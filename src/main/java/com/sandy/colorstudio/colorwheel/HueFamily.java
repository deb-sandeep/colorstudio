package com.sandy.colorstudio.colorwheel;

import java.util.Locale ;

/**
 * The six hue axes of the wheel. A colour's family is the axis nearest to
 * its theta. Primaries (blue, red, yellow) are drawn solid, secondaries
 * dashed.
 */
public enum HueFamily {

    BLUE  ( "Blue",      0, true  ),
    GREEN ( "Green",    60, false ),
    YELLOW( "Yellow",  120, true  ),
    ORANGE( "Orange",  180, false ),
    RED   ( "Red",    -120, true  ),
    VIOLET( "Violet",  -60, false ) ;

    private final String  displayName ;
    private final double  axisAngle ;
    private final boolean primary ;

    HueFamily( String displayName, double axisAngle, boolean primary ) {
        this.displayName = displayName ;
        this.axisAngle   = axisAngle ;
        this.primary     = primary ;
    }

    public String  getDisplayName() { return displayName ; }
    public double  getAxisAngle()   { return axisAngle ;   }
    public boolean isPrimary()      { return primary ;     }

    /** Lower-case key, e.g. "blue", used for theme keys such as Wheel.axis.blue. */
    public String key() {
        return name().toLowerCase( Locale.ROOT ) ;
    }

    /** The family whose axis is nearest to theta (degrees, any range). */
    public static HueFamily of( double theta ) {
        HueFamily best = BLUE ;
        double    bestDist = Double.MAX_VALUE ;
        for( HueFamily f : values() ) {
            double d = angularDistance( theta, f.axisAngle ) ;
            if( d < bestDist ) {
                bestDist = d ;
                best     = f ;
            }
        }
        return best ;
    }

    /** Unsigned angle between two directions, 0..180. */
    public static double angularDistance( double a, double b ) {
        return Math.abs( WheelPoint.normaliseAngle( a - b ) ) ;
    }

    @Override
    public String toString() {
        return displayName ;
    }
}
