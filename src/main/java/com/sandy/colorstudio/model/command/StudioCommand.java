package com.sandy.colorstudio.model.command;

import javax.swing.undo.AbstractUndoableEdit ;

/**
 * One undoable change to the model. Subclasses capture what they need in
 * their constructor and implement {@link #apply()} and {@link #revert()}.
 *
 * Never call apply() directly: hand the command to
 * {@link CommandStack#execute(StudioCommand)}, which applies it and records
 * it for undo. apply() runs again on every redo, so it must be repeatable
 * from the state revert() leaves behind.
 */
public abstract class StudioCommand extends AbstractUndoableEdit {

    private final String name ;

    /** @param name shown in the Edit menu, e.g. "Add Burnt Sienna" */
    protected StudioCommand( String name ) {
        this.name = name ;
    }

    /** Makes the change and fires the matching model events. */
    protected abstract void apply() ;

    /** Undoes exactly what {@link #apply()} did and fires the matching model events. */
    protected abstract void revert() ;

    @Override
    public final void undo() {
        super.undo() ;
        revert() ;
    }

    @Override
    public final void redo() {
        super.redo() ;
        apply() ;
    }

    @Override
    public String getPresentationName() {
        return name ;
    }
}
