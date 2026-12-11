package com.sandy.colorstudio.ui.image;

import com.sandy.colorstudio.image.ImageDocument ;
import com.sandy.colorstudio.ui.image.tools.CanvasTool ;
import org.junit.Test ;

import javax.swing.SwingUtilities ;
import java.awt.Cursor ;
import java.awt.Point ;
import java.awt.event.InputEvent ;
import java.awt.event.MouseEvent ;
import java.awt.image.BufferedImage ;
import java.io.File ;

import static org.junit.Assert.* ;

public class ImageCanvasCentringTest {

    @Test
    public void aSmallImageIsCentredAndTheToolsStillGetImagePoints() throws Exception {
        SwingUtilities.invokeAndWait( () -> {
            ImageCanvas canvas = new ImageCanvas() ;
            BufferedImage img = new BufferedImage( 100, 50, BufferedImage.TYPE_INT_RGB ) ;
            canvas.setDocument( ImageDocument.of( new File( "centred.png" ), img ), img ) ;
            canvas.zoomTo( 1, null ) ;
            canvas.setSize( 300, 250 ) ;
            assertEquals( 100, canvas.marginX() ) ;
            assertEquals( 100, canvas.marginY() ) ;

            Point[] got = new Point[1] ;
            canvas.setTool( new CanvasTool() {
                @Override public String name()    { return "probe" ; }
                @Override public String tooltip() { return "" ; }
                @Override public Cursor cursor()  { return null ; }
                @Override public void pressed( ImageCanvas c, MouseEvent e ) { got[0] = c.toImage( e.getPoint() ) ; }
            } ) ;
            // The middle of the canvas is the middle of the image
            canvas.dispatchEvent( new MouseEvent( canvas, MouseEvent.MOUSE_PRESSED, 0, InputEvent.BUTTON1_DOWN_MASK,
                                                  150, 125, 1, false, MouseEvent.BUTTON1 ) ) ;
            assertEquals( new Point( 50, 25 ), got[0] ) ;

            canvas.setSize( 80, 40 ) ;   // bigger than the view: no margin, it scrolls instead
            assertEquals( 0, canvas.marginX() ) ;
            assertEquals( 0, canvas.marginY() ) ;
        } ) ;
    }
}
