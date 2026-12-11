package com.sandy.colorstudio.core.mixing;

import com.sandy.colorstudio.colorwheel.RgbColor ;

/**
 * OKLab coordinates and the distance between two colours in it. The
 * distance (ΔE) is Euclidean in OKLab: about 0.02 is where two colours
 * side by side start to look different. {@link #display} scales it by 100
 * for showing, so "ΔE 2" is about one just-noticeable step.
 */
public final class OkLab {

    private OkLab() {}

    /** {L, a, b} of an sRGB colour. */
    public static double[] of( RgbColor rgb ) {
        return ofLinear( LinearRgbModel.toLinear( rgb.getRed() ),
                         LinearRgbModel.toLinear( rgb.getGreen() ),
                         LinearRgbModel.toLinear( rgb.getBlue() ) ) ;
    }

    /** {L, a, b} from linear-light sRGB channels (0..1). */
    public static double[] ofLinear( double r, double g, double b ) {
        double l = Math.cbrt( 0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b ) ;
        double m = Math.cbrt( 0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b ) ;
        double s = Math.cbrt( 0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b ) ;
        return new double[]{
            0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s,
            1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s,
            0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s } ;
    }

    public static double deltaE( double[] p, double[] q ) {
        double dl = p[0] - q[0], da = p[1] - q[1], db = p[2] - q[2] ;
        return Math.sqrt( dl * dl + da * da + db * db ) ;
    }

    public static double deltaE( RgbColor a, RgbColor b ) {
        return deltaE( of( a ), of( b ) ) ;
    }

    /** ΔE as shown to the user: ×100, so 2 is about one just-noticeable step. */
    public static double display( double deltaE ) {
        return deltaE * 100 ;
    }

    /** A word for how close a ΔE (display units) is. */
    public static String closeness( double shown ) {
        if( shown < 1 )  return "indistinguishable" ;
        if( shown < 3 )  return "very close" ;
        if( shown < 6 )  return "close" ;
        if( shown < 12 ) return "noticeably different" ;
        return "far off" ;
    }
}
