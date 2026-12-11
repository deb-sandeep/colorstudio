package com.sandy.colorstudio.core.mixing;

import com.sandy.colorstudio.colorwheel.RgbColor ;
import com.sandy.colorstudio.core.palette.ColorRef ;
import com.sandy.colorstudio.core.palette.Ingredient ;

import java.util.ArrayList ;
import java.util.Comparator ;
import java.util.HashMap ;
import java.util.List ;
import java.util.Map ;
import java.util.concurrent.CancellationException ;
import java.util.concurrent.atomic.AtomicInteger ;
import java.util.function.BooleanSupplier ;
import java.util.function.DoubleConsumer ;
import java.util.stream.IntStream ;

/**
 * Finds the recipe that comes closest to a target colour.
 *
 * Tries every single colour, every pair in whole-number parts 1–8 and
 * every triple in parts 1–5 (ratios in lowest terms, so 2:2 isn't tried
 * again after 1:1), each at the strength of water that suits it best. Each
 * candidate is scored as
 * <pre>
 *   cost = ΔE(mix, target) + λn · (colours − 1) + λp · (colours not in the palette)
 * </pre>
 * in display units (ΔE × 100), so a simpler recipe or one from the palette
 * wins unless a busier one is clearly closer.
 *
 * Synchronous and Swing-free: the caller runs it on a background thread,
 * passes a cancel flag and gets progress from 0 to 1. Uses all cores.
 */
public final class OptimalMixSearch {

    public static final int MAX_PAIR_PARTS   = 8 ;
    public static final int MAX_TRIPLE_PARTS = 5 ;

    /** One colour the search may use. */
    public record Candidate( ColorRef ref, ResolvedColor color, boolean inPalette ) {}

    /**
     * @param maxColours     1–3
     * @param extraColourCost λn: cost of each colour beyond the first (ΔE × 100)
     * @param offPaletteCost  λp: cost of each colour not in the palette (ΔE × 100); 0 to not mind
     * @param allowWater     try thinning each recipe (strengths down to {@link Dilution#MIN_STRENGTH})
     */
    public record Settings( int maxColours, double extraColourCost, double offPaletteCost, boolean allowWater ) {
        public static final double DEFAULT_EXTRA_COLOUR_COST = 0.6 ;
        public static final double DEFAULT_OFF_PALETTE_COST  = 1.5 ;

        public Settings {
            if( maxColours < 1 || maxColours > 3 ) throw new IllegalArgumentException( "maxColours must be 1–3" ) ;
        }

        public static Settings defaults( boolean preferPalette ) {
            return new Settings( 3, DEFAULT_EXTRA_COLOUR_COST, preferPalette ? DEFAULT_OFF_PALETTE_COST : 0, true ) ;
        }
    }

    /**
     * A recipe found by the search.
     *
     * @param deltaE   ΔE × 100 between the mix (at {@code strength}) and the target
     * @param cost     deltaE plus the penalties; lower is better
     */
    public record Result( List<Ingredient> recipe, double strength, ResolvedColor color,
                          double deltaE, double cost ) {}

    private final MixingModel model ;
    private final List<Candidate> pool ;
    private final Settings settings ;

    public OptimalMixSearch( MixingModel model, List<Candidate> pool, Settings settings ) {
        this.model    = model ;
        this.pool     = List.copyOf( pool ) ;
        this.settings = settings ;
    }

    /**
     * The best recipes, best first, at most {@code count} and each with a
     * different set of colours.
     *
     * @throws CancellationException if {@code cancelled} turned true
     */
    public List<Result> search( RgbColor target, int count, BooleanSupplier cancelled, DoubleConsumer progress ) {
        if( pool.isEmpty() ) return List.of() ;
        double[] goal = OkLab.of( target ) ;
        int n = pool.size() ;

        List<int[]> pairRatios   = ratios( 2, MAX_PAIR_PARTS ) ;
        List<int[]> tripleRatios = ratios( 3, MAX_TRIPLE_PARTS ) ;

        // Work is split by the first colour; later firsts have fewer partners
        long total = 0 ;
        long[] work = new long[ n ] ;
        for( int i = 0; i < n; i++ ) {
            long rest = n - 1 - i ;
            work[ i ] = 1 + ( settings.maxColours() >= 2 ? rest * pairRatios.size() : 0 )
                          + ( settings.maxColours() >= 3 ? rest * ( rest - 1 ) / 2 * tripleRatios.size() : 0 ) ;
            total += work[ i ] ;
        }
        final long grandTotal = total ;
        AtomicInteger doneMillis = new AtomicInteger() ;
        java.util.concurrent.atomic.AtomicLong done = new java.util.concurrent.atomic.AtomicLong() ;

        List<Best> perFirst = IntStream.range( 0, n ).parallel().mapToObj( i -> {
            Best best = new Best( count ) ;
            check( cancelled ) ;
            try_( best, goal, new int[]{ i }, new int[]{ 1 } ) ;
            if( settings.maxColours() >= 2 ) {
                for( int j = i + 1; j < n; j++ ) {
                    for( int[] r : pairRatios ) try_( best, goal, new int[]{ i, j }, r ) ;
                }
            }
            if( settings.maxColours() >= 3 ) {
                for( int j = i + 1; j < n; j++ ) {
                    check( cancelled ) ;
                    for( int k = j + 1; k < n; k++ ) {
                        for( int[] r : tripleRatios ) try_( best, goal, new int[]{ i, j, k }, r ) ;
                    }
                }
            }
            long d = done.addAndGet( work[ i ] ) ;
            int millis = (int)( 1000 * d / grandTotal ) ;
            if( millis > doneMillis.getAndAccumulate( millis, Math::max ) ) progress.accept( millis / 1000.0 ) ;
            return best ;
        } ).toList() ;
        check( cancelled ) ;

        Best all = new Best( count ) ;
        for( Best b : perFirst ) for( Scored s : b.list ) all.offer( s ) ;

        List<Result> results = new ArrayList<>() ;
        for( Scored s : all.sorted() ) results.add( toResult( s, goal ) ) ;
        results.sort( Comparator.comparingDouble( Result::cost ) ) ;
        progress.accept( 1 ) ;
        return results ;
    }

    /**
     * The best recipe that uses pool colour {@code must} (any recipe if
     * {@code must} is negative), with the same scoring as {@link #search}.
     * Runs on the calling thread, for callers that run many small searches
     * side by side (e.g. the palette optimiser).
     *
     * @return the best recipe, or null if the pool is empty
     */
    public Result bestWith( RgbColor target, int must ) {
        int n = pool.size() ;
        if( n == 0 || must >= n ) return null ;
        double[] goal = OkLab.of( target ) ;
        Best best = new Best( 1 ) ;
        int[] one = { 1 } ;
        List<int[]> pairRatios   = settings.maxColours() >= 2 ? RATIOS_2 : List.of() ;
        List<int[]> tripleRatios = settings.maxColours() >= 3 ? RATIOS_3 : List.of() ;
        for( int i = 0; i < n; i++ ) {
            if( must < 0 || i == must ) try_( best, goal, new int[]{ i }, one ) ;
            for( int j = i + 1; j < n; j++ ) {
                boolean pairHas = must < 0 || i == must || j == must ;
                if( pairHas ) for( int[] r : pairRatios ) try_( best, goal, new int[]{ i, j }, r ) ;
                if( tripleRatios.isEmpty() ) continue ;
                for( int k = j + 1; k < n; k++ ) {
                    if( !pairHas && k != must ) continue ;
                    for( int[] r : tripleRatios ) try_( best, goal, new int[]{ i, j, k }, r ) ;
                }
            }
        }
        List<Scored> found = best.sorted() ;
        return found.isEmpty() ? null : toResult( found.get( 0 ), goal ) ;
    }

    private static final List<int[]> RATIOS_2 = ratios( 2, MAX_PAIR_PARTS ) ;
    private static final List<int[]> RATIOS_3 = ratios( 3, MAX_TRIPLE_PARTS ) ;

    /** Reports a candidate through the real model and 8-bit colour, as the mixing pane will show it. */
    private Result toResult( Scored s, double[] goal ) {
        List<Ingredient> recipe = new ArrayList<>() ;
        List<MixingModel.Part> parts = new ArrayList<>() ;
        for( int t = 0; t < s.idx.length; t++ ) {
            recipe.add( new Ingredient( pool.get( s.idx[ t ] ).ref(), s.parts[ t ] ) ) ;
            parts .add( new MixingModel.Part( pool.get( s.idx[ t ] ).color(), s.parts[ t ] ) ) ;
        }
        double strength = Math.round( s.strength * 100 ) / 100.0 ;
        ResolvedColor colour = Dilution.dilute( model.mix( parts ), strength ) ;
        double dE = OkLab.display( OkLab.deltaE( OkLab.of( colour.rgb() ), goal ) ) ;
        return new Result( List.copyOf( recipe ), strength, colour, dE, dE + penalty( s.idx ) ) ;
    }

    // ---------------- Scoring ----------------

    private void try_( Best best, double[] goal, int[] idx, int[] parts ) {
        double penalty = penalty( idx ) ;
        if( penalty >= best.worstKept() ) return ;    // can't make the list whatever its ΔE

        List<MixingModel.Part> list = new ArrayList<>( idx.length ) ;
        for( int t = 0; t < idx.length; t++ ) list.add( new MixingModel.Part( pool.get( idx[ t ] ).color(), parts[ t ] ) ) ;
        RgbColor rgb = model.mixRgb( list ) ;

        double r = Math.max( 1e-3, LinearRgbModel.toLinear( rgb.getRed() ) ) ;
        double g = Math.max( 1e-3, LinearRgbModel.toLinear( rgb.getGreen() ) ) ;
        double b = Math.max( 1e-3, LinearRgbModel.toLinear( rgb.getBlue() ) ) ;

        double s = 1, dE = distance( goal, r, g, b, 1 ) ;
        if( settings.allowWater() ) {
            // A coarse look first; only a candidate that could still make the list is fine-tuned
            for( double c : COARSE ) {
                double d = distance( goal, r, g, b, c ) ;
                if( d < dE ) { dE = d ; s = c ; }
            }
            if( OkLab.display( dE ) - REFINE_MARGIN + penalty < best.worstKept() ) {
                double[] fine = refineStrength( goal, r, g, b, s ) ;
                if( fine[ 1 ] < dE ) { s = fine[ 0 ] ; dE = fine[ 1 ] ; }
            }
        }
        double cost = OkLab.display( dE ) + penalty ;
        if( cost < best.worstKept() ) best.offer( new Scored( idx.clone(), parts.clone(), s, cost ) ) ;
    }

    private double penalty( int[] idx ) {
        double p = settings.extraColourCost() * ( idx.length - 1 ) ;
        for( int i : idx ) if( !pool.get( i ).inPalette() ) p += settings.offPaletteCost() ;
        return p ;
    }

    /** Distance at a strength: water raises each linear channel to the power s (see {@link Dilution}). */
    private static double distance( double[] goal, double r, double g, double b, double s ) {
        double[] lab = s >= 1 ? OkLab.ofLinear( r, g, b )
                              : OkLab.ofLinear( Math.pow( r, s ), Math.pow( g, s ), Math.pow( b, s ) ) ;
        return OkLab.deltaE( lab, goal ) ;
    }

    /** Strengths tried for every candidate (1 is tried too); denser where washes change fast. */
    private static final double[] COARSE = { 0.75, 0.55, 0.4, 0.28, 0.18, 0.1, Dilution.MIN_STRENGTH } ;

    /** How much fine-tuning the strength can still gain over the coarse look, ΔE × 100 (generous). */
    private static final double REFINE_MARGIN = 4 ;

    /** {strength, ΔE}: golden-section search between the coarse steps either side of {@code around}. */
    private static double[] refineStrength( double[] goal, double r, double g, double b, double around ) {
        double a = Dilution.MIN_STRENGTH, c = 1 ;
        for( double x : COARSE ) {
            if( x < around ) { a = Math.max( a, x ) ; break ; }
        }
        for( int i = COARSE.length - 1; i >= 0; i-- ) {
            if( COARSE[ i ] > around ) { c = COARSE[ i ] ; break ; }
        }
        double bestS = around, bestD = distance( goal, r, g, b, around ) ;
        final double phi = ( Math.sqrt( 5 ) - 1 ) / 2 ;
        double x1 = c - phi * ( c - a ), x2 = a + phi * ( c - a ) ;
        double f1 = distance( goal, r, g, b, x1 ), f2 = distance( goal, r, g, b, x2 ) ;
        for( int i = 0; i < 12; i++ ) {
            if( f1 < f2 ) { c = x2 ; x2 = x1 ; f2 = f1 ; x1 = c - phi * ( c - a ) ; f1 = distance( goal, r, g, b, x1 ) ; }
            else          { a = x1 ; x1 = x2 ; f1 = f2 ; x2 = a + phi * ( c - a ) ; f2 = distance( goal, r, g, b, x2 ) ; }
        }
        double s = ( a + c ) / 2, d = distance( goal, r, g, b, s ) ;
        return d < bestD ? new double[]{ s, d } : new double[]{ bestS, bestD } ;
    }

    /** Every ratio of {@code k} parts, each 1..max, in lowest terms. */
    static List<int[]> ratios( int k, int max ) {
        List<int[]> out = new ArrayList<>() ;
        int[] p = new int[ k ] ;
        java.util.Arrays.fill( p, 1 ) ;
        while( true ) {
            int g = 0 ;
            for( int v : p ) g = gcd( g, v ) ;
            if( g == 1 ) out.add( p.clone() ) ;
            int t = k - 1 ;
            while( t >= 0 && p[ t ] == max ) { p[ t ] = 1 ; t-- ; }
            if( t < 0 ) return out ;
            p[ t ]++ ;
        }
    }

    private static int gcd( int a, int b ) {
        return b == 0 ? a : gcd( b, a % b ) ;
    }

    private static void check( BooleanSupplier cancelled ) {
        if( cancelled.getAsBoolean() ) throw new CancellationException() ;
    }

    // ---------------- Keeping the best ----------------

    private record Scored( int[] idx, int[] parts, double strength, double cost ) {
        String key() {
            return java.util.Arrays.toString( idx ) ;
        }
    }

    /** The best few, at most one per set of colours. Not thread-safe: one per worker. */
    private static final class Best {
        private final int capacity ;
        private final Map<String, Scored> bySet = new HashMap<>() ;
        private final List<Scored> list = new ArrayList<>() ;
        private double worst = Double.MAX_VALUE ;

        Best( int capacity ) {
            this.capacity = Math.max( 1, capacity ) ;
        }

        double worstKept() {
            return list.size() < capacity ? Double.MAX_VALUE : worst ;
        }

        void offer( Scored s ) {
            Scored same = bySet.get( s.key() ) ;
            if( same != null ) {
                if( same.cost() <= s.cost() ) return ;
                list.remove( same ) ;
            }
            else if( list.size() >= capacity ) {
                if( s.cost() >= worst ) return ;
                Scored drop = list.stream().max( Comparator.comparingDouble( Scored::cost ) ).get() ;
                list.remove( drop ) ;
                bySet.remove( drop.key() ) ;
            }
            list.add( s ) ;
            bySet.put( s.key(), s ) ;
            worst = list.stream().mapToDouble( Scored::cost ).max().orElse( Double.MAX_VALUE ) ;
        }

        List<Scored> sorted() {
            List<Scored> out = new ArrayList<>( list ) ;
            out.sort( Comparator.comparingDouble( Scored::cost ) ) ;
            return out ;
        }
    }
}
