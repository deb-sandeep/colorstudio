package com.sandy.colorstudio.ui.wheel.layers;

import com.sandy.colorstudio.colorwheel.WheelGeometry ;
import com.sandy.colorstudio.colorwheel.WheelPoint ;
import com.sandy.colorstudio.colorwheel.layers.Layer ;
import com.sandy.colorstudio.model.StudioModel ;
import com.sandy.colorstudio.model.Target ;
import com.sandy.colorstudio.ui.theme.UiKeys ;

import java.awt.BasicStroke ;
import java.awt.Color ;
import java.awt.Graphics2D ;
import java.awt.geom.Ellipse2D ;
import java.awt.geom.Line2D ;
import java.awt.geom.Point2D ;
import java.util.Locale ;
import java.util.function.Supplier ;

/**
 * The target: its colour inside a dashed magenta ring with four ticks, so
 * it reads apart from paints, mixes and the live mix. A dotted line joins
 * it to the live mix, labelled with how far apart they are.
 */
public class TargetLayer implements Layer {

    private final StudioModel         model ;
    private final Supplier<WheelPoint> dragging ;

    /** @param dragging where the target is being dragged to, or null when it isn't */
    public TargetLayer( StudioModel model, Supplier<WheelPoint> dragging ) {
        this.model    = model ;
        this.dragging = dragging ;
    }

    /** The target ring's radius in pixels, for hit-testing a grab. */
    public static double ringRadius( WheelGeometry geo ) {
        return PaintsLayer.swatchRadius( geo ) * 1.9 ;
    }

    @Override
    public String getName() {
        return "Target" ;
    }

    @Override
    public void render( Graphics2D g, WheelGeometry geo ) {
        Color  ink = UiKeys.color( UiKeys.TARGET_COLOR ) ;
        double rr  = ringRadius( geo ) ;

        Target t = model.getTarget().orElse( null ) ;
        if( t == null ) return ;

        WheelPoint to = dragging.get() ;
        if( to != null ) {
            // Mid-drag: the ring follows the pointer, filled with the colour it would pick
            Target preview = Target.atWheel( to.getRadius(), to.getAngle(), t.placement().lightness() ) ;
            Point2D.Double q = geo.toPixel( preview.wheelPoint() ) ;
            g.setColor( preview.rgb().toAwtColor() ) ;
            g.fill( new Ellipse2D.Double( q.x - rr * 0.62, q.y - rr * 0.62, rr * 1.24, rr * 1.24 ) ) ;
            ring( g, q, rr, ink ) ;
            return ;
        }

        Point2D.Double p = geo.toPixel( t.wheelPoint() ) ;

        Point2D.Double live = LiveMixLayer.position( model, geo ) ;
        Double delta = model.liveMixDelta().orElse( null ) ;
        if( live != null && delta != null && live.distance( p ) > rr + 4 ) {
            g.setStroke( new BasicStroke( 1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 10f, new float[]{ 0.1f, 4.5f }, 0f ) ) ;
            g.setColor( ink ) ;
            g.draw( new Line2D.Double( live, p ) ) ;
            Point2D.Double mid = new Point2D.Double( ( live.x + p.x ) / 2, ( live.y + p.y ) / 2 ) ;
            MixesLayer.label( g, String.format( Locale.ROOT, "ΔE %.1f", delta ), mid, -6, true ) ;
        }

        g.setColor( t.rgb().toAwtColor() ) ;
        g.fill( new Ellipse2D.Double( p.x - rr * 0.62, p.y - rr * 0.62, rr * 1.24, rr * 1.24 ) ) ;
        ring( g, p, rr, ink ) ;
    }

    private static void ring( Graphics2D g, Point2D.Double p, double rr, Color ink ) {
        Ellipse2D circle = new Ellipse2D.Double( p.x - rr, p.y - rr, 2 * rr, 2 * rr ) ;
        g.setStroke( new BasicStroke( 4f ) ) ;
        g.setColor( UiKeys.color( UiKeys.WHEEL_BACKGROUND ) ) ;
        g.draw( circle ) ;
        g.setColor( ink ) ;
        g.setStroke( new BasicStroke( 2f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 10f, new float[]{ 5f, 3.5f }, 0f ) ) ;
        g.draw( circle ) ;
        g.setStroke( new BasicStroke( 2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND ) ) ;
        double a = rr + 2, b = rr + 7 ;
        g.draw( new Line2D.Double( p.x, p.y - a, p.x, p.y - b ) ) ;
        g.draw( new Line2D.Double( p.x, p.y + a, p.x, p.y + b ) ) ;
        g.draw( new Line2D.Double( p.x - a, p.y, p.x - b, p.y ) ) ;
        g.draw( new Line2D.Double( p.x + a, p.y, p.x + b, p.y ) ) ;
    }
}
