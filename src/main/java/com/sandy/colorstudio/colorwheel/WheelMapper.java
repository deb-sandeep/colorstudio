package com.sandy.colorstudio.colorwheel;

/**
 * The single source of truth for moving between a colour and its place on
 * the wheel. It uses the same model the supply paints are placed with
 * ({@link WheelColorModel#paletteAppearance}), so an image sample, a mix
 * result or a wheel click lands where a paint of that colour would.
 *
 * <pre>
 *   (r, theta, L)  --toRgb-->    sRGB
 *   sRGB           --fromRgb-->  (r, theta, L)
 * </pre>
 *
 * Converting there and back is exact up to 8-bit rounding. For near-neutral
 * colours (very small r) theta is poorly defined and may come back different.
 */
public final class WheelMapper {

    /**
     * Where a colour sits on the wheel, and its lightness.
     *
     * @param r         saturation, 0 (grey) .. 1 (most saturated displayable at this L and hue)
     * @param theta     wheel hue in degrees, (-180, 180]
     * @param lightness OKLCH lightness, 0 (black) .. 1 (white)
     */
    public record Placement( double r, double theta, double lightness ) {
        public WheelPoint toWheelPoint() {
            return new WheelPoint( theta, r ) ;
        }
    }

    /** Below this maximum chroma (near black / white) every colour counts as neutral. */
    private static final double MIN_GAMUT_CHROMA = 1e-4 ;

    private WheelMapper() {}

    /** The colour at a wheel position with the given lightness. */
    public static RgbColor toRgb( double r, double theta, double lightness ) {
        return WheelColorModel.paletteAppearance( r, theta, lightness ) ;
    }

    public static RgbColor toRgb( Placement p ) {
        return toRgb( p.r(), p.theta(), p.lightness() ) ;
    }

    /** The wheel position and lightness of an sRGB colour. */
    public static Placement fromRgb( RgbColor rgb ) {
        double[] lch = WheelColorModel.rgbToOklch( rgb ) ;
        double L = clamp01( lch[0] ) ;
        double C = lch[1] ;
        double h = lch[2] ;

        double maxC = WheelColorModel.maxChroma( L, h ) ;
        double r    = maxC < MIN_GAMUT_CHROMA ? 0 : clamp01( C / maxC ) ;
        double theta = WheelColorModel.oklchHueToRybTheta( h ) ;
        return new Placement( r, theta, L ) ;
    }

    /** As {@link #fromRgb}, from "#RRGGBB" or "RRGGBB". */
    public static Placement fromHex( String hex ) {
        return fromRgb( parseHex( hex ) ) ;
    }

    public static RgbColor parseHex( String hex ) {
        String h = hex.startsWith( "#" ) ? hex.substring( 1 ) : hex ;
        if( h.length() != 6 ) {
            throw new IllegalArgumentException( "Not a #RRGGBB colour: " + hex ) ;
        }
        int v = Integer.parseInt( h, 16 ) ;
        return new RgbColor( ( v >> 16 ) & 0xFF, ( v >> 8 ) & 0xFF, v & 0xFF ) ;
    }

    private static double clamp01( double v ) {
        return Math.max( 0, Math.min( 1, v ) ) ;
    }
}
