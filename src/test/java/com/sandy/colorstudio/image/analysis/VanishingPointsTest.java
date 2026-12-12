package com.sandy.colorstudio.image.analysis;

import org.junit.Test ;

import java.awt.BasicStroke ;
import java.awt.Color ;
import java.awt.Graphics2D ;
import java.awt.RenderingHints ;
import java.awt.geom.Line2D ;
import java.awt.geom.Path2D ;
import java.awt.image.BufferedImage ;
import java.util.List ;

import static org.junit.Assert.* ;

public class VanishingPointsTest {

    private static final int W = 800, H = 600 ;

    private static BufferedImage canvas() {
        BufferedImage img = new BufferedImage( W, H, BufferedImage.TYPE_INT_RGB ) ;
        Graphics2D g = img.createGraphics() ;
        g.setColor( new Color( 0xE8E4DC ) ) ;
        g.fillRect( 0, 0, W, H ) ;
        g.dispose() ;
        return img ;
    }

    private static Graphics2D pen( BufferedImage img ) {
        Graphics2D g = img.createGraphics() ;
        g.setRenderingHint( RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON ) ;
        g.setColor( new Color( 0x303030 ) ) ;
        g.setStroke( new BasicStroke( 3f ) ) ;
        return g ;
    }

    /** Lines towards (vx, vy), through points spread down x = through, drawn from x0 to x1. */
    private static void fan( Graphics2D g, double vx, double vy, double through, double x0, double x1, int n ) {
        for( int i = 0; i < n; i++ ) {
            double ty = 40 + i * ( H - 80.0 ) / ( n - 1 ) ;
            double slope = ( ty - vy ) / ( through - vx ) ;
            g.draw( new Line2D.Double( x0, vy + slope * ( x0 - vx ), x1, vy + slope * ( x1 - vx ) ) ) ;
        }
    }

    @Test
    public void onePointPerspectiveFindsThePointInTheImage() {
        BufferedImage img = canvas() ;
        Graphics2D g = img.createGraphics() ;
        g.setRenderingHint( RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON ) ;
        double vx = 430, vy = 260 ;
        // A corridor: wedges from the point, alternately dark, with the middle left plain
        for( int i = 0; i < 24; i += 2 ) {
            double a0 = i * Math.PI / 12, a1 = ( i + 1 ) * Math.PI / 12 ;
            Path2D p = new Path2D.Double() ;
            p.moveTo( vx + 60 * Math.cos( a0 ), vy + 60 * Math.sin( a0 ) ) ;
            p.lineTo( vx + 2000 * Math.cos( a0 ), vy + 2000 * Math.sin( a0 ) ) ;
            p.lineTo( vx + 2000 * Math.cos( a1 ), vy + 2000 * Math.sin( a1 ) ) ;
            p.lineTo( vx + 60 * Math.cos( a1 ), vy + 60 * Math.sin( a1 ) ) ;
            p.closePath() ;
            g.setColor( new Color( 0x404850 ) ) ;
            g.fill( p ) ;
        }
        g.dispose() ;

        VanishingPoints.Result r = VanishingPoints.detect( img, 3, VanishingPoints.DEFAULT_LENGTH_PCT, () -> false ) ;
        assertFalse( r.segments().isEmpty() ) ;
        VanishingPoints.Point p = r.points().get( 0 ) ;
        assertFalse( p.atInfinity() ) ;
        assertEquals( vx, p.x(), 3 ) ;
        assertEquals( vy, p.y(), 3 ) ;
        assertTrue( p.inside( W, H ) ) ;
        assertTrue( p.segments().size() >= 20 ) ;
    }

    @Test
    public void twoPointPerspectiveFindsBothPointsTheVerticalsAndTheHorizon() {
        BufferedImage img = canvas() ;
        Graphics2D g = pen( img ) ;
        double lx = -700, ly = 280, rx = 1600, ry = 300 ;
        fan( g, lx, ly, 620, 440, 780, 9 ) ;   // the right-hand wall, receding to the left point
        fan( g, rx, ry, 180, 20, 360, 9 ) ;    // the left-hand wall, receding to the right point
        for( int x = 30; x < W; x += 70 ) g.draw( new Line2D.Double( x, 200, x, 420 ) ) ;   // verticals: parallel
        g.dispose() ;

        VanishingPoints.Result r = VanishingPoints.detect( img, 3, VanishingPoints.DEFAULT_LENGTH_PCT, () -> false ) ;
        List<VanishingPoints.Point> pts = r.points() ;
        assertEquals( 3, pts.size() ) ;
        VanishingPoints.Point left = null, right = null, up = null ;
        for( VanishingPoints.Point p : pts ) {
            if( p.atInfinity() ) up = p ;
            else if( p.x() < 0 ) left = p ;
            else right = p ;
        }
        assertNotNull( left ) ;
        assertNotNull( right ) ;
        assertNotNull( up ) ;
        assertEquals( lx, left.x(), 30 ) ;      // far outside the image, so less exact
        assertEquals( ly, left.y(), 8 ) ;
        assertEquals( rx, right.x(), 40 ) ;
        assertEquals( ry, right.y(), 8 ) ;
        assertEquals( 1, Math.abs( up.y() ), 1e-3 ) ;   // straight up (or down)
        assertTrue( VanishingPoints.vertical( up, W, H ) ) ;

        double[] h = r.horizon() ;
        assertNotNull( h ) ;
        // On the horizon: y at the image's middle is between the two points' heights
        double yMid = -( h[0] * 400 + h[2] ) / h[1] ;
        assertEquals( 290, yMid, 8 ) ;
    }

    @Test
    public void aSeaHorizonIsUsedAndTheLevelPointMovesOntoIt() {
        BufferedImage img = canvas() ;
        Graphics2D g = img.createGraphics() ;
        g.setColor( new Color( 0x2060B0 ) ) ;   // the sea, from a level horizon at y = 300
        g.fillRect( 0, 300, W, H - 300 ) ;
        g.dispose() ;
        g = pen( img ) ;
        g.setColor( new Color( 0xF0E0B0 ) ) ;
        double vx = -350, vy = 300 ;            // the shore's lines run to a point off the left of the image
        for( int i = 0; i < 9; i++ ) {
            double ty = 340 + i * 30, slope = ( ty - vy ) / ( 500 - vx ) ;
            g.draw( new Line2D.Double( 200 + i * 20, vy + slope * ( 200 + i * 20 - vx ), 780, vy + slope * ( 780 - vx ) ) ) ;
        }
        g.dispose() ;

        VanishingPoints.Result r = VanishingPoints.detect( img, 2, VanishingPoints.DEFAULT_LENGTH_PCT, () -> false ) ;
        double[] h = r.horizon() ;
        assertNotNull( h ) ;
        assertEquals( 300, -( h[0] * 400 + h[2] ) / h[1], 3 ) ;
        VanishingPoints.Point p = r.points().get( 0 ) ;
        assertFalse( p.atInfinity() ) ;
        assertFalse( p.inside( W, H ) ) ;
        assertEquals( vx, p.x(), 25 ) ;
        assertEquals( 0, h[0] * p.x() + h[1] * p.y() + h[2], 1e-6 ) ;   // exactly on the horizon
    }

    @Test
    public void aBlankImageHasNoPoints() {
        VanishingPoints.Result r = VanishingPoints.detect( canvas(), 3, VanishingPoints.DEFAULT_LENGTH_PCT, () -> false ) ;
        assertTrue( r.segments().isEmpty() ) ;
        assertTrue( r.points().isEmpty() ) ;
        assertNull( r.horizon() ) ;
    }

    @Test
    public void cancellingStops() {
        assertNull( VanishingPoints.detect( canvas(), 3, VanishingPoints.DEFAULT_LENGTH_PCT, () -> true ) ) ;
    }

    @Test
    public void smallestEigenvector() {
        double[] v = VanishingPoints.smallestEigenvector( new double[][]{ { 4, 1, 0 }, { 1, 3, 0 }, { 0, 0, 0.5 } } ) ;
        assertEquals( 0, v[0], 1e-9 ) ;
        assertEquals( 0, v[1], 1e-9 ) ;
        assertEquals( 1, Math.abs( v[2] ), 1e-9 ) ;
    }
}
