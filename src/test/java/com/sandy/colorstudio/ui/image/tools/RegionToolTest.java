package com.sandy.colorstudio.ui.image.tools;

import com.sandy.colorstudio.image.ImageDocument ;
import com.sandy.colorstudio.image.region.Region ;
import com.sandy.colorstudio.ui.image.ImageCanvas ;
import org.junit.Test ;

import javax.swing.SwingUtilities ;
import java.awt.event.InputEvent ;
import java.awt.event.MouseEvent ;
import java.awt.image.BufferedImage ;
import java.io.File ;
import java.util.ArrayList ;
import java.util.List ;

import static org.junit.Assert.* ;

/** Region tools on a 40 × 30 image at 100%, shown as a crop whose corner is file pixel (100, 50). */
public class RegionToolTest {

    private final ImageCanvas canvas = new ImageCanvas() ;
    private final List<Object[]> drawn = new ArrayList<>() ;

    public RegionToolTest() throws Exception {
        BufferedImage img = new BufferedImage( 40, 30, BufferedImage.TYPE_INT_RGB ) ;
        ImageDocument doc = ImageDocument.of( new File( "/photos/dusk.jpg" ), img ) ;
        SwingUtilities.invokeAndWait( () -> {
            canvas.setDocument( doc, img ) ;
            canvas.setOrigin( 100, 50 ) ;
            canvas.setSize( 40, 30 ) ;
        } ) ;
    }

    private RegionTool tool( RegionTool.Kind k ) {
        return new RegionTool( k, ( kind, r ) -> drawn.add( new Object[]{ kind, r } ), null ) ;
    }

    private MouseEvent at( int id, int x, int y, boolean alt ) {
        int mods = InputEvent.BUTTON1_DOWN_MASK | ( alt ? InputEvent.ALT_DOWN_MASK : 0 ) ;
        return new MouseEvent( canvas, id, 0, mods, x, y, 1, false, MouseEvent.BUTTON1 ) ;
    }

    private void drag( RegionTool t, boolean alt, int[]... pts ) {
        t.pressed( canvas, at( MouseEvent.MOUSE_PRESSED, pts[0][0], pts[0][1], alt ) ) ;
        for( int i = 1; i < pts.length; i++ ) t.dragged( canvas, at( MouseEvent.MOUSE_DRAGGED, pts[i][0], pts[i][1], alt ) ) ;
        int[] last = pts[ pts.length - 1 ] ;
        t.released( canvas, at( MouseEvent.MOUSE_RELEASED, last[0], last[1], alt ) ) ;
    }

    @Test
    public void aRegionDrawsARectangleInFilePixelsKeptOnTheImage() {
        drag( tool( RegionTool.Kind.OPERATE ), false, new int[]{ 5, 6 }, new int[]{ 20, 10 }, new int[]{ 60, 16 } ) ;
        assertEquals( 1, drawn.size() ) ;
        assertEquals( RegionTool.Kind.OPERATE, drawn.get( 0 )[0] ) ;
        assertEquals( new Region.Rect( 105, 56, 35, 10 ), drawn.get( 0 )[1] ) ;   // clamped at the right edge (x 140)
    }

    @Test
    public void selectDrawsALassoAndAClickClearsIt() {
        RegionTool t = tool( RegionTool.Kind.SELECT ) ;
        drag( t, false, new int[]{ 2, 2 }, new int[]{ 20, 2 }, new int[]{ 20, 20 }, new int[]{ 2, 20 } ) ;
        Region r = (Region) drawn.get( 0 )[1] ;
        assertTrue( r instanceof Region.Lasso ) ;
        assertEquals( new java.awt.Rectangle( 102, 52, 18, 18 ), r.bounds() ) ;

        drag( t, false, new int[]{ 5, 5 }, new int[]{ 6, 5 } ) ;          // a click
        assertNull( drawn.get( 1 )[1] ) ;
        assertTrue( t.escape( canvas ) ) ;                                 // Esc clears too
        assertNull( drawn.get( 2 )[1] ) ;
    }

    @Test
    public void optionSwapsRectangleAndLassoAndEscapeDropsADrag() {
        drag( tool( RegionTool.Kind.SELECT ), true, new int[]{ 1, 1 }, new int[]{ 11, 9 } ) ;
        assertEquals( new Region.Rect( 101, 51, 10, 8 ), drawn.get( 0 )[1] ) ;

        RegionTool p = tool( RegionTool.Kind.OPERATE ) ;
        p.pressed( canvas, at( MouseEvent.MOUSE_PRESSED, 1, 1, false ) ) ;
        p.dragged( canvas, at( MouseEvent.MOUSE_DRAGGED, 15, 15, false ) ) ;
        assertTrue( p.escape( canvas ) ) ;
        p.released( canvas, at( MouseEvent.MOUSE_RELEASED, 15, 15, false ) ) ;
        assertEquals( 1, drawn.size() ) ;                                  // nothing applied
        drag( p, false, new int[]{ 3, 3 }, new int[]{ 3, 4 } ) ;           // a click: clears the selection
        assertEquals( 2, drawn.size() ) ;
        assertNull( drawn.get( 1 )[1] ) ;
    }
}
