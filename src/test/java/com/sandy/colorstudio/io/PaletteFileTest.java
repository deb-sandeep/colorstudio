package com.sandy.colorstudio.io;

import com.sandy.colorstudio.core.palette.ColorRef ;
import com.sandy.colorstudio.core.palette.CustomPalette ;
import org.junit.After ;
import org.junit.Test ;

import java.io.File ;
import java.io.IOException ;
import java.nio.file.Files ;
import java.util.List ;
import java.util.Set ;

import static org.junit.Assert.* ;

public class PaletteFileTest {

    private final File dir = Files.createTempDirectory( "palette-test" ).toFile() ;

    public PaletteFileTest() throws IOException {}

    @After
    public void cleanUp() {
        File[] files = dir.listFiles() ;
        if( files != null ) for( File f : files ) f.delete() ;
        dir.delete() ;
    }

    @Test
    public void roundTrip() throws IOException {
        CustomPalette p = new CustomPalette( List.of( ColorRef.of( "Ultramarine" ), ColorRef.of( "Burnt Sienna" ) ) ) ;
        File f = new File( dir, "dusk.palette.json" ) ;
        PaletteFile.write( f, "dusk", p ) ;

        String json = Files.readString( f.toPath() ) ;
        assertTrue( json, json.contains( "\"version\" : 1" ) ) ;

        PaletteFile.Loaded back = PaletteFile.read( f, id -> true ) ;
        assertEquals( "dusk", back.name() ) ;
        assertEquals( p, back.palette() ) ;
        assertTrue( back.unknownIds().isEmpty() ) ;
        assertEquals( 1, dir.listFiles().length ) ;   // no temp file left behind
    }

    @Test
    public void unknownColoursAreDroppedAndReported() throws IOException {
        File f = write( "{ \"version\": 1, \"name\": \"x\", \"members\": [ \"Ultramarine\", \"Unobtainium\", \"Ultramarine\" ] }" ) ;
        PaletteFile.Loaded back = PaletteFile.read( f, Set.of( "Ultramarine" )::contains ) ;
        assertEquals( List.of( ColorRef.of( "Ultramarine" ) ), back.palette().members() ) ;
        assertEquals( List.of( "Unobtainium" ), back.unknownIds() ) ;
    }

    @Test
    public void newerVersionRejected() throws IOException {
        File f = write( "{ \"version\": 99, \"members\": [] }" ) ;
        try {
            PaletteFile.read( f, id -> true ) ;
            fail() ;
        }
        catch( IOException e ) {
            assertTrue( e.getMessage(), e.getMessage().contains( "newer" ) ) ;
        }
    }

    @Test( expected = IOException.class )
    public void notJsonRejected() throws IOException {
        PaletteFile.read( write( "hello" ), id -> true ) ;
    }

    @Test
    public void names() {
        assertEquals( "dusk", PaletteFile.nameFromFile( new File( "/a/dusk.palette.json" ) ) ) ;
        assertEquals( "dusk.palette.json", PaletteFile.withExtension( new File( "/a/dusk" ) ).getName() ) ;
        assertEquals( "dusk.palette.json", PaletteFile.withExtension( new File( "/a/dusk.json" ) ).getName() ) ;
        assertEquals( "dusk.palette.json", PaletteFile.withExtension( new File( "/a/dusk.palette.json" ) ).getName() ) ;
    }

    private File write( String json ) throws IOException {
        File f = new File( dir, "t.palette.json" ) ;
        Files.writeString( f.toPath(), json ) ;
        return f ;
    }
}
