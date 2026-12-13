package com.sandy.colorstudio.ui.common;

import java.io.File ;
import java.util.prefs.Preferences ;

/** Small helpers for the app's preferences and the values kept in them. */
public final class Prefs {

    private Prefs() {}

    /** The enum constant with this name; the fallback for null or a name that isn't one (e.g. from an older version). */
    public static <E extends Enum<E>> E parseEnum( Class<E> type, String name, E fallback ) {
        if( name == null ) return fallback ;
        try {
            return Enum.valueOf( type, name ) ;
        }
        catch( IllegalArgumentException e ) {
            return fallback ;
        }
    }

    /** The enum kept under the key; the fallback if there is none or it isn't one. */
    public static <E extends Enum<E>> E getEnum( Preferences prefs, String key, E fallback ) {
        return parseEnum( fallback.getDeclaringClass(), prefs.get( key, null ), fallback ) ;
    }

    /** The folder a file dialog last used, kept under the key; the home folder if there is none or it is gone. */
    public static File lastDir( Preferences prefs, String key ) {
        File home = new File( System.getProperty( "user.home" ) ) ;
        File dir  = new File( prefs.get( key, home.getPath() ) ) ;
        return dir.isDirectory() ? dir : home ;
    }

    /** Keeps the folder holding the file under the key, for the next file dialog. */
    public static void rememberDir( Preferences prefs, String key, File file ) {
        File dir = file.getAbsoluteFile().getParentFile() ;
        if( dir != null ) prefs.put( key, dir.getPath() ) ;
    }
}
