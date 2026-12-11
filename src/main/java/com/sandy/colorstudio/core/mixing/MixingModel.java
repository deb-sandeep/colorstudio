package com.sandy.colorstudio.core.mixing;

import com.sandy.colorstudio.colorwheel.RgbColor ;

import java.util.List ;

/**
 * Turns weighted colours into the colour of their mix. Implementations are
 * stateless. The model's id is stored with every saved mix, so a mix keeps
 * its colour even if the default model changes.
 */
public interface MixingModel {

    /** One ingredient's colour and its weight (parts; only the ratios matter). */
    record Part( ResolvedColor color, double weight ) {}

    /** Stable id, written to files: "wheel-vector", "linear-rgb". */
    String id() ;

    /** Name shown in the model selector. */
    String displayName() ;

    /** One-line note on what the model assumes, for the explanation. */
    String lightnessNote() ;

    /** @param parts at least one, with positive weights */
    ResolvedColor mix( List<Part> parts ) ;

    /**
     * Just the colour of the mix, for searches that try many recipes. Same
     * answer as {@code mix(parts).rgb()}; a model may skip working out the
     * wheel position.
     */
    default RgbColor mixRgb( List<Part> parts ) {
        return mix( parts ).rgb() ;
    }
}
