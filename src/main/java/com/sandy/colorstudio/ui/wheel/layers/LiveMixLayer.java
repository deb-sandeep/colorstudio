package com.sandy.colorstudio.ui.wheel.layers;

import com.sandy.colorstudio.colorwheel.WheelGeometry ;
import com.sandy.colorstudio.colorwheel.layers.Layer ;
import com.sandy.colorstudio.core.mixing.ResolvedColor ;
import com.sandy.colorstudio.core.palette.Ingredient ;
import com.sandy.colorstudio.model.StudioModel ;
import com.sandy.colorstudio.ui.theme.UiKeys ;

import java.awt.BasicStroke ;
import java.awt.Color ;
import java.awt.Graphics2D ;
import java.awt.geom.Line2D ;
import java.awt.geom.Path2D ;
import java.awt.geom.Point2D ;

/**
 * The live mix from the mixing pane: a diamond in its colour, with a thin
 * dashed line to each ingredient, thicker for more parts. When the mix is
 * thinned with water, the ingredient lines meet at a small ring (the mix
 * from the tube) and a dotted line runs on to the diluted mix.
 */
public class LiveMixLayer implements Layer {

    private final StudioModel model ;

    public LiveMixLayer( StudioModel model ) {
        this.model = model ;
    }

    @Override
    public String getName() {
        return "Live mix" ;
    }

    @Override
    public void render( Graphics2D g, WheelGeometry geo ) {
        ResolvedColor live = model.getLiveMix().orElse( null ) ;
        if( live == null ) return ;

        Point2D.Double m     = geo.toPixel( live.wheelPoint() ) ;
        Color          ink   = UiKeys.color( UiKeys.MIX_LIVE ) ;
        int            total = model.getMixing().totalParts() ;

        // Ingredient lines meet at the mix straight from the tube; water then carries it to the live mix
        ResolvedColor  full  = model.getLiveMixFull().orElse( live ) ;
        Point2D.Double f     = geo.toPixel( full.wheelPoint() ) ;
        boolean        thinned = model.getMixing().strength() < 1 ;

        for( Ingredient i : model.getMixing().ingredients() ) {
            ResolvedColor c = model.resolve( i.ref() ).orElse( null ) ;
            if( c == null ) continue ;
            float width = (float)( 0.8 + 2.2 * i.parts() / total ) ;
            g.setStroke( new BasicStroke( width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 10f, new float[]{ 5f, 4f }, 0f ) ) ;
            g.setColor( new Color( ink.getRed(), ink.getGreen(), ink.getBlue(), 150 ) ) ;
            g.draw( new Line2D.Double( geo.toPixel( c.wheelPoint() ), f ) ) ;
        }
        if( thinned ) {
            g.setStroke( new BasicStroke( 1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 10f, new float[]{ 0.1f, 4f }, 0f ) ) ;
            g.setColor( ink ) ;
            g.draw( new Line2D.Double( f, m ) ) ;
            double r = PaintsLayer.swatchRadius( geo ) * 0.7 ;
            g.setStroke( new BasicStroke( 1.4f ) ) ;
            g.draw( new java.awt.geom.Ellipse2D.Double( f.x - r, f.y - r, 2 * r, 2 * r ) ) ;   // the tube-strength point
        }

        double s = PaintsLayer.swatchRadius( geo ) * 1.45 ;
        Path2D.Double diamond = new Path2D.Double() ;
        diamond.moveTo( m.x, m.y - s ) ;
        diamond.lineTo( m.x + s, m.y ) ;
        diamond.lineTo( m.x, m.y + s ) ;
        diamond.lineTo( m.x - s, m.y ) ;
        diamond.closePath() ;

        g.setColor( live.rgb().toAwtColor() ) ;
        g.fill( diamond ) ;
        g.setStroke( new BasicStroke( 3.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND ) ) ;
        g.setColor( UiKeys.color( UiKeys.WHEEL_BACKGROUND ) ) ;
        g.draw( diamond ) ;
        g.setStroke( new BasicStroke( 1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND ) ) ;
        g.setColor( ink ) ;
        g.draw( diamond ) ;

    }

    /** Wheel position of the live mix, or null. */
    public static Point2D.Double position( StudioModel model, WheelGeometry geo ) {
        return model.getLiveMix().map( c -> geo.toPixel( c.wheelPoint() ) ).orElse( null ) ;
    }
}
