package com.sandy.colorstudio.image.analysis;

import com.sandy.colorstudio.image.ImageDocument ;
import org.junit.Test ;

import java.awt.image.BufferedImage ;
import java.io.File ;
import java.util.List ;

import static org.junit.Assert.* ;

public class ColourClustersTest {

    private static BufferedImage blocks( int[] colours, int[] widths, int h ) {
        int w = 0 ;
        for( int x : widths ) w += x ;
        BufferedImage img = new BufferedImage( w, h, BufferedImage.TYPE_INT_RGB ) ;
        int x0 = 0 ;
        for( int i = 0; i < colours.length; i++ ) {
            for( int x = x0; x < x0 + widths[i]; x++ ) for( int y = 0; y < h; y++ ) img.setRGB( x, y, colours[i] ) ;
            x0 += widths[i] ;
        }
        return img ;
    }

    @Test
    public void findsFlatColoursWithTheirShares() {
        BufferedImage img = blocks( new int[]{ 0xC0392B, 0x2A1BB3, 0xF2D21A }, new int[]{ 50, 30, 20 }, 40 ) ;
        List<ColourClusters.Cluster> c = ColourClusters.of( img, 3, () -> false ) ;
        assertEquals( 3, c.size() ) ;
        assertEquals( "#C0392B", c.get( 0 ).rgb().toHex() ) ;
        assertEquals( 0.5, c.get( 0 ).share(), 0.02 ) ;
        assertEquals( "#2A1BB3", c.get( 1 ).rgb().toHex() ) ;
        assertEquals( "#F2D21A", c.get( 2 ).rgb().toHex() ) ;
        assertEquals( 1.0, c.stream().mapToDouble( ColourClusters.Cluster::share ).sum(), 1e-9 ) ;
    }

    @Test
    public void fewerColoursThanAskedGiveFewerClusters() {
        BufferedImage img = blocks( new int[]{ 0x000000, 0xFFFFFF }, new int[]{ 10, 10 }, 10 ) ;
        assertEquals( 2, ColourClusters.of( img, 6, () -> false ).size() ) ;
    }

    @Test
    public void sameImageSameClusters() {
        BufferedImage img = new BufferedImage( 200, 150, BufferedImage.TYPE_INT_RGB ) ;
        for( int y = 0; y < 150; y++ ) for( int x = 0; x < 200; x++ ) img.setRGB( x, y, ( x * 255 / 200 ) << 16 | ( y * 255 / 150 ) << 8 | 90 ) ;
        assertEquals( describe( ColourClusters.of( img, 8, () -> false ) ), describe( ColourClusters.of( img, 8, () -> false ) ) ) ;
        assertNull( ColourClusters.of( img, 8, () -> true ) ) ;
    }

    private static List<String> describe( List<ColourClusters.Cluster> cs ) {
        return cs.stream().map( c -> c.rgb().toHex() + " " + c.share() ).toList() ;
    }

    @Test
    public void documentKeepsTheLastClusters() {
        ImageDocument d = ImageDocument.of( new File( "x.png" ), blocks( new int[]{ 0, 0xFFFFFF }, new int[]{ 4, 4 }, 4 ) ) ;
        List<ColourClusters.Cluster> a = d.clusters( 2, () -> false ).get() ;
        assertSame( a, d.clusters( 2, () -> false ).get() ) ;
        assertNotSame( a, d.clusters( 3, () -> false ).get() ) ;
    }
}
