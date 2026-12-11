package com.sandy.colorstudio.ui;

import org.junit.Test ;

import java.util.EnumSet ;
import java.util.List ;

import static com.sandy.colorstudio.ui.StudioPanel.* ;
import static org.junit.Assert.* ;

public class PanelVisibilityTest {

    @Test
    public void everythingShowsByDefault() {
        assertEquals( EnumSet.allOf( StudioPanel.class ), PanelVisibility.ALL.visible() ) ;
        assertTrue( PanelVisibility.ALL.hidden().isEmpty() ) ;
    }

    @Test
    public void togglingHidesAndShows() {
        PanelVisibility v = PanelVisibility.ALL.toggled( INSPECTOR ) ;
        assertFalse( v.isVisible( INSPECTOR ) ) ;
        assertEquals( EnumSet.of( INSPECTOR ), v.hidden() ) ;
        assertEquals( PanelVisibility.ALL, v.toggled( INSPECTOR ) ) ;
    }

    @Test
    public void theLastVisiblePanelCannotBeHidden() {
        PanelVisibility v = new PanelVisibility( EnumSet.of( MIXING ), false ) ;
        assertFalse( v.canToggle( MIXING ) ) ;
        assertSame( v, v.toggled( MIXING ) ) ;
        assertTrue( v.canToggle( PALETTE ) ) ;
        assertEquals( "an empty choice means all", PanelVisibility.ALL, new PanelVisibility( EnumSet.noneOf( StudioPanel.class ), false ) ) ;
    }

    @Test
    public void maximizeShowsOnlyTheImageAndRestoreBringsBackTheChoice() {
        PanelVisibility chosen = PanelVisibility.ALL.toggled( PALETTE ) ;
        PanelVisibility max    = chosen.maximizedImage() ;
        assertEquals( EnumSet.of( IMAGE ), max.visible() ) ;
        assertFalse( max.canToggle( IMAGE ) ) ;
        assertEquals( chosen, max.restored() ) ;
    }

    @Test
    public void maximizeShowsAHiddenImageAndRestoreKeepsIt() {
        PanelVisibility noImage = PanelVisibility.ALL.toggled( IMAGE ) ;
        PanelVisibility max     = noImage.maximizedImage() ;
        assertTrue( max.isVisible( IMAGE ) ) ;
        assertTrue( max.restored().isVisible( IMAGE ) ) ;
    }

    @Test
    public void showingAPanelWhileMaximizedRestoresTheOthersToo() {
        PanelVisibility v = PanelVisibility.ALL.toggled( INSPECTOR ).maximizedImage().toggled( INSPECTOR ) ;
        assertFalse( v.maximized() ) ;
        assertEquals( PanelVisibility.ALL, v ) ;
    }

    @Test
    public void readsSavedNamesIgnoringUnknownOnes() {
        PanelVisibility v = PanelVisibility.hiding( List.of( "PALETTE", "TOOLBOX" ), true ) ;
        assertEquals( EnumSet.of( PALETTE ), v.hidden() ) ;
        assertTrue( v.maximized() ) ;
        assertEquals( PanelVisibility.ALL, PanelVisibility.hiding( null, false ) ) ;
    }
}
