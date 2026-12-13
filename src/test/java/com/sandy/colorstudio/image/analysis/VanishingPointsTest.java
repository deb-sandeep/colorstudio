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

    // ---------------- Settings: perspective type, fine tuning, locks ----------------

    private static final VanishingPoints.Settings AUTO = VanishingPoints.Settings.DEFAULT ;

    /** Two walls receding left and right, and verticals that lean in very slightly, to a point far below. */
    private static BufferedImage twoWallsLeaningVerticals() {
        BufferedImage img = canvas() ;
        Graphics2D g = pen( img ) ;
        fan( g, -700, 280, 620, 440, 780, 9 ) ;
        fan( g, 1600, 300, 180, 20, 360, 9 ) ;
        double vx = 400, vy = 20000 ;
        for( int x = 30; x < W; x += 70 ) {
            double slope = ( x - vx ) / ( 200 - vy ) ;   // dx per dy, towards (vx, vy)
            g.draw( new Line2D.Double( x, 200, x + slope * 220, 420 ) ) ;
        }
        g.dispose() ;
        return img ;
    }

    @Test
    public void twoPointKeepsTheVerticalsUpright() {
        BufferedImage img = twoWallsLeaningVerticals() ;

        VanishingPoints.Result auto = VanishingPoints.detect( img, AUTO, List.of(), () -> false ) ;
        VanishingPoints.Point autoUp = auto.points().stream().filter( p -> VanishingPoints.vertical( p, W, H ) ).findFirst().orElseThrow() ;
        assertFalse( "Auto follows the lean to a far point", autoUp.atInfinity() ) ;

        VanishingPoints.Result two = VanishingPoints.detect( img, AUTO.withType( VanishingPoints.Type.TWO ), List.of(), () -> false ) ;
        assertEquals( 3, two.points().size() ) ;
        VanishingPoints.Point up = two.points().stream().filter( VanishingPoints.Point::atInfinity ).findFirst().orElseThrow() ;
        assertEquals( 0, up.x(), 1e-9 ) ;
        assertEquals( 1, Math.abs( up.y() ), 1e-9 ) ;
        assertFalse( up.locked() ) ;
        long level = two.points().stream().filter( p -> !p.atInfinity() && Math.abs( p.y() - 290 ) < 15 ).count() ;
        assertEquals( 2, level ) ;
        assertNotNull( two.horizon() ) ;
    }

    @Test
    public void onePointSetsAsideTheFrontalLinesAndLevelsTheHorizon() {
        BufferedImage img = canvas() ;
        Graphics2D g = pen( img ) ;
        double vx = 430, vy = 260 ;
        for( int i = 0; i < 12; i++ ) {   // receding lines, from the point out to the edges
            double a = Math.toRadians( 15 + i * 30 ) ;
            g.draw( new Line2D.Double( vx + 80 * Math.cos( a ), vy + 80 * Math.sin( a ), vx + 900 * Math.cos( a ), vy + 900 * Math.sin( a ) ) ) ;
        }
        for( int k = 0; k < 6; k++ ) {    // the facing wall: level and upright lines (a window grid)
            g.draw( new Line2D.Double( 40, 40 + k * 100, 760, 40 + k * 100 ) ) ;
            g.draw( new Line2D.Double( 60 + k * 130, 30, 60 + k * 130, 570 ) ) ;
        }
        g.dispose() ;

        VanishingPoints.Result r = VanishingPoints.detect( img, AUTO.withType( VanishingPoints.Type.ONE ), List.of(), () -> false ) ;
        assertEquals( 1, r.points().size() ) ;
        VanishingPoints.Point p = r.points().get( 0 ) ;
        assertEquals( vx, p.x(), 4 ) ;
        assertEquals( vy, p.y(), 4 ) ;
        assertArrayEquals( new double[]{ 0, 1, -p.y() }, r.horizon(), 1e-9 ) ;   // level, through the point
    }

    @Test
    public void threePointFindsTheVerticalsPointAmongTheSteepLines() {
        BufferedImage img = canvas() ;
        Graphics2D g = pen( img ) ;
        fan( g, -700, 280, 620, 440, 780, 9 ) ;
        fan( g, 1600, 300, 180, 20, 360, 9 ) ;
        double vx = 400, vy = 2600 ;      // looking up at a tower: the verticals meet far below
        for( int x = 30; x < W; x += 70 ) {
            double slope = ( x - vx ) / ( 120 - vy ) ;
            g.draw( new Line2D.Double( x, 120, x + slope * 360, 480 ) ) ;
        }
        g.dispose() ;

        VanishingPoints.Result r = VanishingPoints.detect( img, AUTO.withType( VanishingPoints.Type.THREE ), List.of(), () -> false ) ;
        assertEquals( 3, r.points().size() ) ;
        VanishingPoints.Point up = r.points().stream().filter( p -> VanishingPoints.vertical( p, W, H ) ).findFirst().orElseThrow() ;
        assertFalse( up.atInfinity() ) ;
        assertEquals( vx, up.x(), 30 ) ;
        assertEquals( vy, up.y(), 250 ) ;   // far off, so less exact
    }

    @Test
    public void aLockedPointStaysInItsSlotAndTheOthersAreFoundAroundIt() {
        BufferedImage img = canvas() ;
        Graphics2D g = pen( img ) ;
        fan( g, -700, 280, 620, 440, 780, 9 ) ;
        fan( g, 1600, 300, 180, 20, 360, 9 ) ;
        for( int x = 30; x < W; x += 70 ) g.draw( new Line2D.Double( x, 200, x, 420 ) ) ;
        g.dispose() ;

        // Placed by hand a little off where the left wall's lines meet
        VanishingPoints.Lock lock = new VanishingPoints.Lock( 2, -650, 300, 1 ) ;
        VanishingPoints.Result r = VanishingPoints.detect( img, AUTO, List.of( lock ), () -> false ) ;
        assertEquals( 3, r.points().size() ) ;
        VanishingPoints.Point p = r.points().get( 2 ) ;
        assertTrue( p.locked() ) ;
        assertEquals( -650, p.x(), 1e-9 ) ;
        assertEquals( 300, p.y(), 1e-9 ) ;
        assertEquals( 1, r.points().stream().filter( VanishingPoints.Point::locked ).count() ) ;
        assertTrue( r.points().stream().anyMatch( q -> !q.atInfinity() && Math.abs( q.x() - 1600 ) < 40 ) ) ;   // the right point
        assertTrue( r.points().stream().anyMatch( VanishingPoints.Point::atInfinity ) ) ;                        // the verticals
        assertEquals( List.of( VanishingPoints.Lock.of( 2, p ) ), VanishingPoints.locks( r ) ) ;
    }

    @Test
    public void movingAPointLocksItTakesItsLinesAndRedoesTheHorizon() {
        BufferedImage img = canvas() ;
        Graphics2D g = pen( img ) ;
        fan( g, -700, 280, 620, 440, 780, 9 ) ;
        fan( g, 1600, 300, 180, 20, 360, 9 ) ;
        g.dispose() ;
        VanishingPoints.Result r = VanishingPoints.detect( img, AUTO.withMaxPoints( 2 ), List.of(), () -> false ) ;
        assertEquals( 2, r.points().size() ) ;
        int left = r.points().get( 0 ).x() < 0 ? 0 : 1 ;

        VanishingPoints.Result far = VanishingPoints.move( r, left, -700, 100, 1, AUTO ) ;   // nowhere near its lines
        VanishingPoints.Point p = far.points().get( left ) ;
        assertTrue( p.locked() ) ;
        assertEquals( -700, p.x(), 1e-9 ) ;
        assertEquals( 100, p.y(), 1e-9 ) ;
        assertTrue( p.segments().isEmpty() ) ;
        assertEquals( 0, far.horizon()[0] * p.x() + far.horizon()[1] * p.y() + far.horizon()[2], 1e-6 ) ;   // the horizon runs through it
        assertEquals( r.points().get( 1 - left ), far.points().get( 1 - left ) ) ;                           // the other is untouched

        VanishingPoints.Result back = VanishingPoints.move( far, left, -700, 280, 1, AUTO ) ;
        assertTrue( back.points().get( left ).segments().size() >= 8 ) ;   // its lines run to it again

        VanishingPoints.Result unlocked = VanishingPoints.lock( back, left, false ) ;
        assertFalse( unlocked.points().get( left ).locked() ) ;
        assertTrue( VanishingPoints.locks( unlocked ).isEmpty() ) ;
    }

    @Test
    public void aLooserToleranceTakesInRoughLines() {
        BufferedImage img = canvas() ;
        Graphics2D g = pen( img ) ;
        double vx = -500, vy = 300 ;
        java.util.Random rnd = new java.util.Random( 7 ) ;
        for( int i = 0; i < 14; i++ ) {   // lines to the point, each a few degrees off, as in a hand-drawn or natural scene
            double ty = 40 + i * 40, a = Math.atan2( ty - vy, 600 - vx ) + Math.toRadians( ( rnd.nextDouble() * 2 - 1 ) * 3.5 ) ;
            g.draw( new Line2D.Double( 300, ty - Math.tan( a ) * 300, 780, ty + Math.tan( a ) * 180 ) ) ;
        }
        g.dispose() ;
        VanishingPoints.Result tight = VanishingPoints.detect( img, AUTO.withMaxPoints( 1 ).withToleranceDeg( 1 ), List.of(), () -> false ) ;
        VanishingPoints.Result loose = VanishingPoints.detect( img, AUTO.withMaxPoints( 1 ).withToleranceDeg( 5 ), List.of(), () -> false ) ;
        int tightLines = tight.points().isEmpty() ? 0 : tight.points().get( 0 ).segments().size() ;
        assertFalse( loose.points().isEmpty() ) ;
        assertTrue( loose.points().get( 0 ).segments().size() > tightLines ) ;
        assertTrue( loose.points().get( 0 ).segments().size() >= 12 ) ;
    }

    @Test
    public void edgeSensitivityDecidesWhetherFaintEdgesCount() {
        BufferedImage img = canvas() ;
        Graphics2D g = img.createGraphics() ;
        g.setColor( new Color( 0xDCD8D0 ) ) ;   // barely darker than the paper
        for( int i = 0; i < 8; i++ ) g.fillRect( 100, 60 + i * 60, 600, 24 ) ;
        g.dispose() ;
        assertTrue( VanishingPoints.detect( img, AUTO.withEdgeSensitivity( 0 ), List.of(), () -> false ).segments().isEmpty() ) ;
        assertFalse( VanishingPoints.detect( img, AUTO.withEdgeSensitivity( 100 ), List.of(), () -> false ).segments().isEmpty() ) ;
    }

    @Test
    public void morePointsNeedMoreLines() {
        BufferedImage img = canvas() ;
        Graphics2D g = pen( img ) ;
        fan( g, -700, 280, 620, 440, 780, 4 ) ;   // four strokes to one point
        g.dispose() ;
        VanishingPoints.Result r = VanishingPoints.detect( img, AUTO.withMinSupport( 5 ), List.of(), () -> false ) ;
        assertEquals( 1, r.points().size() ) ;
        int n = r.points().get( 0 ).segments().size() ;   // each stroke's two edges count
        assertEquals( 1, VanishingPoints.detect( img, AUTO.withMinSupport( n ), List.of(), () -> false ).points().size() ) ;
        assertTrue( VanishingPoints.detect( img, AUTO.withMinSupport( n + 1 ), List.of(), () -> false ).points().isEmpty() ) ;
    }

    @Test
    public void settingsAreKeptInRangeAndSayWhenTheLinesStayTheSame() {
        VanishingPoints.Settings s = new VanishingPoints.Settings( null, 9, 0, 99, -5, 1, 90, null ) ;
        assertEquals( VanishingPoints.Type.AUTO, s.type() ) ;
        assertEquals( VanishingPoints.MAX_POINTS, s.maxPoints() ) ;
        assertEquals( VanishingPoints.MIN_LENGTH_PCT, s.minLengthPct() ) ;
        assertEquals( VanishingPoints.MAX_TOLERANCE_DEG, s.toleranceDeg(), 0 ) ;
        assertEquals( VanishingPoints.MIN_SENSITIVITY, s.edgeSensitivity() ) ;
        assertEquals( VanishingPoints.MIN_SUPPORT_LINES, s.minSupport() ) ;
        assertEquals( VanishingPoints.MAX_SEPARATION_DEG, s.separationDeg() ) ;
        assertEquals( VanishingPoints.Lens.NORMAL, s.lens() ) ;
        assertEquals( 20, AUTO.minGradient(), 1e-9 ) ;   // the default is the old fixed threshold

        assertTrue( AUTO.sameSegments( AUTO.withToleranceDeg( 4 ).withType( VanishingPoints.Type.TWO ).withLens( VanishingPoints.Lens.WIDE ) ) ) ;
        assertFalse( AUTO.sameSegments( AUTO.withEdgeSensitivity( 50 ) ) ) ;
        assertFalse( AUTO.sameSegments( AUTO.withMinLengthPct( 6 ) ) ) ;
        assertEquals( AUTO.withType( VanishingPoints.Type.THREE ),
                      AUTO.withType( VanishingPoints.Type.THREE ).withToleranceDeg( 5 ).withMinSupport( 12 ).withDefaultTuning() ) ;
    }

    @Test
    public void detectingFromKnownLinesGivesTheSameAsFromThePixels() {
        BufferedImage img = twoWallsLeaningVerticals() ;
        VanishingPoints.Result a = VanishingPoints.detect( img, AUTO, List.of(), () -> false ) ;
        VanishingPoints.Result b = VanishingPoints.detect( a.segments(), W, H, AUTO, List.of(), () -> false ) ;
        assertEquals( a.points(), b.points() ) ;
        assertArrayEquals( a.horizon(), b.horizon(), 1e-12 ) ;
    }
}
