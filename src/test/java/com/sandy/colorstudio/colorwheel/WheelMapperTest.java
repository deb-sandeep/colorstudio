package com.sandy.colorstudio.colorwheel;

import com.sandy.colorstudio.colorwheel.palette.PaletteColor ;
import com.sandy.colorstudio.colorwheel.palette.PaletteConfigReader ;
import org.junit.Test ;

import java.util.List ;

import static org.junit.Assert.* ;

public class WheelMapperTest {

    @Test
    public void hueMappingInvertsExactly() {
        for( double theta = -179.5; theta <= 180; theta += 0.5 ) {
            double h = WheelColorModel.rybThetaToOklchHue( theta ) ;
            assertEquals( "theta " + theta, theta, WheelColorModel.oklchHueToRybTheta( h ), 1e-9 ) ;
        }
    }

    /**
     * Every supply paint, rendered to 8-bit RGB and mapped back, lands where
     * it was placed. Tolerances cover 8-bit rounding. Rounding moves the hue
     * of a low-chroma colour more (dark earths like Burnt Umber, chroma ~0.02,
     * come back ~5° off), so theta is held tight only where chroma is high
     * enough for the hue to be well defined.
     */
    @Test
    public void supplyPaintsRoundTrip() throws Exception {
        List<PaletteColor> supply = PaletteConfigReader.loadDefault() ;
        assertFalse( supply.isEmpty() ) ;

        for( PaletteColor c : supply ) {
            WheelMapper.Placement p = WheelMapper.fromRgb( c.getRgb() ) ;
            String what = c.getName() + " -> " + p ;

            assertEquals( what, c.getLightness(), p.lightness(), 0.005 ) ;
            assertEquals( what, c.getR(),         p.r(),         0.03  ) ;
            double chroma   = WheelColorModel.rgbToOklch( c.getRgb() )[1] ;
            double thetaTol = chroma >= 0.04 ? 1.5 : 6.0 ;
            assertEquals( what, 0, HueFamily.angularDistance( c.getTheta(), p.theta() ), thetaTol ) ;
            // Rendering the recovered placement gives (almost) the same colour back
            RgbColor back = WheelMapper.toRgb( p ) ;
            assertTrue( what, Math.abs( back.getRed()   - c.getRgb().getRed()   ) <= 1 ) ;
            assertTrue( what, Math.abs( back.getGreen() - c.getRgb().getGreen() ) <= 1 ) ;
            assertTrue( what, Math.abs( back.getBlue()  - c.getRgb().getBlue()  ) <= 1 ) ;
        }
    }

    @Test
    public void neutralsSitAtTheCentre() {
        for( String hex : new String[]{ "#000000", "#808080", "#FFFFFF" } ) {
            assertEquals( hex, 0, WheelMapper.fromHex( hex ).r(), 0.01 ) ;
        }
    }

    @Test
    public void hexParsing() {
        RgbColor c = WheelMapper.parseHex( "#A86A4E" ) ;
        assertEquals( "#A86A4E", c.toHex() ) ;
        assertEquals( "#A86A4E", WheelMapper.parseHex( "a86a4e" ).toHex() ) ;
    }

    @Test( expected = IllegalArgumentException.class )
    public void badHexRejected() {
        WheelMapper.parseHex( "#12345" ) ;
    }
}
