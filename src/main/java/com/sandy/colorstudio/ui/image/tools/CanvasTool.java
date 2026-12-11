package com.sandy.colorstudio.ui.image.tools;

import com.sandy.colorstudio.ui.image.ImageCanvas ;

import javax.swing.JComponent ;
import java.awt.Cursor ;
import java.awt.Graphics2D ;
import java.awt.event.MouseEvent ;

/**
 * What the left mouse button does on the image. One tool is active at a time;
 * the canvas passes it the mouse events (the middle button and Shift + left
 * drag always pan, so a tool never sees them, and
 * the wheel always scrolls or, with Ctrl / Cmd, zooms).
 *
 * A tool may have settings: its {@link #optionsBar()} is shown as a
 * secondary toolbar, a narrow column to the right of the tool rail, and its
 * {@link #topBar()} as a strip across the top of the image, while it is
 * active.
 */
public interface CanvasTool {

    String name() ;

    String tooltip() ;

    Cursor cursor() ;

    /**
     * The tool's settings: the body of its section in the tool control
     * panel, shown while it is active (laid out in rows down a narrow
     * column, see {@code ToolControlPanel}); null for none. The same
     * component each time.
     */
    default JComponent controls() { return null ; }

    default void pressed( ImageCanvas canvas, MouseEvent e )  {}
    default void dragged( ImageCanvas canvas, MouseEvent e )  {}
    default void released( ImageCanvas canvas, MouseEvent e ) {}
    /** The pointer moved with no button down (e.g. to change the cursor over something grabbable). */
    default void moved( ImageCanvas canvas, MouseEvent e )    {}

    /** Enter was pressed over the image (e.g. apply a crop). @return true if the tool used it */
    default boolean enter( ImageCanvas canvas )  { return false ; }

    /** Escape was pressed over the image (e.g. cancel a crop, drop a half-drawn region). @return true if the tool used it */
    default boolean escape( ImageCanvas canvas ) { return false ; }

    /** The tool stops being the active one (e.g. drop a half-drawn region). */
    default void deactivated( ImageCanvas canvas ) {}

    /** Draws the tool's own marks over the image (in canvas coordinates; image pixel × zoom), e.g. a crop rectangle. */
    default void paint( ImageCanvas canvas, Graphics2D g )    {}
}
