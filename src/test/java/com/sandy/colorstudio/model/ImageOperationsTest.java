package com.sandy.colorstudio.model;

import com.sandy.colorstudio.colorwheel.palette.PaletteManager ;
import com.sandy.colorstudio.core.palette.ColorRef ;
import com.sandy.colorstudio.image.ImageDocument ;
import com.sandy.colorstudio.image.pipeline.ImageOp ;
import com.sandy.colorstudio.image.pipeline.Pipeline ;
import com.sandy.colorstudio.image.region.Region ;
import com.sandy.colorstudio.model.event.ModelEvent ;
import org.junit.Test ;

import java.awt.image.BufferedImage ;
import java.io.File ;
import java.util.ArrayList ;
import java.util.List ;

import static org.junit.Assert.* ;

/** Image operations in the model: undoable, rendered in the background (here: by the test), sampled from. */
public class ImageOperationsTest {

    private final StudioModel model = new StudioModel() ;
    private final File photo = new File( "/photos/dusk.jpg" ) ;
    private final List<ModelEvent> events = new ArrayList<>() ;

    public ImageOperationsTest() throws Exception {
        model.setSupply( PaletteManager.fromDefaultConfig() ) ;
        model.openImage( photo ) ;
        model.imageLoaded( doc( photo ) ) ;
        model.addListener( events::add ) ;
    }

    /** 40 × 30: black left half, white right half. */
    private static ImageDocument doc( File f ) {
        BufferedImage img = new BufferedImage( 40, 30, BufferedImage.TYPE_INT_RGB ) ;
        for( int y = 0; y < 30; y++ ) for( int x = 0; x < 40; x++ ) img.setRGB( x, y, x < 20 ? 0x000000 : 0xFFFFFF ) ;
        return ImageDocument.of( f, img ) ;
    }

    /** What the UI does in the background: render what is pending and hand it over. */
    private void renderPending() {
        Pipeline p = model.getPendingRender().orElseThrow() ;
        model.imageRendered( p, model.getFullImageDocument().get().render( p, () -> false ).orElseThrow() ) ;
    }

    private Pipeline pipeline() {
        return model.getImageState().get().pipeline() ;
    }

    @Test
    public void aBlurIsRenderedThenShownAndTheSampleIsReadAgain() {
        model.sampleImage( 15, 10 ) ;                                  // black, near the edge
        assertEquals( "#000000", model.getImageSample().get().rgb().toHex() ) ;
        ImageDocument before = model.getImageDocument().get() ;

        model.blurImage( 3 ) ;
        assertEquals( List.of( new ImageOp.GlobalBlur( 3 ) ), pipeline().ops() ) ;
        assertTrue( model.getPendingRender().isPresent() ) ;
        assertSame( before, model.getImageDocument().get() ) ;         // the last result stays until the new one is ready

        renderPending() ;
        assertTrue( model.getPendingRender().isEmpty() ) ;
        assertNotSame( before, model.getImageDocument().get() ) ;
        assertFalse( "#000000".equals( model.getImageSample().get().rgb().toHex() ) ) ;   // sampled from the blurred pixels
        assertEquals( 40, model.getFullImageDocument().get().original().getWidth() ) ;
        assertEquals( 0x000000, model.getFullImageDocument().get().original().getRGB( 19, 10 ) & 0xFFFFFF ) ;
    }

    @Test
    public void eachOperationIsAnUndoStepOfTheImagesOwnHistory() {
        model.addToPalette( ColorRef.of( model.getSupply().getAll().get( 0 ).getName() ) ) ;   // a palette edit first
        model.blurImage( 2 ) ;
        model.pixelateImage( 4 ) ;
        assertEquals( 2, pipeline().size() ) ;
        assertSame( model.getImageCommands(), model.getUndoStack() ) ;   // the last edit was to the image
        assertEquals( "Undo Pixelate 4 px", model.getUndoStack().currentState().undoName() ) ;

        model.getUndoStack().undo() ;
        assertEquals( List.of( new ImageOp.GlobalBlur( 2 ) ), pipeline().ops() ) ;
        model.getUndoStack().undo() ;
        assertTrue( pipeline().isEmpty() ) ;
        assertTrue( model.getPendingRender().isEmpty() ) ;              // back to the file's pixels, at once
        assertSame( model.getFullImageDocument().get(), model.getImageDocument().get() ) ;
        model.getUndoStack().redo() ;
        assertEquals( 1, pipeline().size() ) ;

        model.setUndoTarget( StudioModel.UndoTarget.PALETTE ) ;
        assertSame( model.getCommands(), model.getUndoStack() ) ;
        assertEquals( 1, model.getPalette().size() ) ;
        model.getUndoStack().undo() ;                                   // the palette's edit, not the image's
        assertEquals( 0, model.getPalette().size() ) ;
        assertEquals( 1, pipeline().size() ) ;
        assertSame( model.getCommands(), model.getUndoStack() ) ;       // the palette can still redo
        model.getCommands().redo() ;
        model.getCommands().undo() ;
        model.loadPalette( model.getPalette(), "Fresh", null ) ;         // no palette history at all: falls back to the image
        assertSame( model.getImageCommands(), model.getUndoStack() ) ;
        assertTrue( events.stream().anyMatch( e -> e instanceof ModelEvent.UndoStateChanged u
                                                   && u.undoName().equals( "Undo Blur σ 2" ) ) ) ;
    }

    @Test
    public void theCropIsUndoableAndMovesTheSample() {
        model.sampleImage( 25, 12 ) ;
        model.setImageCrop( new ImageOp.Crop( 15, 10, 20, 15 ) ) ;
        assertEquals( 20, model.getImageDocument().get().width() ) ;     // a crop is quick: no waiting
        assertTrue( model.getPendingRender().isEmpty() ) ;
        assertEquals( new ImageState.Pixel( 10, 2 ), model.getImageState().get().sample() ) ;
        assertEquals( "Undo Crop to 20 × 15", model.getImageCommands().currentState().undoName() ) ;
        model.getImageCommands().undo() ;
        assertNull( model.getImageState().get().crop() ) ;
        assertEquals( 40, model.getImageDocument().get().width() ) ;
        assertEquals( new ImageState.Pixel( 25, 12 ), model.getImageState().get().sample() ) ;
    }

    @Test
    public void withACropAPendingBlurShowsTheCroppedPixelsMeanwhile() {
        model.setImageCrop( new ImageOp.Crop( 10, 0, 20, 30 ) ) ;
        model.blurImage( 2 ) ;
        model.setImageCrop( new ImageOp.Crop( 0, 0, 10, 10 ) ) ;        // a new crop under the blur
        assertEquals( 10, model.getImageDocument().get().width() ) ;    // right size at once, blur still to come
        assertTrue( model.getPendingRender().isPresent() ) ;
        renderPending() ;
        assertEquals( 10, model.getImageDocument().get().width() ) ;
    }

    @Test
    public void aStaleRenderIsIgnored() {
        model.blurImage( 2 ) ;
        Pipeline old = model.getPendingRender().get() ;
        ImageDocument oldResult = model.getFullImageDocument().get().render( old, () -> false ).get() ;
        model.pixelateImage( 5 ) ;
        ImageDocument shown = model.getImageDocument().get() ;
        model.imageRendered( old, oldResult ) ;
        assertSame( shown, model.getImageDocument().get() ) ;
        assertTrue( model.getPendingRender().isPresent() ) ;
    }

    @Test
    public void blurAndPixelateApplyToTheSelection() {
        Region r = new Region.Rect( 5, 5, 10, 10 ) ;
        model.setImageSelection( r ) ;
        assertEquals( r, model.getImageSelection().get() ) ;
        model.blurImage( 4 ) ;
        model.pixelateImage( 6 ) ;
        model.pixelateImage( 1 ) ;                                      // does nothing
        model.blurImage( 0 ) ;
        assertEquals( List.of( new ImageOp.RegionBlur( r, 4 ), new ImageOp.RegionPixelate( r, 6 ) ), pipeline().ops() ) ;
        model.setImageSelection( null ) ;
        model.blurImage( 1 ) ;
        assertEquals( new ImageOp.GlobalBlur( 1 ), pipeline().ops().get( 2 ) ) ;
        assertTrue( events.stream().anyMatch( e -> e instanceof ModelEvent.ImageSelectionChanged s && r.equals( s.region() ) ) ) ;
    }

    @Test
    public void resetKeepsTheCropAndIsOneStep() {
        model.setImageCrop( new ImageOp.Crop( 0, 0, 30, 30 ) ) ;
        model.blurImage( 2 ) ;
        model.pixelateImage( 3 ) ;
        model.resetImageOps() ;
        assertEquals( Pipeline.EMPTY.withCrop( new ImageOp.Crop( 0, 0, 30, 30 ) ), pipeline() ) ;
        model.getImageCommands().undo() ;
        assertEquals( 3, pipeline().size() ) ;
    }

    @Test
    public void aNewImageOrSavedPixelsStartAFreshHistory() {
        model.blurImage( 2 ) ;
        model.setImageSelection( new Region.Rect( 0, 0, 3, 3 ) ) ;
        File saved = new File( "/photos/dusk-edit.png" ) ;
        model.replaceImage( ImageDocument.of( saved, model.getImageDocument().get().original() ) ) ;
        assertTrue( pipeline().isEmpty() ) ;
        assertFalse( model.getImageCommands().canUndo() ) ;
        assertTrue( model.getImageSelection().isEmpty() ) ;

        model.blurImage( 2 ) ;
        model.openImage( new File( "/photos/other.jpg" ) ) ;
        assertTrue( pipeline().isEmpty() ) ;
        assertFalse( model.getImageCommands().canUndo() ) ;
    }

    @Test
    public void savedOperationsAreRenderedWhenThePixelsLoad() {
        Pipeline p = Pipeline.EMPTY.withCrop( new ImageOp.Crop( 10, 0, 20, 30 ) ).with( new ImageOp.GlobalPixelate( 5 ) ) ;
        model.restoreImage( new ImageState( photo, false, 0, false, p, 0, new ImageState.Pixel( 1, 1 ) ) ) ;
        model.imageLoaded( doc( photo ) ) ;
        assertEquals( 20, model.getImageDocument().get().width() ) ;     // the crop at once
        assertEquals( p, model.getPendingRender().get() ) ;               // the rest in the background
        renderPending() ;
        assertEquals( model.getImageDocument().get().original().getRGB( 0, 0 ), model.getImageDocument().get().original().getRGB( 4, 4 ) ) ;
        assertNotNull( model.getImageSample().orElse( null ) ) ;
    }

    @Test
    public void aSliderAdjustsTheSameAreasEffectAsOneUndoStep() {
        Region r = new Region.Rect( 5, 5, 10, 10 ) ;
        model.adjustBlur( 2 ) ;                                         // whole image
        model.setImageSelection( r ) ;
        model.adjustBlur( 3 ) ;                                         // the region: a new step
        model.adjustBlur( 6 ) ;                                         // the same region: changed, merged
        model.adjustBlur( 9 ) ;
        assertEquals( List.of( new ImageOp.GlobalBlur( 2 ), new ImageOp.RegionBlur( r, 9 ) ), pipeline().ops() ) ;
        assertEquals( "Undo Blur σ 9 (rectangle)", model.getImageCommands().currentState().undoName() ) ;

        model.adjustPixelate( 8 ) ;                                     // another effect on the region: added
        model.adjustBlur( 4 ) ;                                         // the blur changes in place, as its own step
        assertEquals( List.of( new ImageOp.GlobalBlur( 2 ), new ImageOp.RegionBlur( r, 4 ), new ImageOp.RegionPixelate( r, 8 ) ),
                      pipeline().ops() ) ;
        model.adjustPixelate( 1 ) ;                                     // 1 px takes the pixelation off
        assertEquals( 2, pipeline().size() ) ;
        assertEquals( "Undo Remove pixelation (rectangle)", model.getImageCommands().currentState().undoName() ) ;

        model.getImageCommands().undo() ;                               // the pixelation is back
        model.getImageCommands().undo() ;                               // blur 4 → 9
        model.getImageCommands().undo() ;                               // the pixelation goes
        model.getImageCommands().undo() ;                               // the whole region blur drag goes at once
        assertEquals( List.of( new ImageOp.GlobalBlur( 2 ) ), pipeline().ops() ) ;
        model.getImageCommands().redo() ;
        assertEquals( new ImageOp.RegionBlur( r, 9 ), pipeline().ops().get( 1 ) ) ;
    }

    @Test
    public void afterAnUndoAMovedSliderStartsANewStep() {
        model.adjustBlur( 3 ) ;
        model.adjustBlur( 5 ) ;
        model.getImageCommands().undo() ;
        assertTrue( pipeline().isEmpty() ) ;
        model.adjustBlur( 7 ) ;
        assertEquals( List.of( new ImageOp.GlobalBlur( 7 ) ), pipeline().ops() ) ;
        model.getImageCommands().undo() ;
        assertTrue( pipeline().isEmpty() ) ;
        assertFalse( model.getImageCommands().canUndo() ) ;
    }
}
