package com.sandy.colorstudio.colorwheel;

import com.sandy.colorstudio.colorwheel.palette.PaletteColor ;
import com.sandy.colorstudio.colorwheel.palette.PaletteConfigReader ;
import org.junit.Test ;

import java.awt.geom.Point2D ;
import java.awt.image.BufferedImage ;
import java.util.List ;

import static org.junit.Assert.* ;

public class WheelFillTest {

    private static final int SIZE = 201 ;
    private final WheelGeometry geo = new WheelGeometry( SIZE, 1 ) ;

    @Test
    public void anchorsFillIsGreyAtCentreAndTransparentOutside() {
        BufferedImage img = WheelFill.render( geo, SIZE, SIZE, WheelFill.Mode.HUE_ANCHORS, List.of(), () -> false ) ;
        int centre = img.getRGB( SIZE / 2, SIZE / 2 ) ;
        int r = ( centre >> 16 ) & 0xFF, g = ( centre >> 8 ) & 0xFF, b = centre & 0xFF ;
        assertTrue( "near-neutral centre", Math.max( r, Math.max( g, b ) ) - Math.min( r, Math.min( g, b ) ) <= 4 ) ;
        assertEquals( "corner transparent", 0, img.getRGB( 0, 0 ) >>> 24 ) ;
    }

    @Test
    public void anchorsRimMatchesEqualLightnessColour() {
        BufferedImage img = WheelFill.render( geo, SIZE, SIZE, WheelFill.Mode.HUE_ANCHORS, List.of(), () -> false ) ;
        Point2D.Double p = geo.toPixel( 120, 0.95 ) ;   // yellow, near the rim
        WheelPoint w = geo.toWheel( (int)p.x + 0.5, (int)p.y + 0.5 ) ;
        RgbColor expected = WheelColorModel.paletteColor( w.getRadius(), w.getAngle() ) ;
        int got = img.getRGB( (int)p.x, (int)p.y ) ;
        assertEquals( expected.getRed(),   ( got >> 16 ) & 0xFF, 2 ) ;
        assertEquals( expected.getGreen(), ( got >> 8  ) & 0xFF, 2 ) ;
        assertEquals( expected.getBlue(),  got & 0xFF,           2 ) ;
    }

    /** On each paint's own spot the true-colour field is that paint's true colour, so its swatch disappears. */
    @Test
    public void trueColourFieldMatchesEachPaintOnItsSpot() throws Exception {
        List<PaletteColor> supply = PaletteConfigReader.loadDefault() ;
        List<WheelFill.Stop> stops = new java.util.ArrayList<>() ;
        for( PaletteColor p : supply ) stops.add( WheelFill.Stop.of( p ) ) ;
        BufferedImage img = WheelFill.render( geo, SIZE, SIZE, WheelFill.Mode.TRUE_COLOUR, stops, () -> false ) ;

        double worst = 0 ;
        String worstName = "" ;
        for( PaletteColor p : supply ) {
            Point2D.Double px = geo.toPixel( p.toWheelPoint() ) ;
            int got = img.getRGB( (int) px.x, (int) px.y ) ;
            RgbColor field = new RgbColor( ( got >> 16 ) & 0xFF, ( got >> 8 ) & 0xFF, got & 0xFF ) ;
            RgbColor paint = WheelColorModel.paletteAppearance( p.getR(), p.getTheta(), p.getLightness() ) ;
            double dE = 100 * com.sandy.colorstudio.core.mixing.OkLab.deltaE( field, paint ) ;
            if( dE > worst ) { worst = dE ; worstName = p.getName() ; }
        }
        // Within a pixel of the spot, so a little off where paints crowd together
        assertTrue( "worst ΔE " + worst + " at " + worstName, worst < 6 ) ;
    }

    @Test
    public void trueColourLightnessFollowsTheNearestColours() {
        List<WheelFill.Stop> stops = List.of( new WheelFill.Stop( 0.8, 0, 0.3 ), new WheelFill.Stop( 0.8, 180, 0.9 ) ) ;
        BufferedImage img = WheelFill.render( geo, SIZE, SIZE, WheelFill.Mode.TRUE_COLOUR, stops, () -> false ) ;
        double nearDark  = lightness( img, geo.toPixel( 0, 0.7 ) ) ;
        double nearLight = lightness( img, geo.toPixel( 180, 0.7 ) ) ;
        assertTrue( nearDark + " < " + nearLight, nearDark < 0.4 && nearLight > 0.8 ) ;

        BufferedImage none = WheelFill.render( geo, SIZE, SIZE, WheelFill.Mode.TRUE_COLOUR, List.of(), () -> false ) ;
        assertEquals( 0, none.getRGB( SIZE / 2, SIZE / 2 ) ) ;   // nothing to build from: transparent
    }

    private static double lightness( BufferedImage img, Point2D.Double p ) {
        int argb = img.getRGB( (int) p.x, (int) p.y ) ;
        return WheelColorModel.rgbToOklch( new RgbColor( ( argb >> 16 ) & 0xFF, ( argb >> 8 ) & 0xFF, argb & 0xFF ) )[0] ;
    }

    @Test
    public void cancelReturnsNull() {
        assertNull( WheelFill.render( geo, SIZE, SIZE, WheelFill.Mode.HUE_ANCHORS, List.of(), () -> true ) ) ;
    }

    private static double chroma( int argb ) {
        return WheelColorModel.rgbToOklch( new RgbColor( ( argb >> 16 ) & 0xFF, ( argb >> 8 ) & 0xFF, argb & 0xFF ) )[1] ;
    }
}
