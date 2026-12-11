package com.sandy.colorstudio.colorwheel;

import org.junit.Test ;

import static org.junit.Assert.* ;

public class HueFamilyTest {

    @Test
    public void axesMapToThemselves() {
        for( HueFamily f : HueFamily.values() ) {
            assertEquals( f, HueFamily.of( f.getAxisAngle() ) ) ;
        }
    }

    @Test
    public void nearestAxisWins() {
        assertEquals( HueFamily.BLUE,   HueFamily.of( -12 ) ) ;    // Ultramarine
        assertEquals( HueFamily.ORANGE, HueFamily.of( -155 ) ) ;   // Burnt Sienna
        assertEquals( HueFamily.ORANGE, HueFamily.of( 175 ) ) ;
        assertEquals( HueFamily.ORANGE, HueFamily.of( -179 ) ) ;   // wraps through ±180
        assertEquals( HueFamily.YELLOW, HueFamily.of( 125 ) ) ;
        assertEquals( HueFamily.RED,    HueFamily.of( -112 ) ) ;
        assertEquals( HueFamily.VIOLET, HueFamily.of( -70 ) ) ;
        assertEquals( HueFamily.GREEN,  HueFamily.of( 80 ) ) ;
    }

    @Test
    public void angularDistanceWraps() {
        assertEquals( 20, HueFamily.angularDistance( 170, -170 ), 1e-9 ) ;
        assertEquals( 180, HueFamily.angularDistance( 0, 180 ), 1e-9 ) ;
    }
}
