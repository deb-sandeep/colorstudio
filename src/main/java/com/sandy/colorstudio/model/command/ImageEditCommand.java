package com.sandy.colorstudio.model.command;

import com.sandy.colorstudio.image.pipeline.Pipeline ;
import com.sandy.colorstudio.image.region.Region ;
import com.sandy.colorstudio.model.StudioModel ;

import javax.swing.undo.UndoableEdit ;
import java.util.Objects ;

/**
 * Any change to the image's operations (crop, blur, pixelate, reset). The
 * pipeline is immutable, so the command just swaps between the value before
 * and the value after.
 *
 * A change made by a slider names its {@link Slot} (the blur or the
 * pixelation of one area). Consecutive changes to the same slot merge into
 * one undo step, so dragging a slider is undone in one go.
 */
public class ImageEditCommand extends StudioCommand {

    /** Which effect on which area a slider adjusts: blur or pixelate, on a region or (null) the whole image. */
    public record Slot( boolean blur, Region region ) {}

    private final StudioModel model ;
    private final Pipeline    before ;
    private       Pipeline    after ;
    private final Slot        slot ;
    private       String      label ;

    /** @param name for the Edit menu, e.g. "Blur σ 4 (lasso)" */
    public ImageEditCommand( StudioModel model, String name, Pipeline before, Pipeline after ) {
        this( model, name, before, after, null ) ;
    }

    /** @param slot what a slider adjusts, so later adjustments of it merge into this step; null for none */
    public ImageEditCommand( StudioModel model, String name, Pipeline before, Pipeline after, Slot slot ) {
        super( name ) ;
        this.model  = model ;
        this.before = before ;
        this.after  = after ;
        this.slot   = slot ;
        this.label  = name ;
    }

    @Override
    protected void apply() {
        model.applyImagePipeline( after ) ;
    }

    @Override
    protected void revert() {
        model.applyImagePipeline( before ) ;
    }

    @Override
    public String getPresentationName() {
        return label ;
    }

    /** Takes in the next adjustment of the same slot, so both are one undo step. */
    @Override
    public boolean addEdit( UndoableEdit next ) {
        if( !( next instanceof ImageEditCommand c ) || slot == null || !canUndo() ) return false ;
        if( !slot.equals( c.slot ) || !Objects.equals( after, c.before ) ) return false ;
        after = c.after ;
        label = c.label ;
        c.die() ;
        return true ;
    }
}
