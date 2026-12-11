package com.sandy.colorstudio.colorwheel;

import java.awt.geom.Point2D ;

/**
 * Maps wheel coordinates (angle, radius) to image pixel coordinates.
 * This is the single place where the wheel convention lives:
 *
 *   - Blue is at north (0 degrees).
 *   - Angles are positive anticlockwise, negative clockwise.
 *   - Red is at -120, yellow at +120.
 *   - Radius 1.0 is the rim of the wheel.
 *
 * Every layer must go through this class to position things, so that the
 * convention never gets duplicated.
 */
public class WheelGeometry {

    private final int    imageSize ;   // Side of the square the wheel is drawn in; scales fonts
    private final double centerX ;
    private final double centerY ;
    private final double wheelRadiusPx ;

    /** Square image of the given size, wheel centred, marginPx of room for rim labels. */
    public WheelGeometry( int imageSize, int marginPx ) {
        this( imageSize, imageSize / 2.0, imageSize / 2.0, imageSize / 2.0 - marginPx ) ;
    }

    private WheelGeometry( int imageSize, double centerX, double centerY, double wheelRadiusPx ) {
        this.imageSize     = imageSize ;
        this.centerX       = centerX ;
        this.centerY       = centerY ;
        this.wheelRadiusPx = wheelRadiusPx ;
    }

    /**
     * Geometry for a resizable, possibly non-square drawing area such as a
     * Swing component. The wheel sits in the largest square that fits,
     * centred in the area. The margin is a fraction of that square's side,
     * so labels scale with the wheel.
     *
     * @param marginFrac room for rim labels, as a fraction of the square's side (e.g. 0.1)
     */
    public static WheelGeometry forBounds( int width, int height, double marginFrac ) {
        int side = Math.max( 1, Math.min( width, height ) ) ;
        double radius = Math.max( 1, side / 2.0 - side * marginFrac ) ;
        return new WheelGeometry( side, width / 2.0, height / 2.0, radius ) ;
    }

    /** Side of the square the wheel occupies (the image size for PNG export). */
    public int    getImageSize()     { return imageSize ;     }
    public double getCenterX()       { return centerX ;       }
    public double getCenterY()       { return centerY ;       }
    public double getWheelRadiusPx() { return wheelRadiusPx ; }

    public Point2D.Double getCenter() {
        return new Point2D.Double( centerX, centerY ) ;
    }

    /**
     * Converts a wheel coordinate to a pixel location.
     *
     * With θ measured anticlockwise from north and screen y growing
     * downwards:
     *     x = cx - r·R·sin θ
     *     y = cy - r·R·cos θ
     */
    public Point2D.Double toPixel( double angleDeg, double radius ) {
        double theta = Math.toRadians( angleDeg ) ;
        double rPx   = radius * wheelRadiusPx ;
        return new Point2D.Double( centerX - rPx * Math.sin( theta ),
                                   centerY - rPx * Math.cos( theta ) ) ;
    }

    public Point2D.Double toPixel( WheelPoint p ) {
        return toPixel( p.getAngle(), p.getRadius() ) ;
    }

    /** Inverse of {@link #toPixel}. Angle is normalised to (-180, 180]. */
    public WheelPoint toWheel( double px, double py ) {
        double dx = centerX - px ;
        double dy = centerY - py ;
        double radius = Math.hypot( dx, dy ) / wheelRadiusPx ;
        double angle  = Math.toDegrees( Math.atan2( dx, dy ) ) ;
        if( angle <= -180 ) angle += 360 ;
        return new WheelPoint( angle, radius ) ;
    }
}
