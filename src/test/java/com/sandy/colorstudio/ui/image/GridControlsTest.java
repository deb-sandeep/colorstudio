package com.sandy.colorstudio.ui.image;

import org.junit.Test ;

import javax.swing.JSpinner ;
import javax.swing.SwingUtilities ;
import java.awt.Color ;
import java.awt.Component ;
import java.awt.Container ;
import java.util.ArrayList ;
import java.util.List ;

import static org.junit.Assert.* ;

public class GridControlsTest {

    private static void spinners( Component c, List<JSpinner> out ) {
        if( c instanceof JSpinner s ) out.add( s ) ;
        else if( c instanceof Container k ) for( Component x : k.getComponents() ) spinners( x, out ) ;
    }

    @Test
    public void eachChangeIsPassedOnAtOnce() throws Exception {
        List<GridOptions> got = new ArrayList<>() ;
        SwingUtilities.invokeAndWait( () -> {
            GridControls g = new GridControls( GridOptions.DEFAULT, got::add ) ;
            List<JSpinner> s = new ArrayList<>() ;
            spinners( g.component(), s ) ;
            assertEquals( 2, s.size() ) ;
            s.get( 0 ).setValue( 4 ) ;                                  // columns
            s.get( 1 ).setValue( 5 ) ;                                  // rows
            assertEquals( List.of( new GridOptions( 4, 3, Color.WHITE ), new GridOptions( 4, 5, Color.WHITE ) ), got ) ;

            g.change( new GridOptions( 4, 5, Color.RED ) ) ;            // the colour, as the chooser would
            assertEquals( Color.RED, g.options().color() ) ;
            assertEquals( 3, got.size() ) ;
            assertEquals( 4, s.get( 0 ).getValue() ) ;                  // the spinners show it, without echoing
        } ) ;
    }
}
