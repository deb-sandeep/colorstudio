package com.sandy.colorstudio.colorwheel;

import com.sandy.colorstudio.colorwheel.palette.PaletteColor ;

import java.awt.image.BufferedImage ;
import java.util.List ;
import java.util.function.BooleanSupplier ;

/**
 * A continuous colour field across the wheel. Three kinds:
 * <ul>
 *   <li>{@link Mode#SLICE} - every colour at one given lightness, coloured
 *       the way a paint at that (r, theta) and lightness is
 *       ({@link WheelColorModel#paletteAppearance}): one page through the
 *       colour solid, exactly the colours a click at that lightness picks.</li>
 *   <li>{@link Mode#HUE_ANCHORS} - the ideal wheel: hue from theta, chroma
 *       proportional to r, every pixel at the fixed lightness
 *       {@link WheelColorModel#FIXED_L}. Shows hue and saturation only.</li>
 *   <li>{@link Mode#TRUE_COLOUR} - what colours really look like there. Each
 *       pixel is coloured the way a paint at that (r, theta) is, with
 *       {@link WheelColorModel#paletteAppearance}, at a lightness blended
 *       from the given colours over a triangulation of them
 *       ({@link LightnessField}). On each colour's own spot the field is
 *       that colour, so a swatch drawn in its true colour all but
 *       disappears into it.</li>
 * </ul>
 *
 * Pure computation; safe to call off the event thread.
 */
public final class WheelFill {

    public enum Mode { HUE_ANCHORS, TRUE_COLOUR, SLICE }

    /** A colour the true-colour field is built from: where it sits and how light it is. */
    public record Stop( double r, double theta, double lightness ) {
        public static Stop of( PaletteColor p ) {
            return new Stop( p.getR(), p.getTheta(), p.getLightness() ) ;
        }
    }

    /** Rim colour lookup resolution: entries per degree. */
    private static final int STEPS_PER_DEG = 4 ;

    private WheelFill() {}

    /**
     * Renders the fill for a drawing area of the given size. Pixels outside
     * the wheel, and every pixel of a true-colour fill with no stops, are
     * transparent.
     *
     * @param stops     the colours a {@link Mode#TRUE_COLOUR} fill is built from; ignored otherwise
     * @param cancelled checked once per row; when it turns true rendering stops
     * @return the image, or null if cancelled
     */
    public static BufferedImage render( WheelGeometry geo, int width, int height,
                                        Mode mode, List<Stop> stops,
                                        BooleanSupplier cancelled ) {
        return render( geo, width, height, mode, stops, WheelColorModel.FIXED_L, cancelled ) ;
    }

    /** As above; {@code sliceLightness} is the lightness a {@link Mode#SLICE} fill shows. */
    public static BufferedImage render( WheelGeometry geo, int width, int height,
                                        Mode mode, List<Stop> stops, double sliceLightness,
                                        BooleanSupplier cancelled ) {

        boolean    slice      = mode == Mode.SLICE ;
        boolean    trueColour = mode == Mode.TRUE_COLOUR ;
        double[][] rim        = mode == Mode.HUE_ANCHORS ? anchorRim() : null ;
        LightnessField field  = trueColour ? lightnessField( stops ) : null ;

        BufferedImage img = new BufferedImage( Math.max( 1, width ), Math.max( 1, height ),
                                               BufferedImage.TYPE_INT_ARGB ) ;
        if( trueColour && field.isEmpty() ) return img ;

        double cx = geo.getCenterX(), cy = geo.getCenterY(), R = geo.getWheelRadiusPx() ;
        int y0 = (int)Math.max( 0, Math.floor( cy - R ) ), y1 = (int)Math.min( height - 1, Math.ceil( cy + R ) ) ;
        int x0 = (int)Math.max( 0, Math.floor( cx - R ) ), x1 = (int)Math.min( width  - 1, Math.ceil( cx + R ) ) ;

        for( int y = y0; y <= y1; y++ ) {
            if( cancelled.getAsBoolean() ) return null ;
            for( int x = x0; x <= x1; x++ ) {
                double px = x + 0.5, py = y + 0.5 ;
                double r  = Math.hypot( px - cx, py - cy ) / R ;
                if( r > 1 ) continue ;
                double theta = geo.toWheel( px, py ).getAngle() ;
                RgbColor c ;
                if( slice ) {
                    double h = WheelColorModel.rybThetaToOklchHue( theta ) ;
                    c = WheelColorModel.oklchToRgb( sliceLightness, r * MaxChroma.at( sliceLightness, h ), h ) ;
                }
                else if( trueColour ) {
                    double L = field.at( r, theta ) ;
                    double h = WheelColorModel.rybThetaToOklchHue( theta ) ;
                    c = WheelColorModel.oklchToRgb( L, r * MaxChroma.at( L, h ), h ) ;
                }
                else {
                    int    i = (int)Math.round( ( theta + 180 ) * STEPS_PER_DEG ) % rim.length ;
                    double a = rim[i][0] * r ;
                    double b = rim[i][1] * r ;
                    c = WheelColorModel.oklchToRgb( WheelColorModel.FIXED_L, Math.hypot( a, b ),
                                                    Math.toDegrees( Math.atan2( b, a ) ) ) ;
                }
                img.setRGB( x, y, 0xFF000000 | c.getRed() << 16 | c.getGreen() << 8 | c.getBlue() ) ;
            }
        }
        return img ;
    }

    private static LightnessField lightnessField( List<Stop> stops ) {
        List<double[]> list = new java.util.ArrayList<>( stops.size() ) ;
        for( Stop s : stops ) list.add( new double[]{ s.r(), s.theta(), s.lightness() } ) ;
        return new LightnessField( list ) ;
    }

    // ---------------- Hue-anchor rim ----------------
    // An OKLab (a, b) per theta step, starting at theta = -180.

    private static double[][] anchorRim() {
        double[][] rim = new double[ 360 * STEPS_PER_DEG ][] ;
        for( int i = 0; i < rim.length; i++ ) {
            rim[i] = ab( WheelColorModel.C_MAX, thetaOf( i ) ) ;
        }
        return rim ;
    }

    private static double[] ab( double chroma, double theta ) {
        double h = Math.toRadians( WheelColorModel.rybThetaToOklchHue( theta ) ) ;
        return new double[]{ chroma * Math.cos( h ), chroma * Math.sin( h ) } ;
    }

    private static double thetaOf( int step ) {
        return -180 + (double)step / STEPS_PER_DEG ;
    }

    /**
     * {@link WheelColorModel#maxChroma} from a table, interpolated, because
     * the exact one bisects and a fill asks it once per pixel. Built on first
     * use (about 70k bisections).
     */
    private static final class MaxChroma {
        private static final int L_STEPS = 200, H_STEPS = 360 ;
        private static final double[][] TABLE = new double[ L_STEPS + 1 ][ H_STEPS + 1 ] ;
        static {
            for( int i = 0; i <= L_STEPS; i++ ) {
                for( int j = 0; j <= H_STEPS; j++ ) {
                    TABLE[i][j] = WheelColorModel.maxChroma( (double) i / L_STEPS, j ) ;
                }
            }
        }

        static double at( double L, double hDeg ) {
            double li = Math.max( 0, Math.min( 1, L ) ) * L_STEPS ;
            double hj = ( ( hDeg % 360 ) + 360 ) % 360 ;
            int i = Math.min( L_STEPS - 1, (int) li ), j = Math.min( H_STEPS - 1, (int) hj ) ;
            double u = li - i, v = hj - j ;
            return ( 1 - u ) * ( ( 1 - v ) * TABLE[i][j]     + v * TABLE[i][j + 1] )
                 +       u   * ( ( 1 - v ) * TABLE[i + 1][j] + v * TABLE[i + 1][j + 1] ) ;
        }
    }
}
