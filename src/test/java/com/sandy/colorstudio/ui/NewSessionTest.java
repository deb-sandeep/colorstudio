package com.sandy.colorstudio.ui;

import com.sandy.colorstudio.colorwheel.palette.PaletteManager ;
import com.sandy.colorstudio.core.palette.ColorRef ;
import com.sandy.colorstudio.core.palette.CustomPalette ;
import com.sandy.colorstudio.io.PaletteFile ;
import com.sandy.colorstudio.io.SessionFile ;
import com.sandy.colorstudio.model.MixingState ;
import com.sandy.colorstudio.model.SearchSettings ;
import com.sandy.colorstudio.model.StudioModel ;
import com.sandy.colorstudio.model.Target ;
import com.sandy.colorstudio.model.ViewSettings ;
import com.sandy.colorstudio.model.WheelFilter ;
import org.junit.After ;
import org.junit.Test ;

import java.io.File ;
import java.nio.file.Files ;
import java.util.concurrent.atomic.AtomicInteger ;
import java.util.prefs.Preferences ;

import static org.junit.Assert.* ;

/** File → New session, on scratch preferences and temp files. Every state here is saved, so no dialog opens. */
public class NewSessionTest {

    private final File        root  = Files.createTempDirectory( "new-session-test" ).toFile() ;
    private final Preferences prefs = Preferences.userRoot().node( "colorstudio-new-session-test-" + System.nanoTime() ) ;
    private final StudioModel model = new StudioModel() ;
    private final SessionDocument doc ;

    public NewSessionTest() throws Exception {
        model.setSupply( PaletteManager.fromDefaultConfig() ) ;
        doc = new SessionDocument( model, new PaletteDocument( model, null ), null, prefs ) ;
    }

    @After
    public void cleanUp() throws Exception {
        prefs.removeNode() ;
        try( var paths = Files.walk( root.toPath() ) ) {
            paths.sorted( java.util.Comparator.reverseOrder() ).forEach( q -> q.toFile().delete() ) ;
        }
    }

    /** A saved palette with two colours and a saved session using it, with a target, a mix and changed settings. */
    private File openWorkedSession() throws Exception {
        File palette = new File( root, "dusk" + PaletteFile.EXTENSION ) ;
        CustomPalette p = CustomPalette.EMPTY.withAdded( ColorRef.of( "Ultramarine" ) ).withAdded( ColorRef.of( "Burnt Sienna" ) ) ;
        PaletteFile.write( palette, "dusk", p ) ;
        model.loadPalette( p, "dusk", palette ) ;
        model.addToMix( ColorRef.of( "Ultramarine" ) ) ;
        model.setTarget( Target.ofHex( "#617A4C" ) ) ;
        model.setSearchSettings( new SearchSettings( 2, false, false ) ) ;
        model.setView( model.getView().withLabels( ViewSettings.LabelMode.ALL ) ) ;
        model.setFilter( model.getFilter().withMinR( 0.3 ) ) ;

        File f = new File( root, "study" + SessionFile.EXTENSION ) ;
        SessionFile.write( f, SessionDocument.capture( model ) ) ;
        assertTrue( doc.open( f ) ) ;
        assertFalse( doc.isDirty() ) ;
        return f ;
    }

    @Test
    public void startsAnUntitledSessionWithDefaults() throws Exception {
        openWorkedSession() ;
        AtomicInteger changes = new AtomicInteger() ;
        doc.addListener( changes::incrementAndGet ) ;

        assertTrue( doc.newSession() ) ;

        assertNull( doc.getFile() ) ;
        assertEquals( SessionDocument.UNTITLED, doc.getName() ) ;
        assertFalse( doc.isDirty() ) ;
        assertTrue( changes.get() > 0 ) ;

        assertEquals( 1, model.getOpenPalettes().size() ) ;
        assertNull( model.getPaletteFile() ) ;
        assertTrue( model.getPalette().members().isEmpty() ) ;
        assertEquals( MixingState.EMPTY.ingredients(), model.getMixing().ingredients() ) ;
        assertTrue( model.getTarget().isEmpty() ) ;
        assertEquals( SearchSettings.DEFAULT, model.getSearchSettings() ) ;
        assertEquals( ViewSettings.DEFAULT, model.getView() ) ;
        assertEquals( WheelFilter.NONE, model.getFilter() ) ;
        assertTrue( model.getImageState().isEmpty() ) ;
        assertNull( model.getSelection() ) ;
    }

    @Test
    public void theOldSessionIsNoLongerReopenedAtLaunch() throws Exception {
        File f = openWorkedSession() ;
        assertEquals( f.getAbsoluteFile(), doc.lastSessionFile().getAbsoluteFile() ) ;

        doc.newSession() ;

        assertNull( doc.lastSessionFile() ) ;
        assertFalse( doc.reopenLast() ) ;
    }

    @Test
    public void changesAfterwardsMakeTheNewSessionUnsaved() throws Exception {
        openWorkedSession() ;
        doc.newSession() ;

        model.setTarget( Target.ofHex( "#336699" ) ) ;
        assertTrue( doc.isDirty() ) ;
        assertEquals( SessionDocument.AutosaveResult.Outcome.NOT_NAMED, doc.autosave().outcome() ) ;
    }
}
