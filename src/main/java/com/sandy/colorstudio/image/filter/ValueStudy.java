package com.sandy.colorstudio.image.filter;

import java.awt.image.BufferedImage ;
import java.util.ArrayList ;
import java.util.Collections ;
import java.util.List ;
import java.util.function.BooleanSupplier ;

/**
 * A value study of an image: its pixels split into a few value groups (for
 * three, dark, midtone and light) by OKLab lightness, each group drawn flat
 * in its median colour. A pure function of the pixels.
 *
 * <p><b>Grouping.</b> Lightness is binned into {@value #BINS} steps and the
 * bins are split into contiguous groups that minimise the spread of
 * lightness inside each group (an exact multi-level Otsu / Jenks split of
 * the histogram). The breaks therefore follow the image: a low-key photo
 * gets its groups among the darks instead of leaving the light group empty.
 * An image with fewer distinct values than asked for gets fewer groups.
 *
 * <p><b>Median colour.</b> The per-channel median of the group's pixels.
 * The median of each channel is the same whether taken in sRGB or in linear
 * light (the transfer curve is monotonic), so this is the median in linear
 * light too.
 */
public final class ValueStudy {

    /** Lightness steps the grouping works on. */
    public static final int BINS = 256 ;

    /**
     * One value group, darkest first.
     *
     * @param rgb       the group's median colour (packed sRGB)
     * @param lightness OKLab lightness of that colour, 0–1
     * @param fromL     lightness at the group's lower edge, 0–1
     * @param toL       lightness at the group's upper edge, 0–1
     * @param pixels    how many pixels fall in the group
     * @param share     the group's share of the image, 0–1
     */
    public record Group( int rgb, double lightness, double fromL, double toL, long pixels, double share ) {}

    private final int           levels ;
    private final boolean       grey ;
    private final List<Group>   groups ;
    private final BufferedImage image ;
    private final byte[]        bins ;        // each pixel's lightness bin (shared, read-only)
    private final int[]         groupOfBin ;

    private ValueStudy( int levels, boolean grey, List<Group> groups, BufferedImage image, byte[] bins, int[] groupOfBin ) {
        this.levels     = levels ;
        this.grey       = grey ;
        this.groups     = groups ;
        this.image      = image ;
        this.bins       = bins ;
        this.groupOfBin = groupOfBin ;
    }

    /** The number of groups asked for (there may be fewer: see {@link #groups()}). */
    public int levels()          { return levels ; }

    /** True if the groups are drawn in greys of their median's lightness, not in colour. */
    public boolean grey()        { return grey ; }

    /** The groups, darkest first. */
    public List<Group> groups()  { return groups ; }

    /** The study: every pixel in its group's median colour (or grey). */
    public BufferedImage image() { return image ; }

    /** The index in {@link #groups()} of the group pixel (x, y) belongs to. */
    public int groupIndexAt( int x, int y ) {
        if( x < 0 || y < 0 || x >= image.getWidth() || y >= image.getHeight() ) {
            throw new IllegalArgumentException( "(" + x + ", " + y + ") is outside the image" ) ;
        }
        return groupOfBin[ bins[ y * image.getWidth() + x ] & 0xFF ] ;
    }

    /** The group pixel (x, y) belongs to. */
    public Group groupAt( int x, int y ) {
        return groups.get( groupIndexAt( x, y ) ) ;
    }

    /**
     * Which chosen group each pixel is in, row by row (the image's size):
     * the group's index + 1, or 0 for a pixel in no chosen group.
     * {@link RegionOverlay} draws it as outlined, dotted areas, keeping the
     * line between two chosen groups that touch.
     *
     * @param groups indices into {@link #groups()}
     * @return the mask, or null if cancelled
     */
    public byte[] mask( java.util.Set<Integer> groups, BooleanSupplier cancelled ) {
        byte[] chosenBin = new byte[ BINS ] ;
        for( int b = 0; b < BINS; b++ ) chosenBin[b] = (byte) ( groups.contains( groupOfBin[b] ) ? groupOfBin[b] + 1 : 0 ) ;
        int w = image.getWidth(), h = image.getHeight() ;
        byte[] m = new byte[ w * h ] ;
        for( int y = 0; y < h; y++ ) {
            if( cancelled.getAsBoolean() ) return null ;
            for( int i = y * w, end = i + w; i < end; i++ ) m[i] = chosenBin[ bins[i] & 0xFF ] ;
        }
        return m ;
    }

    /** Group names, darkest first, for a study of n groups (e.g. Dark, Midtone, Light). */
    public static List<String> groupNames( int n ) {
        switch( n ) {
            case 1:  return List.of( "Value" ) ;
            case 2:  return List.of( "Dark", "Light" ) ;
            case 3:  return List.of( "Dark", "Midtone", "Light" ) ;
            case 4:  return List.of( "Dark", "Dark midtone", "Light midtone", "Light" ) ;
            case 5:  return List.of( "Dark", "Dark midtone", "Midtone", "Light midtone", "Light" ) ;
            default: {
                String[] names = new String[ n ] ;
                for( int i = 0; i < n; i++ ) names[i] = "Value " + ( i + 1 ) + " of " + n + ( i == 0 ? " (darkest)" : i == n - 1 ? " (lightest)" : "" ) ;
                return List.of( names ) ;
            }
        }
    }

    // ---------------- Building ----------------

    /**
     * The lightness bin (0 to {@value #BINS} − 1) of every pixel, row by row.
     * The slow part of a study; reusable for any number of levels.
     *
     * @return the bins, or null if cancelled (checked once per row)
     */
    public static byte[] lightnessBins( BufferedImage src, BooleanSupplier cancelled ) {
        int w = src.getWidth(), h = src.getHeight() ;
        byte[] bins = new byte[ w * h ] ;
        int[] row = new int[ w ] ;
        for( int y = 0; y < h; y++ ) {
            if( cancelled.getAsBoolean() ) return null ;
            src.getRGB( 0, y, w, 1, row, 0, w ) ;
            for( int x = 0; x < w; x++ ) {
                int b = (int) ( ValueView.lightness( row[x] ) * BINS ) ;
                bins[ y * w + x ] = (byte) Math.min( BINS - 1, b ) ;
            }
        }
        return bins ;
    }

    /**
     * Makes the study.
     *
     * @param src    the image (TYPE_INT_RGB or any type getRGB reads)
     * @param bins   its {@link #lightnessBins}
     * @param levels how many groups to make, at least 2
     * @param grey   draw the groups in greys of the same lightness
     * @return the study, or null if cancelled
     */
    public static ValueStudy of( BufferedImage src, byte[] bins, int levels, boolean grey, BooleanSupplier cancelled ) {
        if( levels < 2 ) throw new IllegalArgumentException( "levels must be at least 2: " + levels ) ;
        int w = src.getWidth(), h = src.getHeight() ;
        if( bins.length != w * h ) throw new IllegalArgumentException( "bins don't match the image" ) ;

        long[] hist = new long[ BINS ] ;
        for( byte b : bins ) hist[ b & 0xFF ]++ ;
        int[] starts = split( hist, levels ) ;          // first bin of each group
        int k = starts.length ;
        int[] groupOfBin = new int[ BINS ] ;
        for( int g = 0, b = 0; b < BINS; b++ ) {
            while( g + 1 < k && b >= starts[ g + 1 ] ) g++ ;
            groupOfBin[b] = g ;
        }

        // Per-group channel histograms, for the medians
        int[][][] ch = new int[ k ][ 3 ][ 256 ] ;
        long[] count = new long[ k ] ;
        int[] row = new int[ w ] ;
        for( int y = 0; y < h; y++ ) {
            if( cancelled.getAsBoolean() ) return null ;
            src.getRGB( 0, y, w, 1, row, 0, w ) ;
            for( int x = 0; x < w; x++ ) {
                int g = groupOfBin[ bins[ y * w + x ] & 0xFF ] ;
                int p = row[x] ;
                ch[g][0][ ( p >> 16 ) & 0xFF ]++ ;
                ch[g][1][ ( p >> 8 ) & 0xFF ]++ ;
                ch[g][2][ p & 0xFF ]++ ;
                count[g]++ ;
            }
        }

        List<Group> groups = new ArrayList<>( k ) ;
        int[] paint = new int[ k ] ;
        long total = (long) w * h ;
        for( int g = 0; g < k; g++ ) {
            int rgb = ( median( ch[g][0], count[g] ) << 16 ) | ( median( ch[g][1], count[g] ) << 8 ) | median( ch[g][2], count[g] ) ;
            double L = ValueView.lightness( rgb ) ;
            int end = g + 1 < k ? starts[ g + 1 ] : BINS ;
            groups.add( new Group( rgb, L, (double) starts[g] / BINS, (double) end / BINS,
                                   count[g], total == 0 ? 0 : (double) count[g] / total ) ) ;
            paint[g] = grey ? ValueView.grey( L ) : rgb ;
        }

        BufferedImage out = new BufferedImage( w, h, BufferedImage.TYPE_INT_RGB ) ;
        for( int y = 0; y < h; y++ ) {
            if( cancelled.getAsBoolean() ) return null ;
            for( int x = 0; x < w; x++ ) row[x] = paint[ groupOfBin[ bins[ y * w + x ] & 0xFF ] ] ;
            out.setRGB( 0, y, w, 1, row, 0, w ) ;
        }
        return new ValueStudy( levels, grey, Collections.unmodifiableList( groups ), out, bins, groupOfBin ) ;
    }

    /**
     * Splits the histogram into at most {@code levels} contiguous, non-empty
     * groups with the least total within-group variance (dynamic programming
     * over the occupied bins).
     *
     * @return the first bin of each group, ascending; the first is 0
     */
    static int[] split( long[] hist, int levels ) {
        // Only occupied bins can start a group, so no group is empty
        int[] occupied = new int[ hist.length ] ;
        int m = 0 ;
        for( int b = 0; b < hist.length; b++ ) if( hist[b] > 0 ) occupied[ m++ ] = b ;
        if( m == 0 ) return new int[]{ 0 } ;
        int k = Math.min( levels, m ) ;

        // Prefix sums over the occupied bins: count, Σ value, Σ value²
        double[] n = new double[ m + 1 ], s = new double[ m + 1 ], q = new double[ m + 1 ] ;
        for( int i = 0; i < m; i++ ) {
            double c = hist[ occupied[i] ], v = occupied[i] + 0.5 ;
            n[ i + 1 ] = n[i] + c ;
            s[ i + 1 ] = s[i] + c * v ;
            q[ i + 1 ] = q[i] + c * v * v ;
        }

        // cost[g][j]: best cost of putting occupied bins 0..j−1 into g groups
        double[][] cost = new double[ k + 1 ][ m + 1 ] ;
        int[][]    from = new int[ k + 1 ][ m + 1 ] ;
        for( double[] r : cost ) java.util.Arrays.fill( r, Double.POSITIVE_INFINITY ) ;
        cost[0][0] = 0 ;
        for( int g = 1; g <= k; g++ ) {
            for( int j = g; j <= m - ( k - g ); j++ ) {
                for( int i = g - 1; i < j; i++ ) {   // the last group is bins i..j−1
                    if( cost[ g - 1 ][i] == Double.POSITIVE_INFINITY ) continue ;
                    double cnt = n[j] - n[i], sum = s[j] - s[i] ;
                    double c = cost[ g - 1 ][i] + ( q[j] - q[i] ) - sum * sum / cnt ;
                    if( c < cost[g][j] ) {
                        cost[g][j] = c ;
                        from[g][j] = i ;
                    }
                }
            }
        }

        int[] starts = new int[ k ] ;
        for( int g = k, j = m; g >= 1; g-- ) {
            int i = from[g][j] ;
            starts[ g - 1 ] = occupied[i] ;
            j = i ;
        }
        starts[0] = 0 ;   // the darkest group also covers any empty bins below it
        return starts ;
    }

    /** The lower median of a channel histogram holding {@code n} values. */
    private static int median( int[] hist, long n ) {
        if( n == 0 ) return 0 ;
        long half = ( n + 1 ) / 2, seen = 0 ;
        for( int v = 0; v < hist.length; v++ ) {
            seen += hist[v] ;
            if( seen >= half ) return v ;
        }
        return hist.length - 1 ;
    }
}
