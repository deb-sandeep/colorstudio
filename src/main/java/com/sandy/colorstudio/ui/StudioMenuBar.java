package com.sandy.colorstudio.ui;

import com.sandy.colorstudio.ui.StudioActions.Id ;

import javax.swing.Action ;
import javax.swing.ButtonGroup ;
import javax.swing.JCheckBoxMenuItem ;
import javax.swing.JMenu ;
import javax.swing.JMenuBar ;
import javax.swing.JMenuItem ;
import javax.swing.JRadioButtonMenuItem ;

/**
 * File, Edit, View, Palette, Mix, Image, Window, Help. Every item is built
 * from a shared action in {@link StudioActions}; menus that a later
 * milestone fills show a disabled placeholder item.
 */
public class StudioMenuBar extends JMenuBar {

    public StudioMenuBar( StudioActions actions, JMenu imageMenu, JMenu autosaveMenu, JMenu physicalMenu,
                          Action... exports ) {

        JMenu file = new JMenu( "File" ) ;
        file.add( actions.get( Id.NEW_SESSION ) ) ;
        file.add( actions.get( Id.OPEN_SESSION ) ) ;
        file.add( actions.get( Id.SAVE_SESSION ) ) ;
        file.add( actions.get( Id.SAVE_SESSION_AS ) ) ;
        file.add( autosaveMenu ) ;
        file.addSeparator() ;
        for( Action a : exports ) file.add( a ) ;
        file.addSeparator() ;
        file.add( actions.get( Id.EXIT ) ) ;
        add( file ) ;

        JMenu edit = new JMenu( "Edit" ) ;
        edit.add( actions.get( Id.UNDO ) ) ;
        edit.add( actions.get( Id.REDO ) ) ;
        add( edit ) ;

        JMenu view  = new JMenu( "View" ) ;
        JMenu theme = new JMenu( "Theme" ) ;
        ButtonGroup themeGroup = new ButtonGroup() ;
        for( Id id : new Id[]{ Id.THEME_LIGHT, Id.THEME_DARK } ) {
            JRadioButtonMenuItem item = new JRadioButtonMenuItem( actions.get( id ) ) ;
            themeGroup.add( item ) ;
            theme.add( item ) ;
        }
        view.add( theme ) ;
        view.addSeparator() ;
        for( StudioPanel p : StudioPanel.values() ) {
            view.add( new JCheckBoxMenuItem( actions.get( StudioActions.panelId( p ) ) ) ) ;
        }
        view.add( actions.get( Id.SHOW_ALL_PANELS ) ) ;
        view.addSeparator() ;
        view.add( actions.get( Id.MAXIMIZE_IMAGE ) ) ;
        add( view ) ;

        JMenu palette = new JMenu( "Palette" ) ;
        palette.add( actions.get( Id.NEW_PALETTE ) ) ;
        palette.add( actions.get( Id.OPEN_PALETTE ) ) ;
        palette.add( actions.get( Id.SAVE_PALETTE ) ) ;
        palette.add( actions.get( Id.SAVE_PALETTE_AS ) ) ;
        palette.add( actions.get( Id.CLOSE_PALETTE ) ) ;
        palette.addSeparator() ;
        palette.add( actions.get( Id.ADD_TO_PALETTE ) ) ;
        palette.add( actions.get( Id.REMOVE_FROM_PALETTE ) ) ;
        palette.addSeparator() ;
        palette.add( actions.get( Id.CLEAR_PALETTE ) ) ;
        palette.addSeparator() ;
        palette.add( physicalMenu ) ;
        add( palette ) ;
        JMenu mix = new JMenu( "Mix" ) ;
        mix.add( actions.get( Id.ADD_TO_MIX ) ) ;
        mix.add( actions.get( Id.LOAD_MIX ) ) ;
        mix.addSeparator() ;
        mix.add( actions.get( Id.UPDATE_MIX ) ) ;
        mix.add( actions.get( Id.ADD_MIX_TO_PALETTE ) ) ;
        mix.add( actions.get( Id.CLEAR_MIX ) ) ;
        mix.addSeparator() ;
        mix.add( actions.get( Id.FIND_MIX ) ) ;
        mix.add( actions.get( Id.CLEAR_TARGET ) ) ;
        add( mix ) ;
        add( imageMenu ) ;
        add( placeholderMenu( "Window",  "M10" ) ) ;

        JMenu help = new JMenu( "Help" ) ;
        help.add( actions.get( Id.ABOUT ) ) ;
        add( help ) ;
    }

    private static JMenu placeholderMenu( String name, String milestone ) {
        JMenu menu = new JMenu( name ) ;
        JMenuItem none = new JMenuItem( "Coming in " + milestone ) ;
        none.setEnabled( false ) ;
        menu.add( none ) ;
        return menu ;
    }
}
