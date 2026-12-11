package com.sandy.colorstudio.ui;

import com.formdev.flatlaf.FlatClientProperties ;
import com.sandy.colorstudio.model.StudioModel ;
import com.sandy.colorstudio.model.event.ModelEvent ;

import javax.swing.BorderFactory ;
import javax.swing.JLabel ;
import javax.swing.JPanel ;
import javax.swing.UIManager ;
import java.awt.BorderLayout ;
import java.awt.FlowLayout ;

/**
 * Bottom strip: supply count · palette count (mixes) · custom-mix count on
 * the left, the selected colour on the right.
 */
public class StatusBar extends JPanel {

    private final JLabel supply   = small() ;
    private final JLabel palette  = small() ;
    private final JLabel mixes    = small() ;
    private final JLabel selected = small() ;
    private final JLabel message  = small() ;

    public StatusBar( StudioModel model ) {
        super( new BorderLayout() ) ;

        JPanel left = new JPanel( new FlowLayout( FlowLayout.LEFT, 14, 3 ) ) ;
        left.setOpaque( false ) ;
        left.add( supply ) ;
        left.add( palette ) ;
        left.add( mixes ) ;

        JPanel right = new JPanel( new FlowLayout( FlowLayout.RIGHT, 14, 3 ) ) ;
        right.setOpaque( false ) ;
        right.add( message ) ;
        right.add( selected ) ;

        add( left,  BorderLayout.WEST ) ;
        add( right, BorderLayout.EAST ) ;

        showSupply( model.getSupply().getAll().size() ) ;
        showPalette( model ) ;
        showSelected( model ) ;

        model.addListener( e -> {
            if( e instanceof ModelEvent.SupplyLoaded s ) showSupply( s.paintCount() ) ;
            if( e instanceof ModelEvent.SelectionChanged ) showSelected( model ) ;
            if( e instanceof ModelEvent.PaletteChanged ) showPalette( model ) ;
        } ) ;
    }

    @Override
    public void updateUI() {
        super.updateUI() ;
        setBorder( BorderFactory.createMatteBorder( 1, 0, 0, 0, UIManager.getColor( "Component.borderColor" ) ) ) ;
    }

    private void showPalette( StudioModel model ) {
        int n = model.getPalette().size() ;
        palette.setText( n + ( n == 1 ? " colour" : " colours" ) + " (" + model.getPalette().mixCount() + " mixes)" ) ;
        int defined = model.getPalette().mixes().size() ;
        mixes.setText( defined + ( defined == 1 ? " custom mix defined" : " custom mixes defined" ) ) ;
    }

    private void showSelected( StudioModel model ) {
        String id = model.getSelection() ;
        selected.setText( "Selected: " + model.describe( id ).map( c -> c.name() + ( c.isMix() ? " (mix)" : "" ) ).orElse( "—" ) ) ;
    }

    /** A passing note on the right (e.g. "Autosaved study at 14:32:05"); it stays until the next one. */
    public void showMessage( String text ) {
        message.setText( text == null ? "" : text ) ;
    }

    private void showSupply( int count ) {
        supply.setText( count + " supply paints" ) ;
    }

    private static JLabel small() {
        JLabel l = new JLabel() ;
        l.putClientProperty( FlatClientProperties.STYLE_CLASS, "small" ) ;
        return l ;
    }
}
