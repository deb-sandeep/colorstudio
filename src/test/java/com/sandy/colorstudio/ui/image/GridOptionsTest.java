package com.sandy.colorstudio.ui.image;

import org.junit.After ;
import org.junit.Test ;

import java.awt.Color ;
import java.util.prefs.Preferences ;

import static org.junit.Assert.* ;

public class GridOptionsTest {

    private final Preferences prefs = Preferences.userRoot().node( "colorstudio-test/grid-" + System.nanoTime() ) ;

    @After
    public void cleanUp() throws Exception {
        prefs.removeNode() ;
    }

    @Test
    public void optionsSurviveTheTripThroughPreferences() {
        assertEquals( GridOptions.DEFAULT, GridOptions.load( prefs ) ) ;
        GridOptions o = new GridOptions( 5, 3, new Color( 0x12, 0xAB, 0xEF ) ) ;
        o.save( prefs ) ;
        assertEquals( o, GridOptions.load( prefs ) ) ;
    }

    @Test
    public void cellCountsAreKeptInRange() {
        GridOptions o = new GridOptions( 0, 99, null ) ;
        assertEquals( GridOptions.MIN_CELLS, o.columns() ) ;
        assertEquals( GridOptions.MAX_CELLS, o.rows() ) ;
        assertEquals( GridOptions.DEFAULT_COLOR, o.color() ) ;
    }
}
