package com.sandy.colorstudio.colorwheel.palette;

import java.io.IOException ;
import java.util.ArrayList ;
import java.util.Collections ;
import java.util.Comparator ;
import java.util.List ;
import java.util.Locale ;
/**
 * Holds the palette colors and answers queries over them.
 *
 * The single-criterion methods are conveniences over
 * {@link #search(PaletteQuery)}, which ANDs any combination of criteria.
 * Results keep the palette's file order, except when a name is part of
 * the query: then the best name matches come first.
 */
public class PaletteManager {

    /** Minimum similarity (0..1) for a name to count as a fuzzy match. */
    public static final double DEFAULT_NAME_THRESHOLD = 0.6 ;

    private final List<PaletteColor> colors ;
    private double nameThreshold = DEFAULT_NAME_THRESHOLD ;

    public PaletteManager( List<PaletteColor> colors ) {
        this.colors = Collections.unmodifiableList( new ArrayList<>( colors ) ) ;
    }

    /** Palette manager over the palette bundled on the classpath. */
    public static PaletteManager fromDefaultConfig() throws IOException {
        return new PaletteManager( PaletteConfigReader.loadDefault() ) ;
    }

    public void setNameThreshold( double threshold ) {
        this.nameThreshold = threshold ;
    }

    public List<PaletteColor> getAll() {
        return colors ;
    }

    // ---------------- Single criterion searches ----------------

    public List<PaletteColor> findByName( String name ) {
        return search( new PaletteQuery().name( name ) ) ;
    }

    public List<PaletteColor> findByLuminosity( double minR, double maxR ) {
        return search( new PaletteQuery().luminosity( minR, maxR ) ) ;
    }

    /** See {@link PaletteQuery#angle(double, double)} for how the sweep works. */
    public List<PaletteColor> findByAngle( double fromAngle, double toAngle ) {
        return search( new PaletteQuery().angle( fromAngle, toAngle ) ) ;
    }

    // ---------------- Combined search ----------------

    public List<PaletteColor> search( PaletteQuery q ) {

        List<ScoredColor> hits = new ArrayList<>() ;
        for( PaletteColor c : colors ) {
            if( q.hasLuminosity() && !inLuminosityRange( c, q ) ) continue ;
            if( q.hasAngle()      && !inAngleRange( c, q )      ) continue ;

            double score = 1.0 ;
            if( q.hasName() ) {
                score = nameSimilarity( q.getName(), c.getName() ) ;
                if( score < nameThreshold ) continue ;
            }
            hits.add( new ScoredColor( c, score ) ) ;
        }

        if( q.hasName() ) {
            // Stable sort, so equal scores keep palette order
            hits.sort( Comparator.comparingDouble( ( ScoredColor s ) -> s.score ).reversed() ) ;
        }

        List<PaletteColor> result = new ArrayList<>( hits.size() ) ;
        for( ScoredColor s : hits ) result.add( s.color ) ;
        return result ;
    }

    // ---------------- Matchers ----------------

    private static boolean inLuminosityRange( PaletteColor c, PaletteQuery q ) {
        return c.getR() >= q.getMinR() && c.getR() <= q.getMaxR() ;
    }

    /**
     * True if the color lies on the anticlockwise sweep from fromAngle to
     * toAngle (inclusive). Works in "degrees travelled from fromAngle" so
     * the wrap at 180 / -180 needs no special casing.
     */
    static boolean inAngleRange( PaletteColor c, PaletteQuery q ) {
        double sweep  = positiveMod( q.getToAngle() - q.getFromAngle() ) ;
        double offset = positiveMod( c.getTheta()   - q.getFromAngle() ) ;
        if( sweep == 0 && q.getToAngle().doubleValue() != q.getFromAngle().doubleValue() ) {
            return true ; // e.g. (-180, 180): the whole wheel
        }
        return offset <= sweep ;
    }

    private static double positiveMod( double deg ) {
        double m = deg % 360 ;
        return m < 0 ? m + 360 : m ;
    }

    // ---------------- Fuzzy name matching ----------------

    /**
     * Similarity in [0, 1] between a query and a color name. Case, spaces
     * and punctuation are ignored.
     *
     *   1.0       exact match
     *   0.9       name starts with the query       ("pruss"  -> Prussian Blue)
     *   0.8       a word of the name starts with   ("blue"   -> Prussian Blue)
     *             the query, or the name contains it
     *   otherwise best edit-distance similarity (scaled by 0.79), against the whole name
     *   and each word in it, so typos still match  ("gambodge" -> Gamboge)
     */
    static double nameSimilarity( String query, String name ) {
        String q = normalise( query ) ;
        String n = normalise( name ) ;
        if( q.isEmpty() ) return 0 ;
        if( q.equals( n ) )     return 1.0 ;
        if( n.startsWith( q ) ) return 0.9 ;

        String[] words = name.toLowerCase( Locale.ROOT ).split( "[^a-z0-9]+" ) ;
        for( String w : words ) {
            if( !w.isEmpty() && w.startsWith( q ) ) return 0.8 ;
        }
        if( n.contains( q ) ) return 0.8 ;

        double best = editSimilarity( q, n ) ;
        for( String w : words ) {
            if( !w.isEmpty() ) best = Math.max( best, editSimilarity( q, w ) ) ;
        }
        // Scale so a typo match never outranks a prefix / substring match
        return best * 0.79 ;
    }

    private static String normalise( String s ) {
        return s.toLowerCase( Locale.ROOT ).replaceAll( "[^a-z0-9]", "" ) ;
    }

    private static double editSimilarity( String a, String b ) {
        int maxLen = Math.max( a.length(), b.length() ) ;
        if( maxLen == 0 ) return 1.0 ;
        return 1.0 - (double)levenshtein( a, b ) / maxLen ;
    }

    private static int levenshtein( String a, String b ) {
        int[] prev = new int[ b.length() + 1 ] ;
        int[] curr = new int[ b.length() + 1 ] ;
        for( int j = 0; j <= b.length(); j++ ) prev[j] = j ;

        for( int i = 1; i <= a.length(); i++ ) {
            curr[0] = i ;
            for( int j = 1; j <= b.length(); j++ ) {
                int cost = a.charAt( i-1 ) == b.charAt( j-1 ) ? 0 : 1 ;
                curr[j] = Math.min( Math.min( curr[j-1] + 1, prev[j] + 1 ),
                                    prev[j-1] + cost ) ;
            }
            int[] t = prev ; prev = curr ; curr = t ;
        }
        return prev[ b.length() ] ;
    }

    private static class ScoredColor {
        final PaletteColor color ;
        final double       score ;
        ScoredColor( PaletteColor color, double score ) {
            this.color = color ;
            this.score = score ;
        }
    }
}
