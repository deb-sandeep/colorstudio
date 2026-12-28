package com.sandy.colorstudio.io;

import com.sandy.colorstudio.core.palette.ColorRef ;
import com.sandy.colorstudio.core.palette.CustomPalette ;
import com.sandy.colorstudio.core.palette.Ingredient ;
import com.sandy.colorstudio.core.palette.Mix ;
import com.sandy.colorstudio.core.physical.Arrangement ;
import com.sandy.colorstudio.core.physical.DesignTemplates ;
import com.sandy.colorstudio.core.physical.PaletteDesign ;
import com.sandy.colorstudio.core.physical.PaletteDesign.Element ;
import com.sandy.colorstudio.core.physical.PaletteDesign.Kind ;
import org.junit.Rule ;
import org.junit.Test ;
import org.junit.rules.TemporaryFolder ;

import java.io.File ;
import java.io.IOException ;
import java.nio.file.Files ;
import java.util.List ;

import static org.junit.Assert.* ;

public class DesignFileTest {

    @Rule public TemporaryFolder dir = new TemporaryFolder() ;

    @Test
    public void libraryRoundTrip() throws IOException {
        DesignLibrary lib = new DesignLibrary( new File( dir.getRoot(), "not/there/yet" ) ) ;
        assertTrue( lib.list().isEmpty() ) ;
        PaletteDesign round = DesignTemplates.all().get( 2 ).withPhoto( new PaletteDesign.Photo( "/tmp/p.jpg", 1, 2, 300, 1 ) ) ;
        lib.save( round ) ;
        lib.save( DesignTemplates.blank() ) ;
        assertEquals( round, lib.find( round.id() ).orElseThrow() ) ;
        lib.save( round.withName( "Mine" ) ) ;   // same id: replaced
        assertEquals( 2, lib.list().size() ) ;
        Files.writeString( new File( lib.dir(), "broken.physical.json" ).toPath(), "{" ) ;
        assertEquals( 2, lib.list().size() ) ;
        lib.delete( round.id() ) ;
        assertEquals( 1, lib.list().size() ) ;
    }

    @Test
    public void paletteFileKeepsArrangements() throws IOException {
        ColorRef u = ColorRef.of( "Ultramarine" ), s = ColorRef.of( "Burnt Sienna" ) ;
        Mix mix = new Mix( "mix:1", "Grey", "wheel-vector", List.of( new Ingredient( u, 2 ), new Ingredient( s, 1 ) ), 1.0 ) ;
        PaletteDesign d = DesignTemplates.all().get( 1 ) ;
        List<Element> w = d.wellsInReadingOrder() ;
        Element m = d.ofKind( Kind.MIXING ).get( 0 ) ;
        CustomPalette p = new CustomPalette( List.of( u, s ) ).withMix( mix )
                .withArrangement( Arrangement.on( d, "Travel" ).withWell( w.get( 0 ).id(), u ).withWell( w.get( 3 ).id(), u )
                                             .withWell( w.get( 4 ).id(), s ).withPuddle( new Arrangement.Puddle( mix.ref(), m.x(), m.y(), 9 ) ) )
                .withArrangement( Arrangement.on( DesignTemplates.all().get( 2 ), "Studio" ) ) ;
        File f = new File( dir.getRoot(), "x.palette.json" ) ;
        PaletteFile.write( f, "x", p ) ;
        assertEquals( p, PaletteFile.read( f, id -> true ).palette() ) ;

        // A paint gone from the supply leaves its wells; the mix that used it leaves its puddle
        Arrangement left = PaletteFile.read( f, id -> !id.equals( "Burnt Sienna" ) ).palette().arrangements().get( 0 ) ;
        assertEquals( 2, left.wells().size() ) ;
        assertTrue( left.puddles().isEmpty() ) ;
    }

    @Test
    public void palettesWithoutArrangementsAreWrittenAsBefore() throws IOException {
        File f = new File( dir.getRoot(), "x.palette.json" ) ;
        PaletteFile.write( f, "x", new CustomPalette( List.of( ColorRef.of( "Ultramarine" ) ) ) ) ;
        assertFalse( Files.readString( f.toPath() ).contains( "arrangements" ) ) ;
    }

    @Test
    public void brokenArrangementIsReportedAndTheRestRead() throws IOException {
        File f = new File( dir.getRoot(), "x.palette.json" ) ;
        Files.writeString( f.toPath(), "{ \"version\": 1, \"members\": [ \"Ultramarine\" ], \"arrangements\": [ { \"id\": \"a\", \"name\": \"Tin\" } ] }" ) ;
        PaletteFile.Loaded l = PaletteFile.read( f, id -> true ) ;
        assertEquals( 1, l.palette().size() ) ;
        assertEquals( 1, l.unknownIds().size() ) ;
        assertTrue( l.unknownIds().get( 0 ).contains( "Tin" ) ) ;
    }
}
