package com.sandy.colorstudio.ui.theme;

import javax.swing.UIManager ;
import java.awt.Color ;

/**
 * Names of the custom UIManager colours used by our own drawing. Values
 * per theme live in FlatLightLaf.properties and FlatDarkLaf.properties in
 * this package's resources.
 *
 * Read them with {@link #color(String)} inside paintComponent, never cache
 * them in fields: they change when the theme changes. Paint swatches never
 * come from here; they never change with the theme.
 */
public final class UiKeys {

    public static final String WHEEL_BACKGROUND      = "Wheel.background" ;
    public static final String WHEEL_GRID            = "Wheel.grid" ;
    public static final String WHEEL_EDGE            = "Wheel.edge" ;
    public static final String WHEEL_GAMUT_STROKE    = "Wheel.gamutStroke" ;
    public static final String WHEEL_SELECTION_RING  = "Wheel.selectionRing" ;
    public static final String WHEEL_AXIS_PREFIX     = "Wheel.axis." ;   // + blue, green, yellow, orange, red, violet
    public static final String WHEEL_ANGLE_TEXT      = "Wheel.angleText" ;
    public static final String WHEEL_MINOR_ANGLE_TEXT= "Wheel.minorAngleText" ;
    public static final String WHEEL_NAME_OUTLINE    = "Wheel.nameOutline" ;
    public static final String WHEEL_LABEL_TEXT      = "Wheel.labelText" ;
    public static final String MIX_WARN_BACKGROUND   = "Mix.warnBackground" ;
    public static final String MIX_WARN_FOREGROUND   = "Mix.warnForeground" ;
    public static final String MIX_BOARD             = "Mix.board" ;
    public static final String MIX_BOARD_EDGE        = "Mix.boardEdge" ;
    public static final String MIX_WELL              = "Mix.well" ;
    public static final String MIX_WELL_SHADE        = "Mix.wellShade" ;
    public static final String MIX_LIVE              = "Mix.liveMix" ;
    public static final String MIX_SCALE_TEXT        = "Mix.scaleText" ;
    public static final String TARGET_COLOR          = "Target.color" ;

    private UiKeys() {}

    /** The colour for a key in the current theme; magenta if the key is missing, so gaps are obvious. */
    public static Color color( String key ) {
        Color c = UIManager.getColor( key ) ;
        return c != null ? c : Color.MAGENTA ;
    }

    /** Axis colour for a hue family name, e.g. "blue". */
    public static Color axisColor( String family ) {
        return color( WHEEL_AXIS_PREFIX + family.toLowerCase( java.util.Locale.ROOT ) ) ;
    }
}
