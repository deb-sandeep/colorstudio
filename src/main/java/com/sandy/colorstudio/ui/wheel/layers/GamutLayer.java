package com.sandy.colorstudio.ui.wheel.layers;

import com.sandy.colorstudio.colorwheel.WheelGeometry ;
import com.sandy.colorstudio.colorwheel.WheelPoint ;
import com.sandy.colorstudio.colorwheel.layers.Layer ;
import com.sandy.colorstudio.core.gamut.Gamut ;
import com.sandy.colorstudio.model.StudioModel ;
import com.sandy.colorstudio.model.ViewSettings ;
import com.sandy.colorstudio.ui.theme.UiKeys ;

import java.awt.BasicStroke ;
import java.awt.Color ;
import java.awt.Graphics2D ;
import java.awt.geom.Path2D ;
import java.awt.geom.Point2D ;
import java.util.List ;

/**
 * The achievable gamut of the custom palette: a dotted outline with a faint
 * fill. The wheel's screen mapping is linear in the wheel vector, so the
 * hull's straight edges stay straight on screen.
 */
public class GamutLayer implements Layer {

    private static final BasicStroke OUTLINE =
            new BasicStroke( 1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 10f, new float[]{ 0.1f, 4.5f }, 0f ) ;

    private static final int FILL_ALPHA = 22 ;

    private final StudioModel model ;

    public GamutLayer( StudioModel model ) {
        this.model = model ;
    }

    @Override
    public String getName() {
        return "Achievable gamut" ;
    }

    @Override
    public void render( Graphics2D g, WheelGeometry geo ) {
        Gamut gamut = model.getGamut() ;
        if( !model.getView().showGamut() || gamut.cornerCount() < 2 ) return ;

        Path2D.Double path = path( gamut, geo ) ;

        // With Gamut fill on, the hue colours fill the region, so skip the grey tint
        Color stroke = UiKeys.color( UiKeys.WHEEL_GAMUT_STROKE ) ;
        if( gamut.cornerCount() >= 3 && model.getView().fillMode() != ViewSettings.FillMode.GAMUT ) {
            g.setColor( new Color( stroke.getRed(), stroke.getGreen(), stroke.getBlue(), FILL_ALPHA ) ) ;
            g.fill( path ) ;
        }
        g.setColor( stroke ) ;
        g.setStroke( OUTLINE ) ;
        g.draw( path ) ;
    }

    /** The gamut outline in screen pixels; closed when it has three or more corners. */
    public static Path2D.Double path( Gamut gamut, WheelGeometry geo ) {
        List<WheelPoint> corners = gamut.outline() ;
        Path2D.Double path = new Path2D.Double() ;
        for( int i = 0; i < corners.size(); i++ ) {
            Point2D.Double p = geo.toPixel( corners.get( i ) ) ;
            if( i == 0 ) path.moveTo( p.x, p.y ) ;
            else         path.lineTo( p.x, p.y ) ;
        }
        if( corners.size() >= 3 ) path.closePath() ;
        return path ;
    }
}
