package com.sandy.colorstudio.core.mixing;

import com.sandy.colorstudio.colorwheel.RgbColor ;
import com.sandy.colorstudio.colorwheel.WheelMapper ;

import java.util.List ;

/**
 * Averages the colours as light: converts each to linear RGB, takes the
 * parts-weighted average and converts back. This is how light (or very
 * thin glazes) combine, not opaque pigment, so it tends to come out lighter
 * and less dull than real paint.
 */
public final class LinearRgbModel implements MixingModel {

    public static final String ID = "linear-rgb" ;

    @Override public String id()          { return ID ; }
    @Override public String displayName() { return "Linear RGB" ; }

    @Override
    public String lightnessNote() {
        return "what averaging the ingredients as light gives" ;
    }

    @Override
    public ResolvedColor mix( List<Part> parts ) {
        RgbColor rgb = mixRgb( parts ) ;
        return new ResolvedColor( WheelMapper.fromRgb( rgb ), rgb ) ;
    }

    @Override
    public RgbColor mixRgb( List<Part> parts ) {
        double r = 0, g = 0, b = 0, total = 0 ;
        for( Part p : parts ) {
            RgbColor c = p.color().rgb() ;
            r += p.weight() * toLinear( c.getRed() ) ;
            g += p.weight() * toLinear( c.getGreen() ) ;
            b += p.weight() * toLinear( c.getBlue() ) ;
            total += p.weight() ;
        }
        return new RgbColor( toSrgb( r / total ), toSrgb( g / total ), toSrgb( b / total ) ) ;
    }

    static double toLinear( int channel ) {
        double c = channel / 255.0 ;
        return c <= 0.04045 ? c / 12.92 : Math.pow( ( c + 0.055 ) / 1.055, 2.4 ) ;
    }

    static int toSrgb( double linear ) {
        double c = linear <= 0.0031308 ? 12.92 * linear : 1.055 * Math.pow( linear, 1 / 2.4 ) - 0.055 ;
        return (int)Math.round( Math.max( 0, Math.min( 1, c ) ) * 255 ) ;
    }
}
