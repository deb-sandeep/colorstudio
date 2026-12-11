package com.sandy.colorstudio.colorwheel.layers;

import com.sandy.colorstudio.colorwheel.WheelGeometry ;

import java.awt.FontMetrics ;
import java.awt.geom.Point2D ;
import java.awt.geom.Rectangle2D ;
import java.util.ArrayList ;
import java.util.Comparator ;
import java.util.List ;

/**
 * Greedy placement of name labels next to swatches on the wheel. For each
 * swatch, candidate spots around it are tried (spots facing away from the
 * wheel center first); the first one that stays inside the rim and doesn't
 * overlap anything already placed wins.
 *
 * Callers keep an "occupied" list: add every swatch's
 * {@link #circleBounds} first, then each placed label box as they go.
 */
public class LabelPlacer {

    private final double gapPx ;
    private final double rimPadPx ;

    /**
     * @param gapPx    space between a swatch's edge and its label
     * @param rimPadPx keep labels this far inside the rim
     */
    public LabelPlacer( double gapPx, double rimPadPx ) {
        this.gapPx    = gapPx ;
        this.rimPadPx = rimPadPx ;
    }

    /**
     * Picks a label box next to the swatch at p. Candidates are the eight
     * compass positions around the swatch, tried in order of how much they
     * point away from the wheel center.
     *
     * A label must stay inside the rim - the ring outside it belongs to
     * Layer 0's angle and color-name labels. If every inside spot collides
     * with something, the first inside spot is used anyway; if none is
     * inside at all, the most outward spot is used.
     */
    public Rectangle2D place( FontMetrics fm, String text, Point2D.Double p,
                              double swatchR, WheelGeometry geo,
                              List<Rectangle2D> occupied ) {

        double w = fm.stringWidth( text ) ;
        double h = fm.getAscent() + fm.getDescent() ;
        double d = swatchR + gapPx ;

        // Outward unit vector (from wheel center through the swatch)
        double ox = p.x - geo.getCenterX() ;
        double oy = p.y - geo.getCenterY() ;
        double len = Math.hypot( ox, oy ) ;
        if( len < 1e-6 ) { ox = 1 ; oy = 0 ; } else { ox /= len ; oy /= len ; }
        final double outX = ox, outY = oy ;

        // (dx, dy) = compass direction; box is anchored so it sits beyond
        // the swatch in that direction.
        List<double[]> dirs = new ArrayList<>() ;
        double k = Math.sqrt( 0.5 ) ;
        dirs.add( new double[]{  1,  0 } ) ;
        dirs.add( new double[]{ -1,  0 } ) ;
        dirs.add( new double[]{  0, -1 } ) ;
        dirs.add( new double[]{  0,  1 } ) ;
        dirs.add( new double[]{  k, -k } ) ;
        dirs.add( new double[]{  k,  k } ) ;
        dirs.add( new double[]{ -k, -k } ) ;
        dirs.add( new double[]{ -k,  k } ) ;
        dirs.sort( Comparator.comparingDouble( ( double[] v ) -> -( v[0]*outX + v[1]*outY ) ) ) ;

        Rectangle2D first       = null ;
        Rectangle2D firstInside = null ;
        for( double[] v : dirs ) {
            Rectangle2D box = boxInDirection( p, d, w, h, v[0], v[1] ) ;
            if( first == null ) first = box ;
            if( !insideWheel( box, geo ) ) continue ;
            if( firstInside == null ) firstInside = box ;
            if( !overlapsAny( box, occupied ) ) {
                return box ;
            }
        }
        return firstInside != null ? firstInside : first ;
    }

    /**
     * Box of size w x h whose nearest edge/corner is distance d from p in
     * direction (dx, dy). Horizontal directions center the box vertically,
     * vertical ones center it horizontally.
     */
    private static Rectangle2D boxInDirection( Point2D.Double p, double d,
                                               double w, double h,
                                               double dx, double dy ) {
        double ax = p.x + dx * d ;
        double ay = p.y + dy * d ;

        double x = ( dx > 0.1 ) ? ax : ( dx < -0.1 ) ? ax - w : ax - w / 2 ;
        double y = ( dy > 0.1 ) ? ay : ( dy < -0.1 ) ? ay - h : ay - h / 2 ;
        return new Rectangle2D.Double( x, y, w, h ) ;
    }

    /** True if all four corners of the box lie inside the rim (with a small pad). */
    private boolean insideWheel( Rectangle2D box, WheelGeometry geo ) {
        double limit = geo.getWheelRadiusPx() - rimPadPx ;
        double[][] corners = {
            { box.getMinX(), box.getMinY() }, { box.getMaxX(), box.getMinY() },
            { box.getMinX(), box.getMaxY() }, { box.getMaxX(), box.getMaxY() },
        } ;
        for( double[] c : corners ) {
            if( Math.hypot( c[0] - geo.getCenterX(), c[1] - geo.getCenterY() ) > limit ) {
                return false ;
            }
        }
        return true ;
    }

    private static boolean overlapsAny( Rectangle2D box, List<Rectangle2D> occupied ) {
        for( Rectangle2D o : occupied ) {
            if( box.intersects( o ) ) return true ;
        }
        return false ;
    }

    /** Bounding box of a circle, for the occupied list. */
    public static Rectangle2D circleBounds( Point2D.Double p, double r ) {
        return new Rectangle2D.Double( p.x - r, p.y - r, 2 * r, 2 * r ) ;
    }
}
