package com.sandy.colorstudio.ui.wheel.layers;

import com.sandy.colorstudio.colorwheel.HueFamily ;
import com.sandy.colorstudio.colorwheel.WheelGeometry ;
import com.sandy.colorstudio.colorwheel.layers.L0_WheelFrameLayer ;
import com.sandy.colorstudio.colorwheel.layers.Layer ;
import com.sandy.colorstudio.ui.theme.UiKeys ;

import java.awt.Graphics2D ;

/**
 * Rings, spokes, hue axes and their labels: the colorwheel package's
 * {@link L0_WheelFrameLayer}, drawn with the current theme's colours.
 * The style is rebuilt on every paint, so a theme switch shows at once.
 */
public class WheelFrameLayer implements Layer {

    /** Labels are scaled up from the 2000 px export proportions, to stay readable on screen. */
    private static final double FONT_SCALE = 1.25 ;

    @Override
    public String getName() {
        return "Frame" ;
    }

    @Override
    public void render( Graphics2D g, WheelGeometry geo ) {
        new L0_WheelFrameLayer( themeStyle() ).render( g, geo ) ;
    }

    private static L0_WheelFrameLayer.Style themeStyle() {
        return new L0_WheelFrameLayer.Style(
                null,                                   // background drawn by WheelBackgroundLayer
                UiKeys.color( UiKeys.WHEEL_GRID ),
                UiKeys.color( UiKeys.WHEEL_GRID ),
                UiKeys.color( UiKeys.WHEEL_GRID ),
                UiKeys.color( UiKeys.WHEEL_EDGE ),
                UiKeys.color( UiKeys.WHEEL_ANGLE_TEXT ),
                UiKeys.color( UiKeys.WHEEL_MINOR_ANGLE_TEXT ),
                UiKeys.color( UiKeys.WHEEL_NAME_OUTLINE ),
                angle -> UiKeys.axisColor( HueFamily.of( angle ).key() ),
                FONT_SCALE ) ;
    }
}
