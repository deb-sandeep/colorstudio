package com.sandy.colorstudio.core.mixing;

import com.sandy.colorstudio.colorwheel.RgbColor ;
import com.sandy.colorstudio.colorwheel.WheelMapper ;

/**
 * Thinning a mix with water, as on white paper. Strength 1 is paint
 * straight from the tube; strength 0 is all water (bare paper).
 *
 * Uses Beer–Lambert: a wash is a layer of pigment over white paper, and
 * light passes through it twice. Halving the pigment takes the square root
 * of each channel's reflectance. So a dilute wash fades towards the paper
 * rather than greying out the way mixing in white paint would. The hue
 * mostly holds; some colours drift a little as they thin (a Burnt Sienna
 * wash reads more orange), as real washes do. Works per channel in linear
 * light.
 */
public final class Dilution {

    /** Below this, a channel counts as fully absorbed; keeps the maths finite. */
    private static final double MIN_REFLECTANCE = 1e-3 ;

    /** Weakest strength the mixing pane allows; at 0 there would be no paint at all. */
    public static final double MIN_STRENGTH = 0.05 ;

    private Dilution() {}

    /** @param strength 0 (all water) .. 1 (from the tube) */
    public static ResolvedColor dilute( ResolvedColor full, double strength ) {
        if( strength >= 1 ) return full ;
        RgbColor rgb = diluteRgb( full.rgb(), strength ) ;
        return new ResolvedColor( WheelMapper.fromRgb( rgb ), rgb ) ;
    }

    public static RgbColor diluteRgb( RgbColor full, double strength ) {
        double s = Math.max( 0, Math.min( 1, strength ) ) ;
        return new RgbColor( channel( full.getRed(), s ), channel( full.getGreen(), s ), channel( full.getBlue(), s ) ) ;
    }

    private static int channel( int srgb, double strength ) {
        double reflectance = Math.max( MIN_REFLECTANCE, LinearRgbModel.toLinear( srgb ) ) ;
        return LinearRgbModel.toSrgb( Math.pow( reflectance, strength ) ) ;
    }
}
