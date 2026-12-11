package com.sandy.colorstudio.model.event;

import com.sandy.colorstudio.colorwheel.WheelPoint ;
import com.sandy.colorstudio.core.mixing.OptimalMixSearch ;
import com.sandy.colorstudio.core.mixing.ResolvedColor ;
import com.sandy.colorstudio.core.palette.CustomPalette ;
import com.sandy.colorstudio.image.ImageDocument ;
import com.sandy.colorstudio.model.ImageSample ;
import com.sandy.colorstudio.model.ImageState ;
import com.sandy.colorstudio.model.MixingState ;
import com.sandy.colorstudio.model.SearchSettings ;
import com.sandy.colorstudio.model.Target ;
import com.sandy.colorstudio.model.ViewSettings ;
import com.sandy.colorstudio.model.WheelFilter ;

import java.io.File ;
import java.util.List ;

/**
 * A change to the studio model. Listeners check the concrete type with
 * instanceof. New event types are added here as the model grows.
 */
public sealed interface ModelEvent {

    /** The supply paints were (re)loaded. */
    record SupplyLoaded( int paintCount ) implements ModelEvent {}

    /**
     * The undo history changed.
     *
     * @param undoName menu text for Undo, e.g. "Undo Add Burnt Sienna", or "" if nothing to undo
     * @param redoName menu text for Redo, e.g. "Redo Add Burnt Sienna", or "" if nothing to redo
     */
    record UndoStateChanged( boolean canUndo, boolean canRedo,
                             String undoName, String redoName ) implements ModelEvent {}

    /** The selected colour changed. colorId is null when nothing is selected. */
    record SelectionChanged( String colorId ) implements ModelEvent {}

    /** The wheel filter changed; the set of matching colours may have changed with it. */
    record FilterChanged( WheelFilter filter, int matchCount ) implements ModelEvent {}

    /** View settings (fill, labels, gamut, palette sort) changed. */
    record ViewChanged( ViewSettings view ) implements ModelEvent {}

    /** The custom palette's members changed (edit, undo, redo, new or opened palette). */
    record PaletteChanged( CustomPalette palette ) implements ModelEvent {}

    /**
     * The palette's name, file or saved state changed.
     *
     * @param name  the palette name (from its file name; "Untitled" if never saved)
     * @param file  the file the palette was last opened from or saved to, or null if never saved
     * @param dirty true if the palette differs from what is in that file
     */
    record PaletteDocumentChanged( String name, File file, boolean dirty ) implements ModelEvent {}

    /**
     * Palettes were opened or closed, another became active, or one's name
     * or unsaved state changed. Read the details from the model.
     */
    record OpenPalettesChanged( int count, int active ) implements ModelEvent {}

    /**
     * The mixing pane changed (ingredients, parts, name or model), or the
     * live mix's colour did (a palette or supply change).
     *
     * @param live the live mix's colour, or null with no (resolvable) ingredients
     */
    record MixingChanged( MixingState state, ResolvedColor live ) implements ModelEvent {}

    /** The target changed. @param target the colour being aimed for, or null for none */
    record TargetChanged( Target target ) implements ModelEvent {}

    /**
     * The search settings or the last search's results changed.
     *
     * @param results    the last search's recipes, best first; empty before a search or after the target changed
     * @param canRestore true if the mixing pane can go back to what it held before a result filled it
     */
    record SearchChanged( SearchSettings settings, List<OptimalMixSearch.Result> results,
                          boolean canRestore ) implements ModelEvent {}

    /**
     * The reference image changed: another file, none, the value view, its
     * operations, or its pixels finished loading or rendering.
     *
     * @param state    the image's state, or null for no image
     * @param document the loaded pixels, or null while loading (or with no image)
     */
    record ImageChanged( ImageState state, ImageDocument document ) implements ModelEvent {}

    /**
     * The selected region of the image changed.
     *
     * @param region the selection in the file's pixels, or null for none
     */
    record ImageSelectionChanged( com.sandy.colorstudio.image.region.Region region ) implements ModelEvent {}

    /** The eyedropper sample changed. @param sample the sample, or null for none */
    record ImageSampleChanged( ImageSample sample ) implements ModelEvent {}

    /** Someone asked to point out a position on the wheel (e.g. "Locate on wheel"). */
    record LocateRequested( WheelPoint point ) implements ModelEvent {}
}
