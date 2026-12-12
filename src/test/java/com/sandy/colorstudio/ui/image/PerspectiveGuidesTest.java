package com.sandy.colorstudio.ui.image;

import com.sandy.colorstudio.image.analysis.VanishingPoints ;
import org.junit.Test ;

import java.awt.Graphics2D ;
import java.awt.image.BufferedImage ;
import java.util.List ;
import java.util.Set ;

import static org.junit.Assert.* ;

public class PerspectiveGuidesTest {

    @Test
    public void clipsRaysAndLinesToTheImage() {
        // A ray from a point far off to the left, heading right: enters at x = 0, leaves at x = 100
        double[] s = PerspectiveGuides.clip( -1000, 50, 1, 0, 0, Double.POSITIVE_INFINITY, 100, 80 ) ;
        assertArrayEquals( new double[]{ 0, 50, 100, 50 }, s, 1e-9 ) ;
        // Heading away from the image: nothing
        assertNull( PerspectiveGuides.clip( -1000, 50, -1, 0, 0, Double.POSITIVE_INFINITY, 100, 80 ) ) ;
        // An unbounded line missing the image
        assertNull( PerspectiveGuides.clip( 0, 200, 1, 0, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY, 100, 80 ) ) ;
        // A diagonal through the corner-to-corner
        s = PerspectiveGuides.clip( 50, 40, 100, 80, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY, 100, 80 ) ;
        assertArrayEquals( new double[]{ 0, 0, 100, 80 }, s, 1e-9 ) ;
    }

    @Test
    public void describesWhereEachPointLies() {
        List<VanishingPoints.Segment> none = List.of() ;
        assertEquals( "in the image at 50, 40",
                      PerspectiveControls.describe( new VanishingPoints.Point( 50, 40, 1, 0, none ), 100, 80 ) ) ;
        assertEquals( "off to the left, at -900, 40",
                      PerspectiveControls.describe( new VanishingPoints.Point( -900, 40, 1, 0, none ), 100, 80 ) ) ;
        assertEquals( "above, at 50, -3000",
                      PerspectiveControls.describe( new VanishingPoints.Point( 50, -3000, 1, 0, none ), 100, 80 ) ) ;
        assertEquals( "at infinity: lines stay upright",
                      PerspectiveControls.describe( new VanishingPoints.Point( 0, 1, 0, 0, none ), 100, 80 ) ) ;
    }

    @Test
    public void paintsPointsInAndOutOfTheImageWithoutFailing() {
        List<VanishingPoints.Segment> segs = List.of( new VanishingPoints.Segment( 10, 10, 40, 30 ) ) ;
        VanishingPoints.Result r = new VanishingPoints.Result( 100, 80, segs, List.of(
                new VanishingPoints.Point( 50, 40, 1, 10, segs ),
                new VanishingPoints.Point( -5000, 30, 1, 10, segs ),
                new VanishingPoints.Point( 0, 1, 0, 10, segs ) ), new double[]{ 0, 1, -35 } ) ;
        BufferedImage img = new BufferedImage( 200, 160, BufferedImage.TYPE_INT_RGB ) ;
        Graphics2D g = img.createGraphics() ;
        PerspectiveGuides.paint( g, new PerspectiveGuides.View( r, PerspectiveOptions.DEFAULT, Set.of( 1 ) ), 2, 200, 160 ) ;
        g.dispose() ;
        assertNotEquals( 0, img.getRGB( 100, 80 ) & 0xFFFFFF ) ;   // the marker of the point in the image, drawn at 2×
    }
}
