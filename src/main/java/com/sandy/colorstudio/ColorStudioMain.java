package com.sandy.colorstudio;

import com.sandy.colorstudio.colorwheel.palette.PaletteManager ;
import com.sandy.colorstudio.model.StudioModel ;
import com.sandy.colorstudio.ui.StudioFrame ;
import com.sandy.colorstudio.ui.theme.ThemeManager ;

import javax.swing.JOptionPane ;
import javax.swing.SwingUtilities ;
import java.awt.Desktop ;

/**
 * Entry point for Color Studio. Applies the saved theme, loads the supply
 * paints and opens the main window, all on the Swing event thread.
 */
public class ColorStudioMain {

    public static void main( String[] args ) {
        System.setProperty( "apple.awt.application.name", StudioFrame.APP_NAME ) ;
        SwingUtilities.invokeLater( ColorStudioMain::start ) ;
    }

    private static void start() {
        ThemeManager themes = new ThemeManager() ;
        themes.install() ;

        StudioModel model = new StudioModel() ;
        try {
            model.setSupply( PaletteManager.fromDefaultConfig() ) ;
        }
        catch( Exception e ) {
            JOptionPane.showMessageDialog( null,
                    "Could not load the supply paints:\n" + e.getMessage(),
                    StudioFrame.APP_NAME, JOptionPane.ERROR_MESSAGE ) ;
        }

        StudioFrame frame = new StudioFrame( model, themes ) ;

        // Route Cmd-Q / the app menu's Quit through our own exit path (unsaved-changes prompt from M3)
        if( Desktop.isDesktopSupported() &&
            Desktop.getDesktop().isSupported( Desktop.Action.APP_QUIT_HANDLER ) ) {
            Desktop.getDesktop().setQuitHandler( ( e, response ) -> {
                response.cancelQuit() ;
                frame.requestExit() ;
            } ) ;
        }

        frame.showWindow() ;
        SwingUtilities.invokeLater( frame::reopenLastSession ) ;   // the session that was open last, if any
    }
}
