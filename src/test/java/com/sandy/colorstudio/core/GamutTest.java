package com.sandy.colorstudio.core;

import com.sandy.colorstudio.colorwheel.WheelPoint ;
import com.sandy.colorstudio.core.gamut.Gamut ;
import org.junit.Test ;

import java.util.List ;

import static org.junit.Assert.* ;

public class GamutTest {

    private static WheelPoint w( double theta, double r ) { return new WheelPoint( theta, r ) ; }

    /** Blue, red and yellow primaries at full saturation: a triangle round the centre. */
    private final Gamut primaries = Gamut.of( List.of( w( 0, 1 ), w( -120, 1 ), w( 120, 1 ) ) ) ;

    @Test
    public void triangleContainsCentreAndMixesBetweenCorners() {
        assertEquals( 3, primaries.cornerCount() ) ;
        assertTrue ( primaries.contains( w( 0, 0 ) ) ) ;          // neutral grey
        assertTrue ( primaries.contains( w( 0, 1 ) ) ) ;          // a corner
        assertTrue ( primaries.contains( w( 60, 0.5 ) ) ) ;       // midpoint of blue–yellow edge (green, r = 0.5)
        assertFalse( primaries.contains( w( 60, 0.6 ) ) ) ;       // just beyond that edge
        assertFalse( primaries.contains( w( 180, 0.9 ) ) ) ;      // saturated orange: out of reach
    }

    @Test
    public void outlineRoundTripsTheCorners() {
        for( WheelPoint c : primaries.outline() ) {
            assertEquals( 1.0, c.getRadius(), 1e-9 ) ;
        }
    }

    @Test
    public void pointAndSegment() {
        assertTrue( Gamut.EMPTY.isEmpty() ) ;
        assertFalse( Gamut.EMPTY.contains( w( 0, 0 ) ) ) ;

        Gamut one = Gamut.of( List.of( w( 30, 0.5 ) ) ) ;
        assertTrue ( one.contains( w( 30, 0.5 ) ) ) ;
        assertFalse( one.contains( w( 30, 0.4 ) ) ) ;

        // Blue + yellow: only the straight line between them (through the greens)
        Gamut two = Gamut.of( List.of( w( 0, 1 ), w( 120, 1 ) ) ) ;
        assertEquals( 2, two.cornerCount() ) ;
        assertTrue ( two.contains( w( 60, 0.5 ) ) ) ;
        assertFalse( two.contains( w( 60, 0.4 ) ) ) ;
    }
}
