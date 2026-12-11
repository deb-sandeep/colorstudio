package com.sandy.colorstudio.colorwheel;

/**
 * A point on the color wheel expressed in wheel (polar) coordinates.
 *
 * <ul>
 *   <li><b>angle</b>  - degrees, measured from north (blue). Positive is
 *                       anticlockwise, negative is clockwise.</li>
 *   <li><b>radius</b> - 0.0 (center) to 1.0 (rim = max luminosity).</li>
 * </ul>
 *
 * Pure blue is (0, 1.0), pure red is (-120, 1.0) and pure yellow is (120, 1.0).
 */
public class WheelPoint {

    public static final WheelPoint BLUE   = new WheelPoint(    0, 1.0 ) ;
    public static final WheelPoint RED    = new WheelPoint( -120, 1.0 ) ;
    public static final WheelPoint YELLOW = new WheelPoint(  120, 1.0 ) ;

    // Secondaries - midway between the primaries
    public static final WheelPoint VIOLET = new WheelPoint(  -60, 1.0 ) ; // blue   <-> red
    public static final WheelPoint ORANGE = new WheelPoint(  180, 1.0 ) ; // red    <-> yellow
    public static final WheelPoint GREEN  = new WheelPoint(   60, 1.0 ) ; // yellow <-> blue

    private final double angle ;
    private final double radius ;

    public WheelPoint( double angle, double radius ) {
        this.angle  = angle ;
        this.radius = radius ;
    }

    /** Normalises any angle in degrees to the range (-180, 180]. */
    public static double normaliseAngle( double angleDeg ) {
        double a = angleDeg % 360 ;
        if( a <= -180 ) a += 360 ;
        if( a >   180 ) a -= 360 ;
        return a ;
    }

    public double getAngle()  { return angle ;  }
    public double getRadius() { return radius ; }

    @Override
    public String toString() {
        return String.format( "(%.1f°, %.3f)", angle, radius ) ;
    }
}
