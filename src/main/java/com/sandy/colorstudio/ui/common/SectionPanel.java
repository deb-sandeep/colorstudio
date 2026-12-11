package com.sandy.colorstudio.ui.common;

import com.formdev.flatlaf.FlatClientProperties ;

import javax.swing.BorderFactory ;
import javax.swing.Box ;
import javax.swing.BoxLayout ;
import javax.swing.JComponent ;
import javax.swing.JLabel ;
import javax.swing.JPanel ;
import javax.swing.UIManager ;
import java.awt.BorderLayout ;
import java.awt.Color ;

/**
 * A bordered panel with a header row (bold title, then optional controls on
 * the right) and a body. Every region of the main window is one of these.
 */
public class SectionPanel extends JPanel {

    private final JPanel header = new JPanel() ;
    private final JLabel title    = new JLabel() ;
    private final JLabel subtitle = new JLabel() ;

    public SectionPanel( String titleText ) {
        super( new BorderLayout() ) ;

        title.setText( titleText ) ;
        title.putClientProperty( FlatClientProperties.STYLE_CLASS, "h4" ) ;

        header.setLayout( new BoxLayout( header, BoxLayout.X_AXIS ) ) ;
        header.setOpaque( false ) ;
        subtitle.putClientProperty( FlatClientProperties.STYLE_CLASS, "small" ) ;

        header.add( title ) ;
        header.add( Box.createHorizontalStrut( 10 ) ) ;
        header.add( subtitle ) ;
        header.add( Box.createHorizontalGlue() ) ;

        add( header, BorderLayout.NORTH ) ;
        applyBorders() ;
    }

    /** Puts the body in the centre, replacing any previous body. */
    public void setBody( JComponent body ) {
        BorderLayout bl = (BorderLayout) getLayout() ;
        JComponent old = (JComponent) bl.getLayoutComponent( BorderLayout.CENTER ) ;
        if( old != null ) remove( old ) ;
        add( body, BorderLayout.CENTER ) ;
        revalidate() ;
    }

    /** Small grey text right after the title. */
    public void setSubtitle( String text ) {
        subtitle.setText( text ) ;
    }

    /** Adds a control to the right-hand end of the header. */
    public void addHeaderControl( JComponent c ) {
        header.add( Box.createHorizontalStrut( 8 ) ) ;
        header.add( c ) ;
    }

    @Override
    public void updateUI() {
        super.updateUI() ;
        applyBorders() ;   // Border colours come from the theme
    }

    private void applyBorders() {
        if( header == null ) return ;   // updateUI() runs from the super constructor
        Color line = UIManager.getColor( "Component.borderColor" ) ;
        setBorder( BorderFactory.createLineBorder( line ) ) ;
        header.setBorder( BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder( 0, 0, 1, 0, line ),
                BorderFactory.createEmptyBorder( 6, 10, 6, 10 ) ) ) ;
    }
}
