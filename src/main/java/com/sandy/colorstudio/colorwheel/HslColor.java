package com.sandy.colorstudio.colorwheel;

/**
 * An HSL color. Immutable.
 *
 *   hue        - degrees [0, 360), standard RGB hue (0 = red, 120 = green,
 *                240 = blue). This is NOT the wheel's theta.
 *   saturation - [0, 1]
 *   lightness  - [0, 1]
 */
public class HslColor {

    private final double hue ;
    private final double saturation ;
    private final double lightness ;

    public HslColor( double hue, double saturation, double lightness ) {
        double h = hue % 360 ;
        this.hue        = h < 0 ? h + 360 : h ;
        this.saturation = clamp01( saturation ) ;
        this.lightness  = clamp01( lightness ) ;
    }

    public double getHue()        { return hue ;        }
    public double getSaturation() { return saturation ; }
    public double getLightness()  { return lightness ;  }

    public RgbColor toRgb() {
        double c  = ( 1 - Math.abs( 2 * lightness - 1 ) ) * saturation ;
        double hp = hue / 60 ;
        double x  = c * ( 1 - Math.abs( hp % 2 - 1 ) ) ;
        double r = 0, g = 0, b = 0 ;
        if     ( hp < 1 ) { r = c ; g = x ; }
        else if( hp < 2 ) { r = x ; g = c ; }
        else if( hp < 3 ) { g = c ; b = x ; }
        else if( hp < 4 ) { g = x ; b = c ; }
        else if( hp < 5 ) { r = x ; b = c ; }
        else              { r = c ; b = x ; }
        double m = lightness - c / 2 ;
        return new RgbColor( (int)Math.round( ( r + m ) * 255 ),
                             (int)Math.round( ( g + m ) * 255 ),
                             (int)Math.round( ( b + m ) * 255 ) ) ;
    }

    @Override
    public String toString() {
        return String.format( "hsl(%.0f°, %.0f%%, %.0f%%)",
                              hue, saturation * 100, lightness * 100 ) ;
    }

    private static double clamp01( double v ) {
        return Math.max( 0, Math.min( 1, v ) ) ;
    }
}
