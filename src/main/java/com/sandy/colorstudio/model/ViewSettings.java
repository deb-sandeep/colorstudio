package com.sandy.colorstudio.model;

/**
 * How things are shown. View state, so changes are not undoable.
 * Grows with later milestones (image clusters). Immutable.
 *
 * @param fillMode     continuous colour field behind the wheel
 * @param fillStrength opacity of the fill, 0.1 .. 1
 * @param sliceLightness the lightness the lightness-slice fill shows, and that a wheel-picked
 *                     target gets; kept equal to the target's lightness while there is one
 * @param showLabels   name every visible colour, not just the selected one
 * @param showGamut    draw the palette's achievable gamut on the wheel. Turning
 *                     it on selects {@link FillMode#GAMUT}; choosing that fill
 *                     turns it on, and turning the gamut off clears that fill.
 * @param paletteSort  order of the custom palette list
 */
public record ViewSettings( FillMode fillMode, double fillStrength, boolean showLabels,
                            boolean showGamut, PaletteSort paletteSort, double sliceLightness ) {

    public enum FillMode {
        OFF          ( "Off" ),
        HUE_ANCHORS  ( "Hue anchors" ),
        /** Every colour at one lightness ({@link ViewSettings#sliceLightness}): exactly what a click picks. */
        LIGHTNESS_SLICE( "Lightness slice" ),
        /** True colour from the palette's colours, only inside the achievable gamut. */
        GAMUT        ( "Gamut fill" ) ;

        private final String label ;

        FillMode( String label ) { this.label = label ; }

        @Override
        public String toString() { return label ; }
    }

    public enum PaletteSort {
        THETA( "θ" ),
        R    ( "r" ),
        /**
         * The palette's own stored order: new colours go at the end, and rows can be dragged.
         * Sessions store the constant's name, so it keeps its original one.
         */
        ADDED( "custom" ) ;

        private final String label ;

        PaletteSort( String label ) { this.label = label ; }

        @Override
        public String toString() { return label ; }
    }

    public static final ViewSettings DEFAULT =
            new ViewSettings( FillMode.GAMUT, 1.0, false, true, PaletteSort.THETA, 0.65 ) ;

    public static final double MIN_SLICE_L = 0.05, MAX_SLICE_L = 0.98 ;

    public ViewSettings {
        fillStrength   = Math.max( 0.1, Math.min( 1, fillStrength ) ) ;
        sliceLightness = Math.max( MIN_SLICE_L, Math.min( MAX_SLICE_L, sliceLightness ) ) ;
    }

    public ViewSettings withFillMode( FillMode m ) {
        return new ViewSettings( m, fillStrength, showLabels, showGamut || m == FillMode.GAMUT, paletteSort, sliceLightness ) ;
    }
    public ViewSettings withFillStrength( double s )     { return new ViewSettings( fillMode, s,            showLabels, showGamut, paletteSort, sliceLightness ) ; }
    public ViewSettings withShowLabels( boolean b )      { return new ViewSettings( fillMode, fillStrength, b,          showGamut, paletteSort, sliceLightness ) ; }
    public ViewSettings withSliceLightness( double L )   { return new ViewSettings( fillMode, fillStrength, showLabels, showGamut, paletteSort, L              ) ; }
    public ViewSettings withShowGamut( boolean b ) {
        FillMode m = b ? FillMode.GAMUT : ( fillMode == FillMode.GAMUT ? FillMode.OFF : fillMode ) ;
        return new ViewSettings( m, fillStrength, showLabels, b, paletteSort, sliceLightness ) ;
    }
    public ViewSettings withPaletteSort( PaletteSort s ) { return new ViewSettings( fillMode, fillStrength, showLabels, showGamut, s,           sliceLightness ) ; }
}
