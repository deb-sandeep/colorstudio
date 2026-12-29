package com.sandy.colorstudio.ui.wheel.layers;

import com.sandy.colorstudio.colorwheel.WheelColorModel ;
import com.sandy.colorstudio.colorwheel.WheelGeometry ;
import com.sandy.colorstudio.colorwheel.layers.L1_ColorSwatchesLayer ;
import com.sandy.colorstudio.colorwheel.layers.LabelPlacer ;
import com.sandy.colorstudio.colorwheel.layers.Layer ;
import com.sandy.colorstudio.colorwheel.palette.PaletteColor ;
import com.sandy.colorstudio.core.palette.ColorRef ;
import com.sandy.colorstudio.model.StudioModel ;
import com.sandy.colorstudio.model.ViewSettings ;
import com.sandy.colorstudio.model.ViewSettings.LabelMode ;
import com.sandy.colorstudio.ui.theme.UiKeys ;

import javax.swing.UIManager ;
import java.awt.AlphaComposite ;
import java.awt.BasicStroke ;
import java.awt.Color ;
import java.awt.Composite ;
import java.awt.Font ;
import java.awt.FontMetrics ;
import java.awt.Graphics2D ;
import java.awt.Shape ;
import java.awt.font.TextLayout ;
import java.awt.geom.AffineTransform ;
import java.awt.geom.Area ;
import java.awt.geom.Ellipse2D ;
import java.awt.geom.Point2D ;
import java.awt.geom.Rectangle2D ;
import java.util.ArrayList ;
import java.util.List ;
import java.util.function.Supplier ;

/**
 * Supply paints as circles at their (r, theta).
 *
 * The custom palette's paints have a double border: a gap, then a ring in the
 * paint's own colour. They are drawn over the other paints so the ring stays whole.
 *
 * Paints that fail the filter are drawn faint (dimmed, not hidden) and
 * underneath the rest. The selected paint gets a two-tone ring and its name;
 * "Labels" also names the matching paints, all of them or only the custom
 * palette's, and the palette's mixes. The mixes' squares are drawn by
 * {@link MixesLayer}, but they are named here so no two labels overlap.
 *
 * Over the lightness slice and the gamut fill, swatches are the paints'
 * true colours. Over the slice, paints far from its lightness fade, so the
 * ones that belong at that value stand out. Otherwise they use the exported wheel's
 * display colour ({@link L1_ColorSwatchesLayer#displayColor}), which lifts
 * dark, low-saturation paints so they stay distinguishable.
 */
public class PaintsLayer implements Layer {

    /** Opacity of paints that fail the filter. */
    public static final float DIMMED_ALPHA = 0.15f ;

    private boolean trueColour ;   // set per render from the fill mode
    private double  sliceL ;       // the slice's lightness, or NaN when not showing a slice

    /** A paint this far in lightness from the slice, or further, is drawn faintest. */
    private static final double SLICE_FADE_L = 0.3 ;
    private static final float  SLICE_MIN_ALPHA = 0.18f ;

    /** The palette ring: a gap around the swatch, then a ring in its colour. */
    private static final double RING_GAP_PX   = 2 ;
    private static final double RING_WIDTH_PX = 2 ;
    /** How far the palette ring reaches beyond the swatch, in px. Shared with hit testing. */
    public  static final double RING_REACH_PX = RING_GAP_PX + RING_WIDTH_PX ;

    private static final double SWATCH_RADIUS_FRAC = 0.026 ;   // of wheel radius
    private static final double MIN_RADIUS_PX = 6 ;
    private static final double MAX_RADIUS_PX = 11 ;

    private final StudioModel      model ;
    private final Supplier<String> selection ;   // id of the colour to ring and name; null for none
    private final LabelPlacer labels = new LabelPlacer( 4, 6 ) ;

    public PaintsLayer( StudioModel model ) {
        this( model, model::getSelection ) ;
    }

    public PaintsLayer( StudioModel model, Supplier<String> selection ) {
        this.model     = model ;
        this.selection = selection ;
    }

    /** Swatch radius in px for this wheel size. Shared with hit testing. */
    public static double swatchRadius( WheelGeometry geo ) {
        return Math.max( MIN_RADIUS_PX, Math.min( MAX_RADIUS_PX, geo.getWheelRadiusPx() * SWATCH_RADIUS_FRAC ) ) ;
    }

    @Override
    public String getName() {
        return "Supply paints" ;
    }

    @Override
    public void render( Graphics2D g, WheelGeometry geo ) {
        double r = swatchRadius( geo ) ;
        ViewSettings.FillMode fill = model.getView().fillMode() ;
        trueColour = fill == ViewSettings.FillMode.LIGHTNESS_SLICE || fill == ViewSettings.FillMode.GAMUT ;
        sliceL     = fill == ViewSettings.FillMode.LIGHTNESS_SLICE ? model.getView().sliceLightness() : Double.NaN ;
        List<PaletteColor> all      = model.getSupply().getAll() ;
        String             selected = selection.get() ;

        // Dimmed paints first, so matching ones sit on top
        Composite normal = g.getComposite() ;
        g.setComposite( AlphaComposite.getInstance( AlphaComposite.SRC_OVER, DIMMED_ALPHA ) ) ;
        for( PaletteColor c : all ) {
            if( !model.matchesFilter( c.getName() ) ) paintSwatch( g, geo.toPixel( c.toWheelPoint() ), r, c ) ;
        }
        g.setComposite( normal ) ;

        List<Rectangle2D> occupied = new ArrayList<>() ;
        PaletteColor      selPaint = null ;
        for( boolean palettePass : new boolean[]{ false, true } ) {   // the palette's paints on top
            for( PaletteColor c : all ) {
                if( inPalette( c ) != palettePass ) continue ;
                if( c.getName().equals( selected ) ) { selPaint = c ; continue ; }
                if( !model.matchesFilter( c.getName() ) ) continue ;
                Point2D.Double p = geo.toPixel( c.toWheelPoint() ) ;
                paintSwatch( g, p, r, c ) ;
                occupied.add( LabelPlacer.circleBounds( p, reach( c, r ) ) ) ;
            }
        }

        // Selected on top of everything, then labels (selected first so it gets the best spot)
        Point2D.Double selPoint = null ;
        if( selPaint != null ) {
            selPoint = geo.toPixel( selPaint.toWheelPoint() ) ;
            if( !model.matchesFilter( selPaint.getName() ) ) {
                g.setComposite( AlphaComposite.getInstance( AlphaComposite.SRC_OVER, 0.5f ) ) ;
            }
            paintSwatch( g, selPoint, r, selPaint ) ;
            g.setComposite( normal ) ;
            paintSelectionRing( g, selPoint, reach( selPaint, r ) ) ;
            occupied.add( LabelPlacer.circleBounds( selPoint, reach( selPaint, r ) + 4 ) ) ;
        }

        List<ResolvedMix> mixes = model.getView().labels() == LabelMode.OFF ? List.of() : mixes( geo ) ;
        for( ResolvedMix m : mixes ) occupied.add( LabelPlacer.circleBounds( m.point(), MixesLayer.halfSide( geo ) ) ) ;

        Font base = UIManager.getFont( "Label.font" ) ;
        if( selPaint != null ) {
            g.setFont( base.deriveFont( Font.BOLD ) ) ;
            placeAndPaintLabel( g, geo, selPaint.getName(), selPoint, reach( selPaint, r ) + 4, occupied ) ;
        }
        if( model.getView().labels() != LabelMode.OFF ) {
            g.setFont( base.deriveFont( base.getSize2D() - 1f ) ) ;
            for( PaletteColor c : all ) {
                if( c == selPaint || !isLabelled( c ) ) continue ;
                placeAndPaintLabel( g, geo, c.getName(), geo.toPixel( c.toWheelPoint() ), reach( c, r ), occupied ) ;
            }
            for( ResolvedMix m : mixes ) {
                if( m.ref().id().equals( selected ) ) continue ;   // MixesLayer names it
                placeAndPaintLabel( g, geo, model.displayName( m.ref() ), m.point(), MixesLayer.halfSide( geo ), occupied ) ;
            }
        }
    }

    // ---------------- Labels ----------------

    /** A palette mix and where it sits on the wheel. */
    private record ResolvedMix( ColorRef ref, Point2D.Double point ) {}

    private List<ResolvedMix> mixes( WheelGeometry geo ) {
        List<ResolvedMix> out = new ArrayList<>() ;
        for( ColorRef ref : model.getPalette().members() ) {
            if( !( ref instanceof ColorRef.MixRef ) ) continue ;
            model.resolve( ref ).ifPresent( c -> out.add( new ResolvedMix( ref, geo.toPixel( c.wheelPoint() ) ) ) ) ;
        }
        return out ;
    }

    /** Whether the Labels setting names this paint. Paints that fail the filter are never named by it. */
    boolean isLabelled( PaletteColor c ) {
        LabelMode mode = model.getView().labels() ;
        if( mode == LabelMode.OFF || !model.matchesFilter( c.getName() ) ) return false ;
        return mode == LabelMode.ALL || inPalette( c ) ;
    }

    private boolean inPalette( PaletteColor c ) {
        return model.getPalette().contains( ColorRef.of( c.getName() ) ) ;
    }

    /** Radius of everything drawn for the paint: its swatch, and its ring if it is in the palette. */
    private double reach( PaletteColor c, double r ) {
        return inPalette( c ) ? r + RING_REACH_PX : r ;
    }

    // ---------------- Painting ----------------

    private void paintSwatch( Graphics2D g, Point2D.Double p, double r, PaletteColor c ) {
        Composite before = g.getComposite() ;
        if( !Double.isNaN( sliceL ) ) {
            // Paints near the slice's lightness stay solid; the rest fade with distance
            float base = before instanceof AlphaComposite ac ? ac.getAlpha() : 1f ;
            float fade = (float) Math.max( SLICE_MIN_ALPHA, 1 - Math.abs( c.getLightness() - sliceL ) / SLICE_FADE_L ) ;
            g.setComposite( AlphaComposite.getInstance( AlphaComposite.SRC_OVER, base * fade ) ) ;
        }
        paintDisc( g, p, r, c ) ;
        g.setComposite( before ) ;
    }

    private void paintDisc( Graphics2D g, Point2D.Double p, double r, PaletteColor c ) {
        Color     colour = trueColour ? WheelColorModel.paletteAppearance( c.getR(), c.getTheta(), c.getLightness() ).toAwtColor()
                                      : L1_ColorSwatchesLayer.displayColor( c ) ;
        Color     edge   = withAlpha( UiKeys.color( UiKeys.WHEEL_EDGE ), 110 ) ;
        Ellipse2D swatch = circle( p, r ) ;
        g.setStroke( new BasicStroke( 1f ) ) ;
        if( inPalette( c ) ) {
            Ellipse2D outer = circle( p, r + RING_REACH_PX ) ;
            g.setColor( colour ) ;
            g.fill( ring( outer, circle( p, r + RING_GAP_PX ) ) ) ;
            g.setColor( edge ) ;   // a hairline, so a pale ring still reads on a pale background
            g.draw( outer ) ;
            g.setColor( UiKeys.color( UiKeys.WHEEL_BACKGROUND ) ) ;
            g.fill( ring( circle( p, r + RING_GAP_PX ), swatch ) ) ;
        }
        g.setColor( colour ) ;
        g.fill( swatch ) ;
        g.setColor( edge ) ;
        g.draw( swatch ) ;
    }

    private static Ellipse2D circle( Point2D.Double p, double r ) {
        return new Ellipse2D.Double( p.x - r, p.y - r, 2 * r, 2 * r ) ;
    }

    private static Area ring( Ellipse2D outer, Ellipse2D inner ) {
        Area a = new Area( outer ) ;
        a.subtract( new Area( inner ) ) ;
        return a ;
    }

    /** Outer ring in the selection colour, inner ring in the background colour, so it reads on any swatch. */
    private static void paintSelectionRing( Graphics2D g, Point2D.Double p, double r ) {
        g.setStroke( new BasicStroke( 2f ) ) ;
        g.setColor( UiKeys.color( UiKeys.WHEEL_BACKGROUND ) ) ;
        g.draw( new Ellipse2D.Double( p.x - r - 1.5, p.y - r - 1.5, 2 * r + 3, 2 * r + 3 ) ) ;
        g.setColor( UiKeys.color( UiKeys.WHEEL_SELECTION_RING ) ) ;
        g.draw( new Ellipse2D.Double( p.x - r - 3.5, p.y - r - 3.5, 2 * r + 7, 2 * r + 7 ) ) ;
    }

    private void placeAndPaintLabel( Graphics2D g, WheelGeometry geo, String text,
                                     Point2D.Double p, double r, List<Rectangle2D> occupied ) {
        FontMetrics fm  = g.getFontMetrics() ;
        Rectangle2D box = labels.place( fm, text, p, r, geo, occupied ) ;
        occupied.add( box ) ;

        TextLayout tl = new TextLayout( text, g.getFont(), g.getFontRenderContext() ) ;
        Shape outline = tl.getOutline( AffineTransform.getTranslateInstance(
                box.getX(), box.getY() + fm.getAscent() ) ) ;
        g.setColor( withAlpha( UiKeys.color( UiKeys.WHEEL_BACKGROUND ), 220 ) ) ;
        g.setStroke( new BasicStroke( 3.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND ) ) ;
        g.draw( outline ) ;
        g.setColor( UiKeys.color( UiKeys.WHEEL_LABEL_TEXT ) ) ;
        g.fill( outline ) ;
    }

    private static Color withAlpha( Color c, int alpha ) {
        return new Color( c.getRed(), c.getGreen(), c.getBlue(), alpha ) ;
    }
}
