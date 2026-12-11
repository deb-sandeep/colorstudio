package com.sandy.colorstudio.ui.image.tools;

import com.sandy.colorstudio.model.ImageSample ;
import com.sandy.colorstudio.model.StudioModel ;
import com.sandy.colorstudio.ui.image.ImageCanvas ;

import java.awt.BasicStroke ;
import java.awt.Color ;
import java.awt.Cursor ;
import java.awt.Dimension ;
import java.awt.Graphics2D ;
import java.awt.Point ;
import java.awt.RenderingHints ;
import java.awt.Toolkit ;
import java.awt.event.MouseEvent ;
import java.awt.image.BufferedImage ;

/**
 * Picks the colour to match. The pointer is a crosshair. Clicking samples
 * the colour under it (a 5×5 average) and makes it the target, which starts
 * the search for a mix. Pressing on the sample's marker (the pointer turns
 * into a move cursor there) grabs it: drag it to a new spot, and letting go
 * matches the colour there. Dragging from anywhere else works the same. The
 * readout follows the drag; the target changes only on release, so a drag
 * runs one search, not one per step.
 */
public class EyedropperTool implements CanvasTool {

    private static final Cursor CROSSHAIR = crosshair() ;
    private static final Cursor MOVE      = Cursor.getPredefinedCursor( Cursor.MOVE_CURSOR ) ;

    private final StudioModel model ;

    private boolean active ;            // a press landed on the image (or on the marker)
    private double  offsetX, offsetY ;  // grabbed marker: its centre minus the pointer, in image pixels

    public EyedropperTool( StudioModel model ) {
        this.model = model ;
    }

    @Override public String name()    { return "Pick" ; }
    @Override public String tooltip() { return "Eyedropper: click to match the colour (5×5 pixel average, or with the value study on, "
                                               + "the median colour of the value group); drag the marker to try another spot; Shift-drag pans" ; }
    @Override public Cursor cursor()  { return CROSSHAIR ; }

    @Override
    public void moved( ImageCanvas canvas, MouseEvent e ) {
        Cursor want = canvas.isOnSampleMarker( e.getPoint() ) ? MOVE : CROSSHAIR ;
        if( canvas.getCursor() != want ) canvas.setCursor( want ) ;
    }

    @Override
    public void pressed( ImageCanvas canvas, MouseEvent e ) {
        ImageSample s = canvas.getSample() ;
        double[] at = canvas.toImageCoords( e.getPoint() ) ;
        if( s != null && canvas.isOnSampleMarker( e.getPoint() ) ) {
            // Grab the marker where it was pressed, so it doesn't jump to the pointer
            offsetX = s.x() + 0.5 - at[0] ;
            offsetY = s.y() + 0.5 - at[1] ;
            active  = true ;
            canvas.setCursor( MOVE ) ;
            return ;
        }
        offsetX = offsetY = 0 ;
        active  = canvas.toImage( e.getPoint() ) != null ;   // a press beside the image does nothing
        if( active ) sampleAt( canvas, e ) ;
    }

    @Override
    public void dragged( ImageCanvas canvas, MouseEvent e ) {
        if( active ) sampleAt( canvas, e ) ;
    }

    @Override
    public void released( ImageCanvas canvas, MouseEvent e ) {
        if( !active ) return ;
        active = false ;
        model.matchSample() ;   // the new target starts the search
        moved( canvas, e ) ;
    }

    /** Samples under the pointer (plus the grab offset), clamped to the image by the model. */
    private void sampleAt( ImageCanvas canvas, MouseEvent e ) {
        double[] at = canvas.toImageCoords( e.getPoint() ) ;
        model.sampleImage( (int) Math.floor( at[0] + offsetX ), (int) Math.floor( at[1] + offsetY ) ) ;
    }

    /**
     * A crosshair drawn white over black, with an open centre, so it shows on
     * any colour and leaves the sampled pixels visible. (The system crosshair
     * is a thin black cross that vanishes on dark photos.)
     */
    private static Cursor crosshair() {
        try {
            return drawCrosshair() ;
        }
        catch( RuntimeException e ) {   // headless, or custom cursors not supported
            return Cursor.getPredefinedCursor( Cursor.CROSSHAIR_CURSOR ) ;
        }
    }

    private static Cursor drawCrosshair() {
        Toolkit tk = Toolkit.getDefaultToolkit() ;
        Dimension size = tk.getBestCursorSize( 32, 32 ) ;
        if( size.width < 16 || size.height < 16 ) return Cursor.getPredefinedCursor( Cursor.CROSSHAIR_CURSOR ) ;
        int w = size.width, h = size.height, c = Math.min( w, h ) / 2 ;
        BufferedImage img = new BufferedImage( w, h, BufferedImage.TYPE_INT_ARGB ) ;
        Graphics2D g = img.createGraphics() ;
        g.setRenderingHint( RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON ) ;
        int arm = Math.min( 11, c - 2 ), gap = 3 ;
        for( int pass = 0; pass < 2; pass++ ) {
            g.setColor( pass == 0 ? new Color( 0, 0, 0, 200 ) : Color.WHITE ) ;
            g.setStroke( new BasicStroke( pass == 0 ? 3f : 1f ) ) ;
            g.drawLine( c - arm, c, c - gap, c ) ;
            g.drawLine( c + gap, c, c + arm, c ) ;
            g.drawLine( c, c - arm, c, c - gap ) ;
            g.drawLine( c, c + gap, c, c + arm ) ;
        }
        g.dispose() ;
        return tk.createCustomCursor( img, new Point( c, c ), "Eyedropper crosshair" ) ;
    }
}
