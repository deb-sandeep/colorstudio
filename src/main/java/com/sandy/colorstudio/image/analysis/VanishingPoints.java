package com.sandy.colorstudio.image.analysis;

import java.awt.image.BufferedImage ;
import java.util.ArrayList ;
import java.util.Comparator ;
import java.util.List ;
import java.util.Random ;
import java.util.function.BooleanSupplier ;

/**
 * Finds an image's vanishing points: where the lines that are parallel in the
 * scene (the edges of a building, a road, a table top) meet in the picture.
 *
 * <ol>
 *   <li><b>Line segments.</b> The image is reduced to at most
 *       {@value #WORK_SIZE} px on its longer side, in greys, and its gradient
 *       taken (Sobel). Pixels whose edges point the same way are grown into
 *       thin regions, strongest edges first (the core of LSD, the Line
 *       Segment Detector; see {@link LineSegments}); a region that is long, thin and well filled
 *       becomes a segment along its main axis.</li>
 *   <li><b>Vanishing points.</b> Sequential RANSAC: two segments, picked
 *       with longer ones likelier, meet at a candidate point; it scores
 *       the length of every segment that points at it within the
 *       tolerance (2° by default). The best candidate is refined by
 *       least squares over its segments, those segments are taken out, and
 *       the search runs again for the next point.</li>
 * </ol>
 *
 * Points are homogeneous, so a point "at infinity" (lines that stay parallel
 * in the picture, like the verticals of a building seen square on) is found
 * like any other. The horizon is estimated from the points found.
 * {@link Settings} tune the search and say which kind of perspective to
 * look for; {@link Lock}s keep points the user placed where they are, and
 * the search finds the others around them.
 * Seeded from a fixed seed, so the same image always gives the same points.
 * A pure function of the pixels.
 */
public final class VanishingPoints {

    /** The longer side the image is reduced to before looking for lines. */
    public static final int    WORK_SIZE = 1000 ;
    public static final int    MIN_POINTS = 1, MAX_POINTS = 4, DEFAULT_POINTS = 3 ;
    /** Shortest segment kept, in percent of the image's longer side. */
    public static final int    MIN_LENGTH_PCT = 1, MAX_LENGTH_PCT = 10, DEFAULT_LENGTH_PCT = 3 ;
    /** How far a segment may point off a vanishing point and still count as running to it. */
    public static final double MIN_TOLERANCE_DEG = 0.5, MAX_TOLERANCE_DEG = 6, ANGLE_TOLERANCE_DEG = 2.0 ;
    /** Edge sensitivity, in percent: higher takes fainter edges as lines. */
    public static final int    MIN_SENSITIVITY = 0, MAX_SENSITIVITY = 100, DEFAULT_SENSITIVITY = 80 ;
    /** Segments a point needs. */
    public static final int    MIN_SUPPORT_LINES = 3, MAX_SUPPORT_LINES = 20, DEFAULT_SUPPORT_LINES = 5 ;
    /** Closer than this, as seen by the camera, two points are the same one. */
    public static final int    MIN_SEPARATION_DEG = 4, MAX_SEPARATION_DEG = 30, DEFAULT_SEPARATION_DEG = 12 ;

    private static final int    ITERATIONS    = 1500 ;
    private static final double INFINITY_DIST = 60 ;     // in half image sizes: farther than this is taken as at infinity
    private static final double VISIBLE_HORIZON_SPAN = 0.3 ;   // of the image's width
    private static final double ON_HORIZON_FIT = 0.6 ;
    private static final double STEEP_DEG     = 30 ;     // 3-point: lines within this of upright may run to the verticals' point
    private static final double FRONTAL_DEG   = 3 ;      // 1-point: lines within this (or twice the tolerance) of level or upright are set aside

    /**
     * Which kind of perspective to look for.
     * <ul>
     *   <li>{@link #AUTO}: up to {@link Settings#maxPoints()} points, wherever the lines meet.</li>
     *   <li>{@link #ONE}: one point. Lines that are level or upright in the picture belong to the
     *       planes facing the viewer and are set aside; the horizon runs level through the point.</li>
     *   <li>{@link #TWO}: two level points, with the verticals kept upright: their point is at
     *       infinity, straight up.</li>
     *   <li>{@link #THREE}: two level points and a verticals' point, found only among the steep
     *       lines, so a stray level point can't take its place.</li>
     * </ul>
     */
    public enum Type {
        AUTO( "Auto" ), ONE( "1-point" ), TWO( "2-point" ), THREE( "3-point" ) ;

        private final String label ;

        Type( String label ) { this.label = label ; }

        @Override public String toString() { return label ; }
    }

    /** The lens the picture was taken with, as a focal length in half image sizes: used to judge when two points are one. */
    public enum Lens {
        WIDE( "Wide angle", 0.8 ), NORMAL( "Normal", 1.5 ), TELE( "Telephoto", 3.0 ) ;

        private final String label ;
        private final double focal ;

        Lens( String label, double focal ) {
            this.label = label ;
            this.focal = focal ;
        }

        public double focal() { return focal ; }

        @Override public String toString() { return label ; }
    }

    /**
     * How to look for the points.
     *
     * @param type            the kind of perspective
     * @param maxPoints       for {@link Type#AUTO}: how many points to look for, {@value #MIN_POINTS}–{@value #MAX_POINTS}
     * @param minLengthPct    the shortest segment used, in percent of the image's longer side
     * @param toleranceDeg    how far a segment may point off a point and still run to it
     * @param edgeSensitivity 0–100 %: higher takes fainter edges as lines
     * @param minSupport      the segments a point needs
     * @param separationDeg   closer than this, as seen by the camera, two points are one
     * @param lens            the lens, for that judgement
     */
    public record Settings( Type type, int maxPoints, int minLengthPct, double toleranceDeg, int edgeSensitivity,
                            int minSupport, int separationDeg, Lens lens ) {

        public static final Settings DEFAULT = new Settings( Type.AUTO, DEFAULT_POINTS, DEFAULT_LENGTH_PCT, ANGLE_TOLERANCE_DEG,
                                                             DEFAULT_SENSITIVITY, DEFAULT_SUPPORT_LINES, DEFAULT_SEPARATION_DEG,
                                                             Lens.NORMAL ) ;

        public Settings {
            if( type == null ) type = Type.AUTO ;
            if( lens == null ) lens = Lens.NORMAL ;
            maxPoints       = clamp( maxPoints, MIN_POINTS, MAX_POINTS ) ;
            minLengthPct    = clamp( minLengthPct, MIN_LENGTH_PCT, MAX_LENGTH_PCT ) ;
            toleranceDeg    = Double.isNaN( toleranceDeg ) ? ANGLE_TOLERANCE_DEG
                                                           : Math.max( MIN_TOLERANCE_DEG, Math.min( MAX_TOLERANCE_DEG, toleranceDeg ) ) ;
            edgeSensitivity = clamp( edgeSensitivity, MIN_SENSITIVITY, MAX_SENSITIVITY ) ;
            minSupport      = clamp( minSupport, MIN_SUPPORT_LINES, MAX_SUPPORT_LINES ) ;
            separationDeg   = clamp( separationDeg, MIN_SEPARATION_DEG, MAX_SEPARATION_DEG ) ;
        }

        private static int clamp( int v, int lo, int hi ) {
            return Math.max( lo, Math.min( hi, v ) ) ;
        }

        /** Sobel magnitude (0–255 greys) below which a pixel isn't an edge: 80 at 0 %, 5 at 100 % (20 by default). */
        public double minGradient() {
            return 5 + ( 100 - edgeSensitivity ) * 0.75 ;
        }

        /** True if these settings find the same segments as o (only the points can differ). */
        public boolean sameSegments( Settings o ) {
            return o != null && minLengthPct == o.minLengthPct && edgeSensitivity == o.edgeSensitivity ;
        }

        /** The fine-tuning values (tolerance, sensitivity, support, separation, lens) at their defaults, the rest kept. */
        public Settings withDefaultTuning() {
            return new Settings( type, maxPoints, minLengthPct, DEFAULT.toleranceDeg, DEFAULT.edgeSensitivity,
                                 DEFAULT.minSupport, DEFAULT.separationDeg, DEFAULT.lens ) ;
        }

        public Settings withType( Type t )              { return new Settings( t, maxPoints, minLengthPct, toleranceDeg, edgeSensitivity, minSupport, separationDeg, lens ) ; }
        public Settings withMaxPoints( int n )          { return new Settings( type, n, minLengthPct, toleranceDeg, edgeSensitivity, minSupport, separationDeg, lens ) ; }
        public Settings withMinLengthPct( int p )       { return new Settings( type, maxPoints, p, toleranceDeg, edgeSensitivity, minSupport, separationDeg, lens ) ; }
        public Settings withToleranceDeg( double d )    { return new Settings( type, maxPoints, minLengthPct, d, edgeSensitivity, minSupport, separationDeg, lens ) ; }
        public Settings withEdgeSensitivity( int s )    { return new Settings( type, maxPoints, minLengthPct, toleranceDeg, s, minSupport, separationDeg, lens ) ; }
        public Settings withMinSupport( int n )         { return new Settings( type, maxPoints, minLengthPct, toleranceDeg, edgeSensitivity, n, separationDeg, lens ) ; }
        public Settings withSeparationDeg( int d )      { return new Settings( type, maxPoints, minLengthPct, toleranceDeg, edgeSensitivity, minSupport, d, lens ) ; }
        public Settings withLens( Lens l )              { return new Settings( type, maxPoints, minLengthPct, toleranceDeg, edgeSensitivity, minSupport, separationDeg, l ) ; }

        double tolerance()  { return Math.toRadians( toleranceDeg ) ; }
        double separation() { return Math.toRadians( separationDeg ) ; }
    }

    /**
     * A point the user has placed or kept, which a search leaves where it is
     * and finds the others around. Homogeneous in image pixels, like
     * {@link Point}.
     *
     * @param slot where it goes among the points found (its colour and number)
     */
    public record Lock( int slot, double x, double y, double w ) {
        public static Lock of( int slot, Point p ) {
            return new Lock( slot, p.x(), p.y(), p.w() ) ;
        }
    }

    /**
     * A straight edge found in the image, in image pixels.
     */
    public record Segment( double x1, double y1, double x2, double y2 ) {
        public double length() { return Math.hypot( x2 - x1, y2 - y1 ) ; }
        public double midX()   { return ( x1 + x2 ) / 2 ; }
        public double midY()   { return ( y1 + y2 ) / 2 ; }
    }

    /**
     * A vanishing point, homogeneous in image pixels: (x, y, 1) for a point
     * (in the image or outside it), or (dx, dy, 0) for a point at infinity
     * in that direction (a unit vector, dy down as in the image).
     *
     * @param support  the total length of its segments, in image pixels
     * @param segments the segments that point at it, longest first
     * @param locked   true if the user placed or kept it: a search leaves it where it is
     */
    public record Point( double x, double y, double w, double support, List<Segment> segments, boolean locked ) {

        public Point( double x, double y, double w, double support, List<Segment> segments ) {
            this( x, y, w, support, segments, false ) ;
        }

        public boolean atInfinity() { return w == 0 ; }

        public Point withLocked( boolean l ) {
            return new Point( x, y, w, support, segments, l ) ;
        }

        /** True for a finite point inside a width × height image. */
        public boolean inside( int width, int height ) {
            return !atInfinity() && x >= 0 && y >= 0 && x <= width && y <= height ;
        }
    }

    /**
     * What was found.
     *
     * @param segments every segment found, longest first
     * @param points   the vanishing points, the best supported first
     * @param horizon  the estimated horizon as a line a·x + b·y + c = 0 in image pixels
     *                 (a² + b² = 1), or null if the points don't give one
     */
    public record Result( int width, int height, List<Segment> segments, List<Point> points, double[] horizon ) {}

    private VanishingPoints() {}

    /**
     * With the default settings but for these two, and nothing locked.
     *
     * @param maxPoints      how many points to look for, {@value #MIN_POINTS}–{@value #MAX_POINTS}
     *                       (fewer come back if the image doesn't have them)
     * @param minLengthPct   the shortest segment to use, in percent of the image's longer side
     * @return what was found, or null if cancelled
     */
    public static Result detect( BufferedImage src, int maxPoints, int minLengthPct, BooleanSupplier cancelled ) {
        if( maxPoints < MIN_POINTS || maxPoints > MAX_POINTS ) throw new IllegalArgumentException( "maxPoints: " + maxPoints ) ;
        return detect( src, Settings.DEFAULT.withMaxPoints( maxPoints ).withMinLengthPct( minLengthPct ), List.of(), cancelled ) ;
    }

    /**
     * @param locks points to keep where they are; the search finds the others around them
     * @return what was found, or null if cancelled
     */
    public static Result detect( BufferedImage src, Settings s, List<Lock> locks, BooleanSupplier cancelled ) {
        List<Segment> segments = segments( src, s.minLengthPct(), s.minGradient(), cancelled ) ;
        if( segments == null ) return null ;
        return detect( segments, src.getWidth(), src.getHeight(), s, locks, cancelled ) ;
    }

    /**
     * From segments found already (by {@link #segments} with the same
     * length and sensitivity), so changing only how the points are found
     * doesn't look for the lines again.
     *
     * @return what was found, or null if cancelled
     */
    public static Result detect( List<Segment> segments, int w, int h, Settings s, List<Lock> locks, BooleanSupplier cancelled ) {
        List<Lock> sorted = new ArrayList<>( locks == null ? List.of() : locks ) ;
        sorted.sort( Comparator.comparingInt( Lock::slot ) ) ;
        List<Point> points = points( segments, w, h, s, sorted, cancelled ) ;
        if( points == null ) return null ;
        double[] horizon = horizonFor( points, w, h, s ) ;
        // A long level edge across the image (the sea's, a plain's) is the horizon itself, if the
        // level points can sit on it; it is steadier than a line through far-off points. Where
        // they can't (a building's sharp points elsewhere), it was just an edge. Not with a level
        // point the user placed: theirs decides
        boolean lockedLevel = points.stream().anyMatch( p -> p.locked() && !vertical( p, w, h ) ) ;
        if( s.type() != Type.ONE && !lockedLevel ) {
            double[] seen = visibleHorizon( segments, w, s ) ;
            List<Point> onIt = seen == null ? null : onHorizon( points, seen, segments, w, h, s ) ;
            if( onIt != null ) {
                points  = onIt ;
                horizon = seen ;
            }
        }
        return new Result( w, h, segments, inSlots( points, sorted ), horizon ) ;
    }

    /**
     * The points in the order they are shown: each locked one (they come
     * first, in slot order) moved to its slot, the ones found filling the rest.
     */
    private static List<Point> inSlots( List<Point> points, List<Lock> sorted ) {
        List<Point> out = new ArrayList<>() ;
        List<Point> locked = new ArrayList<>() ;
        for( Point p : points ) ( p.locked() ? locked : out ).add( p ) ;
        for( int i = 0; i < locked.size() && i < sorted.size(); i++ ) {
            out.add( Math.min( Math.max( 0, sorted.get( i ).slot() ), out.size() ), locked.get( i ) ) ;
        }
        return List.copyOf( out ) ;
    }

    /**
     * The result with one point moved by hand, to (x, y, w) homogeneous in
     * image pixels, and locked there. It takes the segments that run to its
     * new place from its own and from those no other point has; the others
     * keep theirs. The horizon is worked out again.
     */
    public static Result move( Result r, int index, double x, double y, double w, Settings s ) {
        int width = r.width(), height = r.height() ;
        double cx = width / 2.0, cy = height / 2.0, f = Math.max( width, height ) / 2.0 ;
        java.util.Set<Segment> others = new java.util.HashSet<>() ;
        for( int i = 0; i < r.points().size(); i++ ) if( i != index ) others.addAll( r.points().get( i ).segments() ) ;
        List<Segment> pool = new ArrayList<>() ;
        for( Segment seg : r.segments() ) if( !others.contains( seg ) ) pool.add( seg ) ;
        Point p = claim( lines( pool, cx, cy, f ), x, y, w, s, cx, cy, f ) ;
        List<Point> pts = new ArrayList<>( r.points() ) ;
        pts.set( index, p ) ;
        return new Result( width, height, r.segments(), List.copyOf( pts ), horizonFor( pts, width, height, s ) ) ;
    }

    /** The result with one point locked or unlocked where it is; nothing else changes. */
    public static Result lock( Result r, int index, boolean locked ) {
        List<Point> pts = new ArrayList<>( r.points() ) ;
        pts.set( index, pts.get( index ).withLocked( locked ) ) ;
        return new Result( r.width(), r.height(), r.segments(), List.copyOf( pts ), r.horizon() ) ;
    }

    /** The locks for every locked point of a result, each in its slot. */
    public static List<Lock> locks( Result r ) {
        List<Lock> out = new ArrayList<>() ;
        if( r == null ) return out ;
        for( int i = 0; i < r.points().size(); i++ ) if( r.points().get( i ).locked() ) out.add( Lock.of( i, r.points().get( i ) ) ) ;
        return out ;
    }

    /**
     * The horizon for these points: level through the point for one-point
     * perspective, else through the level points ({@link #horizon}), the
     * locked ones counting first.
     */
    static double[] horizonFor( List<Point> points, int width, int height, Settings s ) {
        List<Point> ordered = new ArrayList<>() ;
        for( Point p : points ) if( p.locked() ) ordered.add( p ) ;
        for( Point p : points ) if( !p.locked() ) ordered.add( p ) ;
        if( s.type() == Type.ONE ) {
            for( Point p : ordered ) {
                if( !p.atInfinity() && !vertical( p, width, height ) ) return new double[]{ 0, 1, -p.y() } ;
            }
            return null ;
        }
        return horizon( ordered, width, height ) ;
    }

    // ---------------- Line segments ----------------

    /**
     * The image's straight edges, in its own pixels, longest first; null if cancelled.
     *
     * @param minLengthPct the shortest to keep, in percent of the image's longer side
     */
    public static List<Segment> segments( BufferedImage src, int minLengthPct, BooleanSupplier cancelled ) {
        return segments( src, minLengthPct, Settings.DEFAULT.minGradient(), cancelled ) ;
    }

    /**
     * The image's straight edges, in its own pixels, longest first; null if cancelled.
     *
     * @param minLengthPct the shortest to keep, in percent of the image's longer side
     * @param minGradient  the edge strength (Sobel, 0–255 greys) below which a pixel isn't an edge
     */
    public static List<Segment> segments( BufferedImage src, int minLengthPct, double minGradient, BooleanSupplier cancelled ) {
        return LineSegments.find( src, minLengthPct, minGradient, cancelled ) ;
    }

    // ---------------- Vanishing points ----------------

    /** A segment in normalised coordinates (centred, half the longer side = 1), as RANSAC needs it. */
    private record Line( Segment seg, double a, double b, double c, double mx, double my, double ux, double uy, double weight ) {}

    private static List<Line> lines( List<Segment> segments, double cx, double cy, double f ) {
        List<Line> lines = new ArrayList<>() ;
        for( Segment s : segments ) {
            double x1 = ( s.x1 - cx ) / f, y1 = ( s.y1 - cy ) / f, x2 = ( s.x2 - cx ) / f, y2 = ( s.y2 - cy ) / f ;
            double len = Math.hypot( x2 - x1, y2 - y1 ) ;
            if( len == 0 ) continue ;
            double ux = ( x2 - x1 ) / len, uy = ( y2 - y1 ) / len ;
            double a = -uy, b = ux, c = -( a * x1 + b * y1 ) ;   // a² + b² = 1
            lines.add( new Line( s, a, b, c, ( x1 + x2 ) / 2, ( y1 + y2 ) / 2, ux, uy, len ) ) ;
        }
        return lines ;
    }

    /**
     * The vanishing points the segments meet at, the best supported first,
     * with the default settings but for how many; null if cancelled.
     */
    public static List<Point> points( List<Segment> segments, int width, int height, int maxPoints, BooleanSupplier cancelled ) {
        return points( segments, width, height, Settings.DEFAULT.withMaxPoints( maxPoints ), List.of(), cancelled ) ;
    }

    /**
     * The vanishing points the segments meet at: the locked ones first (in
     * the order given, each taking the segments that run to it), then those
     * found, the best supported first, as the perspective type asks; null if
     * cancelled.
     */
    public static List<Point> points( List<Segment> segments, int width, int height, Settings s, List<Lock> locks,
                                      BooleanSupplier cancelled ) {
        double cx = width / 2.0, cy = height / 2.0, f = Math.max( width, height ) / 2.0 ;
        List<Line> lines = lines( segments, cx, cy, f ) ;
        double tol = s.tolerance() ;
        Random rnd = new Random( 0x5EED_0F_FAL ^ segments.size() ) ;
        List<Point> found = new ArrayList<>() ;

        int lockedLevel = 0 ;
        boolean lockedUp = false ;
        for( Lock k : locks ) {
            Point p = claim( lines, k.x(), k.y(), k.w(), s, cx, cy, f ) ;
            found.add( p ) ;
            if( vertical( p, width, height ) ) lockedUp = true ;
            else lockedLevel++ ;
        }

        switch( s.type() ) {
            case AUTO -> {
                if( !search( lines, s.maxPoints() - found.size(), found, s, cx, cy, f, rnd, cancelled ) ) return null ;
            }
            case ONE -> {
                // The planes facing the viewer: their level and upright lines don't recede
                double frontal = Math.toRadians( Math.max( FRONTAL_DEG, 2 * s.toleranceDeg() ) ) ;
                List<Line> receding = new ArrayList<>() ;
                for( Line l : lines ) {
                    if( Math.abs( l.uy ) > Math.sin( frontal ) && Math.abs( l.ux ) > Math.sin( frontal ) ) receding.add( l ) ;
                }
                if( !search( receding, 1 - lockedLevel, found, s, cx, cy, f, rnd, cancelled ) ) return null ;
            }
            case TWO -> {
                if( !lockedUp ) {
                    // The verticals stay upright: their point is straight up, at infinity. Its lines
                    // are taken out even when too few to show it, so they can't make a level point
                    Point up = claim( lines, 0, 1, 0, s, cx, cy, f ) ;
                    if( up.segments().size() >= s.minSupport() ) found.add( up.withLocked( false ) ) ;
                }
                if( !search( lines, 2 - lockedLevel, found, s, cx, cy, f, rnd, cancelled ) ) return null ;
            }
            case THREE -> {
                if( !lockedUp ) {
                    // The verticals' point, from the steep lines only
                    List<Line> steep = new ArrayList<>() ;
                    for( Line l : lines ) if( Math.abs( l.ux ) < Math.sin( Math.toRadians( STEEP_DEG ) ) ) steep.add( l ) ;
                    List<Line> before = new ArrayList<>( steep ) ;
                    if( !search( steep, 1, found, s, cx, cy, f, rnd, cancelled ) ) return null ;
                    before.removeAll( steep ) ;    // what it took
                    lines.removeAll( before ) ;
                }
                if( !search( lines, 2 - lockedLevel, found, s, cx, cy, f, rnd, cancelled ) ) return null ;
            }
        }
        return found ;
    }

    /**
     * Sequential RANSAC: finds up to n more points among the lines, adding
     * them to {@code found} and taking their lines out of {@code lines}.
     *
     * @return false if cancelled
     */
    private static boolean search( List<Line> lines, int n, List<Point> found, Settings s, double cx, double cy, double f,
                                   Random rnd, BooleanSupplier cancelled ) {
        double tol = s.tolerance() ;
        double firstSupport = 0 ;
        int added = 0 ;
        while( added < n && lines.size() >= s.minSupport() ) {
            double[] best = ransac( lines, tol, rnd, cancelled ) ;
            if( best == null ) return !cancelled.getAsBoolean() ;
            for( int round = 0; round < 3; round++ ) {   // refine over its segments, then gather them again
                List<Line> in = inliers( lines, best, tol ) ;
                if( in.size() < 2 ) break ;
                double[] refined = leastSquares( in ) ;
                if( refined == null ) break ;
                // keep the refined point only if it explains at least as much
                if( score( lines, refined, tol ) >= score( lines, best, tol ) * 0.98 ) best = refined ;
            }
            List<Line> in = inliers( lines, best, tol ) ;
            double support = 0 ;
            for( Line l : in ) support += l.weight ;
            if( in.size() < s.minSupport() || !spread( in ) ) break ;
            if( added == 0 ) firstSupport = support ;
            else if( support < 0.08 * firstSupport ) break ;
            lines.removeAll( in ) ;
            if( nearAny( best, found, cx, cy, f, s ) ) continue ;   // the same direction again, a few degrees off: not a new point

            List<Segment> segs = new ArrayList<>() ;
            for( Line l : in ) segs.add( l.seg ) ;
            segs.sort( Comparator.comparingDouble( Segment::length ).reversed() ) ;
            found.add( toImage( best, cx, cy, f, support * f, segs ) ) ;
            added++ ;
        }
        return true ;
    }

    /**
     * A locked point at (x, y, w), homogeneous in image pixels, with the
     * lines that run to it, which are taken out of {@code lines}. It stays
     * exactly where it was put, even with few lines or none.
     */
    private static Point claim( List<Line> lines, double x, double y, double w, Settings s, double cx, double cy, double f ) {
        double[] v ;
        if( w == 0 ) {
            double d = Math.hypot( x, y ) ;
            v = d == 0 ? new double[]{ 0, 1, 0 } : new double[]{ x / d, y / d, 0 } ;
            x = v[0] ;
            y = v[1] ;
        }
        else v = new double[]{ ( x / w - cx ) / f, ( y / w - cy ) / f, 1 } ;
        List<Line> in = inliers( lines, v, s.tolerance() ) ;
        lines.removeAll( in ) ;
        double support = 0 ;
        List<Segment> segs = new ArrayList<>() ;
        for( Line l : in ) {
            support += l.weight ;
            segs.add( l.seg ) ;
        }
        segs.sort( Comparator.comparingDouble( Segment::length ).reversed() ) ;
        return w == 0 ? new Point( x, y, 0, support * f, List.copyOf( segs ), true )
                      : new Point( x / w, y / w, 1, support * f, List.copyOf( segs ), true ) ;
    }

    /**
     * True if the point lies within the settings' separation of one already
     * found, measured as the angle between the directions they are seen in
     * by a camera with the settings' lens: so a point at infinity and a
     * far-off finite point in the same direction count as one.
     */
    private static boolean nearAny( double[] v, List<Point> found, double cx, double cy, double f, Settings s ) {
        double focal = s.lens().focal() ;
        double[] a = ray( v[0], v[1], v[2], focal ) ;
        for( Point p : found ) {
            double[] b = p.atInfinity() ? ray( p.x, p.y, 0, focal ) : ray( ( p.x - cx ) / f, ( p.y - cy ) / f, 1, focal ) ;
            double cos = Math.abs( a[0] * b[0] + a[1] * b[1] + a[2] * b[2] ) ;
            if( cos > Math.cos( s.separation() ) ) return true ;
        }
        return false ;
    }

    /** The unit direction a camera of this focal length sees a normalised homogeneous point in. */
    private static double[] ray( double x, double y, double w, double focal ) {
        double z = w * focal, n = Math.sqrt( x * x + y * y + z * z ) ;
        return new double[]{ x / n, y / n, z / n } ;
    }

    /** The best-scoring meeting point of two segments, homogeneous and unit length; null if none (or cancelled). */
    private static double[] ransac( List<Line> lines, double tol, Random rnd, BooleanSupplier cancelled ) {
        int n = lines.size() ;
        double[] cum = new double[n] ;
        double total = 0 ;
        for( int i = 0; i < n; i++ ) cum[i] = total += lines.get( i ).weight ;
        double[] best = null ;
        double bestScore = 0 ;
        for( int it = 0; it < ITERATIONS; it++ ) {
            if( ( it & 63 ) == 0 && cancelled.getAsBoolean() ) return null ;
            Line p = lines.get( pick( cum, rnd.nextDouble() * total ) ) ;
            Line q = lines.get( pick( cum, rnd.nextDouble() * total ) ) ;
            if( p == q ) continue ;
            // Pieces of the same straight edge say nothing about where it goes
            double cross = Math.abs( p.ux * q.uy - p.uy * q.ux ) ;
            if( cross < Math.sin( tol ) && Math.abs( p.a * q.mx + p.b * q.my + p.c ) < 0.01 ) continue ;
            double[] v = unit( cross( p, q ) ) ;
            if( v == null ) continue ;
            double s = score( lines, v, tol ) ;
            if( s > bestScore ) {
                bestScore = s ;
                best = v ;
            }
        }
        return best ;
    }

    private static int pick( double[] cum, double r ) {
        int lo = 0, hi = cum.length - 1 ;
        while( lo < hi ) {
            int mid = ( lo + hi ) >>> 1 ;
            if( cum[mid] < r ) lo = mid + 1 ;
            else hi = mid ;
        }
        return lo ;
    }

    private static double[] cross( Line p, Line q ) {
        return new double[]{ p.b * q.c - p.c * q.b, p.c * q.a - p.a * q.c, p.a * q.b - p.b * q.a } ;
    }

    private static double[] unit( double[] v ) {
        double n = Math.sqrt( v[0] * v[0] + v[1] * v[1] + v[2] * v[2] ) ;
        if( n < 1e-12 || Double.isNaN( n ) ) return null ;
        return new double[]{ v[0] / n, v[1] / n, v[2] / n } ;
    }

    /** The angle between a segment and the line from its middle to the point, 0–π/2. */
    private static double misalignment( Line l, double[] v ) {
        double dx = v[0] - v[2] * l.mx, dy = v[1] - v[2] * l.my ;
        double d = Math.hypot( dx, dy ) ;
        if( d < 1e-12 ) return Math.PI / 2 ;
        double cos = Math.abs( dx * l.ux + dy * l.uy ) / d ;
        return Math.acos( Math.min( 1, cos ) ) ;
    }

    /** The point's score: each segment pointing at it counts its length, less the closer it is to the tolerance. */
    private static double score( List<Line> lines, double[] v, double tol ) {
        double s = 0 ;
        for( Line l : lines ) {
            double e = misalignment( l, v ) ;
            if( e < tol ) {
                double r = e / tol ;
                s += l.weight * ( 1 - r * r ) ;
            }
        }
        return s ;
    }

    private static List<Line> inliers( List<Line> lines, double[] v, double tol ) {
        List<Line> in = new ArrayList<>() ;
        for( Line l : lines ) if( misalignment( l, v ) < tol ) in.add( l ) ;
        return in ;
    }

    /**
     * The point closest to all the lines in the least-squares sense
     * (weighted by length): the eigenvector of Σ w·l·lᵀ with the smallest
     * eigenvalue. Homogeneous, so a point at infinity comes out as well.
     */
    private static double[] leastSquares( List<Line> in ) {
        double[][] m = new double[3][3] ;
        for( Line l : in ) {
            double[] v = { l.a, l.b, l.c } ;
            for( int i = 0; i < 3; i++ ) for( int j = 0; j < 3; j++ ) m[i][j] += l.weight * v[i] * v[j] ;
        }
        return unit( smallestEigenvector( m ) ) ;
    }

    /** Jacobi rotations on a symmetric 3 × 3 matrix; the eigenvector of its smallest eigenvalue. */
    static double[] smallestEigenvector( double[][] a0 ) {
        double[][] a = { a0[0].clone(), a0[1].clone(), a0[2].clone() } ;
        double[][] v = { { 1, 0, 0 }, { 0, 1, 0 }, { 0, 0, 1 } } ;
        for( int sweep = 0; sweep < 50; sweep++ ) {
            double off = Math.abs( a[0][1] ) + Math.abs( a[0][2] ) + Math.abs( a[1][2] ) ;
            if( off < 1e-15 ) break ;
            for( int p = 0; p < 2; p++ ) {
                for( int q = p + 1; q < 3; q++ ) {
                    if( Math.abs( a[p][q] ) < 1e-18 ) continue ;
                    double theta = ( a[q][q] - a[p][p] ) / ( 2 * a[p][q] ) ;
                    double t = Math.signum( theta ) / ( Math.abs( theta ) + Math.sqrt( theta * theta + 1 ) ) ;
                    if( theta == 0 ) t = 1 ;
                    double c = 1 / Math.sqrt( t * t + 1 ), s = t * c ;
                    for( int k = 0; k < 3; k++ ) {   // A ← A·J
                        double akp = a[k][p], akq = a[k][q] ;
                        a[k][p] = c * akp - s * akq ;
                        a[k][q] = s * akp + c * akq ;
                    }
                    for( int k = 0; k < 3; k++ ) {   // A ← Jᵀ·A
                        double apk = a[p][k], aqk = a[q][k] ;
                        a[p][k] = c * apk - s * aqk ;
                        a[q][k] = s * apk + c * aqk ;
                    }
                    for( int k = 0; k < 3; k++ ) {   // V ← V·J
                        double vkp = v[k][p], vkq = v[k][q] ;
                        v[k][p] = c * vkp - s * vkq ;
                        v[k][q] = s * vkp + c * vkq ;
                    }
                }
            }
        }
        int min = 0 ;
        for( int i = 1; i < 3; i++ ) if( a[i][i] < a[min][min] ) min = i ;
        return new double[]{ v[0][min], v[1][min], v[2][min] } ;
    }

    /**
     * True if the segments lie on more than one line: pieces of a single long
     * edge meet "anywhere along it" and don't make a vanishing point.
     */
    private static boolean spread( List<Line> in ) {
        Line longest = in.get( 0 ) ;
        for( Line l : in ) if( l.weight > longest.weight ) longest = l ;
        for( Line l : in ) {
            if( Math.abs( longest.a * l.mx + longest.b * l.my + longest.c ) > 0.02 ) return true ;
        }
        return false ;
    }

    /** A normalised homogeneous point back in image pixels: finite, or at infinity if very far. */
    private static Point toImage( double[] v, double cx, double cy, double f, double support, List<Segment> segs ) {
        double d = Math.hypot( v[0], v[1] ) ;
        if( Math.abs( v[2] ) * INFINITY_DIST < d ) {
            return new Point( v[0] / d, v[1] / d, 0, support, List.copyOf( segs ) ) ;
        }
        return new Point( v[0] / v[2] * f + cx, v[1] / v[2] * f + cy, 1, support, List.copyOf( segs ) ) ;
    }

    // ---------------- Horizon ----------------

    /**
     * A horizon seen in the image: the longest segment within the
     * settings' tolerance of level that spans at least
     * {@value #VISIBLE_HORIZON_SPAN} of the image's width, as a line
     * a·x + b·y + c = 0 (a² + b² = 1); null if there is none.
     */
    static double[] visibleHorizon( List<Segment> segments, int width, Settings st ) {
        for( Segment s : segments ) {   // longest first
            if( s.length() < VISIBLE_HORIZON_SPAN * width ) return null ;
            double dx = s.x2 - s.x1, dy = s.y2 - s.y1 ;
            if( Math.abs( dy ) > Math.abs( dx ) * Math.tan( st.tolerance() ) ) continue ;
            double len = Math.hypot( dx, dy ), a = -dy / len, b = dx / len ;
            return new double[]{ a, b, -( a * s.x1 + b * s.y1 ) } ;
        }
        return null ;
    }

    /**
     * The points with every level one (not the verticals' point) moved onto
     * the horizon, where level lines must meet: to the place on it (out to
     * infinity either way) that its lines, and the lines no other point
     * has, best point at; in order, so each claims its lines before the
     * next. A point left with nothing of its own is dropped. Null if a point
     * fits there much worse than where it was found ({@value #ON_HORIZON_FIT}
     * of its score): then that horizon is not this image's.
     */
    static List<Point> onHorizon( List<Point> points, double[] hz, List<Segment> segments, int width, int height, Settings st ) {
        double cx = width / 2.0, cy = height / 2.0, f = Math.max( width, height ) / 2.0 ;
        double tol = st.tolerance() ;
        // The horizon in normalised coordinates: its point nearest the centre, and its direction
        double d0 = hz[0] * cx + hz[1] * cy + hz[2] ;
        double px = ( cx - d0 * hz[0] - cx ) / f, py = ( cy - d0 * hz[1] - cy ) / f, dx = -hz[1], dy = hz[0] ;
        List<Point> out = new ArrayList<>() ;
        for( int i = 0; i < points.size(); i++ ) {
            Point p = points.get( i ) ;
            if( p.locked() || vertical( p, width, height ) ) {   // a locked point stays where it is
                out.add( p ) ;
                continue ;
            }
            // Its lines and the free ones: not those of the points placed already, nor of those still to come
            java.util.Set<Segment> others = new java.util.HashSet<>() ;
            for( Point q : out ) others.addAll( q.segments() ) ;
            for( int j = i + 1; j < points.size(); j++ ) others.addAll( points.get( j ).segments() ) ;
            List<Segment> pool = new ArrayList<>() ;
            for( Segment s : segments ) if( !others.contains( s ) ) pool.add( s ) ;
            List<Line> lines = lines( pool, cx, cy, f ) ;
            double[] own = p.atInfinity() ? new double[]{ p.x, p.y, 0 } : new double[]{ ( p.x - cx ) / f, ( p.y - cy ) / f, 1 } ;
            double ownScore = score( lines, own, tol ) ;
            double[] best = null ;
            double bestScore = -1 ;
            for( int k = -900; k <= 900; k++ ) {   // every 0.1° of the angle seen from the centre, out to infinity
                double t = Math.tan( Math.toRadians( k / 10.0 ) ) ;
                double[] v = k == 900 || k == -900 ? new double[]{ dx, dy, 0 } : new double[]{ px + t * dx, py + t * dy, 1 } ;
                double sc = score( lines, v, tol ) ;
                if( sc > bestScore ) {
                    bestScore = sc ;
                    best = v ;
                }
            }
            if( bestScore < ON_HORIZON_FIT * ownScore ) return null ;
            List<Line> in = inliers( lines, best, tol ) ;
            double[] u = unit( best ) ;
            if( in.size() < st.minSupport() || nearAny( u, out, cx, cy, f, st ) ) continue ;   // nothing of its own left there
            double support = 0 ;
            List<Segment> segs = new ArrayList<>() ;
            for( Line l : in ) {
                support += l.weight ;
                segs.add( l.seg ) ;
            }
            segs.sort( Comparator.comparingDouble( Segment::length ).reversed() ) ;
            out.add( toImage( u, cx, cy, f, support * f, segs ) ) ;
        }
        return out ;
    }

    /** True if the point lies above or below the image rather than to the side: the verticals' point. */
    static boolean vertical( Point p, int width, int height ) {
        double dx = p.atInfinity() ? p.x : p.x - width / 2.0 ;
        double dy = p.atInfinity() ? p.y : p.y - height / 2.0 ;
        if( !p.atInfinity() && Math.hypot( dx, dy ) < Math.max( width, height ) * 0.75 ) return false ;
        return Math.abs( dy ) > Math.abs( dx ) * Math.tan( Math.toRadians( 60 ) ) ;
    }

    /**
     * The horizon, where every set of level lines meets: through the two
     * best-supported points that aren't the verticals' point; or, with only
     * one such point, through it at right angles to the verticals (straight
     * up, without a verticals' point), taking the camera's axis to be the
     * image's centre. As a·x + b·y + c = 0 with a² + b² = 1; null if not
     * found, or if it comes out steeper than 30°.
     */
    static double[] horizon( List<Point> points, int width, int height ) {
        List<Point> level = new ArrayList<>() ;
        Point up = null ;
        for( Point p : points ) {
            if( vertical( p, width, height ) ) { if( up == null ) up = p ; }
            else level.add( p ) ;
        }
        double[] line ;
        if( level.size() >= 2 ) {
            Point p = level.get( 0 ), q = level.get( 1 ) ;
            line = new double[]{ p.y * q.w - p.w * q.y, p.w * q.x - p.x * q.w, p.x * q.y - p.y * q.x } ;
        }
        else if( level.size() == 1 && !level.get( 0 ).atInfinity() ) {
            Point p = level.get( 0 ) ;
            double ux = 0, uy = 1 ;
            if( up != null ) {
                ux = up.atInfinity() ? up.x : up.x - width / 2.0 ;
                uy = up.atInfinity() ? up.y : up.y - height / 2.0 ;
            }
            line = new double[]{ ux, uy, -( ux * p.x + uy * p.y ) } ;   // through p, square to the verticals
        }
        else return null ;
        double n = Math.hypot( line[0], line[1] ) ;
        if( n < 1e-12 ) return null ;
        double[] h = { line[0] / n, line[1] / n, line[2] / n } ;
        if( Math.abs( h[0] ) > Math.sin( Math.toRadians( 30 ) ) ) return null ;   // a horizon is near level
        return h ;
    }
}
