package com.sandy.colorstudio.ui.image.tools;

import com.sandy.colorstudio.ui.image.ImageCanvas ;

import java.awt.Cursor ;
import java.awt.Point ;
import java.awt.event.MouseEvent ;

/** Drag to move the image around. */
public class PanTool implements CanvasTool {

    private Point grabbed ;   // on screen, so the moving view doesn't feed back

    @Override public String name()    { return "Pan" ; }
    @Override public String tooltip() { return "Pan: drag to move the image (Shift-drag or the middle button pans with any tool)" ; }
    @Override public Cursor cursor()  { return Cursor.getPredefinedCursor( Cursor.MOVE_CURSOR ) ; }

    @Override
    public void pressed( ImageCanvas canvas, MouseEvent e ) {
        grabbed = e.getLocationOnScreen() ;
    }

    @Override
    public void dragged( ImageCanvas canvas, MouseEvent e ) {
        if( grabbed == null ) return ;
        Point now = e.getLocationOnScreen() ;
        canvas.scrollBy( grabbed.x - now.x, grabbed.y - now.y ) ;
        grabbed = now ;
    }

    @Override
    public void released( ImageCanvas canvas, MouseEvent e ) {
        grabbed = null ;
    }
}
