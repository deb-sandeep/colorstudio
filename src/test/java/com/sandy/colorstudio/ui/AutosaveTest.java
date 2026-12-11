package com.sandy.colorstudio.ui;

import com.sandy.colorstudio.colorwheel.palette.PaletteManager ;
import com.sandy.colorstudio.core.palette.ColorRef ;
import com.sandy.colorstudio.core.palette.CustomPalette ;
import com.sandy.colorstudio.io.PaletteFile ;
import com.sandy.colorstudio.io.SessionFile ;
import com.sandy.colorstudio.model.StudioModel ;
import com.sandy.colorstudio.model.Target ;
import com.sandy.colorstudio.ui.SessionDocument.AutosaveResult.Outcome ;
import org.junit.After ;
import org.junit.Test ;

import java.io.File ;
import java.nio.file.Files ;
import java.util.ArrayList ;
import java.util.List ;
import java.util.prefs.Preferences ;

import static org.junit.Assert.* ;

/** Autosave on scratch preferences and temp files, so the app's own settings are never touched. */
public class AutosaveTest {

    private final File        root  = Files.createTempDirectory( "autosave-test" ).toFile() ;
    private final Preferences prefs = Preferences.userRoot().node( "colorstudio-autosave-test-" + System.nanoTime() ) ;
    private final StudioModel model = new StudioModel() ;
    private final SessionDocument doc ;

    public AutosaveTest() throws Exception {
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

    /** Opens a session file written from the current (empty) state. */
    private File openNamedSession() throws Exception {
        File f = new File( root, "study" + SessionFile.EXTENSION ) ;
        SessionFile.write( f, SessionDocument.capture( model ) ) ;
        assertTrue( doc.open( f ) ) ;
        return f ;
    }

    @Test
    public void anUntitledSessionIsLeftAlone() {
        model.setTarget( Target.ofHex( "#617A4C" ) ) ;
        assertEquals( Outcome.NOT_NAMED, doc.autosave().outcome() ) ;
    }

    @Test
    public void savesANamedSessionOnlyWhenItHasChanges() throws Exception {
        File f = openNamedSession() ;
        assertEquals( Outcome.NOTHING_TO_SAVE, doc.autosave().outcome() ) ;

        model.setTarget( Target.ofHex( "#617A4C" ) ) ;
        assertTrue( doc.isDirty() ) ;
        SessionDocument.AutosaveResult r = doc.autosave() ;
        assertEquals( Outcome.SAVED, r.outcome() ) ;
        assertFalse( doc.isDirty() ) ;
        assertEquals( "#617A4C", SessionFile.read( f ).target().hex() ) ;
        assertEquals( Outcome.NOTHING_TO_SAVE, doc.autosave().outcome() ) ;
    }

    @Test
    public void savesThePaletteToItsFileToo() throws Exception {
        File palette = new File( root, "dusk" + PaletteFile.EXTENSION ) ;
        PaletteFile.write( palette, "dusk", CustomPalette.EMPTY ) ;
        model.loadPalette( CustomPalette.EMPTY, "dusk", palette ) ;
        openNamedSessionWithPalette( palette ) ;

        model.addToPalette( ColorRef.of( "Burnt Sienna" ) ) ;
        assertTrue( model.isPaletteDirty() ) ;
        assertEquals( Outcome.SAVED, doc.autosave().outcome() ) ;
        assertFalse( model.isPaletteDirty() ) ;
        assertTrue( PaletteFile.read( palette, id -> true ).palette().contains( ColorRef.of( "Burnt Sienna" ) ) ) ;
    }

    private void openNamedSessionWithPalette( File palette ) throws Exception {
        File f = new File( root, "study" + SessionFile.EXTENSION ) ;
        SessionFile.write( f, SessionDocument.capture( model ) ) ;
        assertTrue( doc.open( f ) ) ;
        assertEquals( palette.getAbsoluteFile(), model.getPaletteFile().getAbsoluteFile() ) ;
    }

    @Test
    public void waitsWhileThePaletteHasNoFile() throws Exception {
        File f = openNamedSession() ;
        String before = Files.readString( f.toPath() ) ;
        model.addToPalette( ColorRef.of( "Burnt Sienna" ) ) ;   // untitled palette with a colour: saving it needs a dialog
        SessionDocument.AutosaveResult r = doc.autosave() ;
        assertEquals( Outcome.WAITING_FOR_PALETTE, r.outcome() ) ;
        assertNotNull( r.message() ) ;
        assertEquals( before, Files.readString( f.toPath() ) ) ;
    }

    @Test
    public void theIntervalIsClampedRememberedAndReported() throws Exception {
        Autosave a = new Autosave( doc, prefs ) ;
        List<String> status = new ArrayList<>() ;
        a.addStatusListener( status::add ) ;
        assertEquals( "off by default", 0, a.getSeconds() ) ;

        a.setSeconds( 2 ) ;
        assertEquals( Autosave.MIN_SECONDS, a.getSeconds() ) ;
        a.setSeconds( 90 ) ;
        assertEquals( 90, new Autosave( doc, prefs ).getSeconds() ) ;   // remembered
        assertEquals( "Autosave every 1 min 30 s", status.get( status.size() - 1 ) ) ;
        a.setSeconds( -1 ) ;
        assertEquals( 0, a.getSeconds() ) ;
        a.setSeconds( 0 ) ;   // stop the timers this test started
        new Autosave( doc, prefs ).setSeconds( 0 ) ;
    }

    @Test
    public void tickReportsASave() throws Exception {
        openNamedSession() ;
        Autosave a = new Autosave( doc, prefs ) ;
        List<String> status = new ArrayList<>() ;
        a.addStatusListener( status::add ) ;
        model.setTarget( Target.ofHex( "#617A4C" ) ) ;
        assertEquals( Outcome.SAVED, a.tick().outcome() ) ;
        assertTrue( status.get( 0 ), status.get( 0 ).startsWith( "Autosaved study at " ) ) ;
    }

    @Test
    public void aSessionReopensEveryPaletteTabWithTheActiveOneInFront() throws Exception {
        File a = new File( root, "blues" + PaletteFile.EXTENSION ) ;
        File b = new File( root, "earths" + PaletteFile.EXTENSION ) ;
        PaletteFile.write( a, "blues", new CustomPalette( List.of( ColorRef.of( "Ultramarine" ) ) ) ) ;
        PaletteFile.write( b, "earths", new CustomPalette( List.of( ColorRef.of( "Burnt Sienna" ) ) ) ) ;
        PaletteDocument palettes = new PaletteDocument( model, null ) ;
        palettes.open( a ) ;
        palettes.open( b ) ;
        palettes.open( a ) ;                                     // already open: brought forward
        assertEquals( 2, model.getOpenPalettes().size() ) ;
        assertEquals( "blues", model.getPaletteName() ) ;

        File f = new File( root, "two" + SessionFile.EXTENSION ) ;
        SessionFile.write( f, SessionDocument.capture( model ) ) ;
        assertTrue( Files.readString( f.toPath() ).contains( "\"palettes\"" ) ) ;

        StudioModel other = new StudioModel() ;
        other.setSupply( PaletteManager.fromDefaultConfig() ) ;
        SessionDocument otherDoc = new SessionDocument( other, new PaletteDocument( other, null ), null, prefs ) ;
        assertTrue( otherDoc.open( f ) ) ;
        assertEquals( List.of( "blues", "earths" ), other.getOpenPalettes().stream().map( StudioModel.OpenPaletteInfo::name ).toList() ) ;
        assertEquals( "blues", other.getPaletteName() ) ;
        assertFalse( otherDoc.isDirty() ) ;

        // Changes in a palette that isn't active are autosaved too
        other.activatePalette( 1 ) ;
        other.addToPalette( ColorRef.of( "Cadmium Yellow" ) ) ;
        other.activatePalette( 0 ) ;
        assertEquals( Outcome.SAVED, otherDoc.autosave().outcome() ) ;
        assertFalse( other.getOpenPalette( 1 ).dirty() ) ;
        assertEquals( 2, PaletteFile.read( b, id -> true ).palette().members().size() ) ;
    }

    @Test
    public void anOlderSessionOpensItsOnePalette() throws Exception {
        File a = new File( root, "blues" + PaletteFile.EXTENSION ) ;
        PaletteFile.write( a, "blues", new CustomPalette( List.of( ColorRef.of( "Ultramarine" ) ) ) ) ;
        File f = new File( root, "old" + SessionFile.EXTENSION ) ;
        Files.writeString( f.toPath(), "{ \"version\": 1, \"paletteFile\": \"" + a.getName() + "\" }" ) ;
        assertTrue( doc.open( f ) ) ;
        assertEquals( 1, model.getOpenPalettes().size() ) ;
        assertEquals( "blues", model.getPaletteName() ) ;
    }

    @Test
    public void saveOnExitIsOffByDefaultAndRemembered() {
        Autosave a = new Autosave( doc, prefs ) ;
        assertFalse( a.isSaveOnExit() ) ;
        a.setSaveOnExit( true ) ;
        assertTrue( new Autosave( doc, prefs ).isSaveOnExit() ) ;
    }

    @Test
    public void saveOnExitSavesANamedSessionWithoutAsking() throws Exception {
        File f = openNamedSession() ;
        Autosave a = new Autosave( doc, prefs ) ;
        model.setTarget( Target.ofHex( "#617A4C" ) ) ;
        assertFalse( "off: nothing saved, the usual question follows", a.saveOnExit() ) ;
        assertTrue( doc.isDirty() ) ;

        a.setSaveOnExit( true ) ;
        assertTrue( a.saveOnExit() ) ;
        assertFalse( doc.isDirty() ) ;
        assertEquals( "#617A4C", SessionFile.read( f ).target().hex() ) ;
        assertTrue( "nothing to save is fine too", a.saveOnExit() ) ;
    }

    @Test
    public void saveOnExitLeavesAnUntitledSessionToTheUsualQuestion() {
        Autosave a = new Autosave( doc, prefs ) ;
        a.setSaveOnExit( true ) ;
        model.setTarget( Target.ofHex( "#617A4C" ) ) ;
        assertFalse( a.saveOnExit() ) ;
        assertTrue( doc.isDirty() ) ;
    }
}
