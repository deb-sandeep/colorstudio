package com.sandy.colorstudio.ui.image.tools;

import com.sandy.colorstudio.image.region.Region ;
import com.sandy.colorstudio.ui.image.ImageCanvas ;

import javax.swing.JComponent ;
import java.awt.Cursor ;
import java.awt.Graphics2D ;
import java.awt.Rectangle ;
import java.awt.event.MouseEvent ;
import java.awt.geom.Path2D ;
import java.util.ArrayList ;
import java.util.List ;
import java.util.function.Supplier ;

/**
 * Draws a region on the image, in the file's pixels, and hands it on when
 * the mouse is let go. Two tools share it:
 * <ul>
 *   <li><b>Blur / pixelate region</b>: drag a rectangle (⌥-drag for a
 *       freehand lasso); letting go blurs or pixelates it, as the operations
 *       tool panel's Blur | Pixelate switch says, with its settings, and
 *       selects it so the panel's sliders then adjust it. A click clears
 *       the selection.</li>
 *   <li><b>Select region</b>: drag a freehand lasso (⌥-drag for a rectangle);
 *       letting go selects it, and the operations bar's Blur and Pixelate
 *       then apply to it. A click, or Escape, clears the selection.</li>
 * </ul>
 * Escape while drawing drops the region. Regions are kept inside the image.
 */
public class RegionTool implements CanvasTool {

    public enum Kind { OPERATE, SELECT }

    /** What happens to a finished region (or to a click: region null). */
    public interface Host {
        void regionDrawn( Kind kind, Region region ) ;
    }

    /** Lasso points closer than this (file pixels) to the last one are skipped. */
    private static final double LASSO_STEP = 1.5 ;
    /** A drag shorter than this (screen pixels) is a click. */
    private static final int CLICK = 3 ;

    private final Kind kind ;
    private final Host host ;
    private final Supplier<JComponent> controls ;

    // The drag in progress
    private boolean drawing ;
    private boolean lasso ;
    private java.awt.Point pressedAt ;   // canvas
    private double  x0, y0, x1, y1 ;     // rectangle corners, file pixels
    private final List<Region.Point> points = new ArrayList<>() ;

    /** @param controls the Blur / pixelate settings, shown in the tool control panel while the tool is active (null: none) */
    public RegionTool( Kind kind, Host host, Supplier<JComponent> controls ) {
        this.kind  = kind ;
        this.host  = host ;
        this.controls = controls ;
    }

    public Kind kind() { return kind ; }

    @Override
    public String name() {
        return kind == Kind.OPERATE ? "Blur / pixelate region" : "Select region" ;
    }

    @Override
    public String tooltip() {
        if( kind == Kind.OPERATE ) {
            return "Blur / pixelate region: drag a rectangle (⌥-drag: a freehand lasso) to blur or pixelate it, "
                   + "as chosen in the tool panel, with its σ or block size; the region stays selected for the sliders" ;
        }
        return "Select region: drag a freehand lasso (⌥-drag: a rectangle); the tool panel's sliders then "
               + "act on it. Click or Esc clears the selection" ;
    }

    @Override public Cursor cursor() { return Cursor.getPredefinedCursor( Cursor.CROSSHAIR_CURSOR ) ; }

    @Override
    public JComponent controls() {
        return controls == null ? null : controls.get() ;
    }

    /** True if this kind draws a lasso by default (⌥ swaps). */
    private boolean lassoFirst() {
        return kind == Kind.SELECT ;
    }

    @Override
    public void pressed( ImageCanvas canvas, MouseEvent e ) {
        drawing   = true ;
        lasso     = lassoFirst() != e.isAltDown() ;
        pressedAt = e.getPoint() ;
        double[] f = clamped( canvas, e ) ;
        x0 = x1 = f[0] ;
        y0 = y1 = f[1] ;
        points.clear() ;
        points.add( new Region.Point( (int) Math.round( f[0] ), (int) Math.round( f[1] ) ) ) ;
        canvas.repaint() ;
    }

    @Override
    public void dragged( ImageCanvas canvas, MouseEvent e ) {
        if( !drawing ) return ;
        double[] f = clamped( canvas, e ) ;
        x1 = f[0] ;
        y1 = f[1] ;
        if( lasso ) {
            Region.Point last = points.get( points.size() - 1 ) ;
            Region.Point p = new Region.Point( (int) Math.round( f[0] ), (int) Math.round( f[1] ) ) ;
            if( Math.hypot( p.x() - last.x(), p.y() - last.y() ) >= LASSO_STEP ) points.add( p ) ;
        }
        canvas.repaint() ;
    }

    @Override
    public void released( ImageCanvas canvas, MouseEvent e ) {
        if( !drawing ) return ;
        drawing = false ;
        canvas.repaint() ;
        boolean click = pressedAt != null && pressedAt.distance( e.getPoint() ) < CLICK ;
        Region r = click ? null : region() ;
        if( r == null && !click ) return ;   // too thin to be a region
        host.regionDrawn( kind, r ) ;
    }

    @Override
    public boolean escape( ImageCanvas canvas ) {
        if( drawing ) {
            drawing = false ;
            canvas.repaint() ;
            return true ;
        }
        host.regionDrawn( kind, null ) ;   // clears the selection
        return true ;
    }

    @Override
    public void deactivated( ImageCanvas canvas ) {
        drawing = false ;
        canvas.repaint() ;
    }

    @Override
    public void paint( ImageCanvas canvas, Graphics2D g ) {
        if( !drawing ) return ;
        if( lasso ) {
            if( points.size() < 2 ) return ;
            Path2D.Double p = new Path2D.Double() ;
            p.moveTo( points.get( 0 ).x(), points.get( 0 ).y() ) ;
            for( int i = 1; i < points.size(); i++ ) p.lineTo( points.get( i ).x(), points.get( i ).y() ) ;
            p.closePath() ;
            canvas.paintRegion( g, p ) ;
        }
        else {
            Rectangle r = rect() ;
            if( r != null ) canvas.paintRegion( g, r ) ;
        }
    }

    /** The region drawn so far, or null if it has no area. */
    Region region() {
        if( lasso ) return Region.Lasso.simplified( points, LASSO_STEP ) ;
        Rectangle r = rect() ;
        return r == null ? null : new Region.Rect( r.x, r.y, r.width, r.height ) ;
    }

    private Rectangle rect() {
        int ax = (int) Math.round( Math.min( x0, x1 ) ), ay = (int) Math.round( Math.min( y0, y1 ) ) ;
        int bx = (int) Math.round( Math.max( x0, x1 ) ), by = (int) Math.round( Math.max( y0, y1 ) ) ;
        if( bx - ax < 1 || by - ay < 1 ) return null ;
        return new Rectangle( ax, ay, bx - ax, by - ay ) ;
    }

    /** The pointer in file pixels, kept on the image (its edges included). */
    private static double[] clamped( ImageCanvas canvas, MouseEvent e ) {
        double[] f = canvas.toFileCoords( e.getPoint() ) ;
        int w = canvas.getDocument().width(), h = canvas.getDocument().height() ;
        f[0] = Math.max( canvas.originX(), Math.min( canvas.originX() + w, f[0] ) ) ;
        f[1] = Math.max( canvas.originY(), Math.min( canvas.originY() + h, f[1] ) ) ;
        return f ;
    }
}
