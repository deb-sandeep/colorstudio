package com.sandy.colorstudio.ui.image;

import java.awt.BasicStroke ;
import java.awt.Color ;
import java.awt.Graphics2D ;
import java.awt.RenderingHints ;
import java.util.prefs.Preferences ;

/**
 * How the grid over the image looks: how many equal columns it splits the
 * width into and how many rows the height (3 columns means two vertical
 * lines; 1 means none), and the lines' colour. App preferences, the same
 * in every session; whether the grid is showing is part of the session.
 */
public record GridOptions( int columns, int rows, Color color ) {

    public static final int   MIN_CELLS = 1, MAX_CELLS = 30, DEFAULT_CELLS = 3 ;   // 3 × 3: thirds
    public static final Color DEFAULT_COLOR = Color.WHITE ;
    public static final GridOptions DEFAULT = new GridOptions( DEFAULT_CELLS, DEFAULT_CELLS, DEFAULT_COLOR ) ;

    private static final String PREF_COLUMNS = "gridColumns" ;
    private static final String PREF_ROWS    = "gridRows" ;
    private static final String PREF_COLOR   = "gridColor" ;

    public GridOptions {
        columns = clamp( columns ) ;
        rows    = clamp( rows ) ;
        if( color == null ) color = DEFAULT_COLOR ;
    }

    private static int clamp( int cells ) {
        return Math.max( MIN_CELLS, Math.min( MAX_CELLS, cells ) ) ;
    }

    /** The options last saved, or the defaults. */
    public static GridOptions load( Preferences prefs ) {
        return new GridOptions( prefs.getInt( PREF_COLUMNS, DEFAULT_CELLS ),
                                prefs.getInt( PREF_ROWS, DEFAULT_CELLS ),
                                new Color( prefs.getInt( PREF_COLOR, DEFAULT_COLOR.getRGB() ), true ) ) ;
    }

    public void save( Preferences prefs ) {
        prefs.putInt( PREF_COLUMNS, columns ) ;
        prefs.putInt( PREF_ROWS, rows ) ;
        prefs.putInt( PREF_COLOR, color.getRGB() ) ;
    }

    /**
     * Draws the grid's lines over a w × h area whose top-left corner is at
     * (0, 0), lineWidth wide (1 on screen; more when drawn into a large
     * exported image).
     */
    public void paint( Graphics2D g, int w, int h, float lineWidth ) {
        Graphics2D gg = (Graphics2D) g.create() ;
        try {
            gg.setRenderingHint( RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF ) ;
            gg.setStroke( new BasicStroke( lineWidth ) ) ;
            gg.setColor( color ) ;
            for( int i = 1; i < columns; i++ ) {
                int x = (int) Math.round( w * i / (double) columns ) ;
                gg.drawLine( x, 0, x, h - 1 ) ;
            }
            for( int i = 1; i < rows; i++ ) {
                int y = (int) Math.round( h * i / (double) rows ) ;
                gg.drawLine( 0, y, w - 1, y ) ;
            }
        }
        finally {
            gg.dispose() ;
        }
    }
}
