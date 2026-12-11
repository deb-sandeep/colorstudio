package com.sandy.colorstudio.colorwheel;

import org.junit.Test ;

import java.awt.geom.Point2D ;

import static org.junit.Assert.* ;

public class WheelGeometryTest {

    private static final double EPS = 1e-9 ;

    @Test
    public void squareImageUnchanged() {
        WheelGeometry g = new WheelGeometry( 2000, 200 ) ;
        assertEquals( 2000, g.getImageSize() ) ;
        assertEquals( 1000, g.getCenterX(), EPS ) ;
        assertEquals( 1000, g.getCenterY(), EPS ) ;
        assertEquals( 800,  g.getWheelRadiusPx(), EPS ) ;
    }

    @Test
    public void boundsCentreWheelInLargestSquare() {
        WheelGeometry g = WheelGeometry.forBounds( 800, 500, 0.1 ) ;
        assertEquals( 500, g.getImageSize() ) ;
        assertEquals( 400, g.getCenterX(), EPS ) ;
        assertEquals( 250, g.getCenterY(), EPS ) ;
        assertEquals( 200, g.getWheelRadiusPx(), EPS ) ;   // 250 - 50
    }

    @Test
    public void boundsRoundTrip() {
        WheelGeometry g = WheelGeometry.forBounds( 640, 900, 0.08 ) ;
        Point2D.Double p = g.toPixel( -120, 0.6 ) ;   // red axis
        WheelPoint w = g.toWheel( p.x, p.y ) ;
        assertEquals( -120, w.getAngle(),  1e-6 ) ;
        assertEquals( 0.6,  w.getRadius(), 1e-9 ) ;
        // Blue (0 degrees) is straight up from the centre
        Point2D.Double blue = g.toPixel( 0, 1 ) ;
        assertEquals( g.getCenterX(), blue.x, EPS ) ;
        assertTrue( blue.y < g.getCenterY() ) ;
    }

    @Test
    public void degenerateBoundsStayPositive() {
        WheelGeometry g = WheelGeometry.forBounds( 0, 0, 0.1 ) ;
        assertTrue( g.getWheelRadiusPx() > 0 ) ;
    }
}
