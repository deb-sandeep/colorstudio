package com.sandy.colorstudio.colorwheel;

import java.io.File ;

import com.sandy.colorstudio.colorwheel.layers.L0_WheelFrameLayer ;
import com.sandy.colorstudio.colorwheel.layers.L1_ColorSwatchesLayer ;
import com.sandy.colorstudio.colorwheel.palette.PaletteManager ;

/**
 * Entry point. Assembles the color wheel layer by layer and exports a PNG.
 *
 * Usage: ColorWheelMain [output.png]
 *        (defaults to ~/temp/colorwheel.png)
 */
public class ColorWheelMain {

    private static final int IMAGE_SIZE = 2000 ; // px, square
    private static final int MARGIN     = 200 ;  // px, room for rim labels

    public static void main( String[] args ) throws Exception {

        File outFile = ( args.length > 0 ) ?
                       new File( args[0] ) :
                       new File( System.getProperty( "user.home" ), "temp/colorwheel.png" ) ;

        WheelGeometry   geometry = new WheelGeometry( IMAGE_SIZE, MARGIN ) ;
        ColorWheelImage wheel    = new ColorWheelImage( geometry ) ;

        PaletteManager palette = PaletteManager.fromDefaultConfig() ;

        wheel.addLayer( new L0_WheelFrameLayer() ) ;                        // Layer 0 : wheel line diagram + axes
        wheel.addLayer( new L1_ColorSwatchesLayer( palette.getAll() ) ) ;   // Layer 1 : palette color swatches

        wheel.exportPng( outFile ) ;
    }
}
