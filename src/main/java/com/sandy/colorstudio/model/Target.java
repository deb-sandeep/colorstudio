package com.sandy.colorstudio.model;

import com.sandy.colorstudio.colorwheel.RgbColor ;
import com.sandy.colorstudio.colorwheel.WheelMapper ;
import com.sandy.colorstudio.colorwheel.WheelMapper.Placement ;
import com.sandy.colorstudio.colorwheel.WheelPoint ;
import com.sandy.colorstudio.core.mixing.ResolvedColor ;

import java.util.Objects ;

/**
 * The colour the user is trying to mix.
 *
 * @param rgb       the colour
 * @param placement where it sits on the wheel, and its lightness
 * @param source    how it was chosen
 * @param label     what it was taken from ("Burnt Sienna", "#8A5A3C"), or "" for a wheel pick
 */
public record Target( RgbColor rgb, Placement placement, Source source, String label ) {

    public enum Source {
        WHEEL ( "Picked on the wheel" ),
        HEX   ( "Typed in" ),
        COLOUR( "From a colour" ),
        IMAGE ( "From the image" ) ;

        private final String displayName ;
        Source( String displayName ) { this.displayName = displayName ; }
        public String getDisplayName() { return displayName ; }
    }

    public Target {
        Objects.requireNonNull( rgb ) ;
        Objects.requireNonNull( placement ) ;
        Objects.requireNonNull( source ) ;
        label = label == null ? "" : label ;
    }

    /** A point on the wheel (r is capped at 1) at the given lightness. */
    public static Target atWheel( double r, double theta, double lightness ) {
        Placement p = new Placement( Math.max( 0, Math.min( 1, r ) ), WheelPoint.normaliseAngle( theta ),
                                     Math.max( 0, Math.min( 1, lightness ) ) ) ;
        return new Target( WheelMapper.toRgb( p ), p, Source.WHEEL, "" ) ;
    }

    /** @throws IllegalArgumentException if not "#RRGGBB" or "RRGGBB" */
    public static Target ofHex( String hex ) {
        RgbColor rgb = WheelMapper.parseHex( hex.trim() ) ;
        return new Target( rgb, WheelMapper.fromRgb( rgb ), Source.HEX, rgb.toHex() ) ;
    }

    public static Target ofColour( String name, ResolvedColor c ) {
        return new Target( c.rgb(), c.placement(), Source.COLOUR, name ) ;
    }

    /** A colour sampled from the reference image at (x, y). */
    public static Target ofImage( RgbColor rgb, int x, int y ) {
        return ofImage( rgb, x, y, null ) ;
    }

    /** From an image sample; with a value group, the sample is that group's median colour. */
    public static Target ofImage( RgbColor rgb, int x, int y, String valueGroup ) {
        String label = valueGroup == null ? "Image sample at " + x + ", " + y
                                          : "Value study: " + valueGroup + " at " + x + ", " + y ;
        return new Target( rgb, WheelMapper.fromRgb( rgb ), Source.IMAGE, label ) ;
    }

    /** The same r and θ at another lightness. */
    public Target withLightness( double lightness ) {
        Target t = atWheel( placement.r(), placement.theta(), lightness ) ;
        return new Target( t.rgb(), t.placement(), source, label ) ;
    }

    public WheelPoint wheelPoint() {
        return placement.toWheelPoint() ;
    }

    /** "Burnt Sienna", "#8A5A3C", or "Picked on the wheel". */
    public String describe() {
        return label.isEmpty() ? source.getDisplayName() : label ;
    }
}
