package com.sandy.colorstudio.image.filter;

import com.sandy.colorstudio.image.ImageDocument ;
import org.junit.Test ;

import java.awt.image.BufferedImage ;
import java.io.File ;
import java.util.List ;

import static org.junit.Assert.* ;

public class ValueStudyTest {

    /** An image of horizontal stripes, one colour per stripe, each stripe `rows` tall. */
    private static BufferedImage stripes( int w, int[] colours, int[] rows ) {
        int h = 0 ;
        for( int r : rows ) h += r ;
        BufferedImage img = new BufferedImage( w, h, BufferedImage.TYPE_INT_RGB ) ;
        int y = 0 ;
        for( int i = 0; i < colours.length; i++ ) {
            for( int k = 0; k < rows[i]; k++, y++ ) for( int x = 0; x < w; x++ ) img.setRGB( x, y, colours[i] ) ;
        }
        return img ;
    }

    private static ValueStudy study( BufferedImage img, int levels, boolean grey ) {
        return ValueStudy.of( img, ValueStudy.lightnessBins( img, () -> false ), levels, grey, () -> false ) ;
    }

    @Test
    public void threeValuesSplitIntoDarkMidtoneAndLight() {
        // Two dark browns, two mid greens, two light yellows
        int[] c = { 0x2B1D14, 0x33241A, 0x6E8B4A, 0x75904F, 0xF2E6B0, 0xEDE0A8 } ;
        BufferedImage img = stripes( 10, c, new int[]{ 3, 2, 5, 5, 3, 2 } ) ;
        ValueStudy s = study( img, 3, false ) ;
        List<ValueStudy.Group> g = s.groups() ;
        assertEquals( 3, g.size() ) ;
        assertEquals( 0.25, g.get( 0 ).share(), 1e-9 ) ;
        assertEquals( 0.50, g.get( 1 ).share(), 1e-9 ) ;
        assertEquals( 0.25, g.get( 2 ).share(), 1e-9 ) ;
        assertTrue( g.get( 0 ).lightness() < g.get( 1 ).lightness() ) ;
        assertTrue( g.get( 1 ).lightness() < g.get( 2 ).lightness() ) ;

        // Every pixel is drawn in its group's colour
        assertEquals( g.get( 0 ).rgb(), s.image().getRGB( 0, 4 ) & 0xFFFFFF ) ;
        assertEquals( g.get( 1 ).rgb(), s.image().getRGB( 0, 5 ) & 0xFFFFFF ) ;
        assertEquals( g.get( 2 ).rgb(), s.image().getRGB( 9, 19 ) & 0xFFFFFF ) ;
    }

    @Test
    public void theGroupColourIsTheMedianNotTheMean() {
        // A mid group of mostly one green and a few far-off reds: the mean would drift, the median doesn't
        int[] c = { 0x101010, 0x5A7A3A, 0x9A3A2A, 0xF8F8F8 } ;
        BufferedImage img = stripes( 10, c, new int[]{ 4, 7, 2, 4 } ) ;
        ValueStudy s = study( img, 3, false ) ;
        assertEquals( 3, s.groups().size() ) ;
        assertEquals( 0x5A7A3A, s.groups().get( 1 ).rgb() ) ;
        assertEquals( 0x101010, s.groups().get( 0 ).rgb() ) ;
        assertEquals( 0xF8F8F8, s.groups().get( 2 ).rgb() ) ;
    }

    @Test
    public void breaksFollowTheImageNotFixedSteps() {
        // A low-key image: all values below L 0.45. Equal steps would leave the light group empty.
        int[] c = { 0x0A0A0A, 0x202020, 0x3A3A3A, 0x555555 } ;
        ValueStudy s = study( stripes( 4, c, new int[]{ 3, 3, 3, 3 } ), 3, false ) ;
        assertEquals( 3, s.groups().size() ) ;
        for( ValueStudy.Group g : s.groups() ) assertTrue( g.pixels() > 0 ) ;
    }

    @Test
    public void fewerDistinctValuesGiveFewerGroups() {
        ValueStudy s = study( stripes( 5, new int[]{ 0x000000, 0xFFFFFF }, new int[]{ 2, 2 } ), 5, false ) ;
        assertEquals( 5, s.levels() ) ;
        assertEquals( 2, s.groups().size() ) ;
        assertEquals( 0x000000, s.groups().get( 0 ).rgb() ) ;
        assertEquals( 0xFFFFFF, s.groups().get( 1 ).rgb() ) ;
    }

    @Test
    public void greyStudyKeepsEachGroupsLightness() {
        BufferedImage img = stripes( 6, new int[]{ 0x2A1BB3, 0xF2D21A }, new int[]{ 3, 3 } ) ;
        ValueStudy s = study( img, 2, true ) ;
        for( int i = 0; i < 2; i++ ) {
            int p = s.image().getRGB( 0, i * 3 ) ;
            assertEquals( "grey", ( p >> 16 ) & 0xFF, p & 0xFF ) ;
            assertEquals( s.groups().get( i ).lightness(), ValueView.lightness( p ), 0.005 ) ;
        }
    }

    @Test
    public void splitIsOptimalForAnEasyHistogram() {
        long[] h = new long[ ValueStudy.BINS ] ;
        h[10] = 5 ; h[12] = 5 ; h[100] = 5 ; h[104] = 5 ; h[200] = 5 ; h[201] = 5 ;
        assertArrayEquals( new int[]{ 0, 100, 200 }, ValueStudy.split( h, 3 ) ) ;
        assertArrayEquals( new int[]{ 0, 200 }, ValueStudy.split( h, 2 ) ) ;
    }

    @Test
    public void cancellingStops() {
        BufferedImage img = stripes( 4, new int[]{ 0, 0xFFFFFF }, new int[]{ 2, 2 } ) ;
        assertNull( ValueStudy.lightnessBins( img, () -> true ) ) ;
        assertNull( ValueStudy.of( img, ValueStudy.lightnessBins( img, () -> false ), 3, false, () -> true ) ) ;
    }

    @Test
    public void documentKeepsTheLastStudy() {
        ImageDocument d = ImageDocument.of( new File( "x.png" ), stripes( 4, new int[]{ 0, 0x808080, 0xFFFFFF }, new int[]{ 1, 1, 1 } ) ) ;
        assertTrue( d.valueStudyIfReady( 3, false ).isEmpty() ) ;
        ValueStudy s = d.valueStudy( 3, false, () -> false ).get() ;
        assertSame( s, d.valueStudyIfReady( 3, false ).get() ) ;
        assertTrue( d.valueStudyIfReady( 3, true ).isEmpty() ) ;
        assertEquals( 2, d.valueStudy( 2, false, () -> false ).get().groups().size() ) ;
        assertTrue( d.valueStudyIfReady( 3, false ).isEmpty() ) ;   // only the last is kept
    }

    @Test
    public void theMaskHoldsThePixelsOfTheChosenGroups() {
        // Three stripes 10 wide: dark (rows 0–3), midtone (4–9), light (10–13)
        BufferedImage img = stripes( 10, new int[]{ 0x202020, 0x808080, 0xE0E0E0 }, new int[]{ 4, 6, 4 } ) ;
        ValueStudy s = study( img, 3, false ) ;
        byte[] m = s.mask( java.util.Set.of( 1 ), () -> false ) ;
        for( int y = 0; y < 14; y++ )
            assertEquals( "row " + y, y >= 4 && y <= 9 ? 2 : 0, m[ y * 10 + 3 ] ) ;
        byte[] both = s.mask( java.util.Set.of( 0, 2 ), () -> false ) ;
        assertEquals( 1, both[ 0 ] ) ;
        assertEquals( 0, both[ 5 * 10 ] ) ;
        assertEquals( 3, both[ 13 * 10 + 9 ] ) ;
        assertNull( s.mask( java.util.Set.of( 1 ), () -> true ) ) ;
    }

    @Test
    public void theOverlayIsAOnePixelLineWithDotsInside() {
        // A 20×20 image whose middle 10×10 square is marked
        int w = 20, h = 20 ;
        byte[] m = new byte[ w * h ] ;
        for( int y = 5; y < 15; y++ ) for( int x = 5; x < 15; x++ ) m[ y * w + x ] = 1 ;
        int line = RegionOverlay.LINE ;
        BufferedImage shown = new BufferedImage( w, h, BufferedImage.TYPE_INT_RGB ) ;
        for( int y = 0; y < h; y++ ) for( int x = 0; x < w; x++ ) shown.setRGB( x, y, 0x406080 ) ;
        int dot = RegionOverlay.dotOn( 0x406080 ) ;

        // At 4× the square is 40 screen pixels wide, from 20 to 59: the line stays one pixel
        BufferedImage o = RegionOverlay.render( m, shown, w, h, 4, 0, 0, 80, 80 ) ;
        assertEquals( line, o.getRGB( 20, 40 ) ) ;
        assertEquals( 0, o.getRGB( 19, 40 ) ) ;
        assertEquals( "one pixel wide", 0, o.getRGB( 21, 40 ) & 0xFF000000 ) ;
        assertEquals( line, o.getRGB( 59, 40 ) ) ;
        assertEquals( "a dot on the grid", dot, o.getRGB( 39, 39 ) ) ;
        assertEquals( "between dots: nothing", 0, o.getRGB( 40, 40 ) ) ;
        int dots = 0 ;
        for( int y = 21; y < 59; y++ ) for( int x = 21; x < 59; x++ ) if( o.getRGB( x, y ) == dot ) dots++ ;
        assertTrue( "sparse: " + dots, dots > 20 && dots < 60 ) ;

        // Drawing part of it gives the same pixels as that part of the whole
        BufferedImage part = RegionOverlay.render( m, shown, w, h, 4, 30, 18, 25, 30 ) ;
        for( int y = 0; y < 30; y++ ) for( int x = 0; x < 25; x++ )
            assertEquals( o.getRGB( 30 + x, 18 + y ), part.getRGB( x, y ) ) ;

        // At the image's edge the area is closed off
        byte[] all = new byte[ w * h ] ;
        java.util.Arrays.fill( all, (byte) 1 ) ;
        BufferedImage e = RegionOverlay.render( all, shown, w, h, 0.5, 0, 0, 10, 10 ) ;
        assertEquals( line, e.getRGB( 0, 5 ) ) ;
        assertEquals( line, e.getRGB( 9, 5 ) ) ;
        assertEquals( 0, e.getRGB( 4, 4 ) & 0xFF000000 ) ;   // inside, off the dot grid

        // Two areas that touch keep the line between them (left half 1, right half 2)
        byte[] two = new byte[ w * h ] ;
        for( int i = 0; i < two.length; i++ ) two[i] = (byte) ( i % w < 10 ? 1 : 2 ) ;
        BufferedImage t = RegionOverlay.render( two, shown, w, h, 1, 0, 0, 20, 20 ) ;
        assertEquals( "drawn once, by the higher area", line, t.getRGB( 10, 10 ) ) ;
        assertEquals( 0, t.getRGB( 9, 10 ) & 0xFF000000 ) ;
        assertEquals( 0, t.getRGB( 7, 10 ) & 0xFF000000 ) ;
    }

    @Test
    public void dotsAreLighterOnDarkColoursAndDarkerOnLightOnes() {
        int onDark = RegionOverlay.dotOn( 0x203040 ), onLight = RegionOverlay.dotOn( 0xE0D0C0 ) ;
        assertTrue( ValueView.lightness( onDark )  > ValueView.lightness( 0x203040 ) + 0.1 ) ;
        assertTrue( ValueView.lightness( onLight ) < ValueView.lightness( 0xE0D0C0 ) - 0.1 ) ;
        // Still close to the colour under it, keeping its hue: bluish stays bluish
        assertTrue( ( onDark & 0xFF ) > ( ( onDark >> 16 ) & 0xFF ) ) ;
    }

    @Test
    public void theMuteStyleGreysOutEverythingButTheAreas() {
        int w = 20, h = 20 ;
        byte[] m = new byte[ w * h ] ;
        for( int y = 5; y < 15; y++ ) for( int x = 5; x < 15; x++ ) m[ y * w + x ] = 1 ;
        BufferedImage shown = new BufferedImage( w, h, BufferedImage.TYPE_INT_RGB ) ;
        for( int y = 0; y < h; y++ ) for( int x = 0; x < w; x++ ) shown.setRGB( x, y, x < 10 ? 0x203040 : 0xC08040 ) ;

        BufferedImage o = RegionOverlay.render( m, shown, w, h, 4, 0, 0, 80, 80, RegionOverlay.Style.MUTE ) ;
        assertEquals( "the area is left clear, no line", 0, o.getRGB( 20, 40 ) ) ;
        assertEquals( 0, o.getRGB( 39, 39 ) ) ;
        int darkOut = o.getRGB( 4, 4 ), lightOut = o.getRGB( 76, 4 ) ;
        assertEquals( "opaque", 0xFF000000, darkOut & 0xFF000000 ) ;
        assertEquals( "grey", darkOut & 0xFF, ( darkOut >> 16 ) & 0xFF ) ;
        assertTrue( "light", ValueView.lightness( darkOut ) >= RegionOverlay.MUTE_FLOOR - 0.01 ) ;
        assertTrue( "keeps the order of values", ValueView.lightness( lightOut ) > ValueView.lightness( darkOut ) ) ;

        // Drawing part of it gives the same pixels as that part of the whole
        BufferedImage part = RegionOverlay.render( m, shown, w, h, 4, 30, 18, 25, 30, RegionOverlay.Style.MUTE ) ;
        for( int y = 0; y < 30; y++ ) for( int x = 0; x < 25; x++ )
            assertEquals( o.getRGB( 30 + x, 18 + y ), part.getRGB( x, y ) ) ;
    }
}
