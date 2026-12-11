package com.sandy.colorstudio.model;

import com.sandy.colorstudio.colorwheel.palette.PaletteManager ;
import com.sandy.colorstudio.image.ImageDocument ;
import com.sandy.colorstudio.image.pipeline.ImageOp ;
import org.junit.Test ;

import java.awt.image.BufferedImage ;
import java.io.File ;

import static org.junit.Assert.* ;

public class ImageCropTest {

    private final StudioModel model = new StudioModel() ;
    private final File photo = new File( "/photos/dusk.jpg" ) ;

    public ImageCropTest() throws Exception {
        model.setSupply( PaletteManager.fromDefaultConfig() ) ;
    }

    /** 40 × 30: left half blue, right half white. */
    private ImageDocument doc( File f ) {
        BufferedImage img = new BufferedImage( 40, 30, BufferedImage.TYPE_INT_RGB ) ;
        for( int y = 0; y < 30; y++ ) for( int x = 0; x < 40; x++ ) img.setRGB( x, y, x < 20 ? 0x2A1BB3 : 0xFFFFFF ) ;
        return ImageDocument.of( f, img ) ;
    }

    @Test
    public void aCropIsLogicalAndTheSampleStaysOnTheSamePixel() {
        model.openImage( photo ) ;
        model.imageLoaded( doc( photo ) ) ;
        model.sampleImage( 25, 12 ) ;                                     // white

        model.setImageCrop( new ImageOp.Crop( 15, 10, 20, 15 ) ) ;
        ImageDocument d = model.getImageDocument().get() ;
        assertEquals( 20, d.width() ) ;
        assertEquals( 15, d.height() ) ;
        assertEquals( 40, model.getFullImageDocument().get().width() ) ;  // the file's pixels are untouched
        assertEquals( "#2A1BB3", d.sample( 2, 2 ).toHex() ) ;             // file pixel (17, 12)
        assertEquals( new ImageState.Pixel( 10, 2 ), model.getImageState().get().sample() ) ;
        assertEquals( "#FFFFFF", model.getImageSample().get().rgb().toHex() ) ;

        model.setImageCrop( new ImageOp.Crop( 0, 0, 10, 10 ) ) ;       // the sampled pixel is outside: cleared
        assertNull( model.getImageState().get().sample() ) ;
        assertTrue( model.getImageSample().isEmpty() ) ;

        model.setImageCrop( new ImageOp.Crop( 0, 0, 40, 30 ) ) ;       // the whole image: no crop
        assertNull( model.getImageState().get().crop() ) ;
        assertEquals( 40, model.getImageDocument().get().width() ) ;
    }

    @Test
    public void aSavedCropComesBackWhenThePixelsLoadUnlessItNoLongerFits() {
        model.restoreImage( new ImageState( photo, false, 0, false, new ImageOp.Crop( 5, 5, 10, 10 ),
                                            new ImageState.Pixel( 1, 1 ) ) ) ;
        model.imageLoaded( doc( photo ) ) ;
        assertEquals( 10, model.getImageDocument().get().width() ) ;
        assertEquals( "#2A1BB3", model.getImageSample().get().rgb().toHex() ) ;

        model.restoreImage( new ImageState( photo, false, 0, false, new ImageOp.Crop( 30, 0, 20, 10 ), null ) ) ;
        model.imageLoaded( doc( photo ) ) ;                                // the file is smaller than the crop now
        assertNull( model.getImageState().get().crop() ) ;
        assertEquals( 40, model.getImageDocument().get().width() ) ;
    }

    @Test
    public void savingTheCroppedPixelsToAFileDropsTheCrop() {
        model.openImage( photo ) ;
        model.imageLoaded( doc( photo ) ) ;
        model.setImageCrop( new ImageOp.Crop( 0, 0, 20, 30 ) ) ;
        File saved = new File( "/photos/dusk-crop.png" ) ;
        model.replaceImage( ImageDocument.of( saved, model.getImageDocument().get().original() ) ) ;
        assertNull( model.getImageState().get().crop() ) ;
        assertEquals( saved, model.getImageState().get().path() ) ;
        assertEquals( 20, model.getFullImageDocument().get().width() ) ;
    }

    @Test
    public void theLineSketchIsAViewThatFollowsANewImage() {
        model.openImage( photo ) ;
        model.imageLoaded( doc( photo ) ) ;
        model.setLineSketch( 7 ) ;
        assertEquals( 7, model.getImageState().get().lineSketch() ) ;
        model.sampleImage( 2, 2 ) ;                                       // the eyedropper still reads colours
        assertEquals( "#2A1BB3", model.getImageSample().get().rgb().toHex() ) ;
        model.openImage( new File( "/photos/next.jpg" ) ) ;
        assertTrue( model.getImageState().get().sketchOn() ) ;
        model.setLineSketch( 0 ) ;
        assertFalse( model.getImageState().get().sketchOn() ) ;
        try {
            model.setLineSketch( 11 ) ;
            fail( "detail 11 accepted" ) ;
        }
        catch( IllegalArgumentException expected ) {
            // 1–10 only
        }
    }
}
