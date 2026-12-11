package com.sandy.colorstudio.image.filter;

import org.junit.Test ;

import java.awt.Color ;
import java.awt.Graphics2D ;
import java.awt.image.BufferedImage ;

import static org.junit.Assert.* ;

public class LineSketchTest {

    /** 600 × 400 grey: a big dark square on the left, a scatter of small dark blobs (12 px) on the right. */
    private static BufferedImage scene() {
        BufferedImage img = new BufferedImage( 600, 400, BufferedImage.TYPE_INT_RGB ) ;
        Graphics2D g = img.createGraphics() ;
        g.setColor( new Color( 200, 200, 200 ) ) ;
        g.fillRect( 0, 0, 600, 400 ) ;
        g.setColor( new Color( 40, 40, 40 ) ) ;
        g.fillRect( 60, 100, 200, 200 ) ;
        for( int y = 60; y < 340; y += 32 ) for( int x = 360; x < 560; x += 32 ) g.fillRect( x, y, 12, 12 ) ;
        g.dispose() ;
        return img ;
    }

    private static int ink( BufferedImage img, int x0, int y0, int x1, int y1 ) {
        int n = 0 ;
        for( int y = y0; y < y1; y++ ) for( int x = x0; x < x1; x++ ) if( ( img.getRGB( x, y ) & 0xFFFFFF ) != 0xFFFFFF ) n++ ;
        return n ;
    }

    @Test
    public void lowDetailKeepsTheBigShapeAndDropsTheSmallBlobs() {
        BufferedImage low = LineSketch.render( scene(), 1, () -> false ) ;
        assertTrue( "the square's outline", ink( low, 40, 80, 280, 320 ) > 400 ) ;
        assertEquals( "no blobs", 0, ink( low, 340, 40, 600, 380 ) ) ;
        assertEquals( "the square's inside stays blank", 0, ink( low, 100, 140, 220, 260 ) ) ;
    }

    @Test
    public void highDetailDrawsTheSmallBlobsToo() {
        BufferedImage high = LineSketch.render( scene(), 10, () -> false ) ;
        assertTrue( ink( high, 40, 80, 280, 320 ) > 400 ) ;
        assertTrue( "blobs outlined", ink( high, 340, 40, 600, 380 ) > 300 ) ;
    }

    @Test
    public void moreDetailNeverMeansFewerLinesOnAPhotoLikeImage() {
        BufferedImage img = scene() ;
        int before = -1 ;
        for( int d : new int[]{ 1, 5, 10 } ) {
            BufferedImage out = LineSketch.render( img, d, () -> false ) ;
            int now = ink( out, 340, 40, 600, 380 ) ;
            assertTrue( "detail " + d, now >= before ) ;
            before = now ;
        }
    }

    @Test
    public void aColourEdgeShowsEvenAtTheSameLightness() {
        BufferedImage img = new BufferedImage( 300, 200, BufferedImage.TYPE_INT_RGB ) ;
        Graphics2D g = img.createGraphics() ;
        g.setColor( new Color( 0x7F7F7F ) ) ;           // grey
        g.fillRect( 0, 0, 300, 200 ) ;
        g.setColor( new Color( 0xC0, 0x6A, 0x6A ) ) ;    // a red of about the same lightness
        g.fillRect( 100, 50, 100, 100 ) ;
        g.dispose() ;
        BufferedImage out = LineSketch.render( img, 5, () -> false ) ;
        assertTrue( ink( out, 80, 30, 220, 170 ) > 100 ) ;
    }

    @Test
    public void overABackgroundTheLinesStayAndTheRestIsFaded() {
        BufferedImage sketch = new BufferedImage( 2, 1, BufferedImage.TYPE_INT_RGB ) ;
        sketch.setRGB( 0, 0, 0x262626 ) ;   // a line
        sketch.setRGB( 1, 0, 0xFFFFFF ) ;   // paper
        BufferedImage back = new BufferedImage( 2, 1, BufferedImage.TYPE_INT_RGB ) ;
        back.setRGB( 0, 0, 0x0000FF ) ;
        back.setRGB( 1, 0, 0x0000FF ) ;
        assertEquals( 0x262626, LineSketch.overBackground( sketch, back, 0.5 ).getRGB( 0, 0 ) & 0xFFFFFF ) ;
        assertEquals( 0x0000FF, LineSketch.overBackground( sketch, back, 0 ).getRGB( 1, 0 ) & 0xFFFFFF ) ;
        assertEquals( 0xFFFFFF, LineSketch.overBackground( sketch, back, 1 ).getRGB( 1, 0 ) & 0xFFFFFF ) ;
        int half = LineSketch.overBackground( sketch, back, 0.5 ).getRGB( 1, 0 ) ;
        assertEquals( 128, ( half >> 16 ) & 0xFF, 1 ) ;                 // blue washed halfway to white
        assertEquals( 255, half & 0xFF ) ;
    }

    @Test
    public void flatImageIsBlankAndCancelGivesNull() {
        BufferedImage flat = new BufferedImage( 50, 40, BufferedImage.TYPE_INT_RGB ) ;
        assertEquals( 0, ink( LineSketch.render( flat, 10, () -> false ), 0, 0, 50, 40 ) ) ;
        assertNull( LineSketch.render( scene(), 5, () -> true ) ) ;
    }

    @Test
    public void threeBoxesApproximateTheGaussian() {
        for( double sigma : new double[]{ 0.8, 2.5, 9.7 } ) {
            int[] r = LineSketch.boxRadii( sigma ) ;
            double variance = 0 ;
            for( int k : r ) variance += ( ( 2.0 * k + 1 ) * ( 2 * k + 1 ) - 1 ) / 12 ;
            assertEquals( sigma, Math.sqrt( variance ), 0.35 * sigma + 0.3 ) ;
        }
    }

    @Test
    public void smoothingStraightensStepsAndKeepsTheEnds() {
        // A staircase along x: y goes 0,0,1,1,0,0,1,1… (a wobbly horizontal line), 40 pixels
        int w = 50 ;
        int[] path = new int[40] ;
        for( int i = 0; i < path.length; i++ ) path[i] = ( ( i / 2 ) % 2 + 5 ) * w + i + 5 ;
        double[][] p = LineSketch.smooth( path, w, 3 ) ;
        assertEquals( 5, p[0][0], 1e-9 ) ;                         // the ends stay put
        assertEquals( 44, p[0][39], 1e-9 ) ;
        double spread = 0 ;
        for( int i = 8; i < 32; i++ ) spread = Math.max( spread, Math.abs( p[1][i] - 5.5 ) ) ;
        assertTrue( "the wobble mostly averages out: " + spread, spread < 0.15 ) ;
    }

    @Test
    public void aRingTracesAsOneClosedPath() {
        int w = 20, h = 20 ;
        byte[] kept = new byte[w * h] ;
        for( int i = 4; i <= 14; i++ ) {                           // a square outline
            kept[4 * w + i] = kept[14 * w + i] = kept[i * w + 4] = kept[i * w + 14] = 1 ;
        }
        java.util.List<int[]> paths = LineSketch.trace( new LineSketch.Edges( w, h, kept, 1, 1 ), () -> false ) ;
        assertEquals( 1, paths.size() ) ;
        int[] ring = paths.get( 0 ) ;
        assertEquals( 41, ring.length ) ;                          // 40 pixels, the first repeated to close it
        assertEquals( ring[0], ring[ring.length - 1] ) ;
    }

    @Test
    public void smoothLinesFollowTheSameEdgesAntiAliased() {
        BufferedImage img = scene() ;
        LineSketch.Edges e = LineSketch.edges( img, 5, () -> false ) ;
        BufferedImage crisp = LineSketch.draw( e, 0, () -> false ), smooth = LineSketch.draw( e, 6, () -> false ) ;
        int w = img.getWidth(), h = img.getHeight(), inkedCrisp = 0, near = 0, grey = 0 ;
        for( int y = 0; y < h; y++ ) for( int x = 0; x < w; x++ ) {
            if( ( smooth.getRGB( x, y ) & 0xFF ) < 0x80 && ( crisp.getRGB( x, y ) & 0xFF ) < 0x80 ) near++ ;
            if( ( crisp.getRGB( x, y ) & 0xFF ) < 0x80 ) inkedCrisp++ ;
            int b = smooth.getRGB( x, y ) & 0xFF ;
            if( b > 0x30 && b < 0xF0 ) grey++ ;
        }
        assertTrue( inkedCrisp > 0 ) ;
        assertTrue( "the smooth lines mostly lie on the crisp ones", near > inkedCrisp / 2 ) ;
        assertTrue( "anti-aliased", grey > 0 ) ;
        assertNull( LineSketch.draw( e, 6, () -> true ) ) ;
        assertEquals( crisp.getRGB( 10, 10 ), LineSketch.render( img, 5, () -> false ).getRGB( 10, 10 ) ) ;
    }
}
