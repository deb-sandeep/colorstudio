package com.sandy.colorstudio.model;

import com.sandy.colorstudio.colorwheel.palette.PaletteColor ;
import com.sandy.colorstudio.colorwheel.palette.PaletteManager ;
import com.sandy.colorstudio.core.mixing.OptimalMixSearch.Result ;
import com.sandy.colorstudio.core.palette.ColorRef ;
import com.sandy.colorstudio.model.event.ModelEvent ;
import org.junit.Before ;
import org.junit.Test ;

import java.util.ArrayList ;
import java.util.List ;

import static org.junit.Assert.* ;

public class TargetSearchTest {

    private static final ColorRef BLUE   = ColorRef.of( "Blue" ) ;
    private static final ColorRef YELLOW = ColorRef.of( "Yellow" ) ;

    private final StudioModel model = new StudioModel() ;
    private final List<ModelEvent> events = new ArrayList<>() ;

    @Before
    public void setUp() {
        model.setSupply( new PaletteManager( List.of(
                new PaletteColor( "Blue",   0.85,   0, 0.42 ),
                new PaletteColor( "Yellow", 0.90, 125, 0.88 ),
                new PaletteColor( "Red",    0.85, -115, 0.58 ) ) ) ) ;
        model.addListener( events::add ) ;
    }

    private List<Result> run() {
        return model.newSearch().get().search( model.getTarget().get().rgb(), 4, () -> false, p -> {} ) ;
    }

    @Test
    public void aWheelPointTargetGetsTheDefaultLightness() {
        model.setTarget( Target.atWheel( 0.5, 60, model.nextPickLightness() ) ) ;
        assertEquals( ViewSettings.DEFAULT.sliceLightness(), model.getTarget().get().placement().lightness(), 1e-9 ) ;
        assertEquals( 60, model.getTarget().get().placement().theta(), 1e-9 ) ;
        assertTrue( events.get( events.size() - 1 ) instanceof ModelEvent.TargetChanged ) ;
    }

    @Test
    public void lightnessKeepsThePlaceOnTheWheel() {
        model.setTarget( Target.atWheel( 0.4, -30, 0.5 ) ) ;
        model.setTargetLightness( 0.8 ) ;
        Target t = model.getTarget().get() ;
        assertEquals( 0.4, t.placement().r(), 1e-9 ) ;
        assertEquals( -30, t.placement().theta(), 1e-9 ) ;
        assertEquals( 0.8, t.placement().lightness(), 1e-9 ) ;
        assertEquals( 0.8, model.nextPickLightness(), 1e-9 ) ;   // the next pick keeps it
    }

    @Test
    public void hexTargets() {
        Target t = Target.ofHex( " 8a5a3c " ) ;
        assertEquals( "#8A5A3C", t.rgb().toHex() ) ;
        assertEquals( Target.Source.HEX, t.source() ) ;
        try {
            Target.ofHex( "#12345" ) ;
            fail() ;
        }
        catch( IllegalArgumentException expected ) {}
    }

    @Test
    public void searchPoolIsSupplyPlusPaletteMixesAndKnowsThePalette() {
        model.addToPalette( BLUE ) ;
        model.addToMix( BLUE ) ;
        model.addToMix( YELLOW ) ;
        String green = model.addLiveMixToPalette() ;
        var pool = model.searchPool() ;
        assertEquals( 4, pool.size() ) ;
        assertTrue( pool.stream().anyMatch( c -> c.ref().id().equals( green ) && c.inPalette() ) ) ;
        assertTrue( pool.stream().anyMatch( c -> c.ref().equals( BLUE ) && c.inPalette() ) ) ;
        assertTrue( pool.stream().anyMatch( c -> c.ref().equals( YELLOW ) && c.inPalette() ) ) ;      // came in with the mix
        assertTrue( pool.stream().anyMatch( c -> c.ref().id().equals( "Red" ) && !c.inPalette() ) ) ;
    }

    @Test
    public void aResultFillsThePaneAndTheOldMixCanComeBack() {
        model.addToMix( ColorRef.of( "Red" ) ) ;
        var before = model.getMixing() ;
        model.setTarget( Target.atWheel( 0.3, 70, 0.7 ) ) ;
        List<Result> results = run() ;
        model.searchFinished( results ) ;

        assertEquals( results.get( 0 ).recipe(), model.getMixing().ingredients() ) ;
        assertEquals( results.get( 0 ).strength(), model.getMixing().strength(), 1e-9 ) ;
        assertNull( model.getMixing().editingMixId() ) ;
        assertTrue( model.liveMixDelta().get() < 20 ) ;
        assertEquals( results.get( 0 ).deltaE(), model.liveMixDelta().get(), 1e-6 ) ;   // the pane shows what the search promised

        model.applySearchResult( results.get( 1 ) ) ;               // trying an alternative…
        assertTrue( model.canRestoreMixBeforeSearch() ) ;
        model.restoreMixBeforeSearch() ;                            // …still goes back to the original
        assertEquals( before, model.getMixing() ) ;
        assertFalse( model.canRestoreMixBeforeSearch() ) ;
    }

    @Test
    public void aNewTargetDropsOldResults() {
        model.setTarget( Target.atWheel( 0.3, 70, 0.7 ) ) ;
        model.searchFinished( run() ) ;
        assertFalse( model.getSearchResults().isEmpty() ) ;
        model.setTarget( Target.atWheel( 0.6, -100, 0.5 ) ) ;
        assertTrue( model.getSearchResults().isEmpty() ) ;
        model.setTarget( null ) ;
        assertTrue( model.newSearch().isEmpty() ) ;
        assertTrue( model.liveMixDelta().isEmpty() ) ;
    }

    @Test
    public void settingsReachTheSearch() {
        model.setSearchSettings( SearchSettings.DEFAULT.withMaxColours( 1 ).withAllowWater( false ) ) ;
        model.setTarget( Target.atWheel( 0.3, 70, 0.7 ) ) ;
        for( Result r : run() ) {
            assertEquals( 1, r.recipe().size() ) ;
            assertEquals( 1.0, r.strength(), 0 ) ;
        }
    }

    @Test
    public void startingANewCaseClearsTheTarget() {
        model.setTarget( Target.atWheel( 0.3, 70, 0.7 ) ) ;
        model.searchFinished( run() ) ;

        // Tuning the found mix keeps the target
        var found = model.getMixing() ;
        model.setMixing( found.withStrength( 0.5 ) ) ;
        model.setMixing( model.getMixing().withParts( found.ingredients().get( 0 ).ref(), 3 ) ) ;
        model.applySearchResult( model.getSearchResults().get( 1 ) ) ;
        assertTrue( model.getTarget().isPresent() ) ;

        // Adding a colour starts a new case
        model.addToMix( ColorRef.of( "Red" ) ) ;
        assertTrue( model.getTarget().isEmpty() ) ;
        assertTrue( model.getSearchResults().isEmpty() ) ;
        assertFalse( model.canRestoreMixBeforeSearch() ) ;
        assertTrue( events.get( events.size() - 1 ) instanceof ModelEvent.MixingChanged ) ;

        // So do clearing the pane and loading a saved mix
        model.setTarget( Target.atWheel( 0.3, 70, 0.7 ) ) ;
        model.clearMixing() ;
        assertTrue( model.getTarget().isEmpty() ) ;
        assertTrue( model.getMixing().isEmpty() ) ;

        model.addToMix( BLUE ) ;
        model.addToMix( YELLOW ) ;
        String green = model.addLiveMixToPalette() ;
        model.setTarget( Target.atWheel( 0.3, 70, 0.7 ) ) ;
        model.loadMixIntoPane( green ) ;
        assertTrue( model.getTarget().isEmpty() ) ;
    }

    @Test
    public void theSliceAndTheTargetShareOneLightness() {
        model.setTarget( Target.atWheel( 0.4, -30, 0.5 ) ) ;
        assertEquals( 0.5, model.getView().sliceLightness(), 1e-9 ) ;          // the slice follows the target

        model.setView( model.getView().withSliceLightness( 0.72 ) ) ;           // and the target follows the slice
        assertEquals( 0.72, model.getTarget().get().placement().lightness(), 1e-9 ) ;
        assertEquals( -30, model.getTarget().get().placement().theta(), 1e-9 ) ;

        model.setTarget( Target.ofHex( "#FFFFFF" ) ) ;                          // beyond the slice's range: the target keeps its own L
        assertEquals( ViewSettings.MAX_SLICE_L, model.getView().sliceLightness(), 1e-9 ) ;
        assertEquals( "#FFFFFF", model.getTarget().get().rgb().toHex() ) ;

        model.setTarget( null ) ;
        model.setView( model.getView().withSliceLightness( 0.3 ) ) ;
        assertEquals( 0.3, model.nextPickLightness(), 1e-9 ) ;                  // a wheel pick takes the slice's L
    }
}
