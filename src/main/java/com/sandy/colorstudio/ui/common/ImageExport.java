package com.sandy.colorstudio.ui.common;

import com.sandy.colorstudio.image.ImageDocument ;

import javax.swing.JFileChooser ;
import javax.swing.JOptionPane ;
import javax.swing.SwingWorker ;
import javax.swing.filechooser.FileNameExtensionFilter ;
import java.awt.Component ;
import java.awt.image.BufferedImage ;
import java.io.File ;
import java.util.concurrent.ExecutionException ;
import java.util.function.Consumer ;
import java.util.function.Supplier ;
import java.util.prefs.Preferences ;

/** Asks where to put a picture of a view (the wheel, a physical palette) and writes it there. */
public final class ImageExport {

    private static final String PREF_DIR = "exportDir" ;

    private ImageExport() {}

    /**
     * @param name   suggested file name, without extension
     * @param image  draws the picture; called on the event thread, once a file is chosen
     * @param status told when it is written
     */
    public static void run( Component parent, String title, String name, Supplier<BufferedImage> image, Consumer<String> status ) {
        Preferences  prefs   = Preferences.userNodeForPackage( ImageExport.class ) ;
        File         dir     = Prefs.lastDir( prefs, PREF_DIR ) ;
        JFileChooser chooser = new JFileChooser( dir ) ;
        chooser.setDialogTitle( title ) ;
        chooser.setFileFilter( new FileNameExtensionFilter( "PNG, JPEG, BMP or GIF image", ImageDocument.WRITABLE.toArray( new String[0] ) ) ) ;
        chooser.setSelectedFile( new File( dir, fileName( name ) + ".png" ) ) ;
        if( chooser.showSaveDialog( parent ) != JFileChooser.APPROVE_OPTION ) return ;

        File chosen = chooser.getSelectedFile() ;
        File file   = ImageDocument.formatFor( chosen ) == null ? new File( chosen.getPath() + ".png" ) : chosen ;
        if( file.exists() && JOptionPane.showConfirmDialog( parent, file.getName() + " already exists. Replace it?", title,
                                                            JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE ) != JOptionPane.OK_OPTION ) return ;
        Prefs.rememberDir( prefs, PREF_DIR, file ) ;

        BufferedImage img = image.get() ;
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() throws Exception {
                ImageDocument.write( img, file ) ;
                return null ;
            }

            @Override
            protected void done() {
                try {
                    get() ;
                    status.accept( "Exported " + file.getName() ) ;
                }
                catch( InterruptedException e ) {
                    Thread.currentThread().interrupt() ;
                }
                catch( ExecutionException e ) {
                    JOptionPane.showMessageDialog( parent, "Could not export the image:\n" + e.getCause().getMessage(),
                                                   title, JOptionPane.ERROR_MESSAGE ) ;
                }
            }
        }.execute() ;
    }

    /** The name without characters that file systems refuse. */
    static String fileName( String name ) {
        String n = name.replaceAll( "[\\\\/:*?\"<>|\\p{Cntrl}]+", "-" ).trim() ;
        return n.isEmpty() ? "image" : n ;
    }
}
