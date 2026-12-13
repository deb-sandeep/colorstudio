package com.sandy.colorstudio.image.analysis;

import com.sandy.colorstudio.image.analysis.VanishingPoints.Segment ;

import java.awt.image.BufferedImage ;
import java.util.ArrayList ;
import java.util.Comparator ;
import java.util.List ;
import java.util.function.BooleanSupplier ;

/**
 * The first stage of {@link VanishingPoints}: an image's straight edges.
 * The image is reduced to at most {@value VanishingPoints#WORK_SIZE} px on
 * its longer side, in greys, lightly blurred, and its gradient taken
 * (Sobel). Pixels whose edges point the same way are grown into thin
 * regions, strongest edges first (the core of LSD, the Line Segment
 * Detector); a region that is long, thin and well filled becomes a segment
 * along its main axis. A pure function of the pixels.
 */
final class LineSegments {

    private static final double TAU         = Math.toRadians( 22.5 ) ;  // how far an edge may turn and stay in a region
    private static final double MIN_DENSITY = 0.45 ;   // region pixels / its rectangle's area
    private static final double MIN_ASPECT  = 4 ;      // length / width

    private LineSegments() {}

    /**
     * The image's straight edges, in its own pixels, longest first; null if cancelled.
     *
     * @param minLengthPct the shortest to keep, in percent of the image's longer side
     * @param minGradient  the edge strength (Sobel, 0–255 greys) below which a pixel isn't an edge
     */
    static List<Segment> find( BufferedImage src, int minLengthPct, double minGradient, BooleanSupplier cancelled ) {
        int sw = src.getWidth(), sh = src.getHeight() ;
        double scale = Math.min( 1.0, VanishingPoints.WORK_SIZE / (double) Math.max( sw, sh ) ) ;
        int w = Math.max( 1, (int) Math.round( sw * scale ) ), h = Math.max( 1, (int) Math.round( sh * scale ) ) ;
        float[] grey = blur( greys( src, w, h, cancelled ), w, h ) ;
        if( grey == null || cancelled.getAsBoolean() ) return null ;

        // Gradient: magnitude and the angle it points
        float[] mag = new float[ w * h ], ang = new float[ w * h ] ;
        for( int y = 1; y < h - 1; y++ ) {
            for( int x = 1; x < w - 1; x++ ) {
                int i = y * w + x ;
                float gx = ( grey[ i - w + 1 ] + 2 * grey[ i + 1 ] + grey[ i + w + 1 ] )
                         - ( grey[ i - w - 1 ] + 2 * grey[ i - 1 ] + grey[ i + w - 1 ] ) ;
                float gy = ( grey[ i + w - 1 ] + 2 * grey[ i + w ] + grey[ i + w + 1 ] )
                         - ( grey[ i - w - 1 ] + 2 * grey[ i - w ] + grey[ i - w + 1 ] ) ;
                mag[i] = (float) Math.hypot( gx, gy ) ;
                ang[i] = (float) Math.atan2( gy, gx ) ;
            }
        }
        if( cancelled.getAsBoolean() ) return null ;

        // Strongest edges first: bucket the edge pixels by magnitude
        final int bins = 1024 ;
        float top = 0 ;
        for( float m : mag ) top = Math.max( top, m ) ;
        if( top < minGradient ) return List.of() ;
        int[] count = new int[ bins + 1 ] ;
        for( float m : mag ) if( m >= minGradient ) count[ bin( m, top, bins ) ]++ ;
        int[] start = new int[ bins + 1 ] ;
        for( int b = bins - 1; b >= 0; b-- ) start[b] = start[ b + 1 ] + count[ b + 1 ] ;
        int[] order = new int[ start[0] + count[0] ] ;
        int[] fill  = start.clone() ;
        for( int i = 0; i < mag.length; i++ ) if( mag[i] >= minGradient ) order[ fill[ bin( mag[i], top, bins ) ]++ ] = i ;

        double minLength = Math.max( 10, minLengthPct / 100.0 * Math.max( w, h ) ) ;
        boolean[] used = new boolean[ w * h ] ;
        int[] region = new int[ w * h ] ;
        List<Segment> out = new ArrayList<>() ;
        for( int k = 0; k < order.length; k++ ) {
            if( ( k & 0xFFF ) == 0 && cancelled.getAsBoolean() ) return null ;
            int seed = order[k] ;
            if( used[seed] ) continue ;
            int n = grow( seed, w, h, mag, ang, used, region, TAU, minGradient ) ;
            if( n < minLength / 2 ) continue ;
            Segment s = fit( region, n, w, mag, ang, minLength ) ;
            // A region that came out thick or ragged has usually run into a neighbouring edge:
            // give its pixels back and grow it again, keeping closer to the seed's direction
            for( double tau = TAU / 2; s == null && tau >= TAU / 4 - 1e-9; tau /= 2 ) {
                for( int i = 0; i < n; i++ ) used[ region[i] ] = false ;
                n = grow( seed, w, h, mag, ang, used, region, tau, minGradient ) ;
                if( n < minLength / 2 ) break ;
                s = fit( region, n, w, mag, ang, minLength ) ;
            }
            if( s != null ) out.add( new Segment( ( s.x1() + 0.5 ) / scale, ( s.y1() + 0.5 ) / scale,
                                                  ( s.x2() + 0.5 ) / scale, ( s.y2() + 0.5 ) / scale ) ) ;
        }
        out.sort( Comparator.comparingDouble( Segment::length ).reversed() ) ;
        return out ;
    }

    private static int bin( float m, float top, int bins ) {
        return Math.min( bins, (int) ( m / top * bins ) ) ;
    }

    /** The image in greys (0–255), reduced to w × h by averaging the pixels each covers. */
    private static float[] greys( BufferedImage src, int w, int h, BooleanSupplier cancelled ) {
        int sw = src.getWidth(), sh = src.getHeight() ;
        float[] sum = new float[ w * h ] ;
        int[]   n   = new int[ w * h ] ;
        int[] row = new int[ sw ] ;
        int[] colOf = new int[ sw ] ;
        for( int x = 0; x < sw; x++ ) colOf[x] = Math.min( w - 1, (int) ( (long) x * w / sw ) ) ;
        for( int y = 0; y < sh; y++ ) {
            if( ( y & 63 ) == 0 && cancelled.getAsBoolean() ) return null ;
            src.getRGB( 0, y, sw, 1, row, 0, sw ) ;
            int base = Math.min( h - 1, (int) ( (long) y * h / sh ) ) * w ;
            for( int x = 0; x < sw; x++ ) {
                int p = row[x] ;
                float g = 0.299f * ( ( p >> 16 ) & 0xFF ) + 0.587f * ( ( p >> 8 ) & 0xFF ) + 0.114f * ( p & 0xFF ) ;
                sum[ base + colOf[x] ] += g ;
                n  [ base + colOf[x] ]++ ;
            }
        }
        for( int i = 0; i < sum.length; i++ ) if( n[i] > 0 ) sum[i] /= n[i] ;
        return sum ;
    }

    /** A light 5-tap binomial blur, to quieten noise and pixel steps before the gradient. */
    private static float[] blur( float[] in, int w, int h ) {
        if( in == null ) return null ;
        float[] k = { 1 / 16f, 4 / 16f, 6 / 16f, 4 / 16f, 1 / 16f } ;
        float[] tmp = new float[ in.length ], out = new float[ in.length ] ;
        for( int y = 0; y < h; y++ ) {
            for( int x = 0; x < w; x++ ) {
                float s = 0 ;
                for( int j = -2; j <= 2; j++ ) s += k[ j + 2 ] * in[ y * w + Math.max( 0, Math.min( w - 1, x + j ) ) ] ;
                tmp[ y * w + x ] = s ;
            }
        }
        for( int y = 0; y < h; y++ ) {
            for( int x = 0; x < w; x++ ) {
                float s = 0 ;
                for( int j = -2; j <= 2; j++ ) s += k[ j + 2 ] * tmp[ Math.max( 0, Math.min( h - 1, y + j ) ) * w + x ] ;
                out[ y * w + x ] = s ;
            }
        }
        return out ;
    }

    /**
     * Grows a region from the seed over neighbouring edge pixels whose
     * gradient points within tau of the region's mean direction.
     * Its pixels go into {@code region}; returns how many.
     */
    private static int grow( int seed, int w, int h, float[] mag, float[] ang, boolean[] used, int[] region, double tau,
                             double minGradient ) {
        int n = 0 ;
        region[ n++ ] = seed ;
        used[seed] = true ;
        double sx = Math.cos( ang[seed] ), sy = Math.sin( ang[seed] ) ;
        double mean = ang[seed] ;
        for( int r = 0; r < n; r++ ) {
            int p = region[r], px = p % w, py = p / w ;
            for( int dy = -1; dy <= 1; dy++ ) {
                int y = py + dy ;
                if( y < 1 || y >= h - 1 ) continue ;
                for( int dx = -1; dx <= 1; dx++ ) {
                    int x = px + dx ;
                    if( x < 1 || x >= w - 1 ) continue ;
                    int q = y * w + x ;
                    if( used[q] || mag[q] < minGradient || angleDiff( ang[q], mean ) > tau ) continue ;
                    used[q] = true ;
                    region[ n++ ] = q ;
                    sx += Math.cos( ang[q] ) ;
                    sy += Math.sin( ang[q] ) ;
                    mean = Math.atan2( sy, sx ) ;
                }
            }
        }
        return n ;
    }

    private static double angleDiff( double a, double b ) {
        double d = Math.abs( a - b ) % ( 2 * Math.PI ) ;
        return d > Math.PI ? 2 * Math.PI - d : d ;
    }

    /**
     * The segment along a region's main axis (weighted by edge strength), if
     * the region is long enough, thin, well filled and lies across its edges.
     * In working pixels; null if it doesn't qualify.
     */
    private static Segment fit( int[] region, int n, int w, float[] mag, float[] ang, double minLength ) {
        double sw = 0, cx = 0, cy = 0 ;
        for( int i = 0; i < n; i++ ) {
            int p = region[i] ;
            double m = mag[p] ;
            sw += m ; cx += m * ( p % w ) ; cy += m * ( p / w ) ;
        }
        cx /= sw ; cy /= sw ;
        double sxx = 0, syy = 0, sxy = 0 ;
        for( int i = 0; i < n; i++ ) {
            int p = region[i] ;
            double m = mag[p], dx = p % w - cx, dy = p / w - cy ;
            sxx += m * dx * dx ; syy += m * dy * dy ; sxy += m * dx * dy ;
        }
        double theta = 0.5 * Math.atan2( 2 * sxy, sxx - syy ) ;   // the main axis
        double ux = Math.cos( theta ), uy = Math.sin( theta ) ;

        // The axis should run along the edge, i.e. across the gradient
        double gx = 0, gy = 0 ;
        for( int i = 0; i < n; i++ ) {
            gx += Math.cos( ang[ region[i] ] ) ;
            gy += Math.sin( ang[ region[i] ] ) ;
        }
        double gl = Math.hypot( gx, gy ) ;
        if( gl == 0 || Math.abs( ux * gx + uy * gy ) / gl > Math.sin( TAU ) ) return null ;

        double tMin = Double.MAX_VALUE, tMax = -Double.MAX_VALUE, nMin = Double.MAX_VALUE, nMax = -Double.MAX_VALUE ;
        for( int i = 0; i < n; i++ ) {
            int p = region[i] ;
            double dx = p % w - cx, dy = p / w - cy ;
            double t = dx * ux + dy * uy, o = -dx * uy + dy * ux ;
            tMin = Math.min( tMin, t ) ; tMax = Math.max( tMax, t ) ;
            nMin = Math.min( nMin, o ) ; nMax = Math.max( nMax, o ) ;
        }
        double length = tMax - tMin + 1, width = nMax - nMin + 1 ;
        if( length < minLength || length / width < MIN_ASPECT || n / ( length * width ) < MIN_DENSITY ) return null ;
        return new Segment( cx + tMin * ux, cy + tMin * uy, cx + tMax * ux, cy + tMax * uy ) ;
    }
}
