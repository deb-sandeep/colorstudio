package com.sandy.colorstudio.ui.image;

import com.sandy.colorstudio.image.analysis.VanishingPoints ;

import java.awt.AlphaComposite ;
import java.awt.BasicStroke ;
import java.awt.Color ;
import java.awt.Font ;
import java.awt.Graphics2D ;
import java.awt.RenderingHints ;
import java.awt.Stroke ;
import java.awt.geom.Ellipse2D ;
import java.awt.geom.Line2D ;
import java.awt.geom.Path2D ;
import java.util.List ;
import java.util.Set ;

/**
 * Draws the perspective guides over the image: for each vanishing point, a
 * fan of guide lines running from it across the image (parallel lines for a
 * point at infinity), the lines found that run to it with dashed traces
 * carrying them on to it, and a marker at the point (or, when it lies off
 * the image, an arrow at the image's edge pointing to it); then the
 * estimated horizon. Each point has its own colour; a point the user has
 * locked has a square marker (or an outlined arrow) and says so. Every line has a faint
 * dark halo so it shows on light and dark areas alike. Not part of the
 * image: Save leaves it out, and Export only draws it in with "Include
 * guides" (see {@link ExportGuides}).
 */
public final class PerspectiveGuides {

    /** The points' colours, in the order they were found. */
    public static final List<Color> COLOURS = List.of(
            new Color( 0xFF5252 ), new Color( 0x38D67A ), new Color( 0x4C9DFF ), new Color( 0xF0A030 ) ) ;
    private static final Color HORIZON = new Color( 0xFFF176 ) ;
    private static final Color HALO    = new Color( 0, 0, 0, 110 ) ;

    /**
     * What to draw.
     *
     * @param result  what was found, in the image's own pixels
     * @param hidden  the points (by index) not to draw
     */
    public record View( VanishingPoints.Result result, PerspectiveOptions options, Set<Integer> hidden ) {
        public View {
            hidden = hidden == null ? Set.of() : Set.copyOf( hidden ) ;
        }
    }

    private PerspectiveGuides() {}

    public static Color colour( int index ) {
        return COLOURS.get( index % COLOURS.size() ) ;
    }

    /**
     * Draws the view over a w × h image drawn at this zoom, its top-left
     * corner at (0, 0). Lines stay inside the image.
     */
    public static void paint( Graphics2D g0, View v, double zoom, int w, int h ) {
        if( v == null || v.result() == null || w <= 0 || h <= 0 ) return ;
        Graphics2D g = (Graphics2D) g0.create() ;
        try {
            g.setRenderingHint( RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON ) ;
            g.setRenderingHint( RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE ) ;
            g.setComposite( AlphaComposite.getInstance( AlphaComposite.SRC_OVER, v.options().opacity() / 100f ) ) ;
            g.clipRect( 0, 0, w, h ) ;
            List<VanishingPoints.Point> pts = v.result().points() ;
            for( int i = 0; i < pts.size(); i++ ) {
                if( v.hidden().contains( i ) ) continue ;
                paintPoint( g, pts.get( i ), colour( i ), v.options(), zoom, w, h ) ;
            }
            if( v.options().showHorizon() && v.result().horizon() != null ) paintHorizon( g, v.result().horizon(), zoom, w, h ) ;
            for( int i = 0; i < pts.size(); i++ ) {   // markers last, over every line
                if( !v.hidden().contains( i ) ) paintMarker( g, pts.get( i ), i, zoom, w, h ) ;
            }
        }
        finally {
            g.dispose() ;
        }
    }

    // ---------------- One point ----------------

    private static void paintPoint( Graphics2D g, VanishingPoints.Point p, Color c, PerspectiveOptions o,
                                    double zoom, int w, int h ) {
        if( o.showLines() ) {
            Stroke dash = new BasicStroke( 1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 10f, new float[]{ 4f, 4f }, 0f ) ;
            Color faint = new Color( c.getRed(), c.getGreen(), c.getBlue(), 150 ) ;
            // The traces, under the lines themselves: from each line's end nearer the point, on to it
            // (a point at infinity has none: its lines' own direction is the trace, and the guides show it)
            if( !p.atInfinity() ) {
                double px = p.x() * zoom, py = p.y() * zoom ;
                for( VanishingPoints.Segment s : p.segments() ) {
                    double x1 = s.x1() * zoom, y1 = s.y1() * zoom, x2 = s.x2() * zoom, y2 = s.y2() * zoom ;
                    boolean firstNearer = Math.hypot( x1 - px, y1 - py ) < Math.hypot( x2 - px, y2 - py ) ;
                    double sx = firstNearer ? x1 : x2, sy = firstNearer ? y1 : y2 ;
                    line( g, sx, sy, px - sx, py - sy, 0, 1, w, h, faint, dash, false ) ;
                }
            }
            Stroke solid = new BasicStroke( 2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND ) ;
            for( VanishingPoints.Segment s : p.segments() ) {
                double x1 = s.x1() * zoom, y1 = s.y1() * zoom ;
                line( g, x1, y1, s.x2() * zoom - x1, s.y2() * zoom - y1, 0, 1, w, h, c, solid, true ) ;
            }
        }
        int n = o.rays() ;
        if( n == 0 ) return ;
        Stroke thin = new BasicStroke( 1f ) ;
        if( p.atInfinity() ) {   // parallel lines, evenly spaced across the image
            double dx = p.x(), dy = p.y(), nx = -dy, ny = dx ;
            double lo = Double.MAX_VALUE, hi = -Double.MAX_VALUE ;
            for( double[] k : corners( w, h ) ) {
                double off = nx * k[0] + ny * k[1] ;
                lo = Math.min( lo, off ) ;
                hi = Math.max( hi, off ) ;
            }
            for( int k = 0; k < n; k++ ) {
                double off = lo + ( k + 0.5 ) / n * ( hi - lo ) ;
                line( g, nx * off, ny * off, dx, dy, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY, w, h, c, thin, true ) ;
            }
            return ;
        }
        double px = p.x() * zoom, py = p.y() * zoom ;
        double from, span ;
        if( px >= 0 && py >= 0 && px <= w && py <= h ) {   // in the image: all the way round
            from = 0 ;
            span = 2 * Math.PI ;
        }
        else {   // outside: just the angles that cross the image
            double base = Math.atan2( h / 2.0 - py, w / 2.0 - px ), lo = Double.MAX_VALUE, hi = -Double.MAX_VALUE ;
            for( double[] k : corners( w, h ) ) {
                double rel = Math.IEEEremainder( Math.atan2( k[1] - py, k[0] - px ) - base, 2 * Math.PI ) ;
                lo = Math.min( lo, rel ) ;
                hi = Math.max( hi, rel ) ;
            }
            from = base + lo ;
            span = hi - lo ;
        }
        for( int k = 0; k < n; k++ ) {
            double a = from + ( k + 0.5 ) / n * span ;
            line( g, px, py, Math.cos( a ), Math.sin( a ), 0, Double.POSITIVE_INFINITY, w, h, c, thin, true ) ;
        }
    }

    private static double[][] corners( int w, int h ) {
        return new double[][]{ { 0, 0 }, { w, 0 }, { 0, h }, { w, h } } ;
    }

    private static void paintHorizon( Graphics2D g, double[] hz, double zoom, int w, int h ) {
        double a = hz[0], b = hz[1], c = hz[2] * zoom ;   // a·x + b·y + c = 0 in canvas pixels
        double[] seg = clip( -a * c, -b * c, -b, a, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY, w, h ) ;
        if( seg == null ) return ;
        Stroke dash = new BasicStroke( 1.6f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 10f, new float[]{ 10f, 6f }, 0f ) ;
        draw( g, seg, HORIZON, dash, true ) ;
        boolean firstLeft = seg[0] <= seg[2] ;   // label it at its left end
        double lx = firstLeft ? seg[0] : seg[2], ly = firstLeft ? seg[1] : seg[3] ;
        g.setFont( g.getFont().deriveFont( Font.BOLD, 11f ) ) ;
        label( g, "Horizon", Math.min( lx + 6, w - 50 ), Math.max( 12, ly - 5 ), HORIZON ) ;
    }

    // ---------------- Markers ----------------

    private static void paintMarker( Graphics2D g, VanishingPoints.Point p, int index, double zoom, int w, int h ) {
        Color c = colour( index ) ;
        g.setFont( g.getFont().deriveFont( Font.BOLD, 11f ) ) ;
        String name = ( index + 1 ) + ( p.atInfinity() ? " ∞" : "" ) + ( p.locked() ? " · locked" : "" ) ;
        double[] m = marker( p, zoom, w, h ) ;
        if( m == null ) return ;
        if( m[2] == 0 && m[3] == 0 ) {   // in the image: a ring, or a square when locked
            double px = m[0], py = m[1], r = 7 ;
            java.awt.Shape ring = p.locked() ? new java.awt.geom.Rectangle2D.Double( px - r, py - r, 2 * r, 2 * r )
                                             : new Ellipse2D.Double( px - r, py - r, 2 * r, 2 * r ) ;
            g.setStroke( new BasicStroke( 4f ) ) ;
            g.setColor( HALO ) ;
            g.draw( ring ) ;
            g.setStroke( new BasicStroke( 2f ) ) ;
            g.setColor( c ) ;
            g.draw( ring ) ;
            g.fill( new Ellipse2D.Double( px - 2, py - 2, 4, 4 ) ) ;
            label( g, name, Math.min( px + r + 3, w - g.getFontMetrics().stringWidth( name ) - 2 ), Math.max( 12, py - r ), c ) ;
            return ;
        }
        tip( g, m[0], m[1], m[2], m[3], name, c, w, h, p.locked() ) ;
    }

    /**
     * Where a point's marker is drawn, in canvas pixels: {x, y, 0, 0} for a
     * ring at the point (in the image), or {x, y, ux, uy} for an arrow with
     * its tip at (x, y) pointing in unit direction (ux, uy): for a point off
     * the image, at the nearest place on its edge (so at the point's height
     * if it lies off to a side); for a point at infinity, where a line from
     * the centre in its direction (up for the verticals, else to the right)
     * leaves the image. Null if there is nowhere to draw it.
     */
    static double[] marker( VanishingPoints.Point p, double zoom, int w, int h ) {
        double inset = 14 ;
        if( !p.atInfinity() ) {
            double px = p.x() * zoom, py = p.y() * zoom ;
            if( px >= 0 && py >= 0 && px <= w && py <= h ) return new double[]{ px, py, 0, 0 } ;
            double tx = Math.max( inset, Math.min( w - inset, px ) ), ty = Math.max( inset, Math.min( h - inset, py ) ) ;
            double len = Math.hypot( px - tx, py - ty ) ;
            if( len == 0 ) return new double[]{ px, py, 0, 0 } ;
            return new double[]{ tx, ty, ( px - tx ) / len, ( py - ty ) / len } ;
        }
        double dx = p.x(), dy = p.y() ;
        boolean vertical = Math.abs( dy ) > Math.abs( dx ) ;
        if( vertical ? dy > 0 : dx < 0 ) { dx = -dx ; dy = -dy ; }
        double len = Math.hypot( dx, dy ) ;
        if( len == 0 ) return null ;
        double ux = dx / len, uy = dy / len ;
        double[] seg = clip( w / 2.0, h / 2.0, ux, uy, 0, Double.POSITIVE_INFINITY,
                             (int) Math.max( 1, w - 2 * inset ), (int) Math.max( 1, h - 2 * inset ), -inset ) ;
        return seg == null ? null : new double[]{ seg[2], seg[3], ux, uy } ;
    }

    /** How near (in canvas pixels) the pointer must be to a marker to grab it. */
    static final double GRAB_RADIUS = 11 ;

    /**
     * The point whose marker is under (x, y) in canvas pixels (the one drawn
     * on top if several), skipping hidden points; -1 for none.
     */
    public static int markerAt( View v, double zoom, int w, int h, double x, double y ) {
        if( v == null || v.result() == null ) return -1 ;
        List<VanishingPoints.Point> pts = v.result().points() ;
        for( int i = pts.size() - 1; i >= 0; i-- ) {
            if( v.hidden().contains( i ) ) continue ;
            double[] m = marker( pts.get( i ), zoom, w, h ) ;
            if( m == null ) continue ;
            double mx = m[0] - m[2] * 6, my = m[1] - m[3] * 6 ;   // an arrow's middle, behind its tip
            if( Math.hypot( x - mx, y - my ) <= GRAB_RADIUS ) return i ;
        }
        return -1 ;
    }

    /**
     * Where a point goes when its marker is dragged from (sx, sy) to (nx, ny),
     * in canvas pixels; as {x, y, w}, homogeneous in image pixels. A point
     * (in the image or off it) moves with the pointer. A point at infinity
     * turns to the direction from the image's centre to the pointer, which
     * is where its arrow sits.
     */
    public static double[] dragTo( VanishingPoints.Point p, double sx, double sy, double nx, double ny, double zoom, int w, int h ) {
        if( !p.atInfinity() ) return new double[]{ p.x() + ( nx - sx ) / zoom, p.y() + ( ny - sy ) / zoom, 1 } ;
        double dx = nx - w / 2.0, dy = ny - h / 2.0, len = Math.hypot( dx, dy ) ;
        if( len < 1 ) return new double[]{ p.x(), p.y(), 0 } ;
        return new double[]{ dx / len, dy / len, 0 } ;
    }

    /** An arrow with its tip at (tx, ty), pointing in direction (dx, dy), labelled; outlined in white when locked. */
    private static void tip( Graphics2D g, double tx, double ty, double dx, double dy, String name, Color c, int w, int h,
                             boolean locked ) {
        double len = Math.hypot( dx, dy ) ;
        if( len == 0 ) return ;
        double ux = dx / len, uy = dy / len ;
        double bx = tx - ux * 12, by = ty - uy * 12, nx = -uy * 6, ny = ux * 6 ;
        Path2D tri = new Path2D.Double() ;
        tri.moveTo( tx, ty ) ;
        tri.lineTo( bx + nx, by + ny ) ;
        tri.lineTo( bx - nx, by - ny ) ;
        tri.closePath() ;
        g.setStroke( new BasicStroke( 3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND ) ) ;
        g.setColor( HALO ) ;
        g.draw( tri ) ;
        g.setColor( c ) ;
        g.fill( tri ) ;
        if( locked ) {
            g.setStroke( new BasicStroke( 1.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND ) ) ;
            g.setColor( Color.WHITE ) ;
            g.draw( tri ) ;
        }
        int tw = g.getFontMetrics().stringWidth( name ) ;
        double lx = bx - ux * 6 - tw / 2.0, ly = by - uy * 6 + 4 ;
        lx = Math.max( 2, Math.min( w - tw - 2, lx - ux * 10 ) ) ;
        ly = Math.max( 12, Math.min( h - 4, ly - uy * 10 ) ) ;
        label( g, name, lx, ly, c ) ;
    }

    private static void label( Graphics2D g, String text, double x, double y, Color c ) {
        g.setColor( HALO ) ;
        for( int dx = -1; dx <= 1; dx++ ) for( int dy = -1; dy <= 1; dy++ ) {
            if( dx != 0 || dy != 0 ) g.drawString( text, (float) x + dx, (float) y + dy ) ;
        }
        g.setColor( c ) ;
        g.drawString( text, (float) x, (float) y ) ;
    }

    // ---------------- Lines ----------------

    /** The part of the line (x, y) + t·(dx, dy), t0 ≤ t ≤ t1, inside the w × h image, with a halo. */
    private static void line( Graphics2D g, double x, double y, double dx, double dy, double t0, double t1,
                              int w, int h, Color c, Stroke s, boolean halo ) {
        double[] seg = clip( x, y, dx, dy, t0, t1, w, h ) ;
        if( seg != null ) draw( g, seg, c, s, halo ) ;
    }

    private static void draw( Graphics2D g, double[] seg, Color c, Stroke s, boolean halo ) {
        Line2D l = new Line2D.Double( seg[0], seg[1], seg[2], seg[3] ) ;
        if( halo && s instanceof BasicStroke b ) {
            g.setStroke( new BasicStroke( b.getLineWidth() + 2f, b.getEndCap(), b.getLineJoin(), b.getMiterLimit(),
                                          b.getDashArray(), b.getDashPhase() ) ) ;
            g.setColor( HALO ) ;
            g.draw( l ) ;
        }
        g.setStroke( s ) ;
        g.setColor( c ) ;
        g.draw( l ) ;
    }

    static double[] clip( double x, double y, double dx, double dy, double t0, double t1, int w, int h ) {
        return clip( x, y, dx, dy, t0, t1, w, h, 0 ) ;
    }

    /**
     * Liang–Barsky: the part of (x, y) + t·(dx, dy), t0 ≤ t ≤ t1, inside the
     * w × h rectangle whose top-left corner is at (-o, -o); as {x0, y0, x1, y1},
     * or null if it misses.
     */
    static double[] clip( double x, double y, double dx, double dy, double t0, double t1, int w, int h, double o ) {
        double minX = -o, minY = -o, maxX = -o + w, maxY = -o + h ;
        double[] p = { -dx, dx, -dy, dy } ;
        double[] q = { x - minX, maxX - x, y - minY, maxY - y } ;
        for( int i = 0; i < 4; i++ ) {
            if( p[i] == 0 ) {
                if( q[i] < 0 ) return null ;
                continue ;
            }
            double t = q[i] / p[i] ;
            if( p[i] < 0 ) { if( t > t1 ) return null ; if( t > t0 ) t0 = t ; }
            else           { if( t < t0 ) return null ; if( t < t1 ) t1 = t ; }
        }
        if( Double.isInfinite( t0 ) || Double.isInfinite( t1 ) || t0 > t1 ) return null ;
        return new double[]{ x + t0 * dx, y + t0 * dy, x + t1 * dx, y + t1 * dy } ;
    }
}
