package com.sandy.colorstudio.ui.image.tools;

import com.sandy.colorstudio.colorwheel.palette.PaletteManager ;
import com.sandy.colorstudio.image.ImageDocument ;
import com.sandy.colorstudio.model.ImageSample ;
import com.sandy.colorstudio.model.StudioModel ;
import com.sandy.colorstudio.model.Target ;
import com.sandy.colorstudio.model.event.ModelEvent ;
import com.sandy.colorstudio.ui.image.ImageCanvas ;
import org.junit.Test ;

import javax.swing.SwingUtilities ;
import java.awt.event.InputEvent ;
import java.awt.event.MouseEvent ;
import java.awt.image.BufferedImage ;
import java.io.File ;

import static org.junit.Assert.* ;

/** The eyedropper on a 40 × 30 image at 100%: left half blue, right half white. */
public class EyedropperToolTest {

    private final StudioModel    model  = new StudioModel() ;
    private final ImageCanvas    canvas = new ImageCanvas() ;
    private final EyedropperTool tool   = new EyedropperTool( model ) ;
    private int targetChanges ;

    public EyedropperToolTest() throws Exception {
        model.setSupply( PaletteManager.fromDefaultConfig() ) ;
        File f = new File( "/photos/dusk.jpg" ) ;
        BufferedImage img = new BufferedImage( 40, 30, BufferedImage.TYPE_INT_RGB ) ;
        for( int y = 0; y < 30; y++ ) for( int x = 0; x < 40; x++ ) img.setRGB( x, y, x < 20 ? 0x2A1BB3 : 0xFFFFFF ) ;
        model.openImage( f ) ;
        ImageDocument doc = ImageDocument.of( f, img ) ;
        model.imageLoaded( doc ) ;
        model.addListener( e -> {
            if( e instanceof ModelEvent.ImageSampleChanged s ) canvas.setSample( s.sample() ) ;
            if( e instanceof ModelEvent.TargetChanged ) targetChanges++ ;
        } ) ;
        SwingUtilities.invokeAndWait( () -> {
            canvas.setDocument( doc, img ) ;
            canvas.setSize( 40, 30 ) ;
        } ) ;
    }

    private MouseEvent at( int id, int x, int y ) {
        return new MouseEvent( canvas, id, 0, InputEvent.BUTTON1_DOWN_MASK, x, y, 1, false, MouseEvent.BUTTON1 ) ;
    }

    private void click( int x, int y ) {
        tool.pressed( canvas, at( MouseEvent.MOUSE_PRESSED, x, y ) ) ;
        tool.released( canvas, at( MouseEvent.MOUSE_RELEASED, x, y ) ) ;
    }

    private ImageSample sample() {
        return model.getImageSample().orElseThrow() ;
    }

    @Test
    public void aClickSamplesAndMakesTheTarget() {
        click( 5, 5 ) ;
        assertEquals( 5, sample().x() ) ;
        Target t = model.getTarget().orElseThrow() ;
        assertEquals( Target.Source.IMAGE, t.source() ) ;
        assertEquals( "#2A1BB3", t.rgb().toHex() ) ;
    }

    @Test
    public void clickingElsewhereMatchesTheNewSpot() {
        click( 5, 5 ) ;
        click( 30, 20 ) ;
        assertEquals( 30, sample().x() ) ;
        assertEquals( "#FFFFFF", model.getTarget().orElseThrow().rgb().toHex() ) ;
    }

    @Test
    public void draggingTheMarkerMovesItWithoutAJumpAndMatchesOnRelease() {
        click( 10, 10 ) ;
        int before = targetChanges ;
        assertTrue( canvas.isOnSampleMarker( new java.awt.Point( 12, 10 ) ) ) ;
        tool.pressed( canvas, at( MouseEvent.MOUSE_PRESSED, 12, 10 ) ) ;     // grab 2 px right of centre
        assertEquals( "grabbing doesn't move it", 10, sample().x() ) ;
        tool.dragged( canvas, at( MouseEvent.MOUSE_DRAGGED, 22, 14 ) ) ;
        tool.dragged( canvas, at( MouseEvent.MOUSE_DRAGGED, 32, 18 ) ) ;
        assertEquals( 30, sample().x() ) ;                                       // keeps the grab offset
        assertEquals( 18, sample().y() ) ;
        assertEquals( "the target waits for the release", before, targetChanges ) ;
        tool.released( canvas, at( MouseEvent.MOUSE_RELEASED, 32, 18 ) ) ;
        assertEquals( before + 1, targetChanges ) ;
        assertEquals( "#FFFFFF", model.getTarget().orElseThrow().rgb().toHex() ) ;
    }

    @Test
    public void aDragPastTheEdgeStopsAtIt() {
        click( 10, 10 ) ;
        tool.pressed( canvas, at( MouseEvent.MOUSE_PRESSED, 10, 10 ) ) ;
        tool.dragged( canvas, at( MouseEvent.MOUSE_DRAGGED, 500, -40 ) ) ;
        tool.released( canvas, at( MouseEvent.MOUSE_RELEASED, 500, -40 ) ) ;
        assertEquals( 39, sample().x() ) ;
        assertEquals( 0, sample().y() ) ;
    }

    @Test
    public void aPressBesideTheImageDoesNothing() {
        canvas.setSize( 100, 100 ) ;   // the canvas stretches to fill a larger view
        click( 80, 80 ) ;
        assertTrue( model.getImageSample().isEmpty() ) ;
        assertTrue( model.getTarget().isEmpty() ) ;
    }
}
