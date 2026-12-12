package com.sandy.colorstudio.ui;

import com.sandy.colorstudio.ui.common.Icons ;
import com.sandy.colorstudio.ui.common.Icons.Glyph ;
import com.sandy.colorstudio.core.palette.ColorRef ;
import com.sandy.colorstudio.model.StudioModel ;
import com.sandy.colorstudio.ui.mixing.MixSearchRunner ;
import com.sandy.colorstudio.model.event.ModelEvent ;
import com.sandy.colorstudio.ui.theme.ThemeManager ;
import com.sandy.colorstudio.ui.theme.ThemeManager.Theme ;

import javax.swing.AbstractAction ;
import javax.swing.Action ;
import javax.swing.KeyStroke ;
import java.awt.Toolkit ;
import java.awt.event.ActionEvent ;
import java.awt.event.InputEvent ;
import java.awt.event.KeyEvent ;
import java.util.EnumMap ;
import java.util.Map ;

/**
 * Every user command as one shared Action, so the menu item and the
 * toolbar button for a command are always in step (enabled, name,
 * selected). Menus and toolbars look actions up here by {@link Id}.
 *
 * Commands that a later milestone implements are created disabled, with
 * a tooltip saying which milestone.
 */
public final class StudioActions {

    public enum Id {
        NEW_PALETTE, OPEN_PALETTE, SAVE_PALETTE, SAVE_PALETTE_AS, CLOSE_PALETTE,
        NEW_SESSION, OPEN_SESSION, SAVE_SESSION, SAVE_SESSION_AS,
        ADD_TO_PALETTE, REMOVE_FROM_PALETTE, CLEAR_PALETTE,
        ADD_TO_MIX, ADD_MIX_TO_PALETTE, UPDATE_MIX, LOAD_MIX, CLEAR_MIX,
        FIND_MIX, CLEAR_TARGET,
        UNDO, REDO,
        THEME_LIGHT, THEME_DARK,
        PANEL_COLOUR_SPACE, PANEL_INSPECTOR, PANEL_IMAGE, PANEL_MIXING, PANEL_PALETTE,
        SHOW_ALL_PANELS, MAXIMIZE_IMAGE,
        EXIT, ABOUT
    }

    /** Callbacks the actions need from the main window. */
    public interface Host {
        void newPalette() ;
        void openPalette() ;
        void savePalette() ;
        void savePaletteAs() ;
        void closePalette() ;
        void newSession() ;
        void openSession() ;
        void saveSession() ;
        void saveSessionAs() ;
        void requestExit() ;
        void showAbout() ;
        void togglePanel( StudioPanel p ) ;
        void showAllPanels() ;
        void toggleImageMaximized() ;
    }

    private static final int MENU = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx() ;
    private static final int SHIFT = InputEvent.SHIFT_DOWN_MASK ;

    private final Map<Id, Action> actions = new EnumMap<>( Id.class ) ;

    public StudioActions( StudioModel model, ThemeManager themes, Host host, MixSearchRunner search ) {

        define( Id.NEW_PALETTE,     "New palette",       key( KeyEvent.VK_N, MENU ), host::newPalette ) ;
        define( Id.OPEN_PALETTE,    "Open palette…",     key( KeyEvent.VK_O, MENU ), host::openPalette ) ;
        define( Id.SAVE_PALETTE,    "Save palette",      key( KeyEvent.VK_S, MENU ), host::savePalette ) ;
        define( Id.SAVE_PALETTE_AS, "Save palette as…",  null,                       host::savePaletteAs ) ;
        define( Id.CLOSE_PALETTE,   "Close palette",     key( KeyEvent.VK_W, MENU ), host::closePalette )
                .putValue( Action.SHORT_DESCRIPTION, "Close the active palette's tab (asks about unsaved changes)" ) ;
        actions.get( Id.NEW_PALETTE ) .putValue( Action.SHORT_DESCRIPTION, "Open a new, empty palette in its own tab" ) ;
        actions.get( Id.OPEN_PALETTE ).putValue( Action.SHORT_DESCRIPTION, "Open palette files, each in its own tab" ) ;
        define( Id.NEW_SESSION,     "New session",       key( KeyEvent.VK_N, MENU | SHIFT ), host::newSession )
                .putValue( Action.SHORT_DESCRIPTION, "Start an untitled session with an empty palette (asks about unsaved changes)" ) ;
        define( Id.OPEN_SESSION,    "Open session…",     key( KeyEvent.VK_O, MENU | SHIFT ), host::openSession ) ;
        define( Id.SAVE_SESSION,    "Save session",      key( KeyEvent.VK_S, MENU | SHIFT ), host::saveSession ) ;
        define( Id.SAVE_SESSION_AS, "Save session as…",  null,                               host::saveSessionAs ) ;

        Action add    = define( Id.ADD_TO_PALETTE,      "Add selected to palette",      key( KeyEvent.VK_A, MENU | SHIFT ),
                                () -> addSelected( model ) ) ;
        Action remove = define( Id.REMOVE_FROM_PALETTE, "Remove selected from palette", null,
                                () -> removeSelected( model ) ) ;
        Action clearP = define( Id.CLEAR_PALETTE, "Clear palette", null, model::clearPalette ) ;
        clearP.putValue( Action.SHORT_DESCRIPTION, "Remove every colour and mix from the palette (keeps its file; undoable)" ) ;
        clearP.setEnabled( !model.getPalette().members().isEmpty() ) ;
        model.addListener( e -> {
            if( e instanceof ModelEvent.PaletteChanged p ) clearP.setEnabled( !p.palette().members().isEmpty() ) ;
        } ) ;
        Action toMix   = define( Id.ADD_TO_MIX,         "Add selected to mix",           key( KeyEvent.VK_M, MENU | SHIFT ),
                                 () -> { String id = model.getSelection() ; if( id != null ) model.addToMix( ColorRef.of( id ) ) ; } ) ;
        Action saveMix = define( Id.ADD_MIX_TO_PALETTE, "Add live mix to palette",       null, model::addLiveMixToPalette ) ;
        Action update  = define( Id.UPDATE_MIX,         "Update the mix being edited",   null, model::updateEditedMix ) ;
        Action loadMix = define( Id.LOAD_MIX,           "Edit selected mix in the mixing pane", null,
                                 () -> model.loadMixIntoPane( model.getSelection() ) ) ;
        Action clear   = define( Id.CLEAR_MIX,          "Clear mixing pane",             null,
                                 model::clearMixing ) ;
        Runnable follow = () -> {
            followSelection( add, remove, model ) ;
            String sel = model.getSelection() ;
            toMix  .setEnabled( model.canAddToMix( sel ) ) ;
            boolean editing = model.getEditedMix().isPresent() ;
            saveMix.setEnabled( model.getLiveMix().isPresent() && model.liveMixInPalette().isEmpty() ) ;
            saveMix.putValue( Action.NAME, editing ? "Save live mix as a new mix" : "Add live mix to palette" ) ;
            update .setEnabled( model.editedMixChanged() && model.whyCannotUpdate() == null ) ;
            loadMix.setEnabled( model.getPalette().mix( sel == null ? "" : sel ).isPresent() ) ;
            clear  .setEnabled( !model.getMixing().isEmpty() ) ;
        } ;
        follow.run() ;
        model.addListener( e -> {
            if( e instanceof ModelEvent.SelectionChanged || e instanceof ModelEvent.PaletteChanged
                || e instanceof ModelEvent.MixingChanged ) {
                follow.run() ;
            }
        } ) ;

        Action find  = define( Id.FIND_MIX,     "Find optimal mix",     key( KeyEvent.VK_F, MENU | SHIFT ), search::start ) ;
        Action clearT = define( Id.CLEAR_TARGET, "Clear target",        null, () -> model.setTarget( null ) ) ;
        find.putValue( Action.SHORT_DESCRIPTION, "Fill the mixing pane with the closest recipe to the target" ) ;
        Runnable followTarget = () -> {
            boolean has = model.getTarget().isPresent() ;
            find  .setEnabled( has && !search.isRunning() ) ;
            clearT.setEnabled( has ) ;
        } ;
        followTarget.run() ;
        model.addListener( e -> { if( e instanceof ModelEvent.TargetChanged ) followTarget.run() ; } ) ;
        search.addListener( s -> followTarget.run() ) ;

        // Undo / Redo work on the image's operations after an image edit (or while the image is being
        // worked on), else on the active palette: see StudioModel.getUndoStack
        Action undo = define( Id.UNDO, "Undo", key( KeyEvent.VK_Z, MENU ),         () -> model.getUndoStack().undo() ) ;
        Action redo = define( Id.REDO, "Redo", key( KeyEvent.VK_Z, MENU | SHIFT ), () -> model.getUndoStack().redo() ) ;
        followUndoState( undo, redo, model.getUndoStack().currentState() ) ;
        model.addListener( e -> {
            if( e instanceof ModelEvent.UndoStateChanged s ) followUndoState( undo, redo, s ) ;
        } ) ;

        Action light = define( Id.THEME_LIGHT, "Light", null, () -> themes.setTheme( Theme.LIGHT ) ) ;
        Action dark  = define( Id.THEME_DARK,  "Dark",  null, () -> themes.setTheme( Theme.DARK  ) ) ;
        followTheme( light, dark, themes.getTheme() ) ;
        themes.addListener( t -> followTheme( light, dark, t ) ) ;

        // Panels: ⌘1 … ⌘5 show or hide one; the frame reports the state back through showPanels
        int vk = KeyEvent.VK_1 ;
        for( StudioPanel p : StudioPanel.values() ) {
            Action a = define( panelId( p ), p.title(), key( vk++, MENU ), () -> host.togglePanel( p ) ) ;
            a.putValue( Action.SHORT_DESCRIPTION, "Show or hide the " + p.title().toLowerCase() + " panel" ) ;
        }
        define( Id.SHOW_ALL_PANELS, "Show all panels", key( KeyEvent.VK_0, MENU | SHIFT ), host::showAllPanels ) ;
        Action max = define( Id.MAXIMIZE_IMAGE, "Maximize image", key( KeyEvent.VK_ENTER, MENU | SHIFT ),
                             host::toggleImageMaximized ) ;
        max.putValue( Action.SHORT_DESCRIPTION, "Hide the other panels and give the image the whole window" ) ;
        Icons.withIcon( max, Glyph.MAXIMIZE ) ;
        showPanels( PanelVisibility.ALL ) ;

        define( Id.EXIT,  "Exit",                  key( KeyEvent.VK_Q, MENU ), host::requestExit ) ;
        define( Id.ABOUT, "About Color Studio",    null,                       host::showAbout ) ;

        Icons.withIcon( get( Id.NEW_PALETTE ),        Glyph.NEW_FILE ) ;
        Icons.withIcon( get( Id.OPEN_PALETTE ),       Glyph.OPEN_FOLDER ) ;
        Icons.withIcon( get( Id.SAVE_PALETTE ),       Glyph.SAVE ) ;
        Icons.withIcon( get( Id.SAVE_PALETTE_AS ),    Glyph.SAVE_AS ) ;
        Icons.withIcon( get( Id.REMOVE_FROM_PALETTE ), Glyph.REMOVE_FROM_PALETTE ) ;
        Icons.withIcon( get( Id.CLEAR_PALETTE ),      Glyph.TRASH ) ;
        Icons.withIcon( get( Id.OPEN_SESSION ),       Glyph.OPEN_SESSION ) ;
        Icons.withIcon( get( Id.SAVE_SESSION ),       Glyph.SAVE_SESSION ) ;
        Icons.withIcon( get( Id.UNDO ),               Glyph.UNDO ) ;
        Icons.withIcon( get( Id.REDO ),               Glyph.REDO ) ;
        Icons.withIcon( get( Id.FIND_MIX ),           Glyph.SEARCH ) ;
        Icons.withIcon( get( Id.THEME_LIGHT ),        Glyph.SUN ) ;
        Icons.withIcon( get( Id.THEME_DARK ),         Glyph.MOON ) ;
        Icons.withIcon( get( Id.ADD_TO_PALETTE ),     Glyph.ADD_TO_PALETTE ) ;
        Icons.withIcon( get( Id.ADD_TO_MIX ),         Glyph.ADD_TO_MIX ) ;
        Icons.withIcon( get( Id.ADD_MIX_TO_PALETTE ), Glyph.ADD_TO_PALETTE ) ;
        Icons.withIcon( get( Id.UPDATE_MIX ),         Glyph.CHECK ) ;
        Icons.withIcon( get( Id.CLEAR_MIX ),          Glyph.TRASH ) ;
        Icons.withIcon( get( Id.CLEAR_TARGET ),       Glyph.CLOSE ) ;
    }

    public Action get( Id id ) {
        return actions.get( id ) ;
    }

    /** The View menu item that shows or hides this panel. */
    public static Id panelId( StudioPanel p ) {
        switch( p ) {
            case COLOUR_SPACE: return Id.PANEL_COLOUR_SPACE ;
            case INSPECTOR:    return Id.PANEL_INSPECTOR ;
            case IMAGE:        return Id.PANEL_IMAGE ;
            case MIXING:       return Id.PANEL_MIXING ;
            default:           return Id.PANEL_PALETTE ;
        }
    }

    /**
     * Brings the panel actions in step with what the window shows: ticks,
     * the last visible panel can't be hidden, and Maximize turns into
     * Restore while the image fills the window.
     */
    public void showPanels( PanelVisibility v ) {
        for( StudioPanel p : StudioPanel.values() ) {
            Action a = get( panelId( p ) ) ;
            a.putValue( Action.SELECTED_KEY, v.isVisible( p ) ) ;
            a.setEnabled( v.canToggle( p ) ) ;
        }
        get( Id.SHOW_ALL_PANELS ).setEnabled( !v.equals( PanelVisibility.ALL ) ) ;
        Action max = get( Id.MAXIMIZE_IMAGE ) ;
        max.putValue( Action.NAME, v.maximized() ? "Restore panels" : "Maximize image" ) ;
        max.putValue( Action.SHORT_DESCRIPTION, v.maximized() ? "Bring back the other panels"
                                                              : "Hide the other panels and give the image the whole window" ) ;
        max.putValue( Action.SMALL_ICON, Icons.of( v.maximized() ? Glyph.UNMAXIMIZE : Glyph.MAXIMIZE ) ) ;
    }

    // ---------------- Internals ----------------

    private Action define( Id id, String name, KeyStroke accel, Runnable body ) {
        Action a = new AbstractAction( name ) {
            @Override
            public void actionPerformed( ActionEvent e ) {
                body.run() ;
            }
        } ;
        if( accel != null ) a.putValue( Action.ACCELERATOR_KEY, accel ) ;
        actions.put( id, a ) ;
        return a ;
    }

    private void notYet( Id id, String name, KeyStroke accel, String milestone ) {
        Action a = define( id, name, accel, () -> {} ) ;
        a.putValue( Action.SHORT_DESCRIPTION, name + " (coming in " + milestone + ")" ) ;
        a.setEnabled( false ) ;
    }

    private static void addSelected( StudioModel model ) {
        String id = model.getSelection() ;
        if( id != null ) model.addToPalette( ColorRef.of( id ) ) ;
    }

    private static void removeSelected( StudioModel model ) {
        String id = model.getSelection() ;
        if( id != null ) model.removeFromPalette( ColorRef.of( id ) ) ;
    }

    /** Add is possible for a selected colour not yet in the palette; Remove for one that is. */
    private static void followSelection( Action add, Action remove, StudioModel model ) {
        String  id = model.getSelection() ;
        boolean in = model.isInPalette( id ) ;
        add   .setEnabled( id != null && !in ) ;
        remove.setEnabled( in ) ;
    }

    private static void followUndoState( Action undo, Action redo, ModelEvent.UndoStateChanged s ) {
        undo.setEnabled( s.canUndo() ) ;
        redo.setEnabled( s.canRedo() ) ;
        undo.putValue( Action.NAME, s.canUndo() ? s.undoName() : "Undo" ) ;
        redo.putValue( Action.NAME, s.canRedo() ? s.redoName() : "Redo" ) ;
        undo.putValue( Action.SHORT_DESCRIPTION, undo.getValue( Action.NAME ) ) ;
        redo.putValue( Action.SHORT_DESCRIPTION, redo.getValue( Action.NAME ) ) ;
    }

    private static void followTheme( Action light, Action dark, Theme t ) {
        light.putValue( Action.SELECTED_KEY, t == Theme.LIGHT ) ;
        dark .putValue( Action.SELECTED_KEY, t == Theme.DARK  ) ;
    }

    private static KeyStroke key( int keyCode, int modifiers ) {
        return KeyStroke.getKeyStroke( keyCode, modifiers ) ;
    }
}
