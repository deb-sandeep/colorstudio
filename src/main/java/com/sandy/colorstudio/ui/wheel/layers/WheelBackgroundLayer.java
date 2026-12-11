package com.sandy.colorstudio.ui.wheel.layers;

import com.sandy.colorstudio.colorwheel.WheelGeometry ;
import com.sandy.colorstudio.colorwheel.layers.Layer ;
import com.sandy.colorstudio.ui.theme.UiKeys ;

import java.awt.Graphics2D ;
import java.awt.geom.Ellipse2D ;

/** The wheel disc in the theme's wheel background colour. */
public class WheelBackgroundLayer implements Layer {

    @Override
    public String getName() {
        return "Background" ;
    }

    @Override
    public void render( Graphics2D g, WheelGeometry geo ) {
        double R = geo.getWheelRadiusPx() ;
        g.setColor( UiKeys.color( UiKeys.WHEEL_BACKGROUND ) ) ;
        g.fill( new Ellipse2D.Double( geo.getCenterX() - R, geo.getCenterY() - R, 2 * R, 2 * R ) ) ;
    }
}
