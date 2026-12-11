package com.sandy.colorstudio.colorwheel;

import java.awt.Color ;

/** An sRGB color with 0-255 channels. Immutable. */
public class RgbColor {

    private final int red ;
    private final int green ;
    private final int blue ;

    public RgbColor( int red, int green, int blue ) {
        this.red   = clamp( red ) ;
        this.green = clamp( green ) ;
        this.blue  = clamp( blue ) ;
    }

    public static RgbColor of( Color c ) {
        return new RgbColor( c.getRed(), c.getGreen(), c.getBlue() ) ;
    }

    public int getRed()   { return red ;   }
    public int getGreen() { return green ; }
    public int getBlue()  { return blue ;  }

    /** Hex form, e.g. "#1D3EA8". */
    public String toHex() {
        return String.format( "#%02X%02X%02X", red, green, blue ) ;
    }

    public Color toAwtColor() {
        return new Color( red, green, blue ) ;
    }

    /** Converts to HSL. Hue here is the standard RGB hue, not the wheel angle. */
    public HslColor toHsl() {
        double r = red   / 255.0 ;
        double g = green / 255.0 ;
        double b = blue  / 255.0 ;

        double max = Math.max( r, Math.max( g, b ) ) ;
        double min = Math.min( r, Math.min( g, b ) ) ;
        double d   = max - min ;
        double l   = ( max + min ) / 2 ;

        double h = 0, s = 0 ;
        if( d > 0 ) {
            s = d / ( 1 - Math.abs( 2 * l - 1 ) ) ;
            if( max == r )      h = 60 * ( ( ( g - b ) / d ) % 6 ) ;
            else if( max == g ) h = 60 * ( ( b - r ) / d + 2 ) ;
            else                h = 60 * ( ( r - g ) / d + 4 ) ;
            if( h < 0 ) h += 360 ;
        }
        return new HslColor( h, s, l ) ;
    }

    @Override
    public String toString() {
        return String.format( "rgb(%d, %d, %d)", red, green, blue ) ;
    }

    private static int clamp( int v ) {
        return Math.max( 0, Math.min( 255, v ) ) ;
    }
}
