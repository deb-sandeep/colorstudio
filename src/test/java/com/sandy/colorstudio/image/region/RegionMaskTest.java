package com.sandy.colorstudio.image.region;

import org.junit.Test ;

import java.awt.Rectangle ;
import java.awt.image.BufferedImage ;
import java.util.List ;

import static org.junit.Assert.* ;

public class RegionMaskTest {

    @Test
    public void aRectangleCoversItsPixelsOnly() {
        RegionMask m = RegionMask.of( new Region.Rect( 2, 3, 4, 5 ), 0, 0, 20, 20 ) ;
        assertEquals( new Rectangle( 2, 3, 4, 5 ), m.bounds() ) ;
        assertEquals( 255, m.alpha( 2, 3 ) ) ;
        assertEquals( 255, m.alpha( 5, 7 ) ) ;
        assertEquals( 0, m.alpha( 6, 7 ) ) ;
        assertEquals( 0, m.alpha( 1, 3 ) ) ;
    }

    @Test
    public void theOriginShiftsTheRegionAndTheRasterClipsIt() {
        // The raster is a crop starting at file (10, 10)
        RegionMask m = RegionMask.of( new Region.Rect( 8, 12, 4, 2 ), 10, 10, 5, 5 ) ;
        assertEquals( new Rectangle( 0, 2, 2, 2 ), m.bounds() ) ;
        assertTrue( RegionMask.of( new Region.Rect( 0, 0, 5, 5 ), 10, 10, 5, 5 ).isEmpty() ) ;
    }

    @Test
    public void aLassoIsFilledWithSoftEdges() {
        Region.Lasso tri = new Region.Lasso( List.of( new Region.Point( 0, 0 ), new Region.Point( 20, 0 ), new Region.Point( 0, 20 ) ) ) ;
        RegionMask m = RegionMask.of( tri, 0, 0, 30, 30 ) ;
        assertEquals( 255, m.alpha( 3, 3 ) ) ;
        assertEquals( 0, m.alpha( 15, 15 ) ) ;
        boolean soft = false ;
        for( int x = 0; x < 20; x++ ) {
            int a = m.alpha( x, 19 - x ) ;
            if( a > 0 && a < 255 ) soft = true ;
        }
        assertTrue( "anti-aliased along the diagonal", soft ) ;
    }

    @Test
    public void blendPutsTheChangeInsideOnly() {
        BufferedImage base = new BufferedImage( 6, 6, BufferedImage.TYPE_INT_RGB ) ;
        BufferedImage red  = new BufferedImage( 6, 6, BufferedImage.TYPE_INT_RGB ) ;
        for( int y = 0; y < 6; y++ ) for( int x = 0; x < 6; x++ ) red.setRGB( x, y, 0xFF0000 ) ;
        BufferedImage out = RegionMask.of( new Region.Rect( 1, 1, 2, 2 ), 0, 0, 6, 6 ).blend( base, red ) ;
        assertEquals( 0xFF0000, out.getRGB( 1, 1 ) & 0xFFFFFF ) ;
        assertEquals( 0x000000, out.getRGB( 3, 3 ) & 0xFFFFFF ) ;
        assertEquals( 0x000000, base.getRGB( 1, 1 ) & 0xFFFFFF ) ;   // a copy
    }

    @Test
    public void simplifyingDropsNearDuplicatesAndSlivers() {
        List<Region.Point> raw = List.of( new Region.Point( 0, 0 ), new Region.Point( 0, 0 ), new Region.Point( 10, 0 ),
                                          new Region.Point( 10, 1 ), new Region.Point( 10, 10 ) ) ;
        Region.Lasso l = Region.Lasso.simplified( raw, 1.5 ) ;
        assertEquals( 3, l.points().size() ) ;
        assertNull( Region.Lasso.simplified( List.of( new Region.Point( 0, 0 ), new Region.Point( 5, 0 ),
                                                      new Region.Point( 10, 0 ) ), 1 ) ) ;   // no area
        assertEquals( new Region.Rect( 3, 4, 2, 2 ), new Region.Rect( 1, 1, 2, 2 ).translated( 2, 3 ) ) ;
    }
}
