package com.sandy.colorstudio.ui.image;

import org.junit.Test ;

import javax.swing.AbstractAction ;
import javax.swing.Action ;
import javax.swing.JComponent ;
import javax.swing.JSlider ;
import javax.swing.SwingUtilities ;
import java.awt.Component ;
import java.awt.Container ;
import java.awt.event.ActionEvent ;
import java.util.ArrayList ;
import java.util.List ;
import java.util.prefs.Preferences ;

import static org.junit.Assert.* ;

public class OperationsControlsTest {

    private static Action noop() {
        return new AbstractAction( "x" ) {
            @Override public void actionPerformed( ActionEvent e ) {}
        } ;
    }

    private static void sliders( Component c, List<JSlider> out ) {
        if( c instanceof JSlider s ) out.add( s ) ;
        if( c instanceof Container k ) for( Component x : k.getComponents() ) sliders( x, out ) ;
    }

    @Test
    public void slidersApplyTheirValueOnceItSettles() throws Exception {
        Preferences prefs = Preferences.userRoot().node( "colorstudio-test-opsbar" ) ;
        List<Integer> sigmas = new ArrayList<>(), blocks = new ArrayList<>() ;
        try {
            SwingUtilities.invokeAndWait( () -> {
                OperationsControls bar = new OperationsControls( prefs, noop(), noop(), noop(), sigmas::add, blocks::add ) ;
                JComponent c = bar.component() ;
                assertSame( c, bar.component() ) ;
                assertEquals( OperationsControls.DEFAULT_SIGMA, bar.sigma() ) ;
                assertEquals( OperationsControls.DEFAULT_BLOCK, bar.block() ) ;
                assertEquals( OperationsControls.Mode.BLUR, bar.mode() ) ;
                assertTrue( "one row fits a typical image panel", c.getPreferredSize().width < 560 ) ;

                List<JSlider> s = new ArrayList<>() ;
                sliders( c, s ) ;
                assertEquals( 2, s.size() ) ;
                s.get( 0 ).setValue( 7 ) ;                 // let go at 7: applied
                s.get( 0 ).setValue( 7 ) ;
                s.get( 1 ).setValueIsAdjusting( true ) ;
                s.get( 1 ).setValue( 12 ) ;                // still dragging: waits for a pause
                assertEquals( List.of( 7 ), sigmas ) ;
                assertTrue( blocks.isEmpty() ) ;
                s.get( 1 ).setValueIsAdjusting( false ) ;  // let go
                assertEquals( List.of( 12 ), blocks ) ;
                assertEquals( 12, bar.block() ) ;

                bar.setImageReady( false ) ;               // no image: nothing to apply to
                assertFalse( s.get( 0 ).isEnabled() ) ;
            } ) ;
        }
        finally {
            prefs.removeNode() ;
        }
    }
}
