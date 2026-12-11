package com.sandy.colorstudio.core.gamut;

import java.awt.geom.Point2D ;
import java.util.ArrayList ;
import java.util.Comparator ;
import java.util.List ;

/**
 * Andrew's monotone-chain convex hull, O(n log n).
 */
public final class ConvexHull {

    private static final double EPS = 1e-12 ;

    private ConvexHull() {}

    /**
     * The hull vertices in counter-clockwise order (in a y-up frame), with
     * no repeated first point and no collinear points. Duplicates are
     * removed. Fewer than three distinct points give those points back
     * (one point, or the two ends of a segment).
     */
    public static List<Point2D.Double> of( List<? extends Point2D> input ) {
        List<Point2D.Double> pts = new ArrayList<>() ;
        for( Point2D p : input ) pts.add( new Point2D.Double( p.getX(), p.getY() ) ) ;
        pts.sort( Comparator.comparingDouble( ( Point2D.Double p ) -> p.x ).thenComparingDouble( p -> p.y ) ) ;

        List<Point2D.Double> unique = new ArrayList<>() ;
        for( Point2D.Double p : pts ) {
            if( unique.isEmpty() || unique.get( unique.size() - 1 ).distance( p ) > EPS ) unique.add( p ) ;
        }
        if( unique.size() < 3 ) return unique ;

        List<Point2D.Double> lower = new ArrayList<>() ;
        for( Point2D.Double p : unique ) {
            while( lower.size() >= 2 && cross( lower.get( lower.size() - 2 ), lower.get( lower.size() - 1 ), p ) <= EPS ) {
                lower.remove( lower.size() - 1 ) ;
            }
            lower.add( p ) ;
        }
        List<Point2D.Double> upper = new ArrayList<>() ;
        for( int i = unique.size() - 1; i >= 0; i-- ) {
            Point2D.Double p = unique.get( i ) ;
            while( upper.size() >= 2 && cross( upper.get( upper.size() - 2 ), upper.get( upper.size() - 1 ), p ) <= EPS ) {
                upper.remove( upper.size() - 1 ) ;
            }
            upper.add( p ) ;
        }
        lower.remove( lower.size() - 1 ) ;
        upper.remove( upper.size() - 1 ) ;
        lower.addAll( upper ) ;
        return lower ;   // All points collinear: just the two ends
    }

    /** Cross product of OA × OB; positive when O→A→B turns counter-clockwise. */
    static double cross( Point2D o, Point2D a, Point2D b ) {
        return ( a.getX() - o.getX() ) * ( b.getY() - o.getY() ) -
               ( a.getY() - o.getY() ) * ( b.getX() - o.getX() ) ;
    }
}
