package com.sandy.colorstudio.image.filter;

import org.junit.Test ;

import java.awt.Rectangle ;
import java.awt.image.BufferedImage ;

import static org.junit.Assert.* ;

public class GaussianBlurTest {

    /** w × h: black left of x = split, white from it on. */
    private static BufferedImage edge( int w, int h, int split ) {
        BufferedImage img = new BufferedImage( w, h, BufferedImage.TYPE_INT_RGB ) ;
        for( int y = 0; y < h; y++ ) for( int x = 0; x < w; x++ ) img.setRGB( x, y, x < split ? 0x000000 : 0xFFFFFF ) ;
        return img ;
    }

    private static int red( BufferedImage img, int x, int y ) {
        return ( img.getRGB( x, y ) >> 16 ) & 0xFF ;
    }

    @Test
    public void aFlatImageStaysFlatAndTheSourceIsUntouched() {
        BufferedImage flat = new BufferedImage( 30, 20, BufferedImage.TYPE_INT_RGB ) ;
        for( int y = 0; y < 20; y++ ) for( int x = 0; x < 30; x++ ) flat.setRGB( x, y, 0x5A7FC3 ) ;
        for( double sigma : new double[]{ 1, 2.5, 8, 20 } ) {
            BufferedImage b = GaussianBlur.of( flat, sigma, () -> false ) ;
            for( int y = 0; y < 20; y += 3 ) for( int x = 0; x < 30; x += 3 ) {
                assertEquals( "σ " + sigma, 0x5A7FC3, b.getRGB( x, y ) & 0xFFFFFF ) ;
            }
        }
    }

    @Test
    public void anEdgeBlursSymmetricallyInLinearLight() {
        for( double sigma : new double[]{ 2, 6 } ) {   // the exact kernel and the box approximation
            BufferedImage src = edge( 80, 4, 40 ) ;
            BufferedImage b = GaussianBlur.of( src, sigma, () -> false ) ;
            assertEquals( 0xFFFFFF, src.getRGB( 40, 0 ) & 0xFFFFFF ) ;   // not changed in place
            // Halfway across the edge the linear value is about 0.5: sRGB about 188, not 128
            int mid = ( red( b, 39, 1 ) + red( b, 40, 1 ) ) / 2 ;
            assertTrue( "σ " + sigma + ": " + mid, mid > 170 && mid < 205 ) ;
            assertEquals( 0, red( b, 2, 1 ) ) ;
            assertEquals( 255, red( b, 77, 1 ) ) ;
            assertTrue( red( b, 37, 1 ) > 0 && red( b, 42, 1 ) < 255 ) ;   // spread both ways
        }
    }

    @Test
    public void onlyTheAreaChangesButItReadsPixelsAroundIt() {
        BufferedImage src = edge( 60, 10, 30 ) ;
        BufferedImage b = GaussianBlur.of( src, 3, new Rectangle( 30, 0, 10, 10 ), () -> false ) ;
        assertEquals( 0, red( b, 29, 5 ) ) ;              // outside: unchanged
        assertTrue( red( b, 30, 5 ) < 255 ) ;             // inside, next to the black outside it
        assertEquals( 255, red( b, 50, 5 ) ) ;
    }

    @Test
    public void aKernelSumsToOneAndBoxesMatchTheVariance() {
        float sum = 0 ;
        for( float v : GaussianBlur.kernel( 2.5 ) ) sum += v ;
        assertEquals( 1, sum, 1e-5 ) ;
        for( double sigma : new double[]{ 4, 10, 20 } ) {
            double variance = 0 ;
            for( int w : GaussianBlur.boxes( sigma, 3 ) ) {
                assertEquals( 1, w % 2 ) ;
                variance += ( w * w - 1 ) / 12.0 ;
            }
            assertEquals( "σ " + sigma, sigma * sigma, variance, sigma * sigma * 0.15 ) ;
        }
    }

    @Test
    public void cancellingGivesNull() {
        assertNull( GaussianBlur.of( edge( 100, 100, 50 ), 5, () -> true ) ) ;
    }
}
