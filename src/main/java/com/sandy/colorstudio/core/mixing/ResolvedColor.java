package com.sandy.colorstudio.core.mixing;

import com.sandy.colorstudio.colorwheel.RgbColor ;
import com.sandy.colorstudio.colorwheel.WheelMapper.Placement ;
import com.sandy.colorstudio.colorwheel.WheelPoint ;
import com.sandy.colorstudio.colorwheel.palette.PaletteColor ;

/**
 * An actual colour: where it sits on the wheel and how it looks.
 *
 * @param placement r, theta and lightness
 * @param rgb       its sRGB appearance
 */
public record ResolvedColor( Placement placement, RgbColor rgb ) {

    public static ResolvedColor of( PaletteColor paint ) {
        return new ResolvedColor( new Placement( paint.getR(), paint.getTheta(), paint.getLightness() ), paint.getRgb() ) ;
    }

    public double     r()         { return placement.r() ;         }
    public double     theta()     { return placement.theta() ;     }
    public double     lightness() { return placement.lightness() ; }
    public WheelPoint wheelPoint(){ return placement.toWheelPoint() ; }
}
