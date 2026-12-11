package com.sandy.colorstudio.colorwheel;

import java.util.ArrayList ;
import java.util.HashMap ;
import java.util.LinkedHashMap ;
import java.util.List ;
import java.util.Map ;

/**
 * Lightness anywhere on the wheel, blended from a few colours whose
 * lightness is known.
 *
 * The colours are joined into triangles (a Delaunay triangulation in wheel
 * coordinates, x = r·cos θ, y = r·sin θ). Inside a triangle lightness is the
 * linear blend of its three corners; outside them all, it is taken from the
 * nearest point on the outer edge. So each colour's own spot has exactly its
 * lightness and lightness changes evenly in between, without the spots that
 * distance weighting leaves around each colour.
 *
 * Immutable and thread-safe once built.
 */
public final class LightnessField {

    private final double[][] pts ;        // { x, y, L }
    private final List<int[]> triangles ; // corner indices into pts
    private final List<int[]> outer ;     // edges on the outside, as index pairs

    /**
     * @param stops {r, θ in degrees, L} for each colour; colours on the same
     *              spot are merged, their lightness averaged
     */
    public LightnessField( List<double[]> stops ) {
        this.pts       = merge( stops ) ;
        this.triangles = pts.length >= 3 ? triangulate( pts ) : List.of() ;
        this.outer     = triangles.isEmpty() ? chain( pts ) : outerEdges( triangles ) ;
    }

    public boolean isEmpty() {
        return pts.length == 0 ;
    }

    /** Lightness at wheel position (r, θ). NaN if the field has no colours. */
    public double at( double r, double thetaDeg ) {
        double a = Math.toRadians( thetaDeg ) ;
        return atXY( r * Math.cos( a ), r * Math.sin( a ) ) ;
    }

    double atXY( double x, double y ) {
        if( pts.length == 0 ) return Double.NaN ;
        if( pts.length == 1 ) return pts[0][2] ;

        for( int[] t : triangles ) {
            double[] p = pts[ t[0] ], q = pts[ t[1] ], s = pts[ t[2] ] ;
            double det = ( q[1] - s[1] ) * ( p[0] - s[0] ) + ( s[0] - q[0] ) * ( p[1] - s[1] ) ;
            double u = ( ( q[1] - s[1] ) * ( x - s[0] ) + ( s[0] - q[0] ) * ( y - s[1] ) ) / det ;
            double v = ( ( s[1] - p[1] ) * ( x - s[0] ) + ( p[0] - s[0] ) * ( y - s[1] ) ) / det ;
            double w = 1 - u - v ;
            if( u >= -1e-9 && v >= -1e-9 && w >= -1e-9 ) return u * p[2] + v * q[2] + w * s[2] ;
        }

        // Outside every triangle: the nearest point on the outer edge
        double bestD = Double.MAX_VALUE, bestL = pts[0][2] ;
        for( int[] e : outer ) {
            double[] p = pts[ e[0] ], q = pts[ e[1] ] ;
            double dx = q[0] - p[0], dy = q[1] - p[1] ;
            double len2 = dx * dx + dy * dy ;
            double t = len2 == 0 ? 0 : Math.max( 0, Math.min( 1, ( ( x - p[0] ) * dx + ( y - p[1] ) * dy ) / len2 ) ) ;
            double cx = p[0] + t * dx, cy = p[1] + t * dy ;
            double d = ( x - cx ) * ( x - cx ) + ( y - cy ) * ( y - cy ) ;
            if( d < bestD ) {
                bestD = d ;
                bestL = p[2] + t * ( q[2] - p[2] ) ;
            }
        }
        return bestL ;
    }

    /** How many triangles the colours make (for tests). */
    int triangleCount() {
        return triangles.size() ;
    }

    // ---------------- Building ----------------

    private static double[][] merge( List<double[]> stops ) {
        Map<String, double[]> bySpot = new LinkedHashMap<>() ;   // key: rounded x,y → {x, y, sumL, n}
        for( double[] s : stops ) {
            double a = Math.toRadians( s[1] ) ;
            double x = s[0] * Math.cos( a ), y = s[0] * Math.sin( a ) ;
            String key = Math.round( x * 1e6 ) + "," + Math.round( y * 1e6 ) ;
            double[] acc = bySpot.computeIfAbsent( key, k -> new double[]{ x, y, 0, 0 } ) ;
            acc[2] += s[2] ;
            acc[3] += 1 ;
        }
        double[][] out = new double[ bySpot.size() ][] ;
        int i = 0 ;
        for( double[] acc : bySpot.values() ) out[ i++ ] = new double[]{ acc[0], acc[1], acc[2] / acc[3] } ;
        return out ;
    }

    /** Bowyer–Watson. Empty if the points all lie on one line. */
    private static List<int[]> triangulate( double[][] p ) {
        int n = p.length ;
        double[][] all = new double[ n + 3 ][] ;
        System.arraycopy( p, 0, all, 0, n ) ;
        // A triangle far larger than the wheel (points are within r <= 1)
        all[ n ]     = new double[]{ -100, -100, 0 } ;
        all[ n + 1 ] = new double[]{  100, -100, 0 } ;
        all[ n + 2 ] = new double[]{    0,  100, 0 } ;

        List<int[]> tris = new ArrayList<>() ;
        tris.add( new int[]{ n, n + 1, n + 2 } ) ;

        for( int i = 0; i < n; i++ ) {
            double x = all[i][0], y = all[i][1] ;
            List<int[]> bad = new ArrayList<>() ;
            for( int[] t : tris ) if( inCircumcircle( all, t, x, y ) ) bad.add( t ) ;

            // The hole's boundary: edges of bad triangles that no other bad triangle shares
            Map<Long, int[]> edges = new HashMap<>() ;
            Map<Long, Integer> count = new HashMap<>() ;
            for( int[] t : bad ) {
                for( int k = 0; k < 3; k++ ) {
                    int a = t[k], b = t[ ( k + 1 ) % 3 ] ;
                    long key = edgeKey( a, b ) ;
                    edges.put( key, new int[]{ a, b } ) ;
                    count.merge( key, 1, Integer::sum ) ;
                }
            }
            tris.removeAll( bad ) ;
            for( Map.Entry<Long, int[]> e : edges.entrySet() ) {
                if( count.get( e.getKey() ) == 1 ) tris.add( new int[]{ e.getValue()[0], e.getValue()[1], i } ) ;
            }
        }

        List<int[]> out = new ArrayList<>() ;
        for( int[] t : tris ) {
            if( t[0] >= n || t[1] >= n || t[2] >= n ) continue ;
            if( Math.abs( area2( all, t ) ) < 1e-12 ) continue ;   // flat
            out.add( t ) ;
        }
        return out ;
    }

    private static boolean inCircumcircle( double[][] p, int[] t, double x, double y ) {
        double[] a = p[ t[0] ], b = p[ t[1] ], c = p[ t[2] ] ;
        double ax = a[0] - x, ay = a[1] - y ;
        double bx = b[0] - x, by = b[1] - y ;
        double cx = c[0] - x, cy = c[1] - y ;
        double det = ( ax * ax + ay * ay ) * ( bx * cy - cx * by )
                   - ( bx * bx + by * by ) * ( ax * cy - cx * ay )
                   + ( cx * cx + cy * cy ) * ( ax * by - bx * ay ) ;
        return area2( p, t ) > 0 ? det > 0 : det < 0 ;
    }

    private static double area2( double[][] p, int[] t ) {
        double[] a = p[ t[0] ], b = p[ t[1] ], c = p[ t[2] ] ;
        return ( b[0] - a[0] ) * ( c[1] - a[1] ) - ( c[0] - a[0] ) * ( b[1] - a[1] ) ;
    }

    private static long edgeKey( int a, int b ) {
        return a < b ? ( (long) a << 32 ) | b : ( (long) b << 32 ) | a ;
    }

    /** Edges used by only one triangle: the outside of the triangulation. */
    private static List<int[]> outerEdges( List<int[]> tris ) {
        Map<Long, int[]> edges = new HashMap<>() ;
        Map<Long, Integer> count = new HashMap<>() ;
        for( int[] t : tris ) {
            for( int k = 0; k < 3; k++ ) {
                int a = t[k], b = t[ ( k + 1 ) % 3 ] ;
                long key = edgeKey( a, b ) ;
                edges.put( key, new int[]{ a, b } ) ;
                count.merge( key, 1, Integer::sum ) ;
            }
        }
        List<int[]> out = new ArrayList<>() ;
        for( Map.Entry<Long, int[]> e : edges.entrySet() ) if( count.get( e.getKey() ) == 1 ) out.add( e.getValue() ) ;
        return out ;
    }

    /** With no triangles (two colours, or all on one line): segments joining them in order along the line. */
    private static List<int[]> chain( double[][] p ) {
        if( p.length < 2 ) return List.of() ;
        double dx = p[ p.length - 1 ][0] - p[0][0], dy = p[ p.length - 1 ][1] - p[0][1] ;
        Integer[] order = new Integer[ p.length ] ;
        for( int i = 0; i < order.length; i++ ) order[i] = i ;
        java.util.Arrays.sort( order, ( i, j ) -> Double.compare( p[i][0] * dx + p[i][1] * dy, p[j][0] * dx + p[j][1] * dy ) ) ;
        List<int[]> out = new ArrayList<>() ;
        for( int k = 0; k + 1 < order.length; k++ ) out.add( new int[]{ order[k], order[ k + 1 ] } ) ;
        return out ;
    }
}
