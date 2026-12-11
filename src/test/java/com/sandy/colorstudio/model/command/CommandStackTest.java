package com.sandy.colorstudio.model.command;

import com.sandy.colorstudio.model.event.ModelEvent.UndoStateChanged ;
import org.junit.Test ;

import java.util.ArrayList ;
import java.util.List ;

import static org.junit.Assert.* ;

public class CommandStackTest {

    /** Adds a fixed amount to a shared counter. */
    private static class AddCommand extends StudioCommand {
        private final int[] counter ;
        private final int   amount ;
        AddCommand( int[] counter, int amount ) {
            super( "Add " + amount ) ;
            this.counter = counter ;
            this.amount  = amount ;
        }
        @Override protected void apply()  { counter[0] += amount ; }
        @Override protected void revert() { counter[0] -= amount ; }
    }

    @Test
    public void executeUndoRedo() {
        List<UndoStateChanged> events = new ArrayList<>() ;
        CommandStack stack = new CommandStack( events::add ) ;
        int[] counter = { 0 } ;

        stack.execute( new AddCommand( counter, 2 ) ) ;
        stack.execute( new AddCommand( counter, 5 ) ) ;
        assertEquals( 7, counter[0] ) ;
        assertEquals( new UndoStateChanged( true, false, "Undo Add 5", "" ), events.get( events.size() - 1 ) ) ;

        stack.undo() ;
        assertEquals( 2, counter[0] ) ;
        assertEquals( new UndoStateChanged( true, true, "Undo Add 2", "Redo Add 5" ), events.get( events.size() - 1 ) ) ;

        stack.redo() ;
        assertEquals( 7, counter[0] ) ;

        stack.undo() ;
        stack.undo() ;
        assertEquals( 0, counter[0] ) ;
        assertFalse( stack.canUndo() ) ;

        stack.undo() ;   // Nothing to undo: no change, no exception
        assertEquals( 0, counter[0] ) ;
    }

    @Test
    public void newCommandDropsRedoHistory() {
        CommandStack stack = new CommandStack( e -> {} ) ;
        int[] counter = { 0 } ;

        stack.execute( new AddCommand( counter, 1 ) ) ;
        stack.undo() ;
        assertTrue( stack.canRedo() ) ;

        stack.execute( new AddCommand( counter, 3 ) ) ;
        assertFalse( stack.canRedo() ) ;
        assertEquals( 3, counter[0] ) ;
    }

    @Test
    public void clearForgetsHistory() {
        CommandStack stack = new CommandStack( e -> {} ) ;
        stack.execute( new AddCommand( new int[1], 1 ) ) ;
        stack.clear() ;
        assertFalse( stack.canUndo() ) ;
        assertFalse( stack.canRedo() ) ;
    }
}
