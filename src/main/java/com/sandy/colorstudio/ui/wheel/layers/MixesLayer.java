package com.sandy.colorstudio.ui.wheel.layers;

import com.sandy.colorstudio.colorwheel.WheelGeometry ;
import com.sandy.colorstudio.colorwheel.layers.Layer ;
import com.sandy.colorstudio.core.mixing.ResolvedColor ;
import com.sandy.colorstudio.core.palette.ColorRef ;
import com.sandy.colorstudio.model.StudioModel ;
import com.sandy.colorstudio.ui.theme.UiKeys ;

import javax.swing.UIManager ;
import java.awt.BasicStroke ;
import java.awt.Color ;
import java.awt.Font ;
import java.awt.FontMetrics ;
import java.awt.Graphics2D ;
import java.awt.geom.Point2D ;
import java.awt.geom.RoundRectangle2D ;
import java.util.function.Supplier ;

/**
 * The custom palette's mixes, as rounded squares at their (r, theta), so
 * they read apart from the supply paints' circles. The selected mix gets a
 * square ring and its name.
 */
public class MixesLayer implements Layer {

    private final StudioModel      model ;
    private final Supplier<String> selection ;   // id of the colour to ring and name; null for none

    public MixesLayer( StudioModel model ) {
        this( model, model::getSelection ) ;
    }

    public MixesLayer( StudioModel model, Supplier<String> selection ) {
        this.model     = model ;
        this.selection = selection ;
    }

    /** Half the side of a mix square, in px. Shared with hit testing. */
    public static double halfSide( WheelGeometry geo ) {
        return PaintsLayer.swatchRadius( geo ) * 0.95 ;
    }

    @Override
    public String getName() {
        return "Custom mixes" ;
    }

    @Override
    public void render( Graphics2D g, WheelGeometry geo ) {
        double h = halfSide( geo ) ;
        String selected = selection.get() ;
        Point2D.Double selPoint = null ;
        String         selName  = null ;

        for( ColorRef ref : model.getPalette().members() ) {
            if( !( ref instanceof ColorRef.MixRef ) ) continue ;
            ResolvedColor c = model.resolve( ref ).orElse( null ) ;
            if( c == null ) continue ;
            Point2D.Double p = geo.toPixel( c.wheelPoint() ) ;
            RoundRectangle2D sq = square( p, h, 0 ) ;
            g.setColor( c.rgb().toAwtColor() ) ;
            g.fill( sq ) ;
            g.setColor( UiKeys.color( UiKeys.WHEEL_SELECTION_RING ) ) ;
            g.setStroke( new BasicStroke( 1.4f ) ) ;
            g.draw( sq ) ;
            if( ref.id().equals( selected ) ) {
                selPoint = p ;
                selName  = model.displayName( ref ) ;
            }
        }

        if( selPoint != null ) {
            g.setStroke( new BasicStroke( 2f ) ) ;
            g.setColor( UiKeys.color( UiKeys.WHEEL_BACKGROUND ) ) ;
            g.draw( square( selPoint, h, 1.5 ) ) ;
            g.setColor( UiKeys.color( UiKeys.WHEEL_SELECTION_RING ) ) ;
            g.draw( square( selPoint, h, 3.5 ) ) ;
            label( g, selName, selPoint, h + 6 ) ;
        }
    }

    static RoundRectangle2D square( Point2D.Double p, double half, double grow ) {
        double s = half + grow ;
        return new RoundRectangle2D.Double( p.x - s, p.y - s, 2 * s, 2 * s, s * 0.6, s * 0.6 ) ;
    }

    /** Name below the point, on a background-coloured halo so it reads over anything. */
    static void label( Graphics2D g, String text, Point2D.Double p, double below ) {
        label( g, text, p, below, true ) ;
    }

    /** As above, or above the point when {@code under} is false. */
    static void label( Graphics2D g, String text, Point2D.Double p, double gap, boolean under ) {
        Font base = UIManager.getFont( "Label.font" ) ;
        g.setFont( base.deriveFont( Font.BOLD ) ) ;
        FontMetrics fm = g.getFontMetrics() ;
        float x = (float)( p.x - fm.stringWidth( text ) / 2.0 ) ;
        float y = (float)( under ? p.y + gap + fm.getAscent() : p.y - gap - fm.getDescent() ) ;
        Color bg = UiKeys.color( UiKeys.WHEEL_BACKGROUND ) ;
        g.setColor( new Color( bg.getRed(), bg.getGreen(), bg.getBlue(), 200 ) ) ;
        g.fill( new RoundRectangle2D.Double( x - 3, y - fm.getAscent(), fm.stringWidth( text ) + 6, fm.getHeight(), 6, 6 ) ) ;
        g.setColor( UiKeys.color( UiKeys.WHEEL_LABEL_TEXT ) ) ;
        g.drawString( text, x, y ) ;
    }
}
