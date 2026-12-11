package com.sandy.colorstudio.model;

import com.sandy.colorstudio.model.ViewSettings.FillMode ;
import org.junit.Test ;

import static org.junit.Assert.* ;

public class ViewSettingsTest {

    @Test
    public void defaultShowsGamutWithGamutFill() {
        assertTrue( ViewSettings.DEFAULT.showGamut() ) ;
        assertEquals( FillMode.GAMUT, ViewSettings.DEFAULT.fillMode() ) ;
    }

    @Test
    public void showingTheGamutSelectsGamutFill() {
        ViewSettings v = ViewSettings.DEFAULT.withShowGamut( false ).withFillMode( FillMode.HUE_ANCHORS ) ;
        assertEquals( FillMode.GAMUT, v.withShowGamut( true ).fillMode() ) ;
    }

    @Test
    public void hidingTheGamutClearsOnlyGamutFill() {
        ViewSettings v = ViewSettings.DEFAULT.withShowGamut( false ) ;
        assertFalse( v.showGamut() ) ;
        assertEquals( FillMode.OFF, v.fillMode() ) ;

        ViewSettings anchors = ViewSettings.DEFAULT.withFillMode( FillMode.HUE_ANCHORS ).withShowGamut( false ) ;
        assertEquals( FillMode.HUE_ANCHORS, anchors.fillMode() ) ;   // a different fill is left alone
    }

    @Test
    public void choosingGamutFillShowsTheGamut() {
        ViewSettings v = ViewSettings.DEFAULT.withShowGamut( false ).withFillMode( FillMode.GAMUT ) ;
        assertTrue( v.showGamut() ) ;

        // Another fill with the gamut showing keeps the outline
        ViewSettings other = ViewSettings.DEFAULT.withFillMode( FillMode.LIGHTNESS_SLICE ) ;
        assertTrue( other.showGamut() ) ;
        assertEquals( FillMode.LIGHTNESS_SLICE, other.fillMode() ) ;
    }
}
