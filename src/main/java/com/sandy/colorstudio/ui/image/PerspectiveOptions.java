package com.sandy.colorstudio.ui.image;

import com.sandy.colorstudio.ui.common.Prefs ;
import com.sandy.colorstudio.image.analysis.VanishingPoints ;
import com.sandy.colorstudio.image.analysis.VanishingPoints.Settings ;

import java.util.prefs.Preferences ;

/**
 * How the perspective guides are found and drawn. App preferences, the same
 * in every session.
 *
 * @param detection    how the points are found: the perspective type, how many, the shortest line,
 *                     and the fine tuning (see {@link VanishingPoints.Settings})
 * @param rays         guide lines drawn from each point across the image (0 for none)
 * @param showLines    true to draw the lines found that run to each point, extended to it
 * @param showHorizon  true to draw the estimated horizon
 * @param opacity      of everything drawn, in percent (20–100)
 */
public record PerspectiveOptions( Settings detection, int rays, boolean showLines, boolean showHorizon, int opacity ) {

    public static final int MIN_RAYS = 0, MAX_RAYS = 40, DEFAULT_RAYS = 12 ;
    public static final int MIN_OPACITY = 20, MAX_OPACITY = 100, DEFAULT_OPACITY = 85 ;

    public static final PerspectiveOptions DEFAULT = new PerspectiveOptions( Settings.DEFAULT, DEFAULT_RAYS, true, true, DEFAULT_OPACITY ) ;

    private static final String PREF_TYPE        = "perspectiveType" ;
    private static final String PREF_POINTS      = "perspectivePoints" ;
    private static final String PREF_LENGTH      = "perspectiveMinLength" ;
    private static final String PREF_TOLERANCE   = "perspectiveTolerance" ;
    private static final String PREF_SENSITIVITY = "perspectiveSensitivity" ;
    private static final String PREF_SUPPORT     = "perspectiveSupport" ;
    private static final String PREF_SEPARATION  = "perspectiveSeparation" ;
    private static final String PREF_LENS        = "perspectiveLens" ;
    private static final String PREF_RAYS        = "perspectiveRays" ;
    private static final String PREF_LINES       = "perspectiveLines" ;
    private static final String PREF_HORIZON     = "perspectiveHorizon" ;
    private static final String PREF_OPACITY     = "perspectiveOpacity" ;

    public PerspectiveOptions {
        if( detection == null ) detection = Settings.DEFAULT ;
        rays    = clamp( rays, MIN_RAYS, MAX_RAYS ) ;
        opacity = clamp( opacity, MIN_OPACITY, MAX_OPACITY ) ;
    }

    private static int clamp( int v, int lo, int hi ) {
        return Math.max( lo, Math.min( hi, v ) ) ;
    }

    /** True if these options find the same points as o (only the drawing differs). */
    public boolean sameDetection( PerspectiveOptions o ) {
        return o != null && detection.equals( o.detection ) ;
    }

    public PerspectiveOptions withDetection( Settings s )  { return new PerspectiveOptions( s, rays, showLines, showHorizon, opacity ) ; }
    public PerspectiveOptions withRays( int n )            { return new PerspectiveOptions( detection, n, showLines, showHorizon, opacity ) ; }
    public PerspectiveOptions withShowLines( boolean b )   { return new PerspectiveOptions( detection, rays, b, showHorizon, opacity ) ; }
    public PerspectiveOptions withShowHorizon( boolean b ) { return new PerspectiveOptions( detection, rays, showLines, b, opacity ) ; }
    public PerspectiveOptions withOpacity( int o )         { return new PerspectiveOptions( detection, rays, showLines, showHorizon, o ) ; }

    /** The options last saved, or the defaults. */
    public static PerspectiveOptions load( Preferences prefs ) {
        Settings d = Settings.DEFAULT ;
        Settings detection = new Settings( Prefs.getEnum( prefs, PREF_TYPE, d.type() ),
                                           prefs.getInt( PREF_POINTS, d.maxPoints() ),
                                           prefs.getInt( PREF_LENGTH, d.minLengthPct() ),
                                           prefs.getDouble( PREF_TOLERANCE, d.toleranceDeg() ),
                                           prefs.getInt( PREF_SENSITIVITY, d.edgeSensitivity() ),
                                           prefs.getInt( PREF_SUPPORT, d.minSupport() ),
                                           prefs.getInt( PREF_SEPARATION, d.separationDeg() ),
                                           Prefs.getEnum( prefs, PREF_LENS, d.lens() ) ) ;
        return new PerspectiveOptions( detection,
                                       prefs.getInt( PREF_RAYS, DEFAULT.rays ),
                                       prefs.getBoolean( PREF_LINES, DEFAULT.showLines ),
                                       prefs.getBoolean( PREF_HORIZON, DEFAULT.showHorizon ),
                                       prefs.getInt( PREF_OPACITY, DEFAULT.opacity ) ) ;
    }

    public void save( Preferences prefs ) {
        prefs.put( PREF_TYPE, detection.type().name() ) ;
        prefs.putInt( PREF_POINTS, detection.maxPoints() ) ;
        prefs.putInt( PREF_LENGTH, detection.minLengthPct() ) ;
        prefs.putDouble( PREF_TOLERANCE, detection.toleranceDeg() ) ;
        prefs.putInt( PREF_SENSITIVITY, detection.edgeSensitivity() ) ;
        prefs.putInt( PREF_SUPPORT, detection.minSupport() ) ;
        prefs.putInt( PREF_SEPARATION, detection.separationDeg() ) ;
        prefs.put( PREF_LENS, detection.lens().name() ) ;
        prefs.putInt( PREF_RAYS, rays ) ;
        prefs.putBoolean( PREF_LINES, showLines ) ;
        prefs.putBoolean( PREF_HORIZON, showHorizon ) ;
        prefs.putInt( PREF_OPACITY, opacity ) ;
    }
}
