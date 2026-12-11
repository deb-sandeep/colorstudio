package com.sandy.colorstudio.ui.image;

import com.sandy.colorstudio.ui.image.CropRatios.Ratio ;
import org.junit.After ;
import org.junit.Test ;

import java.util.List ;
import java.util.prefs.Preferences ;

import static org.junit.Assert.* ;

public class CropRatiosTest {

    private final Preferences prefs = Preferences.userRoot().node( "colorstudio-test/crop-" + System.nanoTime() ) ;

    @After
    public void cleanUp() throws Exception {
        prefs.removeNode() ;
    }

    @Test
    public void ratiosSurviveTheTripThroughPreferences() {
        assertEquals( CropRatios.DEFAULTS, CropRatios.load( prefs ) ) ;
        List<Ratio> mine = List.of( new Ratio( "Square", 1, 1 ), new Ratio( 11, 14 ), new Ratio( "Odd\tname", 3, 2 ) ) ;
        CropRatios.save( prefs, mine ) ;
        List<Ratio> back = CropRatios.load( prefs ) ;
        assertEquals( 3, back.size() ) ;
        assertEquals( mine.get( 0 ), back.get( 0 ) ) ;
        assertEquals( "11:14", back.get( 1 ).name() ) ;
        assertEquals( "Odd name", back.get( 2 ).name() ) ;   // tabs can't be stored
    }

    @Test
    public void damagedEntriesAreSkipped() {
        prefs.put( "cropRatios", "Good\t4\t3\nBad\tx\t3\nZero\t0\t3\nshort" ) ;
        assertEquals( List.of( new Ratio( "Good", 4, 3 ) ), CropRatios.load( prefs ) ) ;
    }
}
