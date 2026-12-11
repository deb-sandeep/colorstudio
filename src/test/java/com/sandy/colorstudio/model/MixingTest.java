package com.sandy.colorstudio.model;

import com.sandy.colorstudio.colorwheel.palette.PaletteColor ;
import com.sandy.colorstudio.colorwheel.palette.PaletteManager ;
import com.sandy.colorstudio.core.mixing.LinearRgbModel ;
import com.sandy.colorstudio.core.mixing.ResolvedColor ;
import com.sandy.colorstudio.core.palette.ColorRef ;
import com.sandy.colorstudio.core.palette.CustomPalette ;
import com.sandy.colorstudio.core.palette.Mix ;
import com.sandy.colorstudio.io.PaletteFile ;
import org.junit.Before ;
import org.junit.Test ;

import java.io.File ;
import java.nio.file.Files ;
import java.util.List ;

import static org.junit.Assert.* ;

public class MixingTest {

    private static final ColorRef BLUE   = ColorRef.of( "Blue" ) ;
    private static final ColorRef ORANGE = ColorRef.of( "Orange" ) ;
    private static final ColorRef WHITE  = ColorRef.of( "White" ) ;

    private final StudioModel model = new StudioModel() ;

    @Before
    public void setUp() {
        model.setSupply( new PaletteManager( List.of(
                new PaletteColor( "Blue",   0.8,    0, 0.40 ),
                new PaletteColor( "Orange", 0.8,  180, 0.70 ),
                new PaletteColor( "White",  0.0,    0, 0.98 ) ) ) ) ;
    }

    @Test
    public void wellsCollectPartsAndTheLiveMixFollows() {
        model.addToMix( BLUE ) ;
        model.addToMix( ORANGE ) ;
        assertEquals( 0, model.getLiveMix().get().r(), 1e-9 ) ;   // complements: grey
        model.addToMix( BLUE ) ;                                    // one more part, same well
        assertEquals( 2, model.getMixing().ingredients().size() ) ;
        assertEquals( 2, model.getMixing().ingredients().get( 0 ).parts() ) ;
        assertEquals( 0, model.getLiveMix().get().theta(), 1e-9 ) ;   // now leans blue
        assertEquals( "2 Blue + 1 Orange", model.liveMixName() ) ;
        assertFalse( model.addToMix( ColorRef.of( "Unobtainium" ) ) ) ;
    }

    @Test
    public void addingTheLiveMixIsOneUndoableStepWithItsSources() {
        model.addToPalette( BLUE ) ;
        model.addToMix( BLUE ) ;
        model.addToMix( ORANGE ) ;
        model.setMixing( model.getMixing().withName( "Neutral" ) ) ;
        assertEquals( List.of( ORANGE ), model.liveMixMissingSources() ) ;

        String id = model.addLiveMixToPalette() ;
        assertEquals( "mix:1", id ) ;
        assertEquals( List.of( BLUE, ORANGE, ColorRef.of( id ) ), model.getPalette().members() ) ;
        assertEquals( "Neutral", model.displayName( ColorRef.of( id ) ) ) ;
        assertEquals( id, model.getSelection() ) ;
        assertEquals( "Undo Add mix Neutral (+1 source)", model.getCommands().currentState().undoName() ) ;
        assertTrue( model.liveMixInPalette().isPresent() ) ;
        assertNull( model.addLiveMixToPalette() ) ;                 // same recipe: not added twice

        model.getCommands().undo() ;
        assertEquals( List.of( BLUE ), model.getPalette().members() ) ;
        assertNull( model.getSelection() ) ;                         // the mix is gone, so is its selection
    }

    @Test
    public void nestedMixesAndUndoEmptyTheirWell() {
        model.addToMix( BLUE ) ;
        model.addToMix( ORANGE ) ;
        String grey = model.addLiveMixToPalette() ;

        model.setMixing( model.getMixing().cleared() ) ;
        model.addToMix( ColorRef.of( grey ) ) ;
        model.addToMix( WHITE ) ;
        ResolvedColor live = model.getLiveMix().get() ;
        assertEquals( ( 0.55 + 0.98 ) / 2, live.lightness(), 1e-9 ) ;   // grey's L is itself an average

        model.getCommands().undo() ;                                    // grey no longer exists
        assertEquals( List.of( WHITE ), model.getMixing().ingredients().stream().map( i -> i.ref() ).toList() ) ;
    }

    @Test
    public void mixesSurviveASaveAndReload() throws Exception {
        model.addToMix( BLUE ) ;
        model.addToMix( BLUE ) ;
        model.addToMix( ORANGE ) ;
        model.setMixing( model.getMixing().withModel( LinearRgbModel.ID ) ) ;
        String first = model.addLiveMixToPalette() ;
        model.setMixing( model.getMixing().cleared() ) ;
        model.addToMix( ColorRef.of( first ) ) ;
        model.addToMix( WHITE ) ;
        String second = model.addLiveMixToPalette() ;
        ResolvedColor before = model.resolve( ColorRef.of( second ) ).get() ;

        File dir = Files.createTempDirectory( "mixes" ).toFile() ;
        File f   = new File( dir, "m.palette.json" ) ;
        try {
            PaletteFile.write( f, "m", model.getPalette() ) ;
            CustomPalette saved = model.getPalette() ;

            StudioModel fresh = new StudioModel() ;
            fresh.setSupply( model.getSupply() ) ;
            PaletteFile.Loaded l = PaletteFile.read( f, id -> fresh.findPaint( id ).isPresent() ) ;
            fresh.loadPalette( l.palette(), l.name(), f ) ;

            assertEquals( saved, fresh.getPalette() ) ;
            assertTrue( l.unknownIds().isEmpty() ) ;
            Mix m = fresh.getPalette().mix( first ).get() ;
            assertEquals( LinearRgbModel.ID, m.modelId() ) ;
            assertEquals( before.rgb().toHex(), fresh.resolve( ColorRef.of( second ) ).get().rgb().toHex() ) ;

            // Without "Blue" in the supply, the first mix and the one built on it are both dropped
            PaletteFile.Loaded partial = PaletteFile.read( f, id -> !id.equals( "Blue" ) && fresh.findPaint( id ).isPresent() ) ;
            assertFalse( partial.palette().mix( first ).isPresent() ) ;
            assertFalse( partial.palette().mix( second ).isPresent() ) ;
            assertTrue( partial.unknownIds().contains( "Blue" ) ) ;
            assertEquals( List.of( ORANGE, WHITE ), partial.palette().members() ) ;
        }
        finally {
            for( File x : dir.listFiles() ) x.delete() ;
            dir.delete() ;
        }
    }

    @Test
    public void dilutionIsPartOfTheMix() throws Exception {
        model.addToMix( BLUE ) ;
        model.addToMix( WHITE ) ;
        ResolvedColor full = model.getLiveMix().get() ;
        model.setMixing( model.getMixing().withStrength( 0.4 ) ) ;
        ResolvedColor wash = model.getLiveMix().get() ;
        assertTrue( wash.lightness() > full.lightness() ) ;
        assertEquals( full.rgb().toHex(), model.getLiveMixFull().get().rgb().toHex() ) ;
        assertEquals( "Blue + White (40%)", model.liveMixName() ) ;
        assertTrue( model.explainLiveMix().get().summary().contains( "40% strength" ) ) ;

        String id = model.addLiveMixToPalette() ;
        assertEquals( 0.4, model.getPalette().mix( id ).get().strength(), 1e-9 ) ;
        assertEquals( wash.rgb().toHex(), model.resolve( ColorRef.of( id ) ).get().rgb().toHex() ) ;

        model.setMixing( model.getMixing().withStrength( 1 ) ) ;   // same recipe, other strength: a new shade
        assertTrue( model.liveMixInPalette().isEmpty() ) ;

        model.setMixing( model.getMixing().withStrength( 0.01 ) ) ;
        assertEquals( 0.05, model.getMixing().strength(), 1e-9 ) ;  // never all water

        File dir = Files.createTempDirectory( "wash" ).toFile() ;
        File f   = new File( dir, "w.palette.json" ) ;
        try {
            PaletteFile.write( f, "w", model.getPalette() ) ;
            assertTrue( Files.readString( f.toPath() ).contains( "\"strength\" : 0.4" ) ) ;
            PaletteFile.Loaded l = PaletteFile.read( f, n -> model.findPaint( n ).isPresent() ) ;
            assertEquals( model.getPalette(), l.palette() ) ;
        }
        finally {
            for( File x : dir.listFiles() ) x.delete() ;
            dir.delete() ;
        }
    }

    @Test
    public void explanationNamesTheCancellation() {
        model.addToMix( BLUE ) ;
        model.addToMix( ORANGE ) ;
        var ex = model.explainLiveMix().get() ;
        assertTrue( ex.summary(), ex.summary().startsWith( "Near-neutral grey" ) ) ;
        assertTrue( ex.summary(), ex.summary().contains( "cancel" ) ) ;
        assertTrue( ex.details().toString(), ex.details().stream().anyMatch( d -> d.contains( "100% of that cancels" ) && d.contains( "180°" ) ) ) ;
    }

    @Test
    public void removingFromTheMixTakesTheWholeWellAndKeepsTheTarget() {
        model.addToMix( BLUE ) ;
        model.addToMix( BLUE ) ;
        model.addToMix( ORANGE ) ;
        model.setTarget( Target.ofHex( "#808080" ) ) ;
        assertTrue( model.isInMix( "Blue" ) ) ;

        assertTrue( model.removeFromMix( BLUE ) ) ;
        assertFalse( model.isInMix( "Blue" ) ) ;
        assertEquals( 1, model.getMixing().ingredients().size() ) ;
        assertTrue( "taking a colour out is tuning, not a new case", model.getTarget().isPresent() ) ;
        assertFalse( "not in the pane", model.removeFromMix( BLUE ) ) ;
    }
}
