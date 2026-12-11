package com.sandy.colorstudio.model;

import com.sandy.colorstudio.core.mixing.OptimalMixSearch ;

/**
 * The user's choices for the optimal-mix search.
 *
 * @param maxColours    1–3
 * @param preferPalette favour colours already in the custom palette
 * @param allowWater    let the search thin a recipe with water
 */
public record SearchSettings( int maxColours, boolean preferPalette, boolean allowWater ) {

    public static final SearchSettings DEFAULT = new SearchSettings( 3, true, true ) ;

    public SearchSettings {
        maxColours = Math.max( 1, Math.min( 3, maxColours ) ) ;
    }

    public SearchSettings withMaxColours( int n )        { return new SearchSettings( n, preferPalette, allowWater ) ; }
    public SearchSettings withPreferPalette( boolean b ) { return new SearchSettings( maxColours, b, allowWater ) ; }
    public SearchSettings withAllowWater( boolean b )    { return new SearchSettings( maxColours, preferPalette, b ) ; }

    public OptimalMixSearch.Settings toSearch() {
        return new OptimalMixSearch.Settings( maxColours,
                                              OptimalMixSearch.Settings.DEFAULT_EXTRA_COLOUR_COST,
                                              preferPalette ? OptimalMixSearch.Settings.DEFAULT_OFF_PALETTE_COST : 0,
                                              allowWater ) ;
    }
}
