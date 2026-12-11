package com.sandy.colorstudio.model;

import com.sandy.colorstudio.colorwheel.palette.PaletteManager ;
import com.sandy.colorstudio.image.ImageDocument ;
import com.sandy.colorstudio.model.event.ModelEvent ;
import org.junit.Test ;

import java.awt.image.BufferedImage ;
import java.io.File ;
import java.util.ArrayList ;
import java.util.List ;

import static org.junit.Assert.* ;

public class ImageSamplingTest {

    private final StudioModel model = new StudioModel() ;
    private final File photo = new File( "/photos/dusk.jpg" ) ;

    public ImageSamplingTest() throws Exception {
        model.setSupply( PaletteManager.fromDefaultConfig() ) ;
    }

    private ImageDocument doc( File f, int rgb ) {
        BufferedImage img = new BufferedImage( 40, 30, BufferedImage.TYPE_INT_RGB ) ;
        for( int y = 0; y < 30; y++ ) for( int x = 0; x < 40; x++ ) img.setRGB( x, y, x < 20 ? rgb : 0xFFFFFF ) ;
        return ImageDocument.of( f, img ) ;
    }

    @Test
    public void sampleAndMatch() {
        List<ModelEvent> events = new ArrayList<>() ;
        model.addListener( events::add ) ;
        model.openImage( photo ) ;
        model.sampleImage( 5, 5 ) ;                        // no pixels yet: ignored
        assertTrue( model.getImageSample().isEmpty() ) ;

        model.imageLoaded( doc( photo, 0x2A1BB3 ) ) ;
        model.sampleImage( 5, 5 ) ;
        assertEquals( "#2A1BB3", model.getImageSample().get().rgb().toHex() ) ;
        assertEquals( "Ultramarine", model.nearestSupplyPaint( model.getImageSample().get().rgb() ).get().name() ) ;
        assertTrue( model.nearestPaletteColour( model.getImageSample().get().rgb() ).isEmpty() ) ;   // empty palette

        model.sampleImage( 500, -3 ) ;                    // clamped to the image
        assertEquals( 39, model.getImageSample().get().x() ) ;
        assertEquals( 0, model.getImageSample().get().y() ) ;

        model.sampleImage( 5, 5 ) ;
        assertTrue( model.matchSample() ) ;
        Target t = model.getTarget().get() ;
        assertEquals( Target.Source.IMAGE, t.source() ) ;
        assertEquals( "#2A1BB3", t.rgb().toHex() ) ;
        assertTrue( events.stream().anyMatch( e -> e instanceof ModelEvent.TargetChanged ) ) ;
    }

    @Test
    public void aStaleLoadIsIgnoredAndASavedSampleComesBack() {
        model.restoreImage( new ImageState( photo, true, new ImageState.Pixel( 30, 10 ) ) ) ;
        model.imageLoaded( doc( new File( "/photos/other.jpg" ), 0 ) ) ;   // the user picked another file meanwhile
        assertTrue( model.getImageDocument().isEmpty() ) ;

        model.imageLoaded( doc( photo, 0x2A1BB3 ) ) ;
        assertEquals( "#FFFFFF", model.getImageSample().get().rgb().toHex() ) ;   // (30, 10) is in the white half
        assertTrue( model.getImageState().get().valueView() ) ;

        model.openImage( new File( "/photos/next.jpg" ) ) ;   // another image: sample cleared, value view kept
        assertTrue( model.getImageSample().isEmpty() ) ;
        assertNull( model.getImageState().get().sample() ) ;
        assertTrue( model.getImageState().get().valueView() ) ;

        model.clearImage() ;
        assertTrue( model.getImageState().isEmpty() ) ;
    }

    @Test
    public void aSampleOutsideASmallerImageIsDropped() {
        model.restoreImage( new ImageState( photo, false, new ImageState.Pixel( 400, 400 ) ) ) ;
        model.imageLoaded( doc( photo, 0 ) ) ;
        assertTrue( model.getImageSample().isEmpty() ) ;
        assertNull( model.getImageState().get().sample() ) ;
    }

    @Test
    public void replacingTheImageKeepsSettingsAndRereadsTheSample() {
        model.openImage( photo ) ;
        model.imageLoaded( doc( photo, 0x2A1BB3 ) ) ;
        model.setValueView( true ) ;
        model.sampleImage( 5, 5 ) ;
        model.matchSample() ;
        Target before = model.getTarget().get() ;

        File saved = new File( "/photos/dusk-values3.png" ) ;
        model.replaceImage( doc( saved, 0x404040 ) ) ;
        ImageState s = model.getImageState().get() ;
        assertEquals( saved, s.path() ) ;
        assertTrue( s.valueView() ) ;
        assertEquals( new ImageState.Pixel( 5, 5 ), s.sample() ) ;
        assertEquals( "#404040", model.getImageSample().get().rgb().toHex() ) ;
        assertSame( saved, model.getImageDocument().get().source() ) ;
        assertEquals( before, model.getTarget().get() ) ;              // the target stays
    }

    @Test
    public void withTheValueStudyOnTheEyedropperReadsTheGroupMedian() {
        // Left half: a dark of mostly ultramarine with a few near-blacks; right half white
        BufferedImage img = new BufferedImage( 40, 30, BufferedImage.TYPE_INT_RGB ) ;
        for( int y = 0; y < 30; y++ ) for( int x = 0; x < 40; x++ ) {
            img.setRGB( x, y, x >= 20 ? 0xFFFFFF : y < 4 ? 0x0A0A0A : 0x2A1BB3 ) ;
        }
        model.openImage( photo ) ;
        model.imageLoaded( ImageDocument.of( photo, img ) ) ;
        model.sampleImage( 5, 1 ) ;                                   // a near-black pixel
        assertEquals( "#0A0A0A", model.getImageSample().get().rgb().toHex() ) ;
        assertNull( model.getImageSample().get().valueGroup() ) ;

        model.setValueStudy( 2 ) ;                                    // the sample is read again
        assertEquals( 2, model.getImageState().get().valueStudy() ) ;
        ImageSample s = model.getImageSample().get() ;
        assertEquals( "#2A1BB3", s.rgb().toHex() ) ;                  // the dark group's median
        assertEquals( "Dark (1 of 2)", s.valueGroup() ) ;
        assertTrue( model.getTarget().isEmpty() ) ;                   // toggling doesn't set a target

        model.matchSample() ;
        assertEquals( "Value study: Dark (1 of 2) at 5, 1", model.getTarget().get().label() ) ;

        model.sampleImage( 30, 10 ) ;
        assertEquals( "#FFFFFF", model.getImageSample().get().rgb().toHex() ) ;
        assertEquals( "Light (2 of 2)", model.getImageSample().get().valueGroup() ) ;

        model.setValueStudy( 0 ) ;
        model.sampleImage( 5, 1 ) ;
        assertEquals( "#0A0A0A", model.getImageSample().get().rgb().toHex() ) ;
    }

    @Test
    public void aNewImageKeepsTheValueStudy() {
        model.openImage( photo ) ;
        model.setValueStudy( 5 ) ;
        model.openImage( new File( "/photos/other.jpg" ) ) ;
        assertEquals( 5, model.getImageState().get().valueStudy() ) ;
    }
}
