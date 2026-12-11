package com.sandy.colorstudio.model;

import com.sandy.colorstudio.colorwheel.palette.PaletteColor ;
import com.sandy.colorstudio.colorwheel.palette.PaletteManager ;
import com.sandy.colorstudio.colorwheel.WheelPoint ;
import com.sandy.colorstudio.core.palette.ColorRef ;
import com.sandy.colorstudio.core.palette.CustomPalette ;
import com.sandy.colorstudio.model.event.ModelEvent ;
import org.junit.Before ;
import org.junit.Test ;

import java.io.File ;
import java.util.ArrayList ;
import java.util.List ;

import static org.junit.Assert.* ;

public class PaletteEditingTest {

    private static final ColorRef BLUE   = ColorRef.of( "Blue" ) ;
    private static final ColorRef RED    = ColorRef.of( "Red" ) ;
    private static final ColorRef YELLOW = ColorRef.of( "Yellow" ) ;

    private final StudioModel      model  = new StudioModel() ;
    private final List<ModelEvent> events = new ArrayList<>() ;

    @Before
    public void setUp() {
        model.setSupply( new PaletteManager( List.of(
                new PaletteColor( "Blue",   1.0,    0, 0.5 ),
                new PaletteColor( "Red",    1.0, -120, 0.5 ),
                new PaletteColor( "Yellow", 1.0,  120, 0.8 ) ) ) ) ;
        model.addListener( events::add ) ;
    }

    @Test
    public void addRemoveUndoRedo() {
        model.addToPalette( BLUE ) ;
        model.addToPalette( RED ) ;
        model.addToPalette( RED ) ;   // already there: no command
        assertEquals( List.of( BLUE, RED ), model.getPalette().members() ) ;
        assertEquals( "Undo Add Red", model.getCommands().currentState().undoName() ) ;

        model.removeFromPalette( BLUE ) ;
        assertEquals( List.of( RED ), model.getPalette().members() ) ;

        model.getCommands().undo() ;
        assertEquals( List.of( BLUE, RED ), model.getPalette().members() ) ;
        model.getCommands().undo() ;
        model.getCommands().undo() ;
        assertEquals( CustomPalette.EMPTY, model.getPalette() ) ;
        assertFalse( model.getCommands().canUndo() ) ;

        model.getCommands().redo() ;
        assertEquals( List.of( BLUE ), model.getPalette().members() ) ;
    }

    @Test
    public void dirtyFollowsSavedStateThroughUndo() {
        assertFalse( model.isPaletteDirty() ) ;
        model.addToPalette( BLUE ) ;
        assertTrue( model.isPaletteDirty() ) ;
        assertEquals( new ModelEvent.PaletteDocumentChanged( StudioModel.UNTITLED, null, true ), lastDocEvent() ) ;

        File f = new File( "/tmp/x.palette.json" ) ;
        model.paletteSaved( "x", f ) ;
        assertFalse( model.isPaletteDirty() ) ;

        model.addToPalette( RED ) ;
        assertTrue( model.isPaletteDirty() ) ;
        model.getCommands().undo() ;   // back to what was saved
        assertFalse( model.isPaletteDirty() ) ;
        assertEquals( new ModelEvent.PaletteDocumentChanged( "x", f, false ), lastDocEvent() ) ;
    }

    @Test
    public void loadingClearsHistoryAndCountsAsSaved() {
        model.addToPalette( BLUE ) ;
        model.loadPalette( new CustomPalette( List.of( RED, YELLOW ) ), "warm", new File( "/tmp/warm.palette.json" ) ) ;
        assertFalse( model.isPaletteDirty() ) ;
        assertFalse( model.getCommands().canUndo() ) ;
        assertEquals( "warm", model.getPaletteName() ) ;
    }

    @Test
    public void gamutFollowsThePalette() {
        model.addToPalette( BLUE ) ;
        model.addToPalette( RED ) ;
        model.addToPalette( YELLOW ) ;
        assertEquals( 3, model.getGamut().cornerCount() ) ;
        assertTrue( model.getGamut().contains( new WheelPoint( 0, 0 ) ) ) ;

        model.removeFromPalette( YELLOW ) ;
        assertEquals( 2, model.getGamut().cornerCount() ) ;
        assertFalse( model.getGamut().contains( new WheelPoint( 0, 0 ) ) ) ;   // grey is not between blue and red
    }

    @Test
    public void moveKeepsMembersAndIsUndoable() {
        model.addToPalette( BLUE ) ;
        model.addToPalette( RED ) ;
        model.addToPalette( YELLOW ) ;
        model.movePaletteMember( 2, 0 ) ;
        assertEquals( List.of( YELLOW, BLUE, RED ), model.getPalette().members() ) ;
        model.getCommands().undo() ;
        assertEquals( List.of( BLUE, RED, YELLOW ), model.getPalette().members() ) ;
    }

    private ModelEvent.PaletteDocumentChanged lastDocEvent() {
        for( int i = events.size() - 1; i >= 0; i-- ) {
            if( events.get( i ) instanceof ModelEvent.PaletteDocumentChanged d ) return d ;
        }
        return null ;
    }

    @Test
    public void clearingThePaletteIsOneUndoableStepThatKeepsItsFile() {
        java.io.File f = new java.io.File( "/palettes/dusk.palette.json" ) ;
        model.loadPalette( com.sandy.colorstudio.core.palette.CustomPalette.EMPTY.withAdded( YELLOW ), "dusk", f ) ;
        model.addToPalette( BLUE ) ;
        model.addToPalette( RED ) ;
        var before = model.getPalette() ;

        model.clearPalette() ;
        assertTrue( model.getPalette().members().isEmpty() ) ;
        assertEquals( f, model.getPaletteFile() ) ;
        assertEquals( "dusk", model.getPaletteName() ) ;
        assertTrue( model.isPaletteDirty() ) ;
        assertEquals( "Undo Clear palette", model.getCommands().currentState().undoName() ) ;

        model.getCommands().undo() ;
        assertEquals( before, model.getPalette() ) ;
        model.getCommands().redo() ;
        assertTrue( model.getPalette().members().isEmpty() ) ;

        model.getCommands().undo() ;
        model.getCommands().undo() ;
        model.getCommands().undo() ;
        assertFalse( model.getCommands().canUndo() ) ;
        model.clearPalette() ;
        model.clearPalette() ;                         // already empty: no second step
        model.getCommands().undo() ;
        assertFalse( model.getCommands().canUndo() ) ;
    }

    @Test
    public void addingSeveralIsOneUndoStepAndANewPaletteIsUnsaved() {
        StudioModel m = new StudioModel() ;
        try { m.setSupply( com.sandy.colorstudio.colorwheel.palette.PaletteManager.fromDefaultConfig() ) ; }
        catch( Exception e ) { throw new RuntimeException( e ) ; }
        java.util.List<com.sandy.colorstudio.core.mixing.OptimalMixSearch.Candidate> supply = m.supplyCandidates() ;
        assertTrue( supply.size() > 10 ) ;
        com.sandy.colorstudio.core.palette.ColorRef a = supply.get( 0 ).ref(), b = supply.get( 1 ).ref(), c = supply.get( 2 ).ref() ;

        m.addToPalette( a ) ;
        m.addAllToPalette( java.util.List.of( a, b, c ), "Add paints from image" ) ;   // a is already there
        assertEquals( 3, m.getPalette().size() ) ;
        assertEquals( 3, m.palettePaintCandidates().size() ) ;
        m.getCommands().undo() ;
        assertEquals( 1, m.getPalette().size() ) ;

        m.startNewPalette( "dusk palette", java.util.List.of( b, c ), "Paints from dusk.jpg" ) ;
        assertEquals( "dusk palette", m.getPaletteName() ) ;
        assertNull( m.getPaletteFile() ) ;
        assertEquals( 2, m.getPalette().size() ) ;
        assertTrue( m.isPaletteDirty() ) ;
        m.getCommands().undo() ;
        assertEquals( 0, m.getPalette().size() ) ;
        assertFalse( m.getCommands().canUndo() ) ;   // the old palette's history is gone
    }
}
