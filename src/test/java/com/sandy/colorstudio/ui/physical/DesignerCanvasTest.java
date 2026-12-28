package com.sandy.colorstudio.ui.physical;

import com.sandy.colorstudio.core.physical.DesignTemplates ;
import com.sandy.colorstudio.core.physical.PaletteDesign.Element ;
import com.sandy.colorstudio.core.physical.PaletteDesign.Form ;
import com.sandy.colorstudio.core.physical.PaletteDesign.Kind ;
import com.sandy.colorstudio.ui.physical.DesignerCanvas.Tool ;
import org.junit.Before ;
import org.junit.Test ;

import java.awt.Toolkit ;
import java.awt.event.InputEvent ;
import java.awt.event.MouseEvent ;
import java.util.ArrayList ;
import java.util.List ;

import static org.junit.Assert.* ;

/** Selecting with real mouse events, on a 200 × 140 slab with two close rows of four 18 mm wells. */
public class DesignerCanvasTest {

    private static final int SHIFT = InputEvent.SHIFT_DOWN_MASK ;
    private static final int MENU  = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx() ;

    private final DesignEditor   editor = new DesignEditor( DesignTemplates.blank() ) ;
    private final DesignerCanvas canvas = new DesignerCanvas( editor ) ;
    private final Element        slab   = editor.design().elements().get( 0 ) ;

    @Before
    public void setUp() {
        List<Element> wells = new ArrayList<>() ;
        for( int r = 0; r < 2; r++ ) for( int c = 0; c < 4; c++ ) {
            wells.add( Element.of( Kind.WELL, Form.RECTANGLE, 29 + 22 * c, 29 + 22 * r, 18, 18, 3 ) ) ;
        }
        editor.add( wells ) ;
        canvas.setSize( 660, 480 ) ;   // fits at 3 px per mm, the slab's corner at 30, 30
        canvas.fit() ;
        editor.select( List.of() ) ;
    }

    private void send( int id, double x, double y, int modifiers ) {
        int button = id == MouseEvent.MOUSE_MOVED ? 0 : MouseEvent.BUTTON1 ;
        int down   = id == MouseEvent.MOUSE_PRESSED || id == MouseEvent.MOUSE_DRAGGED ? InputEvent.BUTTON1_DOWN_MASK : 0 ;
        canvas.dispatchEvent( new MouseEvent( canvas, id, 0, modifiers | down, (int) Math.round( 30 + 3 * x ), (int) Math.round( 30 + 3 * y ), 1, false, button ) ) ;
    }

    private void drag( double x0, double y0, double x1, double y1, int modifiers ) {
        send( MouseEvent.MOUSE_MOVED, x0, y0, modifiers ) ;
        send( MouseEvent.MOUSE_PRESSED, x0, y0, modifiers ) ;
        if( x0 != x1 || y0 != y1 ) {
            send( MouseEvent.MOUSE_DRAGGED, ( x0 + x1 ) / 2, ( y0 + y1 ) / 2, modifiers ) ;
            send( MouseEvent.MOUSE_DRAGGED, x1, y1, modifiers ) ;
        }
        send( MouseEvent.MOUSE_RELEASED, x1, y1, modifiers ) ;
    }

    private void click( double x, double y, int modifiers ) { drag( x, y, x, y, modifiers ) ; }
    private int  count()                                     { return editor.selection().size() ; }

    @Test
    public void shiftOrMenuKeyClickAddsNeighboursEvenOverTheHandles() {
        for( int key : new int[]{ SHIFT, MENU } ) {
            double[][] above = { { 29, 29 }, { 29, 33 }, { 29, 37 } }, right = { { 51, 51 }, { 43, 51 }, { 43, 43 } } ;
            for( double[][] spots : new double[][][]{ above, right } ) for( double[] p : spots ) {
                click( 29, 51, 0 ) ;
                assertEquals( 1, count() ) ;
                click( p[0], p[1], key ) ;
                assertEquals( p[0] + ", " + p[1], 2, count() ) ;
                click( p[0], p[1], key ) ;
                assertEquals( 1, count() ) ;
            }
        }
        assertFalse( "nothing moved or resized", editor.design().elements().stream().anyMatch( e -> e.kind() == Kind.WELL && e.w() != 18 ) ) ;
    }

    @Test
    public void boxSelectsWhateverItTouchesAlsoWithTheSlabSelected() {
        click( 150, 100, 0 ) ;
        assertTrue( editor.isSelected( slab.id() ) ) ;
        drag( 15, 15, 45, 60, 0 ) ;            // left column, and the edge of the next
        assertEquals( 4, count() ) ;
        assertEquals( slab, editor.design().elements().get( 0 ) ) ;
        drag( 70, 15, 110, 35, SHIFT ) ;       // adds the top right two
        assertEquals( 6, count() ) ;
    }

    @Test
    public void boxAroundEverythingLeavesTheSlabOut() {
        drag( -8, -8, 208, 148, 0 ) ;
        assertEquals( 8, count() ) ;
        assertFalse( editor.isSelected( slab.id() ) ) ;
    }

    @Test
    public void theMiddleKnobMovesTheSlab() {
        click( 150, 100, 0 ) ;
        drag( 100, 70, 120, 90, 0 ) ;
        assertEquals( slab.x() + 20, editor.design().elements().get( 0 ).x(), 1e-9 ) ;
        assertEquals( 200, editor.design().elements().get( 0 ).w(), 1e-9 ) ;
    }

    @Test
    public void shiftClickPicksPartsWhileADrawingToolIsChosen() {
        click( 29, 29, 0 ) ;
        canvas.setTool( Tool.WELL ) ;
        click( 51, 29, SHIFT ) ;
        assertEquals( 2, count() ) ;
        assertEquals( Tool.SELECT, canvas.getTool() ) ;
        assertEquals( 9, editor.design().elements().size() ) ;
    }

    @Test
    public void draggingOneOfSeveralMovesThemAll() {
        click( 29, 29, 0 ) ;
        click( 51, 29, SHIFT ) ;
        canvas.setSnapToParts( false ) ;
        drag( 51, 29, 51, 100, 0 ) ;
        assertEquals( 2, count() ) ;
        assertTrue( editor.selection().stream().allMatch( e -> e.y() == 100 ) ) ;
        click( 29, 100, 0 ) ;                   // a plain click leaves just that one
        assertEquals( 1, count() ) ;
    }

    private Element last() {
        List<Element> all = editor.design().elements() ;
        return all.get( all.size() - 1 ) ;
    }

    @Test
    public void aCircleIsDrawnRoundAwayFromWhereTheDragBegan() {
        canvas.setSnapToParts( false ) ;
        canvas.setTool( Tool.WELL ) ;
        canvas.setNextForm( Kind.WELL, Form.CIRCLE ) ;
        drag( 100, 120, 130, 110, 0 ) ;          // wider than high, upwards
        assertEquals( Form.CIRCLE, last().form() ) ;
        assertEquals( new java.awt.geom.Rectangle2D.Double( 100, 90, 30, 30 ), last().bounds() ) ;
        click( 160, 100, 0 ) ;                   // a copy
        assertEquals( Form.CIRCLE, last().form() ) ;
        assertEquals( 30, last().w(), 1e-9 ) ;
    }

    @Test
    public void whatIsDrawnNextFollowsAChangedPart() {
        click( 29, 29, 0 ) ;
        editor.apply( editor.withSelected( e -> e.withForm( Form.CIRCLE ).sized( 14, 14 ) ) ) ;
        click( 51, 29, 0 ) ;                     // only selecting or moving another changes nothing
        editor.apply( editor.withSelected( e -> e.movedBy( 1, 0 ) ) ) ;
        canvas.setTool( Tool.WELL ) ;
        click( 160, 100, 0 ) ;
        assertEquals( Form.CIRCLE, last().form() ) ;
        assertEquals( 14, last().h(), 1e-9 ) ;
    }

    @Test
    public void aCircleStaysRoundWhenResized() {
        Element c = Element.of( Kind.WELL, Form.CIRCLE, 50, 50, 20, 20, 0 ) ;
        assertEquals( new java.awt.geom.Rectangle2D.Double( 40, 40, 30, 30 ), DesignEditor.resized( c, 1, 1, 70, 65, true, true ).bounds() ) ;
        assertEquals( new java.awt.geom.Rectangle2D.Double( 40, 35, 30, 30 ), DesignEditor.resized( c, 1, 0, 70, 50, true, true ).bounds() ) ;
        assertEquals( 12, c.sized( c.w(), 12 ).w(), 1e-9 ) ;
        assertEquals( 12, c.sized( 12, c.h() ).h(), 1e-9 ) ;
        assertEquals( 18, Element.of( Kind.WELL, Form.RECTANGLE, 0, 0, 30, 18, 3 ).withForm( Form.CIRCLE ).w(), 1e-9 ) ;
    }
}
