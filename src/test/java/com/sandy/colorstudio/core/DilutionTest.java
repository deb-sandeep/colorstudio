package com.sandy.colorstudio.core;

import com.sandy.colorstudio.colorwheel.HueFamily ;
import com.sandy.colorstudio.colorwheel.RgbColor ;
import com.sandy.colorstudio.colorwheel.palette.PaletteColor ;
import com.sandy.colorstudio.core.mixing.Dilution ;
import com.sandy.colorstudio.core.mixing.ResolvedColor ;
import org.junit.Test ;

import static org.junit.Assert.* ;

public class DilutionTest {

    private final ResolvedColor sienna = ResolvedColor.of( new PaletteColor( "Burnt Sienna", 0.60, -155, 0.45 ) ) ;

    @Test
    public void ends() {
        assertSame( sienna, Dilution.dilute( sienna, 1 ) ) ;
        RgbColor water = Dilution.diluteRgb( sienna.rgb(), 0 ) ;
        assertEquals( "#FFFFFF", water.toHex().toUpperCase() ) ;   // all water: bare paper
    }

    @Test
    public void thinnerIsLighterAndKeepsItsHue() {
        double lastL = sienna.lightness() ;
        for( double s = 0.9; s >= 0.1; s -= 0.2 ) {
            ResolvedColor d = Dilution.dilute( sienna, s ) ;
            assertTrue( "L rises as water is added at " + s, d.lightness() > lastL ) ;
            // Thin washes of earth colours drift a little (sienna goes more orange), but stay in the family
            assertTrue( "hue kept at " + s + ": " + d.theta(), HueFamily.angularDistance( d.theta(), sienna.theta() ) < 20 ) ;
            lastL = d.lightness() ;
        }
    }

    @Test
    public void halfStrengthIsTheSquareRootOfReflectance() {
        // Beer–Lambert: half the pigment -> sqrt of the (linear) reflectance per channel
        RgbColor half = Dilution.diluteRgb( new RgbColor( 0, 0, 0 ), 0.5 ) ;
        // fully absorbing channels are floored at 0.001, so sqrt = 0.0316 linear ≈ sRGB 49
        assertEquals( 49, half.getRed(), 1 ) ;
    }
}
