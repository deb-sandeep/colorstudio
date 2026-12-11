package com.sandy.colorstudio.core.mixing;

import com.sandy.colorstudio.colorwheel.RgbColor ;

import java.util.ArrayList ;
import java.util.HashSet ;
import java.util.List ;
import java.util.Set ;
import java.util.concurrent.CancellationException ;
import java.util.concurrent.atomic.AtomicInteger ;
import java.util.function.BooleanSupplier ;
import java.util.function.DoubleConsumer ;
import java.util.stream.IntStream ;

/**
 * Chooses the paints that best cover a set of target colours (e.g. an
 * image's main colours), each target weighted by how much it matters (its
 * share of the image).
 *
 * <p>A target's error, for a set of paints, is the ΔE of the best mix the
 * set can make for it (the same recipes and scoring as {@link OptimalMixSearch}:
 * up to 3 colours, thinned with water if allowed). The palette's score is the
 * weighted mean of the errors, each capped at {@value #CAP} so a colour no
 * paint can reach doesn't swamp the rest.
 *
 * <p>Greedy: starting from the given paints (e.g. the current palette, or
 * none), it adds one paint at a time, each time the one that lowers the
 * score most. A new paint only adds recipes that use it, so each step tries
 * just those. It stops early when another paint would barely help.
 *
 * Synchronous and Swing-free; uses all cores; checks a cancel flag.
 */
public final class PaletteOptimiser {

    /** Errors above this (ΔE × 100) count as this much: the colour is out of reach either way. */
    public static final double CAP = 25 ;

    /** A paint that improves the weighted mean ΔE by less than this (ΔE × 100) isn't added. */
    public static final double MIN_GAIN = 0.15 ;

    /** A colour to cover, and how much it matters (any positive scale). */
    public record Target( RgbColor rgb, double weight ) {}

    /**
     * How well the final paints cover one target.
     *
     * @param best the closest recipe from the paints (null if there are none)
     */
    public record Coverage( Target target, OptimalMixSearch.Result best ) {
        /** ΔE × 100 of the best recipe; {@link Double#POSITIVE_INFINITY} with no paints. */
        public double deltaE() {
            return best == null ? Double.POSITIVE_INFINITY : best.deltaE() ;
        }
    }

    /**
     * @param added       the paints chosen, in the order they were added (best first)
     * @param coverage    each target with its best recipe from start + added
     * @param meanDeltaE  weighted mean ΔE × 100 over the targets (capped), after adding
     * @param startDeltaE the same for the starting paints alone ({@link #CAP} if none)
     * @param stoppedEarly true if fewer were added than asked, because more wouldn't help
     */
    public record Outcome( List<OptimalMixSearch.Candidate> added, List<Coverage> coverage,
                           double meanDeltaE, double startDeltaE, boolean stoppedEarly ) {}

    private final MixingModel               model ;
    private final OptimalMixSearch.Settings settings ;

    /** @param settings recipe size, penalties and water, as for the mix search (the off-palette cost is ignored) */
    public PaletteOptimiser( MixingModel model, OptimalMixSearch.Settings settings ) {
        this.model    = model ;
        this.settings = new OptimalMixSearch.Settings( settings.maxColours(), settings.extraColourCost(), 0, settings.allowWater() ) ;
    }

    /**
     * @param targets the colours to cover
     * @param pool    the paints that may be added
     * @param start   paints already chosen (they stay; pool members among them are skipped)
     * @param add     how many paints to add, at most
     * @throws CancellationException if {@code cancelled} turned true
     */
    public Outcome optimise( List<Target> targets, List<OptimalMixSearch.Candidate> pool,
                             List<OptimalMixSearch.Candidate> start, int add,
                             BooleanSupplier cancelled, DoubleConsumer progress ) {
        int t = targets.size() ;
        double totalWeight = 0 ;
        for( Target tg : targets ) totalWeight += tg.weight() ;
        if( totalWeight <= 0 ) totalWeight = 1 ;

        List<OptimalMixSearch.Candidate> chosen = new ArrayList<>( start ) ;
        Set<String> taken = new HashSet<>() ;
        for( OptimalMixSearch.Candidate c : start ) taken.add( c.ref().id() ) ;

        // Each target's error with the starting paints
        double[] err = new double[ t ] ;
        java.util.Arrays.fill( err, CAP ) ;
        if( !chosen.isEmpty() ) {
            OptimalMixSearch s = new OptimalMixSearch( model, chosen, settings ) ;
            IntStream.range( 0, t ).parallel().forEach( i -> {
                check( cancelled ) ;
                OptimalMixSearch.Result r = s.bestWith( targets.get( i ).rgb(), -1 ) ;
                err[i] = r == null ? CAP : Math.min( CAP, r.deltaE() ) ;
            } ) ;
        }
        double score = weighted( targets, err ) / totalWeight ;
        double startScore = score ;

        List<OptimalMixSearch.Candidate> added = new ArrayList<>() ;
        boolean stoppedEarly = false ;
        int steps = Math.max( 1, add ) ;
        for( int step = 0; step < add; step++ ) {
            List<OptimalMixSearch.Candidate> open = new ArrayList<>() ;
            for( OptimalMixSearch.Candidate c : pool ) if( !taken.contains( c.ref().id() ) ) open.add( c ) ;
            if( open.isEmpty() ) {
                stoppedEarly = true ;
                break ;
            }
            final int stepNo = step ;
            final double[] base = err.clone() ;
            AtomicInteger done = new AtomicInteger() ;
            double[][] errWith = new double[ open.size() ][] ;
            IntStream.range( 0, open.size() ).parallel().forEach( ci -> {
                check( cancelled ) ;
                List<OptimalMixSearch.Candidate> withIt = new ArrayList<>( chosen ) ;
                withIt.add( open.get( ci ) ) ;
                OptimalMixSearch s = new OptimalMixSearch( model, withIt, settings ) ;
                int must = withIt.size() - 1 ;
                double[] e = new double[ t ] ;
                for( int i = 0; i < t; i++ ) {
                    OptimalMixSearch.Result r = s.bestWith( targets.get( i ).rgb(), must ) ;
                    e[i] = Math.min( base[i], r == null ? CAP : Math.min( CAP, r.deltaE() ) ) ;
                }
                errWith[ ci ] = e ;
                progress.accept( ( stepNo + (double) done.incrementAndGet() / open.size() ) / ( steps + 1 ) ) ;
            } ) ;
            check( cancelled ) ;

            int bestIdx = -1 ;
            double bestScore = Double.POSITIVE_INFINITY ;
            for( int ci = 0; ci < open.size(); ci++ ) {
                double sc = weighted( targets, errWith[ ci ] ) / totalWeight ;
                if( sc < bestScore - 1e-12 ) { bestScore = sc ; bestIdx = ci ; }
            }
            if( !chosen.isEmpty() && score - bestScore < MIN_GAIN ) {
                stoppedEarly = true ;
                break ;
            }
            OptimalMixSearch.Candidate pick = open.get( bestIdx ) ;
            chosen.add( pick ) ;
            added.add( pick ) ;
            taken.add( pick.ref().id() ) ;
            System.arraycopy( errWith[ bestIdx ], 0, err, 0, t ) ;
            score = bestScore ;
        }

        // The recipes the final paints make for each target
        List<Coverage> coverage = new ArrayList<>( t ) ;
        if( chosen.isEmpty() ) {
            for( Target tg : targets ) coverage.add( new Coverage( tg, null ) ) ;
        }
        else {
            OptimalMixSearch s = new OptimalMixSearch( model, chosen, settings ) ;
            OptimalMixSearch.Result[] best = new OptimalMixSearch.Result[ t ] ;
            IntStream.range( 0, t ).parallel().forEach( i -> {
                check( cancelled ) ;
                best[i] = s.bestWith( targets.get( i ).rgb(), -1 ) ;
            } ) ;
            for( int i = 0; i < t; i++ ) coverage.add( new Coverage( targets.get( i ), best[i] ) ) ;
        }
        progress.accept( 1 ) ;
        return new Outcome( List.copyOf( added ), List.copyOf( coverage ), score, startScore, stoppedEarly ) ;
    }

    private static double weighted( List<Target> targets, double[] err ) {
        double sum = 0 ;
        for( int i = 0; i < err.length; i++ ) sum += targets.get( i ).weight() * err[i] ;
        return sum ;
    }

    private static void check( BooleanSupplier cancelled ) {
        if( cancelled.getAsBoolean() ) throw new CancellationException() ;
    }
}
