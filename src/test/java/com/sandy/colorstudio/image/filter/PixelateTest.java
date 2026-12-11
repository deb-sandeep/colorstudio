package com.sandy.colorstudio.image.filter;

import org.junit.Test ;

import java.awt.Rectangle ;
import java.awt.image.BufferedImage ;

import static org.junit.Assert.* ;

public class PixelateTest {

    /** Black and white stripes one pixel wide (vertical). */
    private static BufferedImage stripes( int w, int h ) {
        BufferedImage img = new BufferedImage( w, h, BufferedImage.TYPE_INT_RGB ) ;
        for( int y = 0; y < h; y++ ) for( int x = 0; x < w; x++ ) img.setRGB( x, y, x % 2 == 0 ? 0x000000 : 0xFFFFFF ) ;
        return img ;
    }

    @Test
    public void eachBlockIsItsAverageInLinearLight() {
        BufferedImage p = Pixelate.of( stripes( 8, 8 ), 4, () -> false ) ;
        int c = p.getRGB( 0, 0 ) & 0xFFFFFF ;
        int r = c >> 16 ;
        assertTrue( "half black, half white in linear light is about sRGB 188: " + r, r >= 186 && r <= 190 ) ;
        for( int y = 0; y < 8; y++ ) for( int x = 0; x < 8; x++ ) assertEquals( c, p.getRGB( x, y ) & 0xFFFFFF ) ;
    }

    @Test
    public void blocksFollowTheGridPhaseAndPartBlocksAtTheEdge() {
        BufferedImage src = new BufferedImage( 10, 1, BufferedImage.TYPE_INT_RGB ) ;
        for( int x = 0; x < 10; x++ ) src.setRGB( x, 0, x < 2 ? 0xFFFFFF : 0x000000 ) ;
        // origin 2: grid lines at raster x = 2, 6 (and the edge at 0); the first block is 0–1, white
        BufferedImage p = Pixelate.of( src, 4, 2, 0, new Rectangle( 0, 0, 10, 1 ), () -> false ) ;
        assertEquals( 0xFFFFFF, p.getRGB( 0, 0 ) & 0xFFFFFF ) ;
        assertEquals( 0xFFFFFF, p.getRGB( 1, 0 ) & 0xFFFFFF ) ;
        assertEquals( 0x000000, p.getRGB( 2, 0 ) & 0xFFFFFF ) ;
    }

    @Test
    public void onlyBlocksTouchingTheAreaChange() {
        BufferedImage src = stripes( 16, 4 ) ;
        BufferedImage p = Pixelate.of( src, 4, 0, 0, new Rectangle( 9, 0, 2, 4 ), () -> false ) ;
        assertEquals( 0x000000, p.getRGB( 0, 0 ) & 0xFFFFFF ) ;   // untouched stripes
        assertEquals( 0xFFFFFF, p.getRGB( 7, 0 ) & 0xFFFFFF ) ;
        assertEquals( p.getRGB( 8, 0 ), p.getRGB( 11, 3 ) ) ;     // the whole block 8–11
        assertEquals( 0x000000, p.getRGB( 12, 0 ) & 0xFFFFFF ) ;
    }

    @Test
    public void aBlockOfOneChangesNothing() {
        BufferedImage src = stripes( 6, 3 ) ;
        BufferedImage p = Pixelate.of( src, 1, () -> false ) ;
        for( int x = 0; x < 6; x++ ) assertEquals( src.getRGB( x, 1 ), p.getRGB( x, 1 ) ) ;
    }
}
