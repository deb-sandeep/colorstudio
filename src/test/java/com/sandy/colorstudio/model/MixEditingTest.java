package com.sandy.colorstudio.model;

import com.sandy.colorstudio.colorwheel.palette.PaletteColor ;
import com.sandy.colorstudio.colorwheel.palette.PaletteManager ;
import com.sandy.colorstudio.core.palette.ColorRef ;
import org.junit.Before ;
import org.junit.Test ;

import java.util.List ;

import static org.junit.Assert.* ;

public class MixEditingTest {

    private static final ColorRef BLUE   = ColorRef.of( "Blue" ) ;
    private static final ColorRef ORANGE = ColorRef.of( "Orange" ) ;
    private static final ColorRef WHITE  = ColorRef.of( "White" ) ;

    private final StudioModel model = new StudioModel() ;
    private String grey ;

    @Before
    public void setUp() {
        model.setSupply( new PaletteManager( List.of(
                new PaletteColor( "Blue",   0.8,    0, 0.40 ),
                new PaletteColor( "Orange", 0.8,  180, 0.70 ),
                new PaletteColor( "White",  0.0,    0, 0.98 ) ) ) ) ;
        model.addToMix( BLUE ) ;
        model.addToMix( ORANGE ) ;
        model.setMixing( model.getMixing().withName( "Grey" ) ) ;
        grey = model.addLiveMixToPalette() ;
    }

    @Test
    public void savingLinksThePaneToTheNewMix() {
        assertEquals( grey, model.getMixing().editingMixId() ) ;
        assertFalse( model.editedMixChanged() ) ;
    }

    @Test
    public void renamingInThePaneUpdatesTheSavedMix() {
        model.setMixing( model.getMixing().withName( "Neutral grey" ) ) ;
        assertTrue( model.editedMixChanged() ) ;
        assertEquals( "Grey", model.displayName( ColorRef.of( grey ) ) ) ;   // not until Update

        assertTrue( model.updateEditedMix() ) ;
        assertEquals( "Neutral grey", model.displayName( ColorRef.of( grey ) ) ) ;
        assertEquals( "Undo Rename mix Grey to Neutral grey", model.getCommands().currentState().undoName() ) ;
        assertFalse( model.editedMixChanged() ) ;

        model.getCommands().undo() ;
        assertEquals( "Grey", model.displayName( ColorRef.of( grey ) ) ) ;
    }

    @Test
    public void updateChangesTheRecipeInPlaceAndAddsNewSources() {
        int at = model.getPalette().members().indexOf( ColorRef.of( grey ) ) ;
        model.addToMix( WHITE ) ;
        model.setMixing( model.getMixing().withStrength( 0.5 ) ) ;
        assertTrue( model.updateEditedMix() ) ;

        var mix = model.getPalette().mix( grey ).get() ;
        assertEquals( 3, mix.recipe().size() ) ;
        assertEquals( 0.5, mix.strength(), 1e-9 ) ;
        assertTrue( model.getPalette().contains( WHITE ) ) ;
        assertEquals( at + 1, model.getPalette().members().indexOf( ColorRef.of( grey ) ) ) ;   // White went in before it
        assertEquals( 1, model.getPalette().mixes().size() ) ;                                   // updated, not added
    }

    @Test
    public void saveAsNewKeepsTheOriginal() {
        model.addToMix( BLUE ) ;   // 2:1 now
        String copy = model.addLiveMixToPalette() ;
        assertFalse( grey.equals( copy ) ) ;
        assertEquals( 1, model.getPalette().mix( grey ).get().recipe().get( 0 ).parts() ) ;
        assertEquals( "Grey (2)", model.displayName( ColorRef.of( copy ) ) ) ;   // names stay distinct
        assertEquals( copy, model.getMixing().editingMixId() ) ;               // the pane follows the new one
    }

    @Test
    public void aMixCantBeRebuiltFromItself() {
        model.addToMix( ColorRef.of( grey ) ) ;
        assertNotNull( model.whyCannotUpdate() ) ;
        assertFalse( model.updateEditedMix() ) ;
        assertNotNull( model.addLiveMixToPalette() ) ;   // but it can be saved as a new mix
    }

    @Test
    public void loadingAnAutoNamedMixKeepsItsNameAutomatic() {
        model.setMixing( model.getMixing().cleared() ) ;
        model.addToMix( BLUE ) ;
        model.addToMix( WHITE ) ;
        String auto = model.addLiveMixToPalette() ;
        assertEquals( "Blue + White", model.displayName( ColorRef.of( auto ) ) ) ;

        model.setMixing( model.getMixing().cleared() ) ;
        model.loadMixIntoPane( auto ) ;
        assertEquals( "", model.getMixing().name() ) ;
        model.addToMix( BLUE ) ;
        assertTrue( model.updateEditedMix() ) ;
        assertEquals( "2 Blue + 1 White", model.displayName( ColorRef.of( auto ) ) ) ;
    }

    @Test
    public void undoingTheEditedMixAwayStopsEditing() {
        model.getCommands().undo() ;   // removes "Grey"
        assertNull( model.getMixing().editingMixId() ) ;
        assertEquals( 2, model.getMixing().ingredients().size() ) ;   // the wells stay
    }

    @Test
    public void renameFromTheMenu() {
        model.renameMix( grey, "  Dove  " ) ;
        assertEquals( "Dove", model.displayName( ColorRef.of( grey ) ) ) ;
        assertEquals( "Dove", model.getMixing().name() ) ;   // the pane editing it follows
        model.renameMix( grey, " " ) ;                        // blank: ignored
        assertEquals( "Dove", model.displayName( ColorRef.of( grey ) ) ) ;
    }

    @Test
    public void enterRenamesOnlyTheName() {
        model.addToMix( WHITE ) ;                                    // a pending recipe change
        model.setMixing( model.getMixing().withName( "Slate" ) ) ;
        assertTrue( model.renameEditedMix() ) ;
        assertEquals( "Slate", model.displayName( ColorRef.of( grey ) ) ) ;
        assertEquals( 2, model.getPalette().mix( grey ).get().recipe().size() ) ;   // recipe not saved
        assertTrue( model.editedMixChanged() ) ;                                    // still pending
        assertFalse( model.renameEditedMix() ) ;                                    // same name: nothing

        model.setMixing( model.getMixing().withName( "" ) ) ;       // blank: back to the automatic name
        assertTrue( model.renameEditedMix() ) ;
        assertEquals( "Blue + Orange", model.displayName( ColorRef.of( grey ) ) ) ;
        assertEquals( "", model.getMixing().name() ) ;
    }
}
