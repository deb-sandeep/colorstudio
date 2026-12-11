package com.sandy.colorstudio.colorwheel;

/**
 * Maps wheel coordinates to actual colors. A straight port of
 * src/main/resources/colorstudio/colorwheel/colorPalette.logic.ts - keep the two in step.
 *
 * Model: OKLCH (perceptually uniform).
 *   h = RYB wheel theta mapped to OKLCH hue (piecewise-linear)  -> wheel position
 *   C = r scaled to a chroma                                    -> r = saturation
 *   L = OKLCH lightness                                         -> how light/dark
 *
 * Two renderings are offered:
 *
 *   {@link #paletteAppearance(double, double, double)} - TRUE APPEARANCE.
 *       Uses the paint's own lightness L; r scales the largest chroma that is
 *       displayable at that (L, hue). This is what palette colors render as.
 *
 *   {@link #paletteColor(double, double)} - EQUAL LIGHTNESS.
 *       Every color at FIXED_L, r scales a single C_MAX that is in gamut at
 *       every hue, so equal r looks equally saturated across hues.
 */
public class WheelColorModel {

    /**
     * Fixed OKLCH lightness for the equal-lightness rendering. Change only
     * together with C_MAX:
     *   L 0.60 -> 0.102 | 0.65 -> 0.1105 | 0.70 -> 0.119 | 0.75 -> 0.1275 | 0.80 -> 0.100
     */
    public static final double FIXED_L = 0.75 ;
    public static final double C_MAX   = 0.1275 ;

    /**
     * RYB wheel theta (blue = 0, yellow = +120, red = -120) -> OKLCH hue (deg).
     * OKLCH hue runs the opposite way to theta, so the table is walked by
     * theta ascending.
     */
    private static final double[][] ANCHORS = {
        { -180, 415 },  // orange   (= 55 + 360)
        { -120, 385 },  // red      (= 25 + 360)
        {  -60, 310 },  // violet
        {    0, 264 },  // blue
        {   60, 150 },  // green
        {  120, 100 },  // yellow
        {  180,  55 },  // orange
    } ;

    private WheelColorModel() {}

    // ---------------- Public API ----------------

    /** Maps RYB theta in degrees to an OKLCH hue in [0, 360). */
    public static double rybThetaToOklchHue( double theta ) {
        double t = ( ( ( ( theta + 180 ) % 360 ) + 360 ) % 360 ) - 180 ;
        for( int i = 0; i < ANCHORS.length - 1; i++ ) {
            double t0 = ANCHORS[i][0],   h0 = ANCHORS[i][1] ;
            double t1 = ANCHORS[i+1][0], h1 = ANCHORS[i+1][1] ;
            if( t >= t0 && t <= t1 ) {
                double h = h0 + ( ( t - t0 ) / ( t1 - t0 ) ) * ( h1 - h0 ) ;
                return ( ( h % 360 ) + 360 ) % 360 ;
            }
        }
        return 264 ;
    }

    /**
     * Inverse of {@link #rybThetaToOklchHue}: OKLCH hue (degrees, any range)
     * to RYB wheel theta in (-180, 180].
     */
    public static double oklchHueToRybTheta( double hDeg ) {
        // The table runs from hue 415 (theta -180) down to hue 55 (theta 180),
        // so bring the hue into [55, 415) and walk the same segments.
        double lowest = ANCHORS[ ANCHORS.length - 1 ][1] ;
        double h = ( ( hDeg % 360 ) + 360 ) % 360 ;
        if( h < lowest ) h += 360 ;
        for( int i = 0; i < ANCHORS.length - 1; i++ ) {
            double t0 = ANCHORS[i][0],   h0 = ANCHORS[i][1] ;
            double t1 = ANCHORS[i+1][0], h1 = ANCHORS[i+1][1] ;
            if( h <= h0 && h >= h1 ) {
                double t = t0 + ( ( h - h0 ) / ( h1 - h0 ) ) * ( t1 - t0 ) ;
                return WheelPoint.normaliseAngle( t ) ;
            }
        }
        return 0 ;
    }

    /**
     * TRUE-APPEARANCE color for a palette entry: filled with the paint's own
     * lightness.
     *
     * @param r     saturation, 0 (grey) .. 1 (most saturated displayable at this L and hue)
     * @param theta RYB wheel angle in degrees (blue 0, yellow +120, red -120)
     * @param L     the paint's OKLCH lightness, 0 (black) .. 1 (white)
     */
    public static RgbColor paletteAppearance( double r, double theta, double L ) {
        double h  = rybThetaToOklchHue( theta ) ;
        double rc = clamp01( r ) ;
        return oklchToRgb( L, rc * maxChroma( L, h ), h ) ;
    }

    /** EQUAL-LIGHTNESS color: every color at FIXED_L, r = saturation. */
    public static RgbColor paletteColor( double r, double theta ) {
        return oklchToRgb( FIXED_L, clamp01( r ) * C_MAX, rybThetaToOklchHue( theta ) ) ;
    }

    /** Largest in-gamut OKLCH chroma at (L, h), by bisection. */
    public static double maxChroma( double L, double hDeg ) {
        double lo = 0 ;
        double hi = 0.4 ;
        for( int i = 0; i < 30; i++ ) {
            double mid = ( lo + hi ) / 2 ;
            if( inGamut( L, mid, hDeg ) ) lo = mid ;
            else                          hi = mid ;
        }
        return lo ;
    }

    /** OKLCH -> sRGB. Out of gamut channels are clipped. */
    public static RgbColor oklchToRgb( double L, double C, double hDeg ) {
        double[] lin = oklchToLinearSrgb( L, C, hDeg ) ;
        int[] rgb = new int[3] ;
        for( int i = 0; i < 3; i++ ) {
            double c = Math.min( 1, Math.max( 0, lin[i] ) ) ;
            double g = c <= 0.0031308 ? 12.92 * c
                                      : 1.055 * Math.pow( c, 1 / 2.4 ) - 0.055 ;
            rgb[i] = (int)Math.round( g * 255 ) ;
        }
        return new RgbColor( rgb[0], rgb[1], rgb[2] ) ;
    }

    /**
     * sRGB -> OKLCH.
     *
     * @return { L (0..1), C (chroma, >= 0), h (degrees, [0, 360)) }.
     *         For a neutral grey C is 0 and h is meaningless.
     */
    public static double[] rgbToOklch( RgbColor rgb ) {
        double r = srgbToLinear( rgb.getRed()   / 255.0 ) ;
        double g = srgbToLinear( rgb.getGreen() / 255.0 ) ;
        double b = srgbToLinear( rgb.getBlue()  / 255.0 ) ;

        double l = Math.cbrt( 0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b ) ;
        double m = Math.cbrt( 0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b ) ;
        double s = Math.cbrt( 0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b ) ;

        double L  = 0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s ;
        double A  = 1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s ;
        double B  = 0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s ;

        double C  = Math.hypot( A, B ) ;
        double h  = Math.toDegrees( Math.atan2( B, A ) ) ;
        if( h < 0 ) h += 360 ;
        return new double[]{ L, C, h } ;
    }

    // ---------------- Internals ----------------

    private static double srgbToLinear( double c ) {
        return c <= 0.04045 ? c / 12.92 : Math.pow( ( c + 0.055 ) / 1.055, 2.4 ) ;
    }

    /** True if OKLCH (L, C, h) is displayable in sRGB. */
    private static boolean inGamut( double L, double C, double hDeg ) {
        for( double v : oklchToLinearSrgb( L, C, hDeg ) ) {
            if( v < -1e-6 || v > 1 + 1e-6 ) return false ;
        }
        return true ;
    }

    private static double[] oklchToLinearSrgb( double L, double C, double hDeg ) {
        double h = Math.toRadians( hDeg ) ;
        double a = C * Math.cos( h ) ;
        double b = C * Math.sin( h ) ;
        double l = cube( L + 0.3963377774 * a + 0.2158037573 * b ) ;
        double m = cube( L - 0.1055613458 * a - 0.0638541728 * b ) ;
        double s = cube( L - 0.0894841775 * a - 1.291485548  * b ) ;
        return new double[] {
             4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s,
            -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s,
            -0.0041960863 * l - 0.7034186147 * m + 1.707614701  * s,
        } ;
    }

    private static double cube( double x ) {
        return x * x * x ;
    }

    private static double clamp01( double v ) {
        return Math.max( 0, Math.min( 1, v ) ) ;
    }
}
