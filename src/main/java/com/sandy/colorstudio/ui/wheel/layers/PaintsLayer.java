package com.sandy.colorstudio.ui.wheel.layers;

import com.sandy.colorstudio.colorwheel.WheelColorModel ;
import com.sandy.colorstudio.colorwheel.WheelGeometry ;
import com.sandy.colorstudio.colorwheel.layers.L1_ColorSwatchesLayer ;
import com.sandy.colorstudio.colorwheel.layers.LabelPlacer ;
import com.sandy.colorstudio.colorwheel.layers.Layer ;
import com.sandy.colorstudio.colorwheel.palette.PaletteColor ;
import com.sandy.colorstudio.model.StudioModel ;
import com.sandy.colorstudio.model.ViewSettings ;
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
import java.awt.geom.Ellipse2D ;
import java.awt.geom.Point2D ;
import java.awt.geom.Rectangle2D ;
import java.util.ArrayList ;
import java.util.List ;

/**
 * Supply paints as circles at their (r, theta).
 *
 * Paints that fail the filter are drawn faint (dimmed, not hidden) and
 * underneath the rest. The selected paint gets a two-tone ring and its name;
 * with "Labels" on, every matching paint is named.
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

    private static final double SWATCH_RADIUS_FRAC = 0.026 ;   // of wheel radius
    private static final double MIN_RADIUS_PX = 6 ;
    private static final double MAX_RADIUS_PX = 11 ;

    private final StudioModel model ;
    private final LabelPlacer labels = new LabelPlacer( 4, 6 ) ;

    public PaintsLayer( StudioModel model ) {
        this.model = model ;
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
        String             selected = model.getSelection() ;

        // Dimmed paints first, so matching ones sit on top
        Composite normal = g.getComposite() ;
        g.setComposite( AlphaComposite.getInstance( AlphaComposite.SRC_OVER, DIMMED_ALPHA ) ) ;
        for( PaletteColor c : all ) {
            if( !model.matchesFilter( c.getName() ) ) paintSwatch( g, geo.toPixel( c.toWheelPoint() ), r, c ) ;
        }
        g.setComposite( normal ) ;

        List<Rectangle2D> occupied = new ArrayList<>() ;
        PaletteColor      selPaint = null ;
        for( PaletteColor c : all ) {
            if( c.getName().equals( selected ) ) { selPaint = c ; continue ; }
            if( !model.matchesFilter( c.getName() ) ) continue ;
            Point2D.Double p = geo.toPixel( c.toWheelPoint() ) ;
            paintSwatch( g, p, r, c ) ;
            occupied.add( LabelPlacer.circleBounds( p, r ) ) ;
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
            paintSelectionRing( g, selPoint, r ) ;
            occupied.add( LabelPlacer.circleBounds( selPoint, r + 4 ) ) ;
        }

        Font base = UIManager.getFont( "Label.font" ) ;
        if( selPaint != null ) {
            g.setFont( base.deriveFont( Font.BOLD ) ) ;
            placeAndPaintLabel( g, geo, selPaint.getName(), selPoint, r + 4, occupied ) ;
        }
        if( model.getView().showLabels() ) {
            g.setFont( base.deriveFont( base.getSize2D() - 1f ) ) ;
            for( PaletteColor c : all ) {
                if( c == selPaint || !model.matchesFilter( c.getName() ) ) continue ;
                placeAndPaintLabel( g, geo, c.getName(), geo.toPixel( c.toWheelPoint() ), r, occupied ) ;
            }
        }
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
        Ellipse2D circle = new Ellipse2D.Double( p.x - r, p.y - r, 2 * r, 2 * r ) ;
        g.setColor( trueColour ? WheelColorModel.paletteAppearance( c.getR(), c.getTheta(), c.getLightness() ).toAwtColor()
                               : L1_ColorSwatchesLayer.displayColor( c ) ) ;
        g.fill( circle ) ;
        g.setColor( withAlpha( UiKeys.color( UiKeys.WHEEL_EDGE ), 110 ) ) ;
        g.setStroke( new BasicStroke( 1f ) ) ;
        g.draw( circle ) ;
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
