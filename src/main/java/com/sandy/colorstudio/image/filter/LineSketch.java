package com.sandy.colorstudio.image.filter;

import java.awt.image.BufferedImage ;
import java.util.function.BooleanSupplier ;

/**
 * Line art from a photo: dark lines on white where the image has edges.
 *
 * A Canny edge detector on the image's lightness and colour (so a wire of
 * another hue shows even where it is as light as its background), tuned by
 * one setting,
 * {@code detail} ({@value #MIN_DETAIL}–{@value #MAX_DETAIL}). Low detail
 * keeps only the big shapes; high detail keeps fine edges too. The setting
 * moves three things together:
 * <ul>
 *   <li>Smoothing before edges are looked for (a Gaussian blur): wider at
 *       low detail, so texture and small features melt away first.</li>
 *   <li>The contrast an edge needs, and the share of candidate edges kept:
 *       only strong ones at low detail.</li>
 *   <li>The smallest line kept, by its extent (the diagonal of its bounding
 *       box): specks, short strokes and the outlines of small blobs are
 *       dropped at low detail, while long thin lines stay.</li>
 * </ul>
 * A second setting, {@code smoothness} ({@value #MIN_SMOOTHNESS}–{@value
 * #MAX_SMOOTHNESS}), only changes how the lines are drawn: at 0 each edge
 * pixel is inked as found (crisp, but stepped and a little wobbly); above 0
 * each line is traced into a path, each point is averaged with its
 * neighbours along the line (over a wider stretch the higher the setting, so
 * pixel steps and small wiggles straighten into flowing curves; the ends
 * stay put), and the paths are drawn anti-aliased. Finding the edges is the
 * slow part, so it is a separate step ({@link #edges}) whose result can be
 * drawn ({@link #draw}) at any smoothness.
 *
 * Sizes are relative to the image (per 1000 pixels of its longer side), so
 * a setting gives a similar drawing at any resolution, and lines are drawn
 * thicker on bigger images so they read the same when the image is fitted
 * to the view.
 */
public final class LineSketch {

    public static final int MIN_DETAIL = 1, MAX_DETAIL = 10, DEFAULT_DETAIL = 5 ;
    public static final int MIN_SMOOTHNESS = 0, MAX_SMOOTHNESS = 10, DEFAULT_SMOOTHNESS = 0 ;

    /**
     * The lines a sketch draws: {@code kept[y * width + x]} is 1 where a pixel
     * is on a line; drawn {@code lineWidth} pixels wide. {@code scale} is the
     * image's size per 1000 pixels of its longer side (for the smoothing's reach).
     */
    public record Edges( int width, int height, byte[] kept, int lineWidth, double scale ) {}

    /**
     * How far along the detector's range the most detailed setting goes. The
     * range below was first spread over ten steps; useful line art turned
     * out to stop at the fourth (a third of the way), so the ten steps now
     * span only that part: 1 is a rough sketch, 10 as detailed as line art
     * usefully gets.
     */
    private static final double REACH = 1 / 3.0 ;

    private static final int INK   = 0x262626 ;
    private static final int PAPER = 0xFFFFFF ;
    /** How much colour differences count against lightness differences. */
    private static final float CHROMA = 0.6f ;

    private LineSketch() {}

    /** The settings a detail level stands for (exposed for tests and tooltips). */
    public record Settings( double sigma, double minContrast, double keepShare, double minLength, int lineWidth ) {

        public static Settings of( int detail, int width, int height ) {
            int d = Math.max( MIN_DETAIL, Math.min( MAX_DETAIL, detail ) ) ;
            double t = REACH * ( d - MIN_DETAIL ) / ( MAX_DETAIL - MIN_DETAIL ) ;   // 0 = least detail, REACH = most
            double s = Math.max( 0.5, Math.max( width, height ) / 1000.0 ) ;       // image scale
            return new Settings( Math.max( 0.6, s * geo( 5.0, 0.8, t ) ),          // blur radius, pixels
                                 lerp( 0.10, 0.02, t ),                            // smallest edge contrast (lightness 0–1)
                                 lerp( 0.30, 0.70, t ),                            // share of candidate edges kept
                                 s * geo( 45, 3, t ),                              // smallest line extent, pixels
                                 Math.max( 1, (int) Math.round( s * 0.8 ) ) ) ;    // line width, pixels
        }

        private static double lerp( double a, double b, double t ) { return a + ( b - a ) * t ; }
        private static double geo( double a, double b, double t )  { return a * Math.pow( b / a, t ) ; }
    }

    /** The line sketch of an RGB image, lines drawn as found; null if cancelled. */
    public static BufferedImage render( BufferedImage src, int detail, BooleanSupplier cancelled ) {
        return render( src, detail, MIN_SMOOTHNESS, cancelled ) ;
    }

    /** The line sketch of an RGB image with its lines smoothed; null if cancelled. */
    public static BufferedImage render( BufferedImage src, int detail, int smoothness, BooleanSupplier cancelled ) {
        Edges e = edges( src, detail, cancelled ) ;
        return e == null ? null : draw( e, smoothness, cancelled ) ;
    }

    /** The lines of the sketch at this detail (the slow part); null if cancelled. */
    public static Edges edges( BufferedImage src, int detail, BooleanSupplier cancelled ) {
        int w = src.getWidth(), h = src.getHeight(), n = w * h ;
        Settings s = Settings.of( detail, w, h ) ;
        double scale = Math.max( 0.5, Math.max( w, h ) / 1000.0 ) ;

        // 1. Lightness and two colour-opponent channels (red–green, blue–yellow), each 0–1-ish
        float[][] ch = { new float[n], new float[n], new float[n] } ;
        int[] row = new int[w] ;
        for( int y = 0; y < h; y++ ) {
            src.getRGB( 0, y, w, 1, row, 0, w ) ;
            for( int x = 0; x < w; x++ ) {
                int p = row[x], i = y * w + x ;
                float r = ( ( p >> 16 ) & 0xFF ) / 255f, g = ( ( p >> 8 ) & 0xFF ) / 255f, b = ( p & 0xFF ) / 255f ;
                ch[0][i] = 0.2126f * r + 0.7152f * g + 0.0722f * b ;
                ch[1][i] = CHROMA * ( r - g ) ;
                ch[2][i] = CHROMA * ( 0.5f * ( r + g ) - b ) ;
            }
        }
        if( cancelled.getAsBoolean() ) return null ;

        // 2. Smooth: three box blurs make a close Gaussian, at a cost that doesn't grow with the radius
        float[] tmp = new float[n] ;
        for( float[] c : ch ) {
            for( int r : boxRadii( s.sigma() ) ) {
                boxH( c, tmp, w, h, r ) ;
                boxV( tmp, c, w, h, r ) ;
                if( cancelled.getAsBoolean() ) return null ;
            }
        }

        // 3. Gradient (Sobel), as an estimate of the edge's contrast, and its direction in four steps.
        //    The colour gradient is the sum over the channels (its strongest direction: the
        //    2 × 2 structure tensor's main axis, in closed form).
        float[] mag = tmp ;   // reused
        byte[]  dir = new byte[n] ;
        double toContrast = 2.5 * s.sigma() / 4 ;   // a blurred step of contrast c has a Sobel peak of about 4c / (2.5 σ)
        for( int y = 1; y < h - 1; y++ ) {
            for( int x = 1; x < w - 1; x++ ) {
                int i = y * w + x ;
                float gxx = 0, gyy = 0, gxy = 0 ;
                for( float[] c : ch ) {
                    float cx = ( c[i - w + 1] + 2 * c[i + 1] + c[i + w + 1] ) - ( c[i - w - 1] + 2 * c[i - 1] + c[i + w - 1] ) ;
                    float cy = ( c[i + w - 1] + 2 * c[i + w] + c[i + w + 1] ) - ( c[i - w - 1] + 2 * c[i - w] + c[i - w + 1] ) ;
                    gxx += cx * cx ;
                    gyy += cy * cy ;
                    gxy += cx * cy ;
                }
                double d = Math.sqrt( ( gxx - gyy ) * ( gxx - gyy ) + 4 * gxy * gxy ) ;
                double lambda = 0.5 * ( gxx + gyy + d ) ;                 // the squared gradient along the main axis
                mag[i] = (float) ( Math.sqrt( lambda ) * toContrast ) ;
                // the main axis: (gxy, lambda - gxx), or along x when the tensor is diagonal
                float gx = gxy != 0 ? gxy : ( gxx >= gyy ? 1 : 0 ) ;
                float gy = gxy != 0 ? (float) ( lambda - gxx ) : ( gxx >= gyy ? 0 : 1 ) ;
                float ax = Math.abs( gx ), ay = Math.abs( gy ) ;
                dir[i] = ay <= ax * 0.4142f ? 0                 // across: compare left and right
                       : ay >= ax * 2.4142f ? 2                 // up and down
                       : gx * gy > 0 ? (byte) 1 : (byte) 3 ;    // the diagonals
            }
            if( ( y & 63 ) == 0 && cancelled.getAsBoolean() ) return null ;
        }
        for( int x = 0; x < w; x++ ) { mag[x] = 0 ; mag[( h - 1 ) * w + x] = 0 ; }
        for( int y = 0; y < h; y++ ) { mag[y * w] = 0 ; mag[y * w + w - 1] = 0 ; }

        // 4. Thin to one pixel: keep only the ridge of each edge (non-maximum suppression)
        float[] ridge = ch[0] ;   // reused: the blurred image isn't needed any more
        ch[1] = ch[2] = null ;
        float   most  = 0 ;
        for( int y = 0; y < h; y++ ) {
            for( int x = 0; x < w; x++ ) {
                int i = y * w + x ;
                float m = mag[i] ;
                if( m <= 0 || x == 0 || y == 0 || x == w - 1 || y == h - 1 ) { ridge[i] = 0 ; continue ; }
                float a, b ;
                switch( dir[i] ) {
                    case 0  -> { a = mag[i - 1] ;     b = mag[i + 1] ; }
                    case 2  -> { a = mag[i - w] ;     b = mag[i + w] ; }
                    case 1  -> { a = mag[i - w - 1] ; b = mag[i + w + 1] ; }
                    default -> { a = mag[i - w + 1] ; b = mag[i + w - 1] ; }
                }
                ridge[i] = m >= a && m > b ? m : 0 ;
                if( ridge[i] > most ) most = ridge[i] ;
            }
        }
        if( cancelled.getAsBoolean() ) return null ;
        if( most <= 0 ) return new Edges( w, h, new byte[n], s.lineWidth(), scale ) ;

        // 5. Thresholds: the stronger share of the candidates, but never below the smallest contrast
        int bins = 2048 ;
        int[] hist = new int[bins] ;
        int candidates = 0 ;
        for( int i = 0; i < n; i++ ) {
            if( ridge[i] > 0 ) {
                hist[Math.min( bins - 1, (int) ( ridge[i] / most * ( bins - 1 ) ) )]++ ;
                candidates++ ;
            }
        }
        int skip = (int) Math.round( candidates * ( 1 - s.keepShare() ) ), seen = 0, b = 0 ;
        while( b < bins - 1 && seen + hist[b] <= skip ) seen += hist[b++] ;
        float high = (float) Math.max( s.minContrast(), b / (double) ( bins - 1 ) * most ) ;
        float low  = high * 0.45f ;

        // 6. Hysteresis: lines are runs of edge pixels above the low threshold that
        //    reach the high one somewhere, and are big enough (their bounding box's diagonal)
        final byte NONE = 0, WEAK = 1, STRONG = 2, SEEN = 3, KEPT = 4 ;
        byte[] state = dir ;   // reused
        for( int i = 0; i < n; i++ ) state[i] = ridge[i] >= high ? STRONG : ridge[i] >= low ? WEAK : NONE ;
        int[] stack = new int[1024], line = new int[1024] ;
        int minLength = (int) Math.ceil( s.minLength() ) ;
        for( int start = 0; start < n; start++ ) {
            if( state[start] != WEAK && state[start] != STRONG ) continue ;
            boolean strong = false ;
            int sp = 0, len = 0 ;
            int x0 = Integer.MAX_VALUE, y0 = Integer.MAX_VALUE, x1 = -1, y1 = -1 ;
            stack[sp++] = start ;
            strong |= state[start] == STRONG ;
            state[start] = SEEN ;
            while( sp > 0 ) {
                int i = stack[--sp] ;
                if( len == line.length ) line = java.util.Arrays.copyOf( line, len * 2 ) ;
                line[len++] = i ;
                int x = i % w, y = i / w ;
                if( x < x0 ) x0 = x ;
                if( x > x1 ) x1 = x ;
                if( y < y0 ) y0 = y ;
                if( y > y1 ) y1 = y ;
                for( int dy = -1; dy <= 1; dy++ ) {
                    int yy = y + dy ;
                    if( yy < 0 || yy >= h ) continue ;
                    for( int dx = -1; dx <= 1; dx++ ) {
                        int xx = x + dx ;
                        if( xx < 0 || xx >= w || ( dx == 0 && dy == 0 ) ) continue ;
                        int j = yy * w + xx ;
                        byte st = state[j] ;
                        if( st != WEAK && st != STRONG ) continue ;
                        strong |= st == STRONG ;
                        state[j] = SEEN ;
                        if( sp == stack.length ) stack = java.util.Arrays.copyOf( stack, sp * 2 ) ;
                        stack[sp++] = j ;
                    }
                }
            }
            double extent = Math.hypot( x1 - x0 + 1, y1 - y0 + 1 ) ;
            if( strong && extent >= minLength ) for( int k = 0; k < len; k++ ) state[line[k]] = KEPT ;
            if( ( start & 0xFFFF ) == 0 && cancelled.getAsBoolean() ) return null ;
        }

        for( int i = 0; i < n; i++ ) state[i] = state[i] == KEPT ? (byte) 1 : (byte) 0 ;
        return cancelled.getAsBoolean() ? null : new Edges( w, h, state, s.lineWidth(), scale ) ;
    }

    /** Draws the lines, smoothed this much (0: each pixel as found); null if cancelled. */
    public static BufferedImage draw( Edges e, int smoothness, BooleanSupplier cancelled ) {
        int k = Math.max( MIN_SMOOTHNESS, Math.min( MAX_SMOOTHNESS, smoothness ) ) ;
        return k == 0 ? drawPixels( e, cancelled ) : drawSmooth( e, k, cancelled ) ;
    }

    /** Each line pixel as a round dab of the line width. */
    private static BufferedImage drawPixels( Edges e, BooleanSupplier cancelled ) {
        int w = e.width(), h = e.height(), n = w * h ;
        BufferedImage out = blank( w, h ) ;
        int[] px = ( (java.awt.image.DataBufferInt) out.getRaster().getDataBuffer() ).getData() ;
        int lw = e.lineWidth() ;
        double rad = lw / 2.0 ;
        int reach = (int) Math.ceil( rad ) ;
        java.util.List<int[]> dab = new java.util.ArrayList<>() ;
        for( int dy = -reach; dy <= reach; dy++ ) {
            for( int dx = -reach; dx <= reach; dx++ ) {
                if( lw == 1 ? dx == 0 && dy == 0 : dx * dx + dy * dy <= rad * rad ) dab.add( new int[]{ dx, dy } ) ;
            }
        }
        byte[] kept = e.kept() ;
        for( int i = 0; i < n; i++ ) {
            if( kept[i] == 0 ) continue ;
            int x = i % w, y = i / w ;
            for( int[] d : dab ) {
                int xx = x + d[0], yy = y + d[1] ;
                if( xx >= 0 && yy >= 0 && xx < w && yy < h ) px[yy * w + xx] = INK ;
            }
        }
        return cancelled.getAsBoolean() ? null : out ;
    }

    /** How far along a line points are averaged at smoothness k: σ in pixels of path. */
    static double smoothingSigma( int k, double scale ) {
        return Math.max( 0.5, 0.8 * k * scale ) ;
    }

    /** The lines traced into paths, smoothed, and drawn anti-aliased. */
    private static BufferedImage drawSmooth( Edges e, int k, BooleanSupplier cancelled ) {
        java.util.List<int[]> paths = trace( e, cancelled ) ;
        if( paths == null ) return null ;
        int w = e.width() ;
        double sigma = smoothingSigma( k, e.scale() ) ;
        BufferedImage out = blank( w, e.height() ) ;
        java.awt.Graphics2D g = out.createGraphics() ;
        try {
            g.setRenderingHint( java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON ) ;
            g.setRenderingHint( java.awt.RenderingHints.KEY_STROKE_CONTROL, java.awt.RenderingHints.VALUE_STROKE_PURE ) ;
            g.setColor( new java.awt.Color( INK ) ) ;
            float lw = Math.max( 1.2f, e.lineWidth() ) ;   // a hair wider: anti-aliasing makes thin lines fainter
            g.setStroke( new java.awt.BasicStroke( lw, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND ) ) ;
            int count = 0 ;
            for( int[] path : paths ) {
                double[][] pts = smooth( path, w, sigma ) ;
                double[] xs = pts[0], ys = pts[1] ;
                if( xs.length == 1 ) {
                    g.fill( new java.awt.geom.Ellipse2D.Double( xs[0] + 0.5 - lw / 2, ys[0] + 0.5 - lw / 2, lw, lw ) ) ;
                    continue ;
                }
                java.awt.geom.Path2D.Double p = new java.awt.geom.Path2D.Double() ;
                p.moveTo( xs[0] + 0.5, ys[0] + 0.5 ) ;   // pixel centres
                for( int i = 1; i < xs.length; i++ ) p.lineTo( xs[i] + 0.5, ys[i] + 0.5 ) ;
                g.draw( p ) ;
                if( ( ++count & 1023 ) == 0 && cancelled.getAsBoolean() ) return null ;
            }
        }
        finally {
            g.dispose() ;
        }
        return cancelled.getAsBoolean() ? null : out ;
    }

    /**
     * The line pixels as paths (pixel indices in order): first from each line
     * end, then round what is left (closed loops). A path that starts or
     * stops beside a pixel of an earlier path takes that pixel in, so
     * branches stay joined where they meet. A closed loop is marked by
     * repeating its first pixel at the end.
     */
    static java.util.List<int[]> trace( Edges e, BooleanSupplier cancelled ) {
        int w = e.width(), h = e.height(), n = w * h ;
        byte[] kept = e.kept() ;
        boolean[] done = new boolean[n] ;
        java.util.List<int[]> paths = new java.util.ArrayList<>() ;
        int[] buf = new int[256] ;
        for( int pass = 0; pass < 2; pass++ ) {
            for( int start = 0; start < n; start++ ) {
                if( kept[start] == 0 || done[start] ) continue ;
                if( pass == 0 && neighbours( kept, w, h, start ) > 1 ) continue ;   // ends first
                int len = 0 ;
                int join = doneNeighbour( kept, done, w, h, start, buf, 0 ) ;
                if( join >= 0 ) buf[len++] = join ;
                int cur = start, pdx = 0, pdy = 0 ;
                while( true ) {
                    done[cur] = true ;
                    if( len == buf.length ) buf = java.util.Arrays.copyOf( buf, len * 2 ) ;
                    buf[len++] = cur ;
                    int next = nextPixel( kept, done, w, h, cur, pdx, pdy ) ;
                    if( next < 0 ) break ;
                    pdx = next % w - cur % w ;
                    pdy = next / w - cur / w ;
                    cur = next ;
                }
                int end = doneNeighbour( kept, done, w, h, cur, buf, len ) ;
                if( end >= 0 ) {
                    if( len == buf.length ) buf = java.util.Arrays.copyOf( buf, len * 2 ) ;
                    buf[len++] = end ;
                }
                paths.add( java.util.Arrays.copyOf( buf, len ) ) ;
                if( ( paths.size() & 1023 ) == 0 && cancelled.getAsBoolean() ) return null ;
            }
        }
        return paths ;
    }

    /** How many of a pixel's 8 neighbours are line pixels. */
    private static int neighbours( byte[] kept, int w, int h, int i ) {
        int x = i % w, y = i / w, c = 0 ;
        for( int dy = -1; dy <= 1; dy++ ) for( int dx = -1; dx <= 1; dx++ ) {
            int xx = x + dx, yy = y + dy ;
            if( ( dx != 0 || dy != 0 ) && xx >= 0 && yy >= 0 && xx < w && yy < h && kept[yy * w + xx] != 0 ) c++ ;
        }
        return c ;
    }

    /**
     * The next pixel along a line: an untraced neighbour, preferring the one
     * that turns least from the way the path was going (side neighbours
     * before corners at the start). -1 at the end of the line.
     */
    private static int nextPixel( byte[] kept, boolean[] done, int w, int h, int i, int pdx, int pdy ) {
        int x = i % w, y = i / w, best = -1 ;
        double bestScore = Double.MAX_VALUE ;
        for( int dy = -1; dy <= 1; dy++ ) for( int dx = -1; dx <= 1; dx++ ) {
            int xx = x + dx, yy = y + dy ;
            if( ( dx == 0 && dy == 0 ) || xx < 0 || yy < 0 || xx >= w || yy >= h ) continue ;
            int j = yy * w + xx ;
            if( kept[j] == 0 || done[j] ) continue ;
            double score = ( pdx == 0 && pdy == 0 ) ? Math.abs( dx ) + Math.abs( dy )            // side before corner
                                                    : -( dx * pdx + dy * pdy ) / Math.hypot( dx, dy ) ;   // least turn
            if( score < bestScore ) { bestScore = score ; best = j ; }
        }
        return best ;
    }

    /**
     * A traced neighbour of pixel i that isn't one of the path's own last few
     * pixels (buf[0..len)), to join to; -1 if none.
     */
    private static int doneNeighbour( byte[] kept, boolean[] done, int w, int h, int i, int[] buf, int len ) {
        int x = i % w, y = i / w ;
        for( int dy = -1; dy <= 1; dy++ ) for( int dx = -1; dx <= 1; dx++ ) {
            int xx = x + dx, yy = y + dy ;
            if( ( dx == 0 && dy == 0 ) || xx < 0 || yy < 0 || xx >= w || yy >= h ) continue ;
            int j = yy * w + xx ;
            if( kept[j] == 0 || !done[j] ) continue ;
            boolean own = false ;
            for( int k = Math.max( 0, len - 4 ); k < len && !own; k++ ) own = buf[k] == j ;
            if( !own ) return j ;
        }
        return -1 ;
    }

    /**
     * A path's points averaged with their neighbours along it (Gaussian
     * weights, σ in points). An open path's ends stay put: near them the
     * window shrinks to stay balanced. A closed loop (first point repeated at
     * the end) wraps round.
     */
    static double[][] smooth( int[] path, int w, double sigma ) {
        int len = path.length ;
        boolean closed = len > 3 && path[0] == path[len - 1] ;
        int m = closed ? len - 1 : len ;
        double[] x = new double[m], y = new double[m] ;
        for( int i = 0; i < m; i++ ) { x[i] = path[i] % w ; y[i] = path[i] / w ; }
        int r = (int) Math.ceil( 2.5 * sigma ) ;
        double[] wt = new double[r + 1] ;
        for( int d = 0; d <= r; d++ ) wt[d] = Math.exp( -d * d / ( 2 * sigma * sigma ) ) ;
        double[] sx = new double[closed ? m + 1 : m], sy = new double[sx.length] ;
        boolean wrap = closed && m > 2 * r + 1 ;
        for( int i = 0; i < m; i++ ) {
            int reach = wrap ? r : Math.min( r, Math.min( i, m - 1 - i ) ) ;
            double ax = 0, ay = 0, ws = 0 ;
            for( int d = -reach; d <= reach; d++ ) {
                int j = wrap ? Math.floorMod( i + d, m ) : i + d ;
                double c = wt[Math.abs( d )] ;
                ax += c * x[j] ;
                ay += c * y[j] ;
                ws += c ;
            }
            sx[i] = ax / ws ;
            sy[i] = ay / ws ;
        }
        if( closed ) { sx[m] = sx[0] ; sy[m] = sy[0] ; }
        return new double[][]{ sx, sy } ;
    }

    /**
     * The sketch over a background: the sketch's lines as they are, and
     * where it is blank, the background washed towards white by {@code fade}
     * (0: the background as it is; 1: white). Both images are the same size.
     */
    public static BufferedImage overBackground( BufferedImage sketch, BufferedImage background, double fade ) {
        int w = sketch.getWidth(), h = sketch.getHeight() ;
        if( background.getWidth() != w || background.getHeight() != h ) return sketch ;
        BufferedImage out = new BufferedImage( w, h, BufferedImage.TYPE_INT_RGB ) ;
        int[] dst = ( (java.awt.image.DataBufferInt) out.getRaster().getDataBuffer() ).getData() ;
        int[] lines = new int[w], back = new int[w] ;
        int keep = (int) Math.round( 256 * ( 1 - Math.max( 0, Math.min( 1, fade ) ) ) ) ;   // share of the background, /256
        for( int y = 0; y < h; y++ ) {
            sketch.getRGB( 0, y, w, 1, lines, 0, w ) ;
            background.getRGB( 0, y, w, 1, back, 0, w ) ;
            int o = y * w ;
            for( int x = 0; x < w; x++ ) {
                int l = lines[x] & 0xFFFFFF ;
                if( l != PAPER ) { dst[o + x] = l ; continue ; }
                int p = back[x] ;
                int r = 255 - ( ( 255 - ( ( p >> 16 ) & 0xFF ) ) * keep >> 8 ) ;
                int g = 255 - ( ( 255 - ( ( p >> 8 ) & 0xFF ) ) * keep >> 8 ) ;
                int b = 255 - ( ( 255 - ( p & 0xFF ) ) * keep >> 8 ) ;
                dst[o + x] = ( r << 16 ) | ( g << 8 ) | b ;
            }
        }
        return out ;
    }

    private static BufferedImage blank( int w, int h ) {
        BufferedImage out = new BufferedImage( w, h, BufferedImage.TYPE_INT_RGB ) ;
        java.util.Arrays.fill( ( (java.awt.image.DataBufferInt) out.getRaster().getDataBuffer() ).getData(), PAPER ) ;
        return out ;
    }

    /** Radii of three box blurs that together approximate a Gaussian of this sigma. */
    static int[] boxRadii( double sigma ) {
        int n = 3 ;
        double ideal = Math.sqrt( 12 * sigma * sigma / n + 1 ) ;
        int wl = (int) Math.floor( ideal ) ;
        if( wl % 2 == 0 ) wl-- ;
        int wu = wl + 2 ;
        double mIdeal = ( 12 * sigma * sigma - n * wl * wl - 4 * n * wl - 3 * n ) / ( -4.0 * wl - 4 ) ;
        long m = Math.round( mIdeal ) ;
        int[] r = new int[n] ;
        for( int i = 0; i < n; i++ ) r[i] = ( ( i < m ? wl : wu ) - 1 ) / 2 ;
        return r ;
    }

    /** A box blur along rows, edges extended. */
    private static void boxH( float[] src, float[] dst, int w, int h, int r ) {
        if( r <= 0 ) { System.arraycopy( src, 0, dst, 0, src.length ) ; return ; }
        float inv = 1f / ( 2 * r + 1 ) ;
        for( int y = 0; y < h; y++ ) {
            int o = y * w ;
            float first = src[o] ;
            float sum = ( r + 1 ) * first ;   // the window for x = -1: r + 1 copies of the first pixel, then pixels 0 … r-1
            for( int k = 0; k < r; k++ ) sum += src[o + Math.min( k, w - 1 )] ;
            for( int x = 0; x < w; x++ ) {
                sum += src[o + Math.min( x + r, w - 1 )] ;
                sum -= x - r - 1 >= 0 ? src[o + x - r - 1] : first ;
                dst[o + x] = sum * inv ;
            }
        }
    }

    /** A box blur along columns, edges extended. */
    private static void boxV( float[] src, float[] dst, int w, int h, int r ) {
        if( r <= 0 ) { System.arraycopy( src, 0, dst, 0, src.length ) ; return ; }
        float inv = 1f / ( 2 * r + 1 ) ;
        for( int x = 0; x < w; x++ ) {
            float first = src[x] ;
            float sum = ( r + 1 ) * first ;
            for( int k = 0; k < r; k++ ) sum += src[Math.min( k, h - 1 ) * w + x] ;
            for( int y = 0; y < h; y++ ) {
                sum += src[Math.min( y + r, h - 1 ) * w + x] ;
                sum -= y - r - 1 >= 0 ? src[( y - r - 1 ) * w + x] : first ;
                dst[y * w + x] = sum * inv ;
            }
        }
    }
}
