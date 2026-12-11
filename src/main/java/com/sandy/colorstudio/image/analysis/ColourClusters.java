package com.sandy.colorstudio.image.analysis;

import com.sandy.colorstudio.colorwheel.RgbColor ;
import com.sandy.colorstudio.image.sampling.Sampler ;

import java.awt.image.BufferedImage ;
import java.util.ArrayList ;
import java.util.Comparator ;
import java.util.List ;
import java.util.Random ;
import java.util.function.BooleanSupplier ;

/**
 * An image's main colours: k-means in OKLab (so groups are perceptually
 * even) over up to {@value #MAX_SAMPLES} evenly spread pixels. Each cluster
 * reports the average of its pixels in linear light (how they would blend
 * seen from afar) and its share of the image. Seeded with k-means++ from a
 * fixed seed, so the same image always gives the same clusters.
 * A pure function of the pixels.
 */
public final class ColourClusters {

    public static final int MAX_SAMPLES = 120_000 ;
    private static final int MAX_ROUNDS = 30 ;

    /**
     * One of the image's main colours.
     *
     * @param rgb   the average of its pixels, in linear light
     * @param share its share of the image, 0–1
     */
    public record Cluster( RgbColor rgb, double share ) {}

    private ColourClusters() {}

    /**
     * @param k how many clusters, at least 1 (fewer come back if the image has fewer colours)
     * @return the clusters, largest first, or null if cancelled
     */
    public static List<Cluster> of( BufferedImage src, int k, BooleanSupplier cancelled ) {
        if( k < 1 ) throw new IllegalArgumentException( "k must be at least 1" ) ;
        int w = src.getWidth(), h = src.getHeight() ;
        int step = Math.max( 1, (int) Math.ceil( Math.sqrt( (double) w * h / MAX_SAMPLES ) ) ) ;

        // Samples: OKLab for clustering, linear RGB for the averages
        int cap = ( ( w + step - 1 ) / step ) * ( ( h + step - 1 ) / step ) ;
        float[] lab = new float[ cap * 3 ] ;
        float[] lin = new float[ cap * 3 ] ;
        int n = 0 ;
        int[] row = new int[ w ] ;
        for( int y = step / 2; y < h; y += step ) {
            if( cancelled.getAsBoolean() ) return null ;
            src.getRGB( 0, y, w, 1, row, 0, w ) ;
            for( int x = step / 2; x < w; x += step ) {
                int p = row[x] ;
                double r = Sampler.toLinear( ( p >> 16 ) & 0xFF ), g = Sampler.toLinear( ( p >> 8 ) & 0xFF ), b = Sampler.toLinear( p & 0xFF ) ;
                double[] o = okLab( r, g, b ) ;
                lab[ n * 3 ] = (float) o[0] ; lab[ n * 3 + 1 ] = (float) o[1] ; lab[ n * 3 + 2 ] = (float) o[2] ;
                lin[ n * 3 ] = (float) r ;    lin[ n * 3 + 1 ] = (float) g ;    lin[ n * 3 + 2 ] = (float) b ;
                n++ ;
            }
        }
        if( n == 0 ) return List.of() ;

        double[][] centres = seed( lab, n, k, new Random( 7 ) ) ;
        k = centres.length ;
        int[] assign = new int[ n ] ;
        for( int round = 0; round < MAX_ROUNDS; round++ ) {
            if( cancelled.getAsBoolean() ) return null ;
            boolean moved = false ;
            for( int i = 0; i < n; i++ ) {
                int c = nearest( lab, i, centres ) ;
                if( c != assign[i] || round == 0 ) { moved |= c != assign[i] ; assign[i] = c ; }
            }
            if( !moved && round > 0 ) break ;
            double[][] sum = new double[ k ][ 3 ] ;
            int[] count = new int[ k ] ;
            for( int i = 0; i < n; i++ ) {
                int c = assign[i] ;
                count[c]++ ;
                for( int d = 0; d < 3; d++ ) sum[c][d] += lab[ i * 3 + d ] ;
            }
            for( int c = 0; c < k; c++ ) {
                if( count[c] > 0 ) for( int d = 0; d < 3; d++ ) centres[c][d] = sum[c][d] / count[c] ;
                else centres[c] = farthest( lab, n, assign, centres ) ;   // an emptied cluster takes the worst-fit sample
            }
        }

        double[][] avg = new double[ k ][ 3 ] ;
        int[] count = new int[ k ] ;
        for( int i = 0; i < n; i++ ) {
            int c = assign[i] ;
            count[c]++ ;
            for( int d = 0; d < 3; d++ ) avg[c][d] += lin[ i * 3 + d ] ;
        }
        List<Cluster> out = new ArrayList<>() ;
        for( int c = 0; c < k; c++ ) {
            if( count[c] == 0 ) continue ;
            out.add( new Cluster( new RgbColor( toSrgb( avg[c][0] / count[c] ), toSrgb( avg[c][1] / count[c] ), toSrgb( avg[c][2] / count[c] ) ),
                                  (double) count[c] / n ) ) ;
        }
        out.sort( Comparator.comparingDouble( Cluster::share ).reversed() ) ;
        return List.copyOf( out ) ;
    }

    /** k-means++: each next centre is a sample picked with odds by its squared distance to the nearest centre so far. */
    private static double[][] seed( float[] lab, int n, int k, Random rnd ) {
        List<double[]> centres = new ArrayList<>() ;
        int first = rnd.nextInt( n ) ;
        centres.add( point( lab, first ) ) ;
        double[] d2 = new double[ n ] ;
        for( int i = 0; i < n; i++ ) d2[i] = dist2( lab, i, centres.get( 0 ) ) ;
        while( centres.size() < k ) {
            double total = 0 ;
            for( double v : d2 ) total += v ;
            if( total <= 1e-12 ) break ;   // every sample sits on a centre: fewer colours than k
            double pick = rnd.nextDouble() * total ;
            int chosen = n - 1 ;
            for( int i = 0; i < n; i++ ) {
                pick -= d2[i] ;
                if( pick <= 0 ) { chosen = i ; break ; }
            }
            double[] c = point( lab, chosen ) ;
            centres.add( c ) ;
            for( int i = 0; i < n; i++ ) d2[i] = Math.min( d2[i], dist2( lab, i, c ) ) ;
        }
        return centres.toArray( new double[0][] ) ;
    }

    private static double[] farthest( float[] lab, int n, int[] assign, double[][] centres ) {
        int worst = 0 ;
        double far = -1 ;
        for( int i = 0; i < n; i++ ) {
            double d = dist2( lab, i, centres[ assign[i] ] ) ;
            if( d > far ) { far = d ; worst = i ; }
        }
        return point( lab, worst ) ;
    }

    private static int nearest( float[] lab, int i, double[][] centres ) {
        int best = 0 ;
        double bd = Double.MAX_VALUE ;
        for( int c = 0; c < centres.length; c++ ) {
            double d = dist2( lab, i, centres[c] ) ;
            if( d < bd ) { bd = d ; best = c ; }
        }
        return best ;
    }

    private static double[] point( float[] lab, int i ) {
        return new double[]{ lab[ i * 3 ], lab[ i * 3 + 1 ], lab[ i * 3 + 2 ] } ;
    }

    private static double dist2( float[] lab, int i, double[] c ) {
        double a = lab[ i * 3 ] - c[0], b = lab[ i * 3 + 1 ] - c[1], d = lab[ i * 3 + 2 ] - c[2] ;
        return a * a + b * b + d * d ;
    }

    /** OKLab of a linear-light colour. */
    private static double[] okLab( double r, double g, double b ) {
        double l = Math.cbrt( 0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b ) ;
        double m = Math.cbrt( 0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b ) ;
        double s = Math.cbrt( 0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b ) ;
        return new double[]{
                0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s,
                1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s,
                0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s } ;
    }

    private static int toSrgb( double linear ) {
        double c = linear <= 0.0031308 ? 12.92 * linear : 1.055 * Math.pow( linear, 1 / 2.4 ) - 0.055 ;
        return (int) Math.round( Math.max( 0, Math.min( 1, c ) ) * 255 ) ;
    }
}
