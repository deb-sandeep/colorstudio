package com.sandy.colorstudio.colorwheel;

import com.sandy.colorstudio.colorwheel.palette.PaletteColor ;
import com.sandy.colorstudio.colorwheel.palette.PaletteConfigReader ;
import org.junit.Test ;

import java.util.ArrayList ;
import java.util.List ;

import static org.junit.Assert.* ;

public class LightnessFieldTest {

    @Test
    public void exactAtEachColourAndLinearBetween() {
        LightnessField f = new LightnessField( List.of(
                new double[]{ 0.8,    0, 0.2 },
                new double[]{ 0.8,  120, 0.5 },
                new double[]{ 0.8, -120, 0.8 } ) ) ;
        assertEquals( 1, f.triangleCount() ) ;
        assertEquals( 0.2, f.at( 0.8,    0 ), 1e-9 ) ;
        assertEquals( 0.5, f.at( 0.8,  120 ), 1e-9 ) ;
        assertEquals( 0.8, f.at( 0.8, -120 ), 1e-9 ) ;
        assertEquals( 0.5, f.at( 0, 0 ), 1e-9 ) ;   // the centroid: the mean
        // Halfway along an edge: halfway in lightness
        double a = Math.toRadians( 120 ) ;
        double mx = ( 0.8 + 0.8 * Math.cos( a ) ) / 2, my = 0.8 * Math.sin( a ) / 2 ;
        assertEquals( 0.35, f.atXY( mx, my ), 1e-9 ) ;
    }

    @Test
    public void outsideTakesTheNearestEdge() {
        LightnessField f = new LightnessField( List.of(
                new double[]{ 0.5,    0, 0.2 },
                new double[]{ 0.5,  120, 0.5 },
                new double[]{ 0.5, -120, 0.8 } ) ) ;
        assertEquals( 0.2, f.at( 1, 0 ), 1e-9 ) ;   // straight out past a corner
    }

    @Test
    public void fewColours() {
        assertTrue( Double.isNaN( new LightnessField( List.of() ).at( 0.5, 0 ) ) ) ;
        assertEquals( 0.4, new LightnessField( List.<double[]>of( new double[]{ 0.3, 10, 0.4 } ) ).at( 0.9, -100 ), 1e-9 ) ;
        LightnessField two = new LightnessField( List.of( new double[]{ 0.5, 90, 0.2 }, new double[]{ 0.5, -90, 0.6 } ) ) ;
        assertEquals( 0, two.triangleCount() ) ;
        assertEquals( 0.4, two.at( 0, 0 ), 1e-9 ) ;
        // Two colours on one spot are merged
        LightnessField same = new LightnessField( List.of( new double[]{ 0.5, 30, 0.2 }, new double[]{ 0.5, 30, 0.6 } ) ) ;
        assertEquals( 0.4, same.at( 0.9, 0 ), 1e-9 ) ;
    }

    /** No halos: between neighbouring paints the field stays within their range of lightness. */
    @Test
    public void noSpotsAroundTheSupplyPaints() throws Exception {
        List<double[]> stops = new ArrayList<>() ;
        for( PaletteColor p : PaletteConfigReader.loadDefault() ) stops.add( new double[]{ p.getR(), p.getTheta(), p.getLightness() } ) ;
        LightnessField f = new LightnessField( stops ) ;
        assertTrue( f.triangleCount() > stops.size() ) ;
        for( double[] s : stops ) assertEquals( s[2], f.at( s[0], s[1] ), 1e-9 ) ;

        double lo = Double.MAX_VALUE, hi = -Double.MAX_VALUE ;
        for( double[] s : stops ) { lo = Math.min( lo, s[2] ) ; hi = Math.max( hi, s[2] ) ; }
        for( double r = 0; r <= 1; r += 0.05 ) {
            for( double t = -180; t < 180; t += 7 ) {
                double L = f.at( r, t ) ;
                assertTrue( L >= lo - 1e-9 && L <= hi + 1e-9 ) ;   // never darker or lighter than any paint
            }
        }
    }
}
