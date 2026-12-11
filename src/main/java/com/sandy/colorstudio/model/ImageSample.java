package com.sandy.colorstudio.model;

import com.sandy.colorstudio.colorwheel.RgbColor ;

/**
 * A colour read off the image: where (image coordinates) and what: the 5×5
 * average, or, with the value study on, the median colour of the value
 * group the pixel falls in.
 *
 * @param valueGroup the group's name, e.g. "Dark (1 of 3)", or null for a 5×5 average
 */
public record ImageSample( int x, int y, RgbColor rgb, String valueGroup ) {

    /** A 5×5 average. */
    public ImageSample( int x, int y, RgbColor rgb ) {
        this( x, y, rgb, null ) ;
    }
}
