package com.sandy.colorstudio.colorwheel.layers;

import java.awt.Graphics2D ;

import com.sandy.colorstudio.colorwheel.WheelGeometry ;

/**
 * One logical layer of the color wheel image. Layers are painted bottom-up
 * in the order they are added to the {@link com.sandy.colorstudio.colorwheel.ColorWheelImage}.
 *
 * A layer should only paint its own content and must position everything
 * via the supplied {@link WheelGeometry}.
 *
 * Naming convention: implementations are prefixed with their layer number,
 * e.g. L0_WheelFrameLayer, L1_..., so the stacking order is visible from
 * the class name.
 */
public interface Layer {

    String getName() ;

    void render( Graphics2D g, WheelGeometry geo ) ;
}
