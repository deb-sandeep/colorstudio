package com.sandy.colorstudio.ui.image;

import com.sandy.colorstudio.image.analysis.VanishingPoints ;
import org.junit.Test ;

import java.awt.Color ;
import java.awt.Graphics2D ;
import java.awt.image.BufferedImage ;
import java.util.List ;
import java.util.Set ;

import static org.junit.Assert.* ;

/** Export image… with "Include guides": the grid and perspective guides drawn into a copy. */
public class ExportGuidesTest {

    private static final int GREY = 0x606060 ;

    private static BufferedImage plain( int w, int h ) {
        BufferedImage img = new BufferedImage( w, h, BufferedImage.TYPE_INT_RGB ) ;
        Graphics2D g = img.createGraphics() ;
        g.setColor( new Color( GREY ) ) ;
        g.fillRect( 0, 0, w, h ) ;
        g.dispose() ;
        return img ;
    }

    private static int rgb( BufferedImage img, int x, int y ) {
        return img.getRGB( x, y ) & 0xFFFFFF ;
    }

    /** One point in the image at (x, y), with one of its lines; no guide lines, so the marker stands alone. */
    private static PerspectiveGuides.View onePoint( int w, int h, double x, double y ) {
        List<VanishingPoints.Segment> segs = List.of( new VanishingPoints.Segment( 10, 10, 40, 30 ) ) ;
        VanishingPoints.Result r = new VanishingPoints.Result( w, h, segs,
                List.of( new VanishingPoints.Point( x, y, 1, 10, segs ) ), null ) ;
        return new PerspectiveGuides.View( r, PerspectiveOptions.DEFAULT.withOpacity( 100 ).withRays( 0 ), Set.of() ) ;
    }

    @Test
    public void drawsTheGridIntoACopyAndLeavesTheImageAlone() {
        BufferedImage img = plain( 300, 200 ) ;
        BufferedImage out = ExportGuides.compose( img, new GridOptions( 3, 2, Color.RED ), null ) ;
        assertNotSame( img, out ) ;
        assertEquals( 0xFF0000, rgb( out, 100, 50 ) ) ;   // the first column line, at a third of the width
        assertEquals( 0xFF0000, rgb( out, 50, 100 ) ) ;   // the row line, at half the height
        assertEquals( GREY, rgb( out, 50, 50 ) ) ;        // inside a cell
        assertEquals( GREY, rgb( img, 100, 50 ) ) ;       // the image itself is untouched
    }

    @Test
    public void drawsThePerspectiveGuides() {
        BufferedImage img = plain( 300, 200 ) ;
        BufferedImage out = ExportGuides.compose( img, null, onePoint( 300, 200, 150, 100 ) ) ;
        assertNotEquals( GREY, rgb( out, 143, 100 ) ) ;   // the marker's ring, 7 px left of the point
        assertEquals( GREY, rgb( img, 143, 100 ) ) ;
    }

    @Test
    public void inALargeImageTheGuidesAreScaledUpToMatch() {
        assertEquals( 1, ExportGuides.scale( 800, 600 ), 0 ) ;
        assertEquals( 4, ExportGuides.scale( 4000, 3000 ), 1e-9 ) ;

        BufferedImage big = plain( 4000, 3000 ) ;
        BufferedImage grid = ExportGuides.compose( big, new GridOptions( 2, 2, Color.RED ), null ) ;
        int red = 0 ;
        for( int x = 1990; x < 2010; x++ ) if( rgb( grid, x, 500 ) == 0xFF0000 ) red++ ;
        assertTrue( "a grid line 4 px wide, not 1: " + red, red >= 3 ) ;

        // The ring is 7 screen px from the point, so 28 image px here
        BufferedImage guides = ExportGuides.compose( big, null, onePoint( 4000, 3000, 2000, 1500 ) ) ;
        assertNotEquals( GREY, rgb( guides, 1972, 1500 ) ) ;
        assertEquals( GREY, rgb( guides, 1985, 1500 ) ) ;   // between the ring and the centre dot
    }

    @Test
    public void guidesFoundForAnotherSizeAreLeftOut() {
        BufferedImage img = plain( 300, 200 ) ;
        BufferedImage out = ExportGuides.compose( img, null, onePoint( 600, 400, 150, 100 ) ) ;
        for( int x = 0; x < 300; x += 7 ) for( int y = 0; y < 200; y += 7 ) assertEquals( GREY, rgb( out, x, y ) ) ;
    }

    @Test
    public void saysWhenThereIsSomethingToDraw() {
        assertFalse( ExportGuides.any( null, null ) ) ;
        assertTrue( ExportGuides.any( GridOptions.DEFAULT, null ) ) ;
        assertTrue( ExportGuides.any( null, onePoint( 300, 200, 1, 1 ) ) ) ;
        assertFalse( ExportGuides.any( null, new PerspectiveGuides.View( null, PerspectiveOptions.DEFAULT, Set.of() ) ) ) ;
    }

    @Test
    public void keepsTransparency() {
        BufferedImage img = new BufferedImage( 50, 50, BufferedImage.TYPE_INT_ARGB ) ;
        BufferedImage out = ExportGuides.compose( img, new GridOptions( 2, 2, Color.RED ), null ) ;
        assertTrue( out.getColorModel().hasAlpha() ) ;
        assertEquals( 0, out.getRGB( 10, 10 ) >>> 24 ) ;     // still clear inside a cell
        assertEquals( 0xFF, out.getRGB( 25, 10 ) >>> 24 ) ;  // the line is solid
    }
}
