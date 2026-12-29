package com.sandy.colorstudio.ui;

import com.sandy.colorstudio.colorwheel.HueFamily ;
import com.sandy.colorstudio.colorwheel.palette.PaletteManager ;
import com.sandy.colorstudio.core.mixing.OptimalMixSearch ;
import com.sandy.colorstudio.core.palette.ColorRef ;
import com.sandy.colorstudio.io.PaletteFile ;
import com.sandy.colorstudio.io.SessionFile ;
import com.sandy.colorstudio.model.MixingState ;
import com.sandy.colorstudio.model.SearchSettings ;
import com.sandy.colorstudio.model.StudioModel ;
import com.sandy.colorstudio.model.Target ;
import com.sandy.colorstudio.model.ViewSettings ;
import com.sandy.colorstudio.model.event.ModelEvent ;
import org.junit.After ;
import org.junit.Test ;

import java.io.File ;
import java.util.ArrayList ;
import java.util.List ;
import java.util.Set ;

import static org.junit.Assert.* ;

/** Save a session from one model, open it in a fresh one: the same working state comes back. */
public class SessionRoundTripTest {

    private final File root = java.nio.file.Files.createTempDirectory( "session-test" ).toFile() ;

    public SessionRoundTripTest() throws java.io.IOException {}

    @After
    public void cleanUp() throws java.io.IOException {
        try( var paths = java.nio.file.Files.walk( root.toPath() ) ) {
            paths.sorted( java.util.Comparator.reverseOrder() ).forEach( q -> q.toFile().delete() ) ;
        }
    }

    private static StudioModel newModel() throws Exception {
        StudioModel m = new StudioModel() ;
        m.setSupply( PaletteManager.fromDefaultConfig() ) ;
        return m ;
    }

    @Test
    public void savingAndReopeningGivesBackTheSameState() throws Exception {
        StudioModel a = newModel() ;
        a.addToPalette( ColorRef.of( "Ultramarine" ) ) ;
        a.addToPalette( ColorRef.of( "Burnt Sienna" ) ) ;
        a.addToMix( ColorRef.of( "Ultramarine" ) ) ;
        a.addToMix( ColorRef.of( "Burnt Sienna" ) ) ;
        a.addToMix( ColorRef.of( "Burnt Sienna" ) ) ;
        String mixId = a.addLiveMixToPalette() ;                 // a saved mix, now being edited
        a.addToMix( ColorRef.of( "Cadmium Yellow" ) ) ;            // paint not in the palette, in the pane
        a.setMixing( a.getMixing().withStrength( 0.45 ).withName( "Dusk" ) ) ;
        a.setView( a.getView().withFillMode( ViewSettings.FillMode.LIGHTNESS_SLICE ).withLabels( ViewSettings.LabelMode.PALETTE )
                    .withPaletteSort( ViewSettings.PaletteSort.R ) ) ;
        a.setFilter( a.getFilter().withFamilies( Set.of( HueFamily.BLUE, HueFamily.ORANGE ) ).withMinR( 0.25 ) ) ;
        a.setSearchSettings( new SearchSettings( 2, false, true ) ) ;
        a.setTarget( Target.atWheel( 0.4, 160, 0.48 ) ) ;
        a.setSelection( "Burnt Sienna" ) ;

        File palette = new File( root, "dusk.palette.json" ) ;
        PaletteFile.write( palette, "dusk", a.getPalette() ) ;
        a.paletteSaved( "dusk", palette ) ;
        File session = new File( root, "study.session.json" ) ;
        SessionFile.Session saved = SessionDocument.capture( a ) ;
        SessionFile.write( session, saved ) ;

        // Open in a fresh model, as SessionDocument.open does
        StudioModel b = newModel() ;
        List<ModelEvent> events = new ArrayList<>() ;
        b.addListener( e -> events.add( e ) ) ;
        boolean[] restoringDuringTarget = { false } ;
        b.addListener( e -> { if( e instanceof ModelEvent.TargetChanged ) restoringDuringTarget[0] = b.isRestoring() ; } ) ;
        SessionFile.Session read = SessionFile.read( session ) ;
        PaletteFile.Loaded loaded = PaletteFile.read( new File( read.paletteFile() ), id -> b.findPaint( id ).isPresent() ) ;
        b.loadPalette( loaded.palette(), loaded.name(), new File( read.paletteFile() ) ) ;
        SessionDocument.restore( b, read ) ;

        assertEquals( saved, SessionDocument.capture( b ) ) ;
        assertEquals( a.getMixing(), b.getMixing() ) ;
        assertEquals( mixId, b.getMixing().editingMixId() ) ;
        assertEquals( a.getLiveMix().get().rgb().toHex(), b.getLiveMix().get().rgb().toHex() ) ;
        assertEquals( a.getTarget().get().placement(), b.getTarget().get().placement() ) ;
        assertEquals( a.getTarget().get().rgb().toHex(), b.getTarget().get().rgb().toHex() ) ;
        assertEquals( a.getView(), b.getView() ) ;
        assertEquals( a.getFilter(), b.getFilter() ) ;
        assertEquals( "Burnt Sienna", b.getSelection() ) ;
        assertTrue( "the restored target must not start a search", restoringDuringTarget[0] ) ;
        assertTrue( b.getSearchResults().isEmpty() ) ;
    }

    @Test
    public void aTypedTargetKeepsItsExactColour() throws Exception {
        StudioModel a = newModel() ;
        a.setTarget( Target.ofHex( "#3A6E8F" ) ) ;
        StudioModel b = newModel() ;
        SessionDocument.restore( b, SessionDocument.capture( a ) ) ;
        assertEquals( "#3A6E8F", b.getTarget().get().rgb().toHex() ) ;
        assertEquals( Target.Source.HEX, b.getTarget().get().source() ) ;
    }

    @Test
    public void mixesMissingFromThePaletteLeaveThePane() throws Exception {
        StudioModel a = newModel() ;
        a.addToMix( ColorRef.of( "Ultramarine" ) ) ;
        a.addToMix( ColorRef.of( "Burnt Sienna" ) ) ;
        String mixId = a.addLiveMixToPalette() ;
        a.clearMixing() ;
        a.addToMix( ColorRef.of( mixId ) ) ;
        a.addToMix( ColorRef.of( "Cadmium Yellow" ) ) ;

        StudioModel b = newModel() ;   // its palette doesn't have the mix
        SessionDocument.restore( b, SessionDocument.capture( a ) ) ;
        assertEquals( 1, b.getMixing().ingredients().size() ) ;
        assertEquals( "Cadmium Yellow", b.getMixing().ingredients().get( 0 ).ref().id() ) ;
    }

    @Test
    public void unknownNamesFallBackToDefaults() throws Exception {
        StudioModel b = newModel() ;
        SessionDocument.restore( b, new SessionFile.Session( null, null, null, null,
                new SessionFile.View( "FROM_THE_FUTURE", 0.7, false, true, "NOPE", 0.5, "NOPE" ),
                new SessionFile.Filter( "", List.of( "BLUE", "PLAID" ), 0, -180, 180 ), "No such paint", null ) ) ;
        assertEquals( ViewSettings.DEFAULT.fillMode(), b.getView().fillMode() ) ;
        assertEquals( 0.5, b.getView().sliceLightness(), 1e-9 ) ;
        assertEquals( Set.of( HueFamily.BLUE ), b.getFilter().families() ) ;
        assertNull( b.getSelection() ) ;
    }

    @Test
    public void olderSessionsKeepTheirLabelsSetting() throws Exception {
        for( boolean on : new boolean[]{ true, false } ) {
            StudioModel b = newModel() ;
            SessionDocument.restore( b, new SessionFile.Session( null, null, null, null,
                    new SessionFile.View( "GAMUT", 1, on, true, "THETA", 0.5, null ), null, null, null ) ) ;
            assertEquals( on ? ViewSettings.LabelMode.ALL : ViewSettings.LabelMode.OFF, b.getView().labels() ) ;
        }
    }

    @Test
    public void theLastSearchComesBack() throws Exception {
        StudioModel a = newModel() ;
        a.addToMix( ColorRef.of( "Ultramarine" ) ) ;                 // what the pane held before searching
        a.setMixing( a.getMixing().withName( "My try" ) ) ;
        MixingState mine = a.getMixing() ;
        a.setTarget( Target.ofHex( "#6B7A55" ) ) ;                    // (setting a target keeps the pane)
        a.setMixing( mine ) ;
        List<OptimalMixSearch.Result> found = a.newSearch().get().search( a.getTarget().get().rgb(), 4, () -> false, p -> {} ) ;
        a.searchFinished( found ) ;                                   // fills the pane with the best
        a.applySearchResult( found.get( 1 ) ) ;                       // then the user picks another

        StudioModel b = newModel() ;
        SessionDocument.restore( b, SessionFile.read( write( SessionDocument.capture( a ) ) ) ) ;

        assertEquals( found.size(), b.getSearchResults().size() ) ;
        for( int i = 0; i < found.size(); i++ ) {
            assertEquals( found.get( i ).recipe(), b.getSearchResults().get( i ).recipe() ) ;
            assertEquals( found.get( i ).color().rgb().toHex(), b.getSearchResults().get( i ).color().rgb().toHex() ) ;
            assertEquals( found.get( i ).deltaE(), b.getSearchResults().get( i ).deltaE(), 1e-9 ) ;
        }
        assertEquals( a.getMixing(), b.getMixing() ) ;
        assertTrue( b.canRestoreMixBeforeSearch() ) ;
        b.restoreMixBeforeSearch() ;
        assertEquals( mine, b.getMixing() ) ;
    }

    @Test
    public void layoutIsSavedButIsNotAnUnsavedChange() throws Exception {
        SessionFile.Layout l = new SessionFile.Layout( "DARK", 0.37, 340, 170, 0.48 ) ;
        SessionFile.Session s = SessionDocument.capture( newModel() ).withLayout( l ) ;
        assertEquals( l, SessionFile.read( write( s ) ).layout() ) ;
        assertEquals( s.withoutPresentation(), s.withLayout( null ).withoutPresentation() ) ;
    }

    private File write( SessionFile.Session s ) throws Exception {
        File f = File.createTempFile( "roundtrip", SessionFile.EXTENSION, root ) ;
        SessionFile.write( f, s ) ;
        return f ;
    }

    @Test
    public void theImageComesBackRelativeToTheSession() throws Exception {
        StudioModel a = newModel() ;
        File photo = new File( new File( root, "photos" ), "dusk.jpg" ) ;
        a.restoreImage( new com.sandy.colorstudio.model.ImageState(
                photo, true, new com.sandy.colorstudio.model.ImageState.Pixel( 120, 45 ) ) ) ;
        File f = write( SessionDocument.capture( a ) ) ;
        assertTrue( java.nio.file.Files.readString( f.toPath() ).contains( "\"path\" : \"photos" + File.separator + "dusk.jpg\"" ) ) ;

        StudioModel b = newModel() ;
        SessionDocument.restore( b, SessionFile.read( f ) ) ;
        assertEquals( a.getImageState(), b.getImageState() ) ;

        StudioModel c = newModel() ;   // a session without an image closes the open one
        c.openImage( photo ) ;
        SessionDocument.restore( c, SessionDocument.capture( newModel() ) ) ;
        assertTrue( c.getImageState().isEmpty() ) ;
    }

    @Test
    public void theValueStudyIsPartOfTheSession() throws Exception {
        StudioModel a = newModel() ;
        File photo = new File( root, "study.png" ) ;
        a.restoreImage( new com.sandy.colorstudio.model.ImageState( photo, false, 4, null ) ) ;
        SessionFile.Session s = SessionDocument.capture( a ) ;
        assertEquals( Integer.valueOf( 4 ), s.image().valueStudy() ) ;

        StudioModel b = newModel() ;
        SessionDocument.restore( b, SessionFile.read( write( s ) ) ) ;
        assertEquals( 4, b.getImageState().get().valueStudy() ) ;

        a.setValueStudy( 0 ) ;   // turning it off is an unsaved change, and is written as absent
        SessionFile.Session off = SessionDocument.capture( a ) ;
        assertFalse( s.withoutPresentation().equals( off.withoutPresentation() ) ) ;
        assertNull( off.image().valueStudy() ) ;
    }

    @Test
    public void whetherTheGridShowsIsPartOfTheSession() throws Exception {
        StudioModel a = newModel() ;
        File photo = new File( root, "grid.png" ) ;
        a.openImage( photo ) ;
        a.setImageGrid( true ) ;
        SessionFile.Session s = SessionDocument.capture( a ) ;
        assertEquals( Boolean.TRUE, s.image().grid() ) ;

        StudioModel b = newModel() ;
        SessionDocument.restore( b, SessionFile.read( write( s ) ) ) ;
        assertTrue( b.getImageState().get().grid() ) ;

        a.setImageGrid( false ) ;   // hiding it is an unsaved change, and is written as absent
        SessionFile.Session off = SessionDocument.capture( a ) ;
        assertFalse( s.withoutPresentation().equals( off.withoutPresentation() ) ) ;
        assertNull( off.image().grid() ) ;

        a.setImageGrid( true ) ;
        a.openImage( new File( root, "other.png" ) ) ;   // another image keeps the grid showing
        assertTrue( a.getImageState().get().grid() ) ;
    }

    @Test
    public void theCropIsPartOfTheSession() throws Exception {
        StudioModel a = newModel() ;
        File photo = new File( root, "crop.png" ) ;
        a.restoreImage( new com.sandy.colorstudio.model.ImageState(
                photo, false, 0, false, new com.sandy.colorstudio.image.pipeline.ImageOp.Crop( 3, 4, 50, 60 ), null ) ) ;
        SessionFile.Session s = SessionDocument.capture( a ) ;
        assertEquals( new SessionFile.CropData( 3, 4, 50, 60 ), s.image().crop() ) ;

        StudioModel b = newModel() ;
        SessionDocument.restore( b, SessionFile.read( write( s ) ) ) ;
        assertEquals( a.getImageState(), b.getImageState() ) ;
    }

    @Test
    public void theLineSketchIsPartOfTheSession() throws Exception {
        StudioModel a = newModel() ;
        a.openImage( new File( root, "sketch.png" ) ) ;
        a.setLineSketch( 3 ) ;
        SessionFile.Session s = SessionDocument.capture( a ) ;
        assertEquals( Integer.valueOf( 3 ), s.image().lineSketch() ) ;

        StudioModel b = newModel() ;
        SessionDocument.restore( b, SessionFile.read( write( s ) ) ) ;
        assertEquals( 3, b.getImageState().get().lineSketch() ) ;

        a.setLineSketch( 0 ) ;   // off: an unsaved change, written as absent
        SessionFile.Session off = SessionDocument.capture( a ) ;
        assertFalse( s.withoutPresentation().equals( off.withoutPresentation() ) ) ;
        assertNull( off.image().lineSketch() ) ;
    }

    @Test
    public void theOperationsArePartOfTheSession() throws Exception {
        StudioModel a = newModel() ;
        File photo = new File( root, "ops.png" ) ;
        com.sandy.colorstudio.image.pipeline.Pipeline p =
                com.sandy.colorstudio.image.pipeline.Pipeline.EMPTY
                        .withCrop( new com.sandy.colorstudio.image.pipeline.ImageOp.Crop( 1, 2, 30, 40 ) )
                        .with( new com.sandy.colorstudio.image.pipeline.ImageOp.GlobalBlur( 2.5 ) )
                        .with( new com.sandy.colorstudio.image.pipeline.ImageOp.RegionPixelate(
                                new com.sandy.colorstudio.image.region.Region.Rect( 3, 4, 5, 6 ), 8 ) )
                        .with( new com.sandy.colorstudio.image.pipeline.ImageOp.RegionBlur(
                                new com.sandy.colorstudio.image.region.Region.Lasso( java.util.List.of(
                                        new com.sandy.colorstudio.image.region.Region.Point( 0, 0 ),
                                        new com.sandy.colorstudio.image.region.Region.Point( 9, 0 ),
                                        new com.sandy.colorstudio.image.region.Region.Point( 0, 9 ) ) ), 3 ) ) ;
        a.restoreImage( new com.sandy.colorstudio.model.ImageState( photo, false, 0, false, p, 0, null ) ) ;
        SessionFile.Session s = SessionDocument.capture( a ) ;
        assertEquals( new SessionFile.CropData( 1, 2, 30, 40 ), s.image().crop() ) ;
        assertEquals( 3, s.image().ops().size() ) ;
        assertEquals( new SessionFile.OpData( "pixelate", null, 8, new SessionFile.RegionData( java.util.List.of( 3, 4, 5, 6 ), null ) ),
                      s.image().ops().get( 1 ) ) ;

        StudioModel b = newModel() ;
        SessionDocument.restore( b, SessionFile.read( write( s ) ) ) ;
        assertEquals( p, b.getImageState().get().pipeline() ) ;

        a.restoreImage( a.getImageState().get().withPipeline( p.cropOnly() ) ) ;   // fewer operations: an unsaved change
        assertFalse( s.withoutPresentation().equals( SessionDocument.capture( a ).withoutPresentation() ) ) ;
        assertNull( SessionDocument.capture( a ).image().ops() ) ;
    }

    @Test
    public void unreadableOperationsAreLeftOut() {
        java.util.List<SessionFile.OpData> ops = java.util.List.of(
                new SessionFile.OpData( "blur", 99.0, null, null ),                  // σ out of range
                new SessionFile.OpData( "sharpen", 2.0, null, null ),                // unknown
                new SessionFile.OpData( "pixelate", null, 6, new SessionFile.RegionData( java.util.List.of( 1, 2 ), null ) ),
                new SessionFile.OpData( "pixelate", null, null, null ),              // no block
                new SessionFile.OpData( "blur", 1.0, null, null ) ) ;
        assertEquals( java.util.List.of( new com.sandy.colorstudio.image.pipeline.ImageOp.GlobalBlur( 1 ) ),
                      SessionDocument.pipeline( null, ops ).ops() ) ;
    }
}
