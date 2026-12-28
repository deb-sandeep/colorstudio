package com.sandy.colorstudio.ui.physical;

import com.sandy.colorstudio.core.physical.DesignTemplates ;
import com.sandy.colorstudio.core.physical.PaletteDesign ;
import com.sandy.colorstudio.core.physical.PaletteDesign.Element ;
import com.sandy.colorstudio.core.physical.PaletteDesign.Form ;
import com.sandy.colorstudio.core.physical.PaletteDesign.Kind ;
import org.junit.Test ;

import java.util.List ;

import static org.junit.Assert.* ;

public class DesignEditorTest {

    private final DesignEditor editor = new DesignEditor( DesignTemplates.blank() ) ;

    private static Element well( double x, double y ) {
        return Element.of( Kind.WELL, Form.RECTANGLE, x, y, 20, 10, 2 ) ;
    }

    @Test
    public void aDragIsOneUndoStep() {
        PaletteDesign start = editor.design() ;
        editor.select( List.of( start.elements().get( 0 ).id() ) ) ;
        for( int i = 1; i <= 5; i++ ) editor.preview( start.withElements( List.of( start.elements().get( 0 ).movedBy( i, 0 ) ) ) ) ;
        editor.commit() ;
        assertTrue( editor.isDirty() ) ;
        editor.undo() ;
        assertEquals( start, editor.design() ) ;
        assertFalse( editor.canUndo() ) ;
        assertFalse( editor.isDirty() ) ;
        editor.redo() ;
        assertEquals( start.elements().get( 0 ).x() + 5, editor.design().elements().get( 0 ).x(), 1e-9 ) ;
    }

    @Test
    public void undoingAnAddDropsItFromTheSelection() {
        editor.add( List.of( well( 10, 10 ) ) ) ;
        assertEquals( 1, editor.selection().size() ) ;
        editor.undo() ;
        assertTrue( editor.selection().isEmpty() ) ;
    }

    private List<Double> of( java.util.function.Function<Element, Double> f ) {
        return editor.selection().stream().map( f ).toList() ;
    }

    @Test
    public void alignsOnTheBoxAroundTheSelection() {
        Element wide = well( 100, 40 ).sized( 40, 30 ) ;
        editor.add( List.of( well( 20, 10 ), wide ) ) ;           // box: 10..120 across, 5..55 down
        editor.align( DesignEditor.Align.LEFT ) ;
        assertEquals( List.of( 20.0, 30.0 ), of( Element::x ) ) ;
        editor.undo() ;
        editor.align( DesignEditor.Align.RIGHT ) ;
        assertEquals( List.of( 110.0, 100.0 ), of( Element::x ) ) ;
        editor.undo() ;
        editor.align( DesignEditor.Align.CENTRE ) ;
        assertEquals( List.of( 65.0, 65.0 ), of( Element::x ) ) ;
        assertEquals( List.of( 10.0, 40.0 ), of( Element::y ) ) ;
        editor.align( DesignEditor.Align.TOP ) ;
        assertEquals( List.of( 10.0, 20.0 ), of( Element::y ) ) ;
        editor.undo() ;
        editor.align( DesignEditor.Align.BOTTOM ) ;
        assertEquals( List.of( 50.0, 40.0 ), of( Element::y ) ) ;
    }

    @Test
    public void distributesWithEqualGapsAlsoForUnequalSizes() {
        editor.add( List.of( well( 10, 10 ), well( 100, 14 ), well( 30, 12 ).sized( 40, 10 ) ) ) ;   // 0..20, 90..110, 40 wide
        editor.distribute( true ) ;
        assertEquals( List.of( 10.0, 100.0, 55.0 ), of( Element::x ) ) ;   // 35..75: gaps of 15
        assertEquals( List.of( 10.0, 14.0, 12.0 ), of( Element::y ) ) ;
    }

    @Test
    public void sameSizeFollowsThePartSelectedFirst() {
        Element a = well( 10, 10 ), b = well( 50, 10 ).sized( 33, 44 ) ;
        editor.add( List.of( a, b ) ) ;
        editor.select( List.of( b.id() ) ) ;
        editor.toggle( a.id() ) ;
        editor.sameSize( true, false ) ;
        assertEquals( List.of( 33.0, 33.0 ), of( Element::w ) ) ;
        assertEquals( List.of( 10.0, 44.0 ), of( Element::h ) ) ;
        editor.sameSize( false, true ) ;
        assertEquals( List.of( 44.0, 44.0 ), of( Element::h ) ) ;
    }

    @Test
    public void snapsToTheNearestSideOrCentreInReach() {
        List<Element> parts = List.of( well( 50, 50 ) ) ;          // 40, 50, 60 across; 45, 50, 55 down
        assertEquals( 60, DesignEditor.nearestLine( parts, true, 58.5, 2 ).orElseThrow(), 1e-9 ) ;
        assertEquals( 45, DesignEditor.nearestLine( parts, false, 46, 4.5 ).orElseThrow(), 1e-9 ) ;
        assertTrue( DesignEditor.nearestLine( parts, true, 65, 2 ).isEmpty() ) ;
    }

    @Test
    public void boundsAreExactWhenTurned() {
        java.awt.geom.Rectangle2D b = Element.of( Kind.WELL, Form.OVAL, 0, 0, 20, 20, 0 ).withRotation( 45 ).bounds() ;
        assertEquals( 20, b.getWidth(), 1e-9 ) ;
        assertEquals( 10, well( 0, 0 ).withRotation( 90 ).bounds().getWidth(), 1e-9 ) ;
    }

    @Test
    public void resizeKeepsTheOppositeSideEvenWhenTurned() {
        Element e = DesignEditor.resized( well( 50, 50 ), 1, 0, 70, 50, true, true ) ;
        assertEquals( 30, e.w(), 1e-9 ) ;
        assertEquals( 40, e.x() - e.w() / 2, 1e-9 ) ;

        // Turned a quarter: its right side faces down
        Element t = DesignEditor.resized( well( 50, 50 ).withRotation( 90 ), 1, 0, 50, 70, true, true ) ;
        assertEquals( 30, t.w(), 1e-9 ) ;
        assertEquals( 40, t.shape().getBounds2D().getMinY(), 1e-6 ) ;
        assertEquals( 70, t.shape().getBounds2D().getMaxY(), 1e-6 ) ;
    }
}
