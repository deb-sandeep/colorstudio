package com.sandy.colorstudio.ui;

/** The main window's panels, each of which can be shown or hidden from the View menu. */
public enum StudioPanel {

    COLOUR_SPACE( "Colour space" ),
    INSPECTOR   ( "Inspector" ),
    IMAGE       ( "Image" ),
    MIXING      ( "Mixing" ),
    PALETTE     ( "Custom palette" ) ;

    private final String title ;

    StudioPanel( String title ) {
        this.title = title ;
    }

    public String title() {
        return title ;
    }
}
