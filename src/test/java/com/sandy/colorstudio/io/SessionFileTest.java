package com.sandy.colorstudio.io;

import com.sandy.colorstudio.io.SessionFile.Session ;
import org.junit.After ;
import org.junit.Test ;

import java.io.File ;
import java.io.IOException ;
import java.nio.file.Files ;
import java.util.List ;

import static org.junit.Assert.* ;

public class SessionFileTest {

    private final File root = java.nio.file.Files.createTempDirectory( "session-test" ).toFile() ;

    public SessionFileTest() throws java.io.IOException {}

    @After
    public void cleanUp() throws java.io.IOException {
        try( var paths = java.nio.file.Files.walk( root.toPath() ) ) {
            paths.sorted( java.util.Comparator.reverseOrder() ).forEach( q -> q.toFile().delete() ) ;
        }
    }

    private static Session sample( String palettePath ) {
        return new Session( palettePath,
                new SessionFile.Mixing( List.of( new SessionFile.Part( "Burnt Sienna", 2 ),
                                                 new SessionFile.Part( "mix:olive", 1 ) ),
                                        "Shadow", "wheel-vector", 0.4, "mix:olive" ),
                new SessionFile.TargetData( "#617A4C", 0.35, 70, 0.55, "HEX", "#617A4C" ),
                new SessionFile.Search( 2, false, true ),
                new SessionFile.View( "LIGHTNESS_SLICE", 0.8, true, false, "R", 0.55, "ALL" ),
                new SessionFile.Filter( "sienna", List.of( "ORANGE", "RED" ), 0.2, -150, 30 ),
                "Burnt Sienna", null ) ;
    }

    @Test
    public void roundTripsWithThePaletteRelativeToTheSession() throws IOException {
        File dir      = new File( root, "work" ) ;
        assertTrue( dir.mkdirs() ) ;
        File palette  = new File( new File( dir, "palettes" ), "dusk.palette.json" ) ;
        File session  = new File( dir, "study.session.json" ) ;
        Session s     = sample( palette.getAbsolutePath() ) ;

        SessionFile.write( session, s ) ;
        String json = Files.readString( session.toPath() ) ;
        assertTrue( json, json.contains( "\"paletteFile\" : \"palettes" + File.separator + "dusk.palette.json\"" ) ) ;
        assertTrue( json.contains( "\"version\" : 1" ) ) ;
        assertFalse( "no mixes in a session", json.contains( "\"recipe\"" ) ) ;

        assertEquals( s, SessionFile.read( session ) ) ;
    }

    @Test
    public void noPaletteAndNoTarget() throws IOException {
        File f = new File( root, "empty.session.json" ) ;
        Session s = new Session( null, null, null, null, null, null, null, null ) ;
        SessionFile.write( f, s ) ;
        assertEquals( s, SessionFile.read( f ) ) ;
    }

    @Test
    public void refusesNewerOrMissingVersions() throws IOException {
        File newer = new File( root, "newer.session.json" ) ;
        Files.writeString( newer.toPath(), "{ \"version\": 99 }" ) ;
        try {
            SessionFile.read( newer ) ;
            fail() ;
        }
        catch( IOException e ) {
            assertTrue( e.getMessage(), e.getMessage().contains( "newer" ) ) ;
        }

        File none = new File( root, "none.session.json" ) ;
        Files.writeString( none.toPath(), "{ \"members\": [] }" ) ;
        try {
            SessionFile.read( none ) ;
            fail() ;
        }
        catch( IOException e ) {
            assertTrue( e.getMessage(), e.getMessage().contains( "version" ) ) ;
        }
    }

    @Test
    public void ignoresFieldsItDoesNotKnow() throws IOException {
        File f = new File( root, "extra.session.json" ) ;
        Files.writeString( f.toPath(), "{ \"version\": 1, \"selection\": \"Viridian Hue\", \"somethingNew\": 3 }" ) ;
        assertEquals( "Viridian Hue", SessionFile.read( f ).selection() ) ;
    }

    @Test
    public void names() {
        assertEquals( "study", SessionFile.nameFromFile( new File( "/a/study.session.json" ) ) ) ;
        assertEquals( "study.session.json", SessionFile.withExtension( new File( "/a/study" ) ).getName() ) ;
    }

    @Test
    public void layoutKeepsHiddenPanelsAndMaximize() throws IOException {
        File f = new File( root, "panels.session.json" ) ;
        SessionFile.Layout l = new SessionFile.Layout( "DARK", 0.37, 340, 170, 0.48, 0.5, 0.25, 0.75,
                                                       List.of( "INSPECTOR", "PALETTE" ), true ) ;
        Session s = sample( null ).withLayout( l ) ;
        SessionFile.write( f, s ) ;
        assertEquals( l, SessionFile.read( f ).layout() ) ;
    }

    @Test
    public void olderLayoutsShowEveryPanel() throws IOException {
        File f = new File( root, "old.session.json" ) ;
        Files.writeString( f.toPath(), "{ \"version\": 1, \"layout\": { \"theme\": \"LIGHT\", \"column1Fraction\": 0.4,"
                                       + " \"column3Width\": 320, \"inspectorHeight\": 150, \"imageFraction\": 0.55 } }" ) ;
        SessionFile.Layout l = SessionFile.read( f ).layout() ;
        assertNull( l.hiddenPanels() ) ;
        assertFalse( l.imageMaximized() ) ;
    }

    @Test
    public void olderImagesHaveNoValueStudy() throws IOException {
        File f = new File( root, "old-image.session.json" ) ;
        Files.writeString( f.toPath(), "{ \"version\": 1, \"image\": { \"path\": \"/p/dusk.jpg\", \"valueView\": true,"
                                       + " \"sampleX\": 3, \"sampleY\": 4 } }" ) ;
        SessionFile.ImageData d = SessionFile.read( f ).image() ;
        assertNull( d.valueStudy() ) ;
        assertNull( d.grid() ) ;
        assertTrue( d.valueView() ) ;
        assertEquals( Integer.valueOf( 3 ), d.sampleX() ) ;
    }

    @Test
    public void aLayoutSurvivesTheTripThroughPreferencesText() {
        SessionFile.Layout l = new SessionFile.Layout( "DARK", 0.37, 340, 170, 0.48, 1.5, 0.25, 0.75,
                                                       List.of( "INSPECTOR" ), false ) ;
        assertEquals( l, SessionFile.layoutFromJson( SessionFile.layoutToJson( l ) ) ) ;
        assertNull( SessionFile.layoutFromJson( null ) ) ;
        assertNull( SessionFile.layoutFromJson( "not json" ) ) ;

        SessionFile.Layout noView = l.withoutImageView() ;
        assertNull( noView.imageZoom() ) ;
        assertEquals( l.column3Width(), noView.column3Width() ) ;
        assertEquals( l.hiddenPanels(), noView.hiddenPanels() ) ;
    }
}
