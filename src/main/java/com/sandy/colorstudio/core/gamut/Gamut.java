package com.sandy.colorstudio.core.gamut;

import com.sandy.colorstudio.colorwheel.WheelPoint ;

import java.awt.geom.Point2D ;
import java.util.ArrayList ;
import java.util.Collections ;
import java.util.List ;

/**
 * The colours reachable by mixing a set of palette colours, under the
 * wheel-vector model: the convex hull of their wheel vectors
 * v = r (cos θ, sin θ).
 *
 * The screen mapping of the wheel is linear in v, so the hull drawn on the
 * wheel is the straight-edged polygon through {@link #outline()}.
 */
public final class Gamut {

    /** Points this close to the boundary count as inside. */
    private static final double EPS = 1e-9 ;

    public static final Gamut EMPTY = new Gamut( List.of() ) ;

    private final List<Point2D.Double> hull ;   // wheel vectors, counter-clockwise

    private Gamut( List<Point2D.Double> hull ) {
        this.hull = hull ;
    }

    public static Gamut of( List<WheelPoint> colours ) {
        List<Point2D.Double> vs = new ArrayList<>() ;
        for( WheelPoint p : colours ) vs.add( toVector( p ) ) ;
        return new Gamut( ConvexHull.of( vs ) ) ;
    }

    public boolean isEmpty() {
        return hull.isEmpty() ;
    }

    /** Number of hull corners: 0 empty, 1 a point, 2 a segment, 3+ a polygon. */
    public int cornerCount() {
        return hull.size() ;
    }

    /** Hull corners as wheel points, in order around the hull. */
    public List<WheelPoint> outline() {
        List<WheelPoint> out = new ArrayList<>() ;
        for( Point2D.Double v : hull ) {
            out.add( new WheelPoint( Math.toDegrees( Math.atan2( v.y, v.x ) ), Math.hypot( v.x, v.y ) ) ) ;
        }
        return Collections.unmodifiableList( out ) ;
    }

    /** True if the wheel point lies inside or on the gamut. */
    public boolean contains( WheelPoint p ) {
        Point2D.Double v = toVector( p ) ;
        switch( hull.size() ) {
            case 0 : return false ;
            case 1 : return hull.get( 0 ).distance( v ) <= EPS ;
            case 2 : return onSegment( hull.get( 0 ), hull.get( 1 ), v ) ;
            default:
                for( int i = 0; i < hull.size(); i++ ) {
                    Point2D.Double a = hull.get( i ), b = hull.get( ( i + 1 ) % hull.size() ) ;
                    if( ConvexHull.cross( a, b, v ) < -EPS ) return false ;
                }
                return true ;
        }
    }

    private static boolean onSegment( Point2D.Double a, Point2D.Double b, Point2D.Double p ) {
        if( Math.abs( ConvexHull.cross( a, b, p ) ) > EPS ) return false ;
        return p.x >= Math.min( a.x, b.x ) - EPS && p.x <= Math.max( a.x, b.x ) + EPS &&
               p.y >= Math.min( a.y, b.y ) - EPS && p.y <= Math.max( a.y, b.y ) + EPS ;
    }

    private static Point2D.Double toVector( WheelPoint p ) {
        double t = Math.toRadians( p.getAngle() ) ;
        return new Point2D.Double( p.getRadius() * Math.cos( t ), p.getRadius() * Math.sin( t ) ) ;
    }
}
