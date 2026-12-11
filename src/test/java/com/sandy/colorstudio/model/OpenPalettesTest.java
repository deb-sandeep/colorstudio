package com.sandy.colorstudio.model;

import com.sandy.colorstudio.colorwheel.palette.PaletteManager ;
import com.sandy.colorstudio.core.palette.ColorRef ;
import com.sandy.colorstudio.core.palette.CustomPalette ;
import com.sandy.colorstudio.model.event.ModelEvent ;
import org.junit.Test ;

import java.io.File ;
import java.util.ArrayList ;
import java.util.List ;

import static org.junit.Assert.* ;

public class OpenPalettesTest {

    private final StudioModel model = new StudioModel() ;
    private static final ColorRef ULTRA = ColorRef.of( "Ultramarine" ), SIENNA = ColorRef.of( "Burnt Sienna" ),
                                  YELLOW = ColorRef.of( "Cadmium Yellow" ) ;

    public OpenPalettesTest() throws Exception {
        model.setSupply( PaletteManager.fromDefaultConfig() ) ;
    }

    private static CustomPalette of( ColorRef... refs ) {
        return new CustomPalette( List.of( refs ) ) ;
    }

    @Test
    public void openingAddsTabsAndReusesAnUntouchedUntitledOne() {
        assertEquals( 1, model.getOpenPalettes().size() ) ;
        assertEquals( 0, model.openPalette( of( ULTRA ), "blues", new File( "/p/blues.palette.json" ) ) ) ;   // reused
        assertEquals( 1, model.getOpenPalettes().size() ) ;
        assertEquals( 1, model.openPalette( of( SIENNA ), "earths", new File( "/p/earths.palette.json" ) ) ) ;
        assertEquals( 2, model.getOpenPalettes().size() ) ;
        assertEquals( 1, model.getActivePaletteIndex() ) ;
        assertEquals( "earths", model.getPaletteName() ) ;
        assertTrue( model.isInPalette( "Burnt Sienna" ) ) ;
        assertFalse( model.isInPalette( "Ultramarine" ) ) ;
        assertEquals( 0, model.findOpenPalette( new File( "/p/blues.palette.json" ) ) ) ;
        assertEquals( -1, model.findOpenPalette( new File( "/p/other.palette.json" ) ) ) ;

        List<ModelEvent> events = new ArrayList<>() ;
        model.addListener( events::add ) ;
        model.activatePalette( 0 ) ;
        assertEquals( "blues", model.getPaletteName() ) ;
        assertTrue( model.isInPalette( "Ultramarine" ) ) ;
        assertTrue( events.stream().anyMatch( e -> e instanceof ModelEvent.PaletteChanged ) ) ;
        assertTrue( events.stream().anyMatch( e -> e instanceof ModelEvent.OpenPalettesChanged ) ) ;
    }

    @Test
    public void eachPaletteKeepsItsOwnUndoHistoryAndUnsavedState() {
        model.openPalette( of( ULTRA ), "blues", new File( "/p/blues.palette.json" ) ) ;
        model.addToPalette( SIENNA ) ;
        model.openPalette( of(), "earths", new File( "/p/earths.palette.json" ) ) ;
        assertFalse( model.getCommands().canUndo() ) ;   // earths has no history yet
        assertFalse( model.isPaletteDirty() ) ;
        assertTrue( model.getOpenPalette( 0 ).dirty() ) ;

        model.activatePalette( 0 ) ;
        assertTrue( model.getCommands().canUndo() ) ;
        model.getCommands().undo() ;
        assertEquals( 1, model.getPalette().size() ) ;
        assertFalse( model.isPaletteDirty() ) ;

        model.addToPalette( YELLOW ) ;
        model.paletteSaved( 0, "blues", new File( "/p/blues.palette.json" ) ) ;
        assertFalse( model.getOpenPalette( 0 ).dirty() ) ;
    }

    @Test
    public void closingMovesToANeighbourAndTheLastLeavesAnEmptyOne() {
        model.openPalette( of( ULTRA ), "a", new File( "/p/a.palette.json" ) ) ;
        model.openPalette( of( SIENNA ), "b", new File( "/p/b.palette.json" ) ) ;
        model.openPalette( of( YELLOW ), "c", new File( "/p/c.palette.json" ) ) ;
        model.activatePalette( 1 ) ;
        model.closePalette( 1 ) ;
        assertEquals( List.of( "a", "c" ), model.getOpenPalettes().stream().map( StudioModel.OpenPaletteInfo::name ).toList() ) ;
        assertEquals( "c", model.getPaletteName() ) ;
        model.closePalette( 0 ) ;                       // closing another tab keeps the active one
        assertEquals( "c", model.getPaletteName() ) ;
        assertEquals( 0, model.getActivePaletteIndex() ) ;
        model.closePalette( 0 ) ;
        assertEquals( 1, model.getOpenPalettes().size() ) ;
        assertEquals( StudioModel.UNTITLED, model.getPaletteName() ) ;
        assertTrue( model.getPalette().members().isEmpty() ) ;
        assertNull( model.getPaletteFile() ) ;
    }

    @Test
    public void switchingDropsThePreviousPalettesMixesFromThePane() {
        model.openPalette( of( ULTRA, SIENNA ), "a", new File( "/p/a.palette.json" ) ) ;
        model.addToMix( ULTRA ) ;
        model.addToMix( SIENNA ) ;
        String mixId = model.addLiveMixToPalette() ;
        model.clearMixing() ;
        model.addToMix( ColorRef.of( mixId ) ) ;
        model.addToMix( YELLOW ) ;
        assertEquals( 2, model.getMixing().ingredients().size() ) ;

        model.openPalette( of( YELLOW ), "b", new File( "/p/b.palette.json" ) ) ;
        assertEquals( List.of( YELLOW ), model.getMixing().ingredients().stream().map( i -> i.ref() ).toList() ) ;
        assertNull( model.getMixing().editingMixId() ) ;
    }

    @Test
    public void addingToAnotherPaletteMakesItActive() {
        model.openPalette( of( ULTRA ), "a", new File( "/p/a.palette.json" ) ) ;
        model.openPalette( of(), "b", new File( "/p/b.palette.json" ) ) ;
        model.addAllToPalette( 0, List.of( SIENNA, YELLOW ), "Add paints from image" ) ;
        assertEquals( 0, model.getActivePaletteIndex() ) ;
        assertEquals( 3, model.getPalette().size() ) ;
        model.getCommands().undo() ;
        assertEquals( 1, model.getPalette().size() ) ;
        assertTrue( model.getOpenPalette( 1 ).palette().members().isEmpty() ) ;
    }

    @Test
    public void replacingAllOpenPalettes() {
        model.openPalette( of( ULTRA ), "a", new File( "/p/a.palette.json" ) ) ;
        model.replaceOpenPalettes( List.of( new StudioModel.PaletteContent( of( SIENNA ), "x", new File( "/p/x.palette.json" ) ),
                                            new StudioModel.PaletteContent( of( YELLOW ), "y", new File( "/p/y.palette.json" ) ) ), 1 ) ;
        assertEquals( 2, model.getOpenPalettes().size() ) ;
        assertEquals( "y", model.getPaletteName() ) ;
        assertFalse( model.getOpenPalette( 0 ).dirty() ) ;
        model.replaceOpenPalettes( List.of(), 0 ) ;
        assertEquals( 1, model.getOpenPalettes().size() ) ;
        assertEquals( StudioModel.UNTITLED, model.getPaletteName() ) ;
    }
}
