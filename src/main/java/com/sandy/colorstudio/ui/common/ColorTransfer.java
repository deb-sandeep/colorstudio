package com.sandy.colorstudio.ui.common;

import java.awt.datatransfer.DataFlavor ;
import java.awt.datatransfer.Transferable ;
import java.awt.datatransfer.UnsupportedFlavorException ;
import javax.swing.TransferHandler ;

/**
 * Drag and drop of a colour between the wheel, the palette list and the
 * mixing pane. The payload is the colour's id. Within the app the id
 * travels in its own flavour, so dropping onto unrelated components (or
 * other apps) does nothing; it is also offered as plain text.
 */
public final class ColorTransfer implements Transferable {

    public static final DataFlavor FLAVOR =
            new DataFlavor( DataFlavor.javaJVMLocalObjectMimeType + ";class=java.lang.String", "Colour id" ) ;

    private final String id ;
    private final Object source ;

    /** The component the drag started from, so a list can tell a reorder from a drop. */
    private static Object dragSource ;

    public ColorTransfer( String id, Object source ) {
        this.id     = id ;
        this.source = source ;
        dragSource  = source ;
    }

    /** The component the current (or last) drag started from. */
    public static Object dragSource() {
        return dragSource ;
    }

    public static boolean canImport( TransferHandler.TransferSupport support ) {
        return support.isDataFlavorSupported( FLAVOR ) ;
    }

    /** The colour id being dropped, or null. */
    public static String idFrom( TransferHandler.TransferSupport support ) {
        try {
            return (String) support.getTransferable().getTransferData( FLAVOR ) ;
        }
        catch( Exception e ) {
            return null ;
        }
    }

    @Override
    public DataFlavor[] getTransferDataFlavors() {
        return new DataFlavor[]{ FLAVOR, DataFlavor.stringFlavor } ;
    }

    @Override
    public boolean isDataFlavorSupported( DataFlavor f ) {
        return FLAVOR.equals( f ) || DataFlavor.stringFlavor.equals( f ) ;
    }

    @Override
    public Object getTransferData( DataFlavor f ) throws UnsupportedFlavorException {
        if( !isDataFlavorSupported( f ) ) throw new UnsupportedFlavorException( f ) ;
        return id ;
    }

    public Object source() {
        return source ;
    }
}
