package com.sandy.colorstudio.ui.image;

import org.junit.Test ;

import javax.swing.JLabel ;
import javax.swing.SwingUtilities ;
import java.util.List ;
import java.util.prefs.Preferences ;

import static org.junit.Assert.* ;

public class ToolControlPanelTest {

    @Test
    public void sectionsShowInOrderFoldAndRememberIt() throws Exception {
        Preferences prefs = Preferences.userRoot().node( "colorstudio-test-toolpanel" ) ;
        try {
            SwingUtilities.invokeAndWait( () -> {
                ToolControlPanel panel = new ToolControlPanel( prefs ) ;
                assertFalse( "nothing to show: hidden", panel.component().isVisible() ) ;

                JLabel crop = new JLabel( "crop" ), study = new JLabel( "study" ) ;
                panel.show( List.of( new ToolControlPanel.Section( "crop", "Crop", null, crop ),
                                     new ToolControlPanel.Section( "study", "Value study", null, study ) ) ) ;
                assertTrue( panel.component().isVisible() ) ;
                assertEquals( List.of( "crop", "study" ), panel.shownKeys() ) ;
                assertTrue( crop.getParent().isVisible() ) ;

                panel.setFolded( "crop", true ) ;
                assertFalse( "a folded section hides its body", crop.getParent().isVisible() ) ;
                assertTrue( study.getParent().isVisible() ) ;
                assertTrue( "remembered", new ToolControlPanel( prefs ).isFolded( "crop" ) ) ;

                // Closing hides a section while it stays wanted; once it goes and comes back, it shows again
                List<ToolControlPanel.Section> both = List.of( new ToolControlPanel.Section( "crop", "Crop", null, crop ),
                                                               new ToolControlPanel.Section( "study", "Value study", null, study ) ) ;
                panel.close( "study" ) ;
                assertEquals( List.of( "crop" ), panel.shownKeys() ) ;
                panel.show( both ) ;
                assertEquals( List.of( "crop" ), panel.shownKeys() ) ;
                panel.show( both.subList( 0, 1 ) ) ;                  // the study turned off…
                panel.show( both ) ;                                  // …and on again
                assertEquals( List.of( "crop", "study" ), panel.shownKeys() ) ;
                panel.close( "crop" ) ;
                panel.close( "study" ) ;
                assertFalse( "everything closed: hidden", panel.component().isVisible() ) ;

                panel.show( List.of() ) ;
                assertFalse( panel.component().isVisible() ) ;
                assertTrue( panel.shownKeys().isEmpty() ) ;
            } ) ;
        }
        finally {
            prefs.removeNode() ;
        }
    }
}
