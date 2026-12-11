package com.sandy.colorstudio.image.filter;

import com.sandy.colorstudio.image.sampling.Sampler ;

import java.awt.Rectangle ;
import java.awt.image.BufferedImage ;
import java.util.function.BooleanSupplier ;

/**
 * Gaussian blur, done in linear light (like the eyedropper's average), so a
 * blurred edge between two colours goes through the colour they make
 * optically rather than a muddy darker one. A pure function of the pixels;
 * the image's edges are extended.
 *
 * Up to σ = {@value #EXACT_UP_TO} it uses the true Gaussian kernel; above,
 * three box blurs of matched variance, which looks the same and costs the
 * same at any σ.
 */
public final class GaussianBlur {

    public static final double MAX_SIGMA = 20 ;
    static final double EXACT_UP_TO = 3 ;

    private static final float[] TO_LINEAR = new float[ 256 ] ;
    private static final int     LUT = 4096 ;
    private static final int[]   TO_SRGB = new int[ LUT + 1 ] ;
    static {
        for( int i = 0; i < 256; i++ ) TO_LINEAR[i] = (float) Sampler.toLinear( i ) ;
        for( int i = 0; i <= LUT; i++ ) {
            double l = (double) i / LUT ;
            double c = l <= 0.0031308 ? 12.92 * l : 1.055 * Math.pow( l, 1 / 2.4 ) - 0.055 ;
            TO_SRGB[i] = (int) Math.round( Math.max( 0, Math.min( 1, c ) ) * 255 ) ;
        }
    }

    private GaussianBlur() {}

    /** The whole image blurred; σ ≤ 0 gives a plain copy. Null if cancelled. */
    public static BufferedImage of( BufferedImage src, double sigma, BooleanSupplier cancelled ) {
        return of( src, sigma, new Rectangle( 0, 0, src.getWidth(), src.getHeight() ), cancelled ) ;
    }

    /**
     * A copy of the image with the pixels inside {@code area} blurred (those
     * outside unchanged). Pixels within reach of the area are read, so the
     * blur doesn't stop at the area's edge. Null if cancelled.
     */
    public static BufferedImage of( BufferedImage src, double sigma, Rectangle area, BooleanSupplier cancelled ) {
        int w = src.getWidth(), h = src.getHeight() ;
        BufferedImage out = new BufferedImage( w, h, BufferedImage.TYPE_INT_RGB ) ;
        int[] all = src.getRGB( 0, 0, w, h, null, 0, w ) ;
        Rectangle a = area.intersection( new Rectangle( 0, 0, w, h ) ) ;
        if( sigma <= 0 || a.isEmpty() ) {
            out.setRGB( 0, 0, w, h, all, 0, w ) ;
            return out ;
        }
        // Work on the area plus the reach of the kernel
        int reach = (int) Math.ceil( 3 * Math.min( sigma, MAX_SIGMA ) ) + 1 ;
        Rectangle work = new Rectangle( a.x - reach, a.y - reach, a.width + 2 * reach, a.height + 2 * reach )
                .intersection( new Rectangle( 0, 0, w, h ) ) ;
        int ww = work.width, wh = work.height ;
        float[][] ch = new float[3][ ww * wh ] ;
        for( int y = 0; y < wh; y++ ) {
            int srcRow = ( work.y + y ) * w + work.x ;
            for( int x = 0; x < ww; x++ ) {
                int p = all[ srcRow + x ] ;
                int i = y * ww + x ;
                ch[0][i] = TO_LINEAR[ ( p >> 16 ) & 0xFF ] ;
                ch[1][i] = TO_LINEAR[ ( p >>  8 ) & 0xFF ] ;
                ch[2][i] = TO_LINEAR[   p         & 0xFF ] ;
            }
        }
        float[] tmp = new float[ ww * wh ] ;
        for( float[] c : ch ) {
            if( !blurChannel( c, tmp, ww, wh, Math.min( sigma, MAX_SIGMA ), cancelled ) ) return null ;
        }
        for( int y = a.y; y < a.y + a.height; y++ ) {
            int row = ( y - work.y ) * ww - work.x ;
            for( int x = a.x; x < a.x + a.width; x++ ) {
                int i = row + x ;
                all[ y * w + x ] = ( srgb( ch[0][i] ) << 16 ) | ( srgb( ch[1][i] ) << 8 ) | srgb( ch[2][i] ) ;
            }
        }
        out.setRGB( 0, 0, w, h, all, 0, w ) ;
        return out ;
    }

    private static int srgb( float linear ) {
        int i = (int) ( linear * LUT + 0.5f ) ;
        return TO_SRGB[ i < 0 ? 0 : Math.min( LUT, i ) ] ;
    }

    /** Blurs one channel in place (horizontally, then vertically). False if cancelled. */
    private static boolean blurChannel( float[] c, float[] tmp, int w, int h, double sigma, BooleanSupplier cancelled ) {
        if( sigma <= EXACT_UP_TO ) {
            float[] k = kernel( sigma ) ;
            if( !convolveRows( c, tmp, w, h, k, cancelled ) ) return false ;
            return convolveColumns( tmp, c, w, h, k, cancelled ) ;
        }
        for( int box : boxes( sigma, 3 ) ) {
            int r = ( box - 1 ) / 2 ;
            if( r == 0 ) continue ;
            if( !boxRows( c, tmp, w, h, r, cancelled ) ) return false ;
            if( !boxColumns( tmp, c, w, h, r, cancelled ) ) return false ;
        }
        return true ;
    }

    /** The normalised Gaussian kernel out to 3σ. */
    static float[] kernel( double sigma ) {
        int r = Math.max( 1, (int) Math.ceil( 3 * sigma ) ) ;
        float[] k = new float[ 2 * r + 1 ] ;
        double sum = 0 ;
        for( int i = -r; i <= r; i++ ) {
            double v = Math.exp( -( i * i ) / ( 2 * sigma * sigma ) ) ;
            k[ i + r ] = (float) v ;
            sum += v ;
        }
        for( int i = 0; i < k.length; i++ ) k[i] /= sum ;
        return k ;
    }

    /**
     * Widths (odd) of n box blurs whose combined variance is closest to σ²
     * (after Kovesi, "Fast almost-Gaussian filtering").
     */
    static int[] boxes( double sigma, int n ) {
        double ideal = Math.sqrt( 12 * sigma * sigma / n + 1 ) ;
        int wl = (int) Math.floor( ideal ) ;
        if( wl % 2 == 0 ) wl-- ;
        int wu = wl + 2 ;
        double mIdeal = ( 12 * sigma * sigma - n * wl * wl - 4.0 * n * wl - 3.0 * n ) / ( -4.0 * wl - 4 ) ;
        long m = Math.round( mIdeal ) ;
        int[] sizes = new int[ n ] ;
        for( int i = 0; i < n; i++ ) sizes[i] = i < m ? wl : wu ;
        return sizes ;
    }

    private static boolean convolveRows( float[] in, float[] out, int w, int h, float[] k, BooleanSupplier cancelled ) {
        int r = k.length / 2 ;
        for( int y = 0; y < h; y++ ) {
            if( ( y & 63 ) == 0 && cancelled.getAsBoolean() ) return false ;
            int row = y * w ;
            for( int x = 0; x < w; x++ ) {
                float s = 0 ;
                for( int i = -r; i <= r; i++ ) {
                    int xx = x + i ;
                    xx = xx < 0 ? 0 : ( xx >= w ? w - 1 : xx ) ;
                    s += in[ row + xx ] * k[ i + r ] ;
                }
                out[ row + x ] = s ;
            }
        }
        return true ;
    }

    private static boolean convolveColumns( float[] in, float[] out, int w, int h, float[] k, BooleanSupplier cancelled ) {
        int r = k.length / 2 ;
        float[] acc = new float[ w ] ;
        for( int y = 0; y < h; y++ ) {
            if( ( y & 63 ) == 0 && cancelled.getAsBoolean() ) return false ;
            java.util.Arrays.fill( acc, 0 ) ;
            for( int i = -r; i <= r; i++ ) {
                int yy = y + i ;
                yy = yy < 0 ? 0 : ( yy >= h ? h - 1 : yy ) ;
                float kv = k[ i + r ] ;
                int row = yy * w ;
                for( int x = 0; x < w; x++ ) acc[x] += in[ row + x ] * kv ;
            }
            System.arraycopy( acc, 0, out, y * w, w ) ;
        }
        return true ;
    }

    /** A running-sum box blur of radius r along each row, edges extended. */
    private static boolean boxRows( float[] in, float[] out, int w, int h, int r, BooleanSupplier cancelled ) {
        float norm = 1f / ( 2 * r + 1 ) ;
        for( int y = 0; y < h; y++ ) {
            if( ( y & 63 ) == 0 && cancelled.getAsBoolean() ) return false ;
            int row = y * w ;
            double sum = 0 ;
            for( int i = -r; i <= r; i++ ) sum += in[ row + clamp( i, w ) ] ;
            for( int x = 0; x < w; x++ ) {
                out[ row + x ] = (float) ( sum * norm ) ;
                sum += in[ row + clamp( x + r + 1, w ) ] - in[ row + clamp( x - r, w ) ] ;
            }
        }
        return true ;
    }

    private static boolean boxColumns( float[] in, float[] out, int w, int h, int r, BooleanSupplier cancelled ) {
        float norm = 1f / ( 2 * r + 1 ) ;
        double[] sum = new double[ w ] ;
        for( int i = -r; i <= r; i++ ) {
            int row = clamp( i, h ) * w ;
            for( int x = 0; x < w; x++ ) sum[x] += in[ row + x ] ;
        }
        for( int y = 0; y < h; y++ ) {
            if( ( y & 63 ) == 0 && cancelled.getAsBoolean() ) return false ;
            int row = y * w, add = clamp( y + r + 1, h ) * w, sub = clamp( y - r, h ) * w ;
            for( int x = 0; x < w; x++ ) {
                out[ row + x ] = (float) ( sum[x] * norm ) ;
                sum[x] += in[ add + x ] - in[ sub + x ] ;
            }
        }
        return true ;
    }

    private static int clamp( int i, int n ) {
        return i < 0 ? 0 : ( i >= n ? n - 1 : i ) ;
    }
}
