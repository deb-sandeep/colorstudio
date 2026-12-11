package com.sandy.colorstudio.ui.image.tools;

import com.sandy.colorstudio.ui.image.CropRatios ;
import com.sandy.colorstudio.ui.image.CropRatios.Ratio ;
import com.sandy.colorstudio.ui.image.ImageCanvas ;
import org.junit.Test ;

import javax.swing.AbstractButton ;
import java.awt.Component ;
import java.awt.Container ;
import java.awt.Rectangle ;
import java.awt.event.InputEvent ;
import java.awt.event.MouseEvent ;
import java.util.ArrayList ;
import java.util.List ;

import static org.junit.Assert.* ;

/** The crop rectangle's geometry, driven with mouse events on a canvas at 100%. */
public class CropToolTest {

    private final List<Object[]> applied = new ArrayList<>() ;
    private final CropTool tool = new CropTool( new CropTool.Host() {
        @Override public void applyCrop( Rectangle crop, boolean toFile ) { applied.add( new Object[]{ crop, toFile } ) ; }
        @Override public void editCropRatios() {}
        @Override public void cancelCrop() {}
    }, CropRatios.DEFAULTS ) ;
    private final ImageCanvas canvas = new ImageCanvas() ;

    private void drag( int x0, int y0, int x1, int y1 ) {
        tool.pressed( canvas, event( MouseEvent.MOUSE_PRESSED, x0, y0, 1 ) ) ;
        tool.dragged( canvas, event( MouseEvent.MOUSE_DRAGGED, ( x0 + x1 ) / 2, ( y0 + y1 ) / 2, 0 ) ) ;
        tool.dragged( canvas, event( MouseEvent.MOUSE_DRAGGED, x1, y1, 0 ) ) ;
        tool.released( canvas, event( MouseEvent.MOUSE_RELEASED, x1, y1, 1 ) ) ;
    }

    private MouseEvent event( int id, int x, int y, int clicks ) {
        return new MouseEvent( canvas, id, 0, InputEvent.BUTTON1_DOWN_MASK, x, y, clicks, false, MouseEvent.BUTTON1 ) ;
    }

    /** Clicks the column's button with this text. */
    private void click( String text ) {
        AbstractButton b = find( tool.controls(), text ) ;
        assertNotNull( text, b ) ;
        b.doClick() ;
    }

    private static AbstractButton find( Container c, String text ) {
        for( Component k : c.getComponents() ) {
            if( k instanceof AbstractButton b && text.equals( b.getName() ) ) return b ;
            if( k instanceof Container inner ) {
                AbstractButton b = find( inner, text ) ;
                if( b != null ) return b ;
            }
        }
        return null ;
    }

    @Test
    public void startsFromTheWholeImageOrTheCurrentCrop() {
        tool.begin( 400, 300, null ) ;
        assertEquals( new Rectangle( 0, 0, 400, 300 ), tool.crop() ) ;
        tool.begin( 400, 300, new Rectangle( 10, 20, 100, 50 ) ) ;
        assertEquals( new Rectangle( 10, 20, 100, 50 ), tool.crop() ) ;
    }

    @Test
    public void freeEdgesAndCornersResizeAndTheInsideMoves() {
        tool.begin( 400, 300, new Rectangle( 100, 100, 100, 70 ) ) ;   // no preset's shape: Free
        drag( 200, 150, 250, 150 ) ;                                   // right edge
        assertEquals( new Rectangle( 100, 100, 150, 70 ), tool.crop() ) ;
        drag( 100, 100, 80, 60 ) ;                                     // top-left corner
        assertEquals( new Rectangle( 80, 60, 170, 110 ), tool.crop() ) ;
        drag( 150, 150, 500, 150 ) ;                                   // move: stops at the image's edge
        assertEquals( new Rectangle( 230, 60, 170, 110 ), tool.crop() ) ;
    }

    @Test
    public void aRatioKeepsItsShapeWhileTheCornersScale() {
        tool.begin( 400, 300, new Rectangle( 0, 0, 400, 300 ) ) ;     // 4:3 already: chosen for it
        tool.controls() ;
        click( "1:1" ) ;
        Rectangle sq = tool.crop() ;
        assertEquals( sq.width, sq.height ) ;
        assertTrue( sq.width <= 300 ) ;

        drag( sq.x + sq.width, sq.y + sq.height, sq.x + sq.width - 100, sq.y + sq.height - 10 ) ;   // bottom-right in
        Rectangle r = tool.crop() ;
        assertEquals( sq.x, r.x ) ;
        assertEquals( sq.y, r.y ) ;
        assertEquals( r.width, r.height ) ;
        assertEquals( sq.width - 10, r.width ) ;                      // the larger of the two sizes the pointer asks for

        click( "3:2" ) ;
        click( "Turn" ) ;                                              // 2:3
        Rectangle t = tool.crop() ;
        assertEquals( 2.0 / 3, t.width / (double) t.height, 0.02 ) ;
        drag( t.x + t.width, t.y, t.x + t.width + 500, t.y - 500 ) ;  // top-right out: limited by the image, shape kept
        Rectangle big = tool.crop() ;
        assertEquals( 2.0 / 3, big.width / (double) big.height, 0.02 ) ;
        assertTrue( big.x >= 0 && big.y >= 0 && big.x + big.width <= 400 && big.y + big.height <= 300 ) ;
    }

    @Test
    public void dragOutsideDrawsANewRectangle() {
        tool.begin( 400, 300, new Rectangle( 0, 0, 50, 35 ) ) ;       // Free
        drag( 300, 250, 200, 100 ) ;                                   // up and to the left
        assertEquals( new Rectangle( 200, 100, 100, 150 ), tool.crop() ) ;
    }

    @Test
    public void cropAndDoubleClickApply() {
        tool.begin( 400, 300, new Rectangle( 10, 10, 100, 100 ) ) ;
        tool.controls() ;
        click( "Crop" ) ;
        assertEquals( new Rectangle( 10, 10, 100, 100 ), applied.get( 0 )[0] ) ;
        assertEquals( false, applied.get( 0 )[1] ) ;
        tool.pressed( canvas, event( MouseEvent.MOUSE_PRESSED, 50, 50, 2 ) ) ;
        assertEquals( 2, applied.size() ) ;
    }

    @Test
    public void aCropOfAPresetShapeSelectsThatPreset() {
        tool.begin( 400, 300, new Rectangle( 0, 0, 300, 200 ) ) ;   // 3:2
        tool.controls() ;
        assertTrue( find( tool.controls(), "3:2" ).isSelected() ) ;
        tool.setRatios( List.of( new Ratio( 1, 1 ) ) ) ;               // that preset removed: Free
        assertTrue( find( tool.controls(), "Free" ).isSelected() ) ;
    }
}
