package com.sandy.colorstudio.model.command;

import com.sandy.colorstudio.model.event.ModelEvent.UndoStateChanged ;

import javax.swing.undo.UndoManager ;
import java.util.function.Consumer ;

/**
 * Executes commands and keeps the undo history. Every change in history
 * state is reported as an {@link UndoStateChanged} event so the Undo / Redo
 * actions can follow it.
 */
public class CommandStack {

    private final UndoManager                history = new UndoManager() ;
    private final Consumer<UndoStateChanged> events ;

    /** @param events where undo-state events go (the model's fire method) */
    public CommandStack( Consumer<UndoStateChanged> events ) {
        this.events = events ;
        history.setLimit( 500 ) ;
    }

    /** Applies the command and records it for undo. */
    public void execute( StudioCommand command ) {
        command.apply() ;
        history.addEdit( command ) ;
        fireState() ;
    }

    public void undo() {
        if( history.canUndo() ) {
            history.undo() ;
            fireState() ;
        }
    }

    public void redo() {
        if( history.canRedo() ) {
            history.redo() ;
            fireState() ;
        }
    }

    public boolean canUndo() { return history.canUndo() ; }
    public boolean canRedo() { return history.canRedo() ; }

    /** Forgets all history, e.g. after a new palette or session is loaded. */
    public void clear() {
        history.discardAllEdits() ;
        fireState() ;
    }

    public UndoStateChanged currentState() {
        return new UndoStateChanged( history.canUndo(), history.canRedo(),
                                     history.canUndo() ? history.getUndoPresentationName() : "",
                                     history.canRedo() ? history.getRedoPresentationName() : "" ) ;
    }

    private void fireState() {
        events.accept( currentState() ) ;
    }
}
