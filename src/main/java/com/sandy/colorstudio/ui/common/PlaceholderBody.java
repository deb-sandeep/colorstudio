package com.sandy.colorstudio.ui.common;

import javax.swing.JLabel ;
import javax.swing.SwingConstants ;
import javax.swing.UIManager ;
import java.awt.Dimension ;

/** Greyed, centred text standing in for a panel body that a later milestone builds. */
public class PlaceholderBody extends JLabel {

    public PlaceholderBody( String text ) {
        super( text, SwingConstants.CENTER ) ;
        setMinimumSize( new Dimension( 60, 60 ) ) ;
    }

    @Override
    public void updateUI() {
        super.updateUI() ;
        setForeground( UIManager.getColor( "Label.disabledForeground" ) ) ;
    }
}
