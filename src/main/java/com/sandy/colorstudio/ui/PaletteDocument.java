package com.sandy.colorstudio.ui;

import com.sandy.colorstudio.core.palette.CustomPalette ;
import com.sandy.colorstudio.io.PaletteFile ;
import com.sandy.colorstudio.model.StudioModel ;

import javax.swing.JFileChooser ;
import javax.swing.JOptionPane ;
import javax.swing.filechooser.FileFilter ;
import java.awt.Component ;
import java.io.File ;
import java.io.IOException ;
import java.util.prefs.Preferences ;

/**
 * New / Open / Save / Save As / Close for the open palettes (the palette
 * tabs), with the file dialogs and the "unsaved changes" prompts. New and
 * Open add a tab; Save works on the active palette. The model holds the
 * state; this class only talks to the user and to {@link PaletteFile}.
 */
public class PaletteDocument {

    private static final String PREF_LAST_DIR = "paletteDir" ;

    private final StudioModel model ;
    private final Component   parent ;
    private final Preferences prefs = Preferences.userNodeForPackage( PaletteDocument.class ) ;

    public PaletteDocument( StudioModel model, Component parent ) {
        this.model  = model ;
        this.parent = parent ;
    }

    /** Opens a new, empty palette in its own tab. */
    public void newPalette() {
        model.openPalette( CustomPalette.EMPTY, StudioModel.UNTITLED, null ) ;
    }

    /** Opens palette files (several may be chosen), each in its own tab; one already open is just brought forward. */
    public void open() {
        JFileChooser chooser = chooser( "Open palette" ) ;
        chooser.setMultiSelectionEnabled( true ) ;
        if( chooser.showOpenDialog( parent ) != JFileChooser.APPROVE_OPTION ) return ;
        File[] files = chooser.getSelectedFiles() ;
        if( files.length == 0 ) files = new File[]{ chooser.getSelectedFile() } ;
        for( File file : files ) {
            rememberDir( file ) ;
            open( file ) ;
        }
    }

    /** Opens a palette file in a tab, or brings its tab forward if it is open already. */
    public void open( File file ) {
        int already = model.findOpenPalette( file ) ;
        if( already >= 0 ) {
            model.activatePalette( already ) ;
            return ;
        }
        try {
            PaletteFile.Loaded loaded = PaletteFile.read( file, id -> model.findPaint( id ).isPresent() ) ;
            model.openPalette( loaded.palette(), loaded.name(), file ) ;
            if( !loaded.unknownIds().isEmpty() ) {
                JOptionPane.showMessageDialog( parent,
                        "These colours in " + file.getName() + " could not be loaded and were left out\n"
                        + "(paints not in your supply, or mixes that use them):\n  "
                        + String.join( "\n  ", loaded.unknownIds() ),
                        "Open palette", JOptionPane.WARNING_MESSAGE ) ;
            }
        }
        catch( IOException e ) {
            error( "Could not open the palette", e ) ;
        }
    }

    /** Closes the active palette's tab, asking about unsaved changes first. */
    public void close() {
        close( model.getActivePaletteIndex() ) ;
    }

    /** Closes an open palette's tab, asking about unsaved changes first. @return false if cancelled */
    public boolean close( int index ) {
        if( !confirmDiscard( index ) ) return false ;
        model.closePalette( index ) ;
        return true ;
    }

    /**
     * Asks about each open palette with unsaved changes (Save / Discard /
     * Cancel), e.g. before quitting or replacing them all.
     *
     * @return false if the user cancelled
     */
    public boolean confirmDiscardAll() {
        for( int i = 0; i < model.getOpenPalettes().size(); i++ ) {
            if( !confirmDiscard( i ) ) return false ;
        }
        return true ;
    }

    /** Saves to the current file, or asks for one. @return true if saved */
    public boolean save() {
        File file = model.getPaletteFile() ;
        if( file == null ) return saveAs() ;
        return writeTo( file ) ;
    }

    /** @return true if saved */
    public boolean saveAs() {
        JFileChooser chooser = chooser( "Save palette as" ) ;
        String base = model.getPaletteFile() != null ? model.getPaletteFile().getName()
                                                     : model.getPaletteName() + PaletteFile.EXTENSION ;
        chooser.setSelectedFile( new File( chooser.getCurrentDirectory(), base ) ) ;
        if( chooser.showSaveDialog( parent ) != JFileChooser.APPROVE_OPTION ) return false ;

        File file = PaletteFile.withExtension( chooser.getSelectedFile() ) ;
        rememberDir( file ) ;
        int other = model.findOpenPalette( file ) ;
        if( other >= 0 && other != model.getActivePaletteIndex() ) {
            JOptionPane.showMessageDialog( parent, file.getName() + " is open in another tab. Close it first, or choose another name.",
                                           "Save palette as", JOptionPane.WARNING_MESSAGE ) ;
            return false ;
        }
        if( file.exists() && !file.equals( model.getPaletteFile() ) ) {
            int answer = JOptionPane.showConfirmDialog( parent,
                    file.getName() + " already exists. Replace it?", "Save palette as",
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE ) ;
            if( answer != JOptionPane.OK_OPTION ) return false ;
        }
        return writeTo( file ) ;
    }

    /**
     * If the palette has unsaved changes, asks Save / Discard / Cancel.
     *
     * @return true if it is fine to go ahead and replace the palette
     */
    public boolean confirmDiscard() {
        return confirmDiscard( model.getActivePaletteIndex() ) ;
    }

    /** The same for open palette {@code index}, whose tab is brought forward to ask. */
    public boolean confirmDiscard( int index ) {
        if( !model.getOpenPalette( index ).dirty() ) return true ;
        model.activatePalette( index ) ;

        Object[] options = { "Save", "Discard", "Cancel" } ;
        int answer = JOptionPane.showOptionDialog( parent,
                "The palette \"" + model.getPaletteName() + "\" has unsaved changes.",
                "Unsaved changes", JOptionPane.YES_NO_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE,
                null, options, options[0] ) ;
        if( answer == 0 ) return save() ;
        return answer == 1 ;
    }

    /** Saves open palette {@code index} to its file with no dialogs, for autosave. @throws IOException if it can't be written */
    void writeQuietly( int index ) throws IOException {
        StudioModel.OpenPaletteInfo p = model.getOpenPalette( index ) ;
        File file = p.file() ;
        if( file == null ) throw new IOException( "the palette \"" + p.name() + "\" has no file yet" ) ;
        String name = PaletteFile.nameFromFile( file ) ;
        PaletteFile.write( file, name, p.palette() ) ;
        model.paletteSaved( index, name, file ) ;
    }

    /** Saves open palette {@code index} (asking for a file if it has none). @return true if saved */
    public boolean save( int index ) {
        model.activatePalette( index ) ;
        return save() ;
    }

    // ---------------- Internals ----------------

    private boolean writeTo( File file ) {
        String name = PaletteFile.nameFromFile( file ) ;
        try {
            PaletteFile.write( file, name, model.getPalette() ) ;
            model.paletteSaved( name, file ) ;
            return true ;
        }
        catch( IOException e ) {
            error( "Could not save the palette", e ) ;
            return false ;
        }
    }

    private JFileChooser chooser( String title ) {
        JFileChooser chooser = new JFileChooser( lastDir() ) ;
        chooser.setDialogTitle( title ) ;
        chooser.setFileFilter( new FileFilter() {
            @Override
            public boolean accept( File f ) {
                return f.isDirectory() || f.getName().endsWith( PaletteFile.EXTENSION ) ;
            }

            @Override
            public String getDescription() {
                return "Palettes (*" + PaletteFile.EXTENSION + ")" ;
            }
        } ) ;
        return chooser ;
    }

    private File lastDir() {
        File dir = new File( prefs.get( PREF_LAST_DIR, System.getProperty( "user.home" ) ) ) ;
        return dir.isDirectory() ? dir : new File( System.getProperty( "user.home" ) ) ;
    }

    private void rememberDir( File file ) {
        File dir = file.getAbsoluteFile().getParentFile() ;
        if( dir != null ) prefs.put( PREF_LAST_DIR, dir.getPath() ) ;
    }

    private void error( String what, IOException e ) {
        JOptionPane.showMessageDialog( parent, what + ":\n" + e.getMessage(),
                                       StudioFrame.APP_NAME, JOptionPane.ERROR_MESSAGE ) ;
    }
}
