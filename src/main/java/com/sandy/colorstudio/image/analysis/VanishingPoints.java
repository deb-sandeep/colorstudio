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
 *       Segment Detector); a region that is long, thin and well filled
 *       becomes a segment along its main axis.</li>
 *   <li><b>Vanishing points.</b> Sequential RANSAC: two segments, picked
 *       with longer ones likelier, meet at a candidate point; it scores
 *       the length of every segment that points at it within
 *       {@value #ANGLE_TOLERANCE_DEG}°. The best candidate is refined by
 *       least squares over its segments, those segments are taken out, and
 *       the search runs again for the next point.</li>
 * </ol>
 *
 * Points are homogeneous, so a point "at infinity" (lines that stay parallel
 * in the picture, like the verticals of a building seen square on) is found
 * like any other. The horizon is estimated from the points found.
 * Seeded from a fixed seed, so the same image always gives the same points.
 * A pure function of the pixels.
 */
public final class VanishingPoints {

    /** The longer side the image is reduced to before looking for lines. */
    public static final int    WORK_SIZE = 1000 ;
    public static final int    MIN_POINTS = 1, MAX_POINTS = 4, DEFAULT_POINTS = 3 ;
    /** Shortest segment kept, in percent of the image's longer side. */
    public static final int    MIN_LENGTH_PCT = 1, MAX_LENGTH_PCT = 10, DEFAULT_LENGTH_PCT = 3 ;
    public static final double ANGLE_TOLERANCE_DEG = 2.0 ;

    private static final double TAU           = Math.toRadians( 22.5 ) ;  // how far an edge may turn and stay in a region
    private static final double MIN_GRADIENT  = 20 ;     // Sobel magnitude (0–255 greys) below which a pixel isn't an edge
    private static final double MIN_DENSITY   = 0.45 ;   // region pixels / its rectangle's area
    private static final double MIN_ASPECT    = 4 ;      // length / width
    private static final int    MIN_SUPPORT   = 5 ;      // segments a point needs
    private static final int    ITERATIONS    = 1500 ;
    private static final double INFINITY_DIST = 60 ;     // in half image sizes: farther than this is taken as at infinity
    private static final double FOCAL         = 1.5 ;    // a typical lens's focal length, in half image sizes
    private static final double VISIBLE_HORIZON_SPAN = 0.3 ;   // of the image's width
    private static final double ON_HORIZON_FIT = 0.6 ;
    private static final double MIN_SEPARATION = Math.toRadians( 12 ) ;   // closer than this, as seen by the camera, is the same point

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
     */
    public record Point( double x, double y, double w, double support, List<Segment> segments ) {
        public boolean atInfinity() { return w == 0 ; }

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
     * @param maxPoints      how many points to look for, {@value #MIN_POINTS}–{@value #MAX_POINTS}
     *                       (fewer come back if the image doesn't have them)
     * @param minLengthPct   the shortest segment to use, in percent of the image's longer side
     * @return what was found, or null if cancelled
     */
    public static Result detect( BufferedImage src, int maxPoints, int minLengthPct, BooleanSupplier cancelled ) {
        if( maxPoints < MIN_POINTS || maxPoints > MAX_POINTS ) throw new IllegalArgumentException( "maxPoints: " + maxPoints ) ;
        List<Segment> segments = segments( src, minLengthPct, cancelled ) ;
        if( segments == null ) return null ;
        int w = src.getWidth(), h = src.getHeight() ;
        List<Point> points = points( segments, w, h, maxPoints, cancelled ) ;
        if( points == null ) return null ;
        double[] horizon = horizon( points, w, h ) ;
        // A long level edge across the image (the sea's, a plain's) is the horizon itself, if the
        // level points can sit on it; it is steadier than a line through far-off points. Where
        // they can't (a building's sharp points elsewhere), it was just an edge
        double[] seen = visibleHorizon( segments, w ) ;
        List<Point> onIt = seen == null ? null : onHorizon( points, seen, segments, w, h ) ;
        if( onIt != null ) {
            points  = onIt ;
            horizon = seen ;
        }
        return new Result( w, h, segments, points, horizon ) ;
    }

    // ---------------- Line segments ----------------

    /**
     * The image's straight edges, in its own pixels, longest first; null if cancelled.
     *
     * @param minLengthPct the shortest to keep, in percent of the image's longer side
     */
    public static List<Segment> segments( BufferedImage src, int minLengthPct, BooleanSupplier cancelled ) {
        int sw = src.getWidth(), sh = src.getHeight() ;
        double scale = Math.min( 1.0, WORK_SIZE / (double) Math.max( sw, sh ) ) ;
        int w = Math.max( 1, (int) Math.round( sw * scale ) ), h = Math.max( 1, (int) Math.round( sh * scale ) ) ;
        float[] grey = blur( greys( src, w, h, cancelled ), w, h ) ;
        if( grey == null || cancelled.getAsBoolean() ) return null ;

        // Gradient: magnitude and the angle it points
        float[] mag = new float[ w * h ], ang = new float[ w * h ] ;
        for( int y = 1; y < h - 1; y++ ) {
            for( int x = 1; x < w - 1; x++ ) {
                int i = y * w + x ;
                float gx = ( grey[ i - w + 1 ] + 2 * grey[ i + 1 ] + grey[ i + w + 1 ] )
                         - ( grey[ i - w - 1 ] + 2 * grey[ i - 1 ] + grey[ i + w - 1 ] ) ;
                float gy = ( grey[ i + w - 1 ] + 2 * grey[ i + w ] + grey[ i + w + 1 ] )
                         - ( grey[ i - w - 1 ] + 2 * grey[ i - w ] + grey[ i - w + 1 ] ) ;
                mag[i] = (float) Math.hypot( gx, gy ) ;
                ang[i] = (float) Math.atan2( gy, gx ) ;
            }
        }
        if( cancelled.getAsBoolean() ) return null ;

        // Strongest edges first: bucket the edge pixels by magnitude
        final int bins = 1024 ;
        float top = 0 ;
        for( float m : mag ) top = Math.max( top, m ) ;
        if( top < MIN_GRADIENT ) return List.of() ;
        int[] count = new int[ bins + 1 ] ;
        for( float m : mag ) if( m >= MIN_GRADIENT ) count[ bin( m, top, bins ) ]++ ;
        int[] start = new int[ bins + 1 ] ;
        for( int b = bins - 1; b >= 0; b-- ) start[b] = start[ b + 1 ] + count[ b + 1 ] ;
        int[] order = new int[ start[0] + count[0] ] ;
        int[] fill  = start.clone() ;
        for( int i = 0; i < mag.length; i++ ) if( mag[i] >= MIN_GRADIENT ) order[ fill[ bin( mag[i], top, bins ) ]++ ] = i ;

        double minLength = Math.max( 10, minLengthPct / 100.0 * Math.max( w, h ) ) ;
        boolean[] used = new boolean[ w * h ] ;
        int[] region = new int[ w * h ] ;
        List<Segment> out = new ArrayList<>() ;
        for( int k = 0; k < order.length; k++ ) {
            if( ( k & 0xFFF ) == 0 && cancelled.getAsBoolean() ) return null ;
            int seed = order[k] ;
            if( used[seed] ) continue ;
            int n = grow( seed, w, h, mag, ang, used, region, TAU ) ;
            if( n < minLength / 2 ) continue ;
            Segment s = fit( region, n, w, mag, ang, minLength ) ;
            // A region that came out thick or ragged has usually run into a neighbouring edge:
            // give its pixels back and grow it again, keeping closer to the seed's direction
            for( double tau = TAU / 2; s == null && tau >= TAU / 4 - 1e-9; tau /= 2 ) {
                for( int i = 0; i < n; i++ ) used[ region[i] ] = false ;
                n = grow( seed, w, h, mag, ang, used, region, tau ) ;
                if( n < minLength / 2 ) break ;
                s = fit( region, n, w, mag, ang, minLength ) ;
            }
            if( s != null ) out.add( new Segment( ( s.x1 + 0.5 ) / scale, ( s.y1 + 0.5 ) / scale,
                                                  ( s.x2 + 0.5 ) / scale, ( s.y2 + 0.5 ) / scale ) ) ;
        }
        out.sort( Comparator.comparingDouble( Segment::length ).reversed() ) ;
        return out ;
    }

    private static int bin( float m, float top, int bins ) {
        return Math.min( bins, (int) ( m / top * bins ) ) ;
    }

    /** The image in greys (0–255), reduced to w × h by averaging the pixels each covers. */
    private static float[] greys( BufferedImage src, int w, int h, BooleanSupplier cancelled ) {
        int sw = src.getWidth(), sh = src.getHeight() ;
        float[] sum = new float[ w * h ] ;
        int[]   n   = new int[ w * h ] ;
        int[] row = new int[ sw ] ;
        int[] colOf = new int[ sw ] ;
        for( int x = 0; x < sw; x++ ) colOf[x] = Math.min( w - 1, (int) ( (long) x * w / sw ) ) ;
        for( int y = 0; y < sh; y++ ) {
            if( ( y & 63 ) == 0 && cancelled.getAsBoolean() ) return null ;
            src.getRGB( 0, y, sw, 1, row, 0, sw ) ;
            int base = Math.min( h - 1, (int) ( (long) y * h / sh ) ) * w ;
            for( int x = 0; x < sw; x++ ) {
                int p = row[x] ;
                float g = 0.299f * ( ( p >> 16 ) & 0xFF ) + 0.587f * ( ( p >> 8 ) & 0xFF ) + 0.114f * ( p & 0xFF ) ;
                sum[ base + colOf[x] ] += g ;
                n  [ base + colOf[x] ]++ ;
            }
        }
        for( int i = 0; i < sum.length; i++ ) if( n[i] > 0 ) sum[i] /= n[i] ;
        return sum ;
    }

    /** A light 5-tap binomial blur, to quieten noise and pixel steps before the gradient. */
    private static float[] blur( float[] in, int w, int h ) {
        if( in == null ) return null ;
        float[] k = { 1 / 16f, 4 / 16f, 6 / 16f, 4 / 16f, 1 / 16f } ;
        float[] tmp = new float[ in.length ], out = new float[ in.length ] ;
        for( int y = 0; y < h; y++ ) {
            for( int x = 0; x < w; x++ ) {
                float s = 0 ;
                for( int j = -2; j <= 2; j++ ) s += k[ j + 2 ] * in[ y * w + Math.max( 0, Math.min( w - 1, x + j ) ) ] ;
                tmp[ y * w + x ] = s ;
            }
        }
        for( int y = 0; y < h; y++ ) {
            for( int x = 0; x < w; x++ ) {
                float s = 0 ;
                for( int j = -2; j <= 2; j++ ) s += k[ j + 2 ] * tmp[ Math.max( 0, Math.min( h - 1, y + j ) ) * w + x ] ;
                out[ y * w + x ] = s ;
            }
        }
        return out ;
    }

    /**
     * Grows a region from the seed over neighbouring edge pixels whose
     * gradient points within tau of the region's mean direction.
     * Its pixels go into {@code region}; returns how many.
     */
    private static int grow( int seed, int w, int h, float[] mag, float[] ang, boolean[] used, int[] region, double tau ) {
        int n = 0 ;
        region[ n++ ] = seed ;
        used[seed] = true ;
        double sx = Math.cos( ang[seed] ), sy = Math.sin( ang[seed] ) ;
        double mean = ang[seed] ;
        for( int r = 0; r < n; r++ ) {
            int p = region[r], px = p % w, py = p / w ;
            for( int dy = -1; dy <= 1; dy++ ) {
                int y = py + dy ;
                if( y < 1 || y >= h - 1 ) continue ;
                for( int dx = -1; dx <= 1; dx++ ) {
                    int x = px + dx ;
                    if( x < 1 || x >= w - 1 ) continue ;
                    int q = y * w + x ;
                    if( used[q] || mag[q] < MIN_GRADIENT || angleDiff( ang[q], mean ) > tau ) continue ;
                    used[q] = true ;
                    region[ n++ ] = q ;
                    sx += Math.cos( ang[q] ) ;
                    sy += Math.sin( ang[q] ) ;
                    mean = Math.atan2( sy, sx ) ;
                }
            }
        }
        return n ;
    }

    private static double angleDiff( double a, double b ) {
        double d = Math.abs( a - b ) % ( 2 * Math.PI ) ;
        return d > Math.PI ? 2 * Math.PI - d : d ;
    }

    /**
     * The segment along a region's main axis (weighted by edge strength), if
     * the region is long enough, thin, well filled and lies across its edges.
     * In working pixels; null if it doesn't qualify.
     */
    private static Segment fit( int[] region, int n, int w, float[] mag, float[] ang, double minLength ) {
        double sw = 0, cx = 0, cy = 0 ;
        for( int i = 0; i < n; i++ ) {
            int p = region[i] ;
            double m = mag[p] ;
            sw += m ; cx += m * ( p % w ) ; cy += m * ( p / w ) ;
        }
        cx /= sw ; cy /= sw ;
        double sxx = 0, syy = 0, sxy = 0 ;
        for( int i = 0; i < n; i++ ) {
            int p = region[i] ;
            double m = mag[p], dx = p % w - cx, dy = p / w - cy ;
            sxx += m * dx * dx ; syy += m * dy * dy ; sxy += m * dx * dy ;
        }
        double theta = 0.5 * Math.atan2( 2 * sxy, sxx - syy ) ;   // the main axis
        double ux = Math.cos( theta ), uy = Math.sin( theta ) ;

        // The axis should run along the edge, i.e. across the gradient
        double gx = 0, gy = 0 ;
        for( int i = 0; i < n; i++ ) {
            gx += Math.cos( ang[ region[i] ] ) ;
            gy += Math.sin( ang[ region[i] ] ) ;
        }
        double gl = Math.hypot( gx, gy ) ;
        if( gl == 0 || Math.abs( ux * gx + uy * gy ) / gl > Math.sin( TAU ) ) return null ;

        double tMin = Double.MAX_VALUE, tMax = -Double.MAX_VALUE, nMin = Double.MAX_VALUE, nMax = -Double.MAX_VALUE ;
        for( int i = 0; i < n; i++ ) {
            int p = region[i] ;
            double dx = p % w - cx, dy = p / w - cy ;
            double t = dx * ux + dy * uy, o = -dx * uy + dy * ux ;
            tMin = Math.min( tMin, t ) ; tMax = Math.max( tMax, t ) ;
            nMin = Math.min( nMin, o ) ; nMax = Math.max( nMax, o ) ;
        }
        double length = tMax - tMin + 1, width = nMax - nMin + 1 ;
        if( length < minLength || length / width < MIN_ASPECT || n / ( length * width ) < MIN_DENSITY ) return null ;
        return new Segment( cx + tMin * ux, cy + tMin * uy, cx + tMax * ux, cy + tMax * uy ) ;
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
     * The vanishing points the segments meet at, the best supported first;
     * null if cancelled.
     */
    public static List<Point> points( List<Segment> segments, int width, int height, int maxPoints, BooleanSupplier cancelled ) {
        double cx = width / 2.0, cy = height / 2.0, f = Math.max( width, height ) / 2.0 ;
        List<Line> lines = lines( segments, cx, cy, f ) ;
        double tol = Math.toRadians( ANGLE_TOLERANCE_DEG ) ;
        Random rnd = new Random( 0x5EED_0F_FAL ^ segments.size() ) ;
        List<Point> found = new ArrayList<>() ;
        double firstSupport = 0 ;

        while( found.size() < maxPoints && lines.size() >= MIN_SUPPORT ) {
            double[] best = ransac( lines, tol, rnd, cancelled ) ;
            if( best == null ) return cancelled.getAsBoolean() ? null : found ;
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
            if( in.size() < MIN_SUPPORT || !spread( in ) ) break ;
            if( found.isEmpty() ) firstSupport = support ;
            else if( support < 0.08 * firstSupport ) break ;
            lines.removeAll( in ) ;
            if( nearAny( best, found, cx, cy, f ) ) continue ;   // the same direction again, a few degrees off: not a new point

            List<Segment> segs = new ArrayList<>() ;
            for( Line l : in ) segs.add( l.seg ) ;
            segs.sort( Comparator.comparingDouble( Segment::length ).reversed() ) ;
            found.add( toImage( best, cx, cy, f, support * f, segs ) ) ;
        }
        return found ;
    }

    /**
     * True if the point lies within {@link #MIN_SEPARATION} of one already
     * found, measured as the angle between the directions they are seen in
     * by a camera of {@link #FOCAL} focal length: so a point at infinity and
     * a far-off finite point in the same direction count as one.
     */
    private static boolean nearAny( double[] v, List<Point> found, double cx, double cy, double f ) {
        double[] a = ray( v[0], v[1], v[2] ) ;
        for( Point p : found ) {
            double[] b = p.atInfinity() ? ray( p.x, p.y, 0 ) : ray( ( p.x - cx ) / f, ( p.y - cy ) / f, 1 ) ;
            double cos = Math.abs( a[0] * b[0] + a[1] * b[1] + a[2] * b[2] ) ;
            if( cos > Math.cos( MIN_SEPARATION ) ) return true ;
        }
        return false ;
    }

    /** The unit direction a camera sees a normalised homogeneous point in. */
    private static double[] ray( double x, double y, double w ) {
        double z = w * FOCAL, n = Math.sqrt( x * x + y * y + z * z ) ;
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
     * A horizon seen in the image: the longest segment within
     * {@value #ANGLE_TOLERANCE_DEG}° of level that spans at least
     * {@value #VISIBLE_HORIZON_SPAN} of the image's width, as a line
     * a·x + b·y + c = 0 (a² + b² = 1); null if there is none.
     */
    static double[] visibleHorizon( List<Segment> segments, int width ) {
        for( Segment s : segments ) {   // longest first
            if( s.length() < VISIBLE_HORIZON_SPAN * width ) return null ;
            double dx = s.x2 - s.x1, dy = s.y2 - s.y1 ;
            if( Math.abs( dy ) > Math.abs( dx ) * Math.tan( Math.toRadians( ANGLE_TOLERANCE_DEG ) ) ) continue ;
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
    static List<Point> onHorizon( List<Point> points, double[] hz, List<Segment> segments, int width, int height ) {
        double cx = width / 2.0, cy = height / 2.0, f = Math.max( width, height ) / 2.0 ;
        double tol = Math.toRadians( ANGLE_TOLERANCE_DEG ) ;
        // The horizon in normalised coordinates: its point nearest the centre, and its direction
        double d0 = hz[0] * cx + hz[1] * cy + hz[2] ;
        double px = ( cx - d0 * hz[0] - cx ) / f, py = ( cy - d0 * hz[1] - cy ) / f, dx = -hz[1], dy = hz[0] ;
        List<Point> out = new ArrayList<>() ;
        for( int i = 0; i < points.size(); i++ ) {
            Point p = points.get( i ) ;
            if( vertical( p, width, height ) ) {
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
            if( in.size() < MIN_SUPPORT || nearAny( u, out, cx, cy, f ) ) continue ;   // nothing of its own left there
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
