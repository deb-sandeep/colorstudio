package com.sandy.colorstudio.ui.image;

import com.formdev.flatlaf.FlatClientProperties ;
import com.sandy.colorstudio.ui.common.SwatchIcon ;

import javax.swing.JButton ;
import javax.swing.JColorChooser ;
import javax.swing.JComponent ;
import javax.swing.JSpinner ;
import javax.swing.SpinnerNumberModel ;
import java.awt.Color ;
import java.awt.Dimension ;
import java.util.Locale ;
import java.util.function.Consumer ;

/**
 * The Grid section of the tool control panel, shown while the grid is on:
 * how many columns and rows it has, and its line colour. Each change shows
 * on the image straight away and is kept (the options are app preferences,
 * see {@link GridOptions}).
 */
public class GridControls {

    private final Consumer<GridOptions> onChange ;
    private GridOptions options ;
    private JComponent  body ;
    private JSpinner    columns, rows ;
    private JButton     colorButton ;
    private boolean     updating ;

    /** @param onChange called with the new options after each change */
    public GridControls( GridOptions current, Consumer<GridOptions> onChange ) {
        this.options  = current ;
        this.onChange = onChange ;
    }

    public GridOptions options() {
        return options ;
    }

    public JComponent component() {
        if( body == null ) build() ;
        return body ;
    }

    private void build() {
        columns = spinner( options.columns(), "Equal parts across the width (1: no lines)" ) ;
        rows    = spinner( options.rows(),    "Equal parts down the height (1: no lines)" ) ;
        colorButton = new JButton() ;
        colorButton.setName( "Line colour" ) ;
        colorButton.putClientProperty( FlatClientProperties.STYLE_CLASS, "small" ) ;
        colorButton.setFocusable( false ) ;
        colorButton.setToolTipText( "Choose the colour of the grid lines" ) ;
        colorButton.addActionListener( e -> {
            Color c = JColorChooser.showDialog( colorButton, "Grid line colour", options.color() ) ;
            if( c != null ) change( new GridOptions( options.columns(), options.rows(), c ) ) ;
        } ) ;
        showOptions() ;
        body = ToolControlPanel.rows(
                ToolControlPanel.spread( ToolControlPanel.small( "Columns" ), columns ),
                ToolControlPanel.gap( 4 ),
                ToolControlPanel.spread( ToolControlPanel.small( "Rows" ), rows ),
                ToolControlPanel.gap( 6 ),
                ToolControlPanel.spread( ToolControlPanel.small( "Line colour" ), colorButton ) ) ;
    }

    private JSpinner spinner( int value, String tip ) {
        JSpinner s = new JSpinner( new SpinnerNumberModel( value, GridOptions.MIN_CELLS, GridOptions.MAX_CELLS, 1 ) ) ;
        s.setToolTipText( tip ) ;
        s.setPreferredSize( new Dimension( 64, s.getPreferredSize().height ) ) ;
        s.addChangeListener( e -> {
            if( !updating ) change( new GridOptions( (Integer) columns.getValue(), (Integer) rows.getValue(), options.color() ) ) ;
        } ) ;
        return s ;
    }

    /** Takes new options (from the controls, or a test) and passes them on. */
    void change( GridOptions o ) {
        if( o.equals( options ) ) return ;
        options = o ;
        if( body != null ) showOptions() ;
        onChange.accept( o ) ;
    }

    private void showOptions() {
        updating = true ;
        try {
            columns.setValue( options.columns() ) ;
            rows.setValue( options.rows() ) ;
            colorButton.setIcon( SwatchIcon.of( 14, options.color(), true ) ) ;
            colorButton.setText( String.format( Locale.ROOT, "#%06X", options.color().getRGB() & 0xFFFFFF ) ) ;
        }
        finally {
            updating = false ;
        }
    }
}
