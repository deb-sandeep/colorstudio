package com.sandy.colorstudio.colorwheel.palette;

import com.fasterxml.jackson.annotation.JsonCreator ;
import com.fasterxml.jackson.annotation.JsonProperty ;
import com.sandy.colorstudio.colorwheel.HslColor ;
import com.sandy.colorstudio.colorwheel.RgbColor ;
import com.sandy.colorstudio.colorwheel.WheelColorModel ;
import com.sandy.colorstudio.colorwheel.WheelPoint ;

/**
 * One named color in the palette, as read from the palette JSON.
 *
 * <pre>
 * {
 *   "name"  : "Prussian Blue",
 *   "r"     : 0.70,     // saturation, 0.0 (center, grey) .. 1.0 (rim, most saturated)
 *   "theta" : 22,       // wheel angle in degrees, +ve anticlockwise from blue
 *   "L"     : 0.40      // the paint's OKLCH lightness, 0.0 (black) .. 1.0 (white)
 * }
 * </pre>
 *
 * (r, theta) is the position on the wheel; L only affects the color the
 * entry renders as. See {@link WheelColorModel#paletteAppearance}.
 *
 * Instances are immutable. theta is normalised to (-180, 180].
 */
public class PaletteColor {

    private final String name ;
    private final double r ;
    private final double theta ;
    private final double lightness ;

    @JsonCreator
    public PaletteColor( @JsonProperty( value = "name",  required = true ) String name,
                         @JsonProperty( value = "r",     required = true ) double r,
                         @JsonProperty( value = "theta", required = true ) double theta,
                         @JsonProperty( value = "L",     required = true ) double lightness ) {

        if( name == null || name.isBlank() ) {
            throw new IllegalArgumentException( "Color name is missing" ) ;
        }
        if( r < 0 || r > 1 ) {
            throw new IllegalArgumentException( "'" + name + "': r must be within [0, 1], got " + r ) ;
        }
        if( lightness < 0 || lightness > 1 ) {
            throw new IllegalArgumentException( "'" + name + "': L must be within [0, 1], got " + lightness ) ;
        }

        this.name  = name.trim() ;
        this.r     = r ;
        this.theta = WheelPoint.normaliseAngle( theta ) ;
        this.lightness = lightness ;
    }

    public String getName()  { return name ;  }
    public double getR()     { return r ;     }
    public double getTheta() { return theta ; }

    /** The paint's OKLCH lightness (the JSON "L" field). */
    public double getLightness() { return lightness ; }

    /** Where this color sits on the wheel. */
    public WheelPoint toWheelPoint() {
        return new WheelPoint( theta, r ) ;
    }

    /** True-appearance RGB of this color, from (r, theta, L). */
    public RgbColor getRgb() {
        return WheelColorModel.paletteAppearance( r, theta, lightness ) ;
    }

    /** HSL of this color, converted from {@link #getRgb()}. */
    public HslColor getHsl() {
        return getRgb().toHsl() ;
    }

    @Override
    public String toString() {
        return String.format( "%s (θ=%.1f°, r=%.2f, L=%.2f) %s %s %s",
                              name, theta, r, lightness, getRgb().toHex(), getRgb(), getHsl() ) ;
    }
}
