package com.sandy.colorstudio.ui.image;

import com.sandy.colorstudio.image.analysis.VanishingPoints ;

import java.util.prefs.Preferences ;

/**
 * How the perspective guides are found and drawn. App preferences, the same
 * in every session.
 *
 * @param maxPoints    how many vanishing points to look for (1–4)
 * @param minLengthPct the shortest line used, in percent of the image's longer side
 * @param rays         guide lines drawn from each point across the image (0 for none)
 * @param showLines    true to draw the lines found that run to each point, extended to it
 * @param showHorizon  true to draw the estimated horizon
 * @param opacity      of everything drawn, in percent (20–100)
 */
public record PerspectiveOptions( int maxPoints, int minLengthPct, int rays, boolean showLines, boolean showHorizon,
                                  int opacity ) {

    public static final int MIN_RAYS = 0, MAX_RAYS = 40, DEFAULT_RAYS = 12 ;
    public static final int MIN_OPACITY = 20, MAX_OPACITY = 100, DEFAULT_OPACITY = 85 ;

    public static final PerspectiveOptions DEFAULT = new PerspectiveOptions(
            VanishingPoints.DEFAULT_POINTS, VanishingPoints.DEFAULT_LENGTH_PCT, DEFAULT_RAYS, true, true, DEFAULT_OPACITY ) ;

    private static final String PREF_POINTS  = "perspectivePoints" ;
    private static final String PREF_LENGTH  = "perspectiveMinLength" ;
    private static final String PREF_RAYS    = "perspectiveRays" ;
    private static final String PREF_LINES   = "perspectiveLines" ;
    private static final String PREF_HORIZON = "perspectiveHorizon" ;
    private static final String PREF_OPACITY = "perspectiveOpacity" ;

    public PerspectiveOptions {
        maxPoints    = clamp( maxPoints, VanishingPoints.MIN_POINTS, VanishingPoints.MAX_POINTS ) ;
        minLengthPct = clamp( minLengthPct, VanishingPoints.MIN_LENGTH_PCT, VanishingPoints.MAX_LENGTH_PCT ) ;
        rays         = clamp( rays, MIN_RAYS, MAX_RAYS ) ;
        opacity      = clamp( opacity, MIN_OPACITY, MAX_OPACITY ) ;
    }

    private static int clamp( int v, int lo, int hi ) {
        return Math.max( lo, Math.min( hi, v ) ) ;
    }

    /** True if these options find the same points as o (only the drawing differs). */
    public boolean sameDetection( PerspectiveOptions o ) {
        return o != null && maxPoints == o.maxPoints && minLengthPct == o.minLengthPct ;
    }

    public PerspectiveOptions withMaxPoints( int n )      { return new PerspectiveOptions( n, minLengthPct, rays, showLines, showHorizon, opacity ) ; }
    public PerspectiveOptions withMinLengthPct( int p )   { return new PerspectiveOptions( maxPoints, p, rays, showLines, showHorizon, opacity ) ; }
    public PerspectiveOptions withRays( int n )           { return new PerspectiveOptions( maxPoints, minLengthPct, n, showLines, showHorizon, opacity ) ; }
    public PerspectiveOptions withShowLines( boolean b )  { return new PerspectiveOptions( maxPoints, minLengthPct, rays, b, showHorizon, opacity ) ; }
    public PerspectiveOptions withShowHorizon( boolean b ){ return new PerspectiveOptions( maxPoints, minLengthPct, rays, showLines, b, opacity ) ; }
    public PerspectiveOptions withOpacity( int o )        { return new PerspectiveOptions( maxPoints, minLengthPct, rays, showLines, showHorizon, o ) ; }

    /** The options last saved, or the defaults. */
    public static PerspectiveOptions load( Preferences prefs ) {
        return new PerspectiveOptions( prefs.getInt( PREF_POINTS, DEFAULT.maxPoints ),
                                       prefs.getInt( PREF_LENGTH, DEFAULT.minLengthPct ),
                                       prefs.getInt( PREF_RAYS, DEFAULT.rays ),
                                       prefs.getBoolean( PREF_LINES, DEFAULT.showLines ),
                                       prefs.getBoolean( PREF_HORIZON, DEFAULT.showHorizon ),
                                       prefs.getInt( PREF_OPACITY, DEFAULT.opacity ) ) ;
    }

    public void save( Preferences prefs ) {
        prefs.putInt( PREF_POINTS, maxPoints ) ;
        prefs.putInt( PREF_LENGTH, minLengthPct ) ;
        prefs.putInt( PREF_RAYS, rays ) ;
        prefs.putBoolean( PREF_LINES, showLines ) ;
        prefs.putBoolean( PREF_HORIZON, showHorizon ) ;
        prefs.putInt( PREF_OPACITY, opacity ) ;
    }
}
