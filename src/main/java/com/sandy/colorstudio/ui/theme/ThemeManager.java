package com.sandy.colorstudio.ui.theme;

import com.formdev.flatlaf.FlatDarkLaf ;
import com.formdev.flatlaf.FlatLaf ;
import com.formdev.flatlaf.FlatLightLaf ;

import java.util.List ;
import java.util.concurrent.CopyOnWriteArrayList ;
import java.util.function.Consumer ;
import java.util.prefs.Preferences ;

/**
 * Switches between the light and dark FlatLaf themes and remembers the
 * choice across launches (java.util.prefs, never a document file).
 *
 * Call {@link #install()} once, on the event thread, before creating any
 * component.
 */
public final class ThemeManager {

    public enum Theme { LIGHT, DARK }

    private static final String PREF_KEY = "theme" ;

    /** Package holding FlatLightLaf.properties / FlatDarkLaf.properties with our custom keys. */
    private static final String DEFAULTS_PACKAGE = "com.sandy.colorstudio.ui.theme" ;

    private final Preferences             prefs     = Preferences.userNodeForPackage( ThemeManager.class ) ;
    private final List<Consumer<Theme>>   listeners = new CopyOnWriteArrayList<>() ;

    private Theme current ;

    /** Registers our theme keys and applies the saved theme (light if none). */
    public void install() {
        FlatLaf.registerCustomDefaultsSource( DEFAULTS_PACKAGE ) ;
        current = loadPreference() ;
        setupLaf( current ) ;
    }

    public Theme getTheme() {
        return current ;
    }

    /** Re-skins every open window, saves the choice and notifies listeners. */
    public void setTheme( Theme theme ) {
        if( theme == current ) return ;
        current = theme ;
        setupLaf( theme ) ;
        FlatLaf.updateUI() ;
        prefs.put( PREF_KEY, theme.name() ) ;
        for( Consumer<Theme> l : listeners ) l.accept( theme ) ;
    }

    public void addListener( Consumer<Theme> l ) {
        listeners.add( l ) ;
    }

    private Theme loadPreference() {
        try {
            return Theme.valueOf( prefs.get( PREF_KEY, Theme.LIGHT.name() ) ) ;
        }
        catch( IllegalArgumentException e ) {
            return Theme.LIGHT ;
        }
    }

    private static void setupLaf( Theme theme ) {
        if( theme == Theme.DARK ) FlatDarkLaf.setup() ;
        else                      FlatLightLaf.setup() ;
    }
}
