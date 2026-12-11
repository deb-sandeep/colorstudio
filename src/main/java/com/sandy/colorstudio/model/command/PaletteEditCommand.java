package com.sandy.colorstudio.model.command;

import com.sandy.colorstudio.core.palette.CustomPalette ;
import com.sandy.colorstudio.model.StudioModel ;

/**
 * Any edit to the custom palette. The palette is immutable, so the command
 * just swaps between the value before and the value after.
 */
public class PaletteEditCommand extends StudioCommand {

    private final StudioModel   model ;
    private final CustomPalette before ;
    private final CustomPalette after ;

    /** @param name for the Edit menu, e.g. "Add Burnt Sienna" */
    public PaletteEditCommand( StudioModel model, String name,
                               CustomPalette before, CustomPalette after ) {
        super( name ) ;
        this.model  = model ;
        this.before = before ;
        this.after  = after ;
    }

    @Override
    protected void apply() {
        model.applyPalette( after ) ;
    }

    @Override
    protected void revert() {
        model.applyPalette( before ) ;
    }
}
