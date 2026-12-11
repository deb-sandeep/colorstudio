package com.sandy.colorstudio.ui.image.tools;

import com.sandy.colorstudio.ui.image.ImageCanvas ;

import java.awt.Cursor ;
import java.awt.event.MouseEvent ;

/** Click to zoom in on that point; Option / Alt-click to zoom out. */
public class ZoomTool implements CanvasTool {

    @Override public String name()    { return "Zoom" ; }
    @Override public String tooltip() { return "Zoom: click to zoom in on a point, ⌥ / Alt-click to zoom out; Shift-drag pans" ; }
    @Override public Cursor cursor()  { return Cursor.getPredefinedCursor( Cursor.CROSSHAIR_CURSOR ) ; }

    @Override
    public void pressed( ImageCanvas canvas, MouseEvent e ) {
        if( e.isAltDown() ) canvas.zoomOut( e.getPoint() ) ;
        else                canvas.zoomIn( e.getPoint() ) ;
    }
}
