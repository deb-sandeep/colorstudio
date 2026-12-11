package com.sandy.colorstudio.model;

import com.sandy.colorstudio.core.mixing.ResolvedColor ;
import com.sandy.colorstudio.core.palette.ColorRef ;
import com.sandy.colorstudio.core.palette.Mix ;

/**
 * Everything the UI shows about one colour, paint or mix.
 *
 * @param ref   the colour
 * @param name  display name
 * @param color its resolved colour
 * @param mix   the mix definition, or null for a supply paint
 */
public record ColorInfo( ColorRef ref, String name, ResolvedColor color, Mix mix ) {

    public boolean isMix() {
        return mix != null ;
    }
}
