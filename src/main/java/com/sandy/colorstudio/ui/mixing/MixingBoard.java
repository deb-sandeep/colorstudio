package com.sandy.colorstudio.ui.mixing;

import com.sandy.colorstudio.core.mixing.Dilution ;
import com.sandy.colorstudio.core.mixing.ResolvedColor ;
import com.sandy.colorstudio.core.palette.ColorRef ;
import com.sandy.colorstudio.core.palette.Ingredient ;
import com.sandy.colorstudio.model.MixingState ;
import com.sandy.colorstudio.model.StudioModel ;
import com.sandy.colorstudio.model.event.ModelEvent ;
import com.sandy.colorstudio.ui.common.ColorTransfer ;
import com.sandy.colorstudio.ui.theme.UiKeys ;

import javax.swing.JComponent ;
import javax.swing.TransferHandler ;
import javax.swing.UIManager ;
import java.awt.BasicStroke ;
import java.awt.Color ;
import java.awt.Cursor ;
import java.awt.Dimension ;
import java.awt.Font ;
import java.awt.FontMetrics ;
import java.awt.GradientPaint ;
import java.awt.Graphics ;
import java.awt.Graphics2D ;
import java.awt.LinearGradientPaint ;
import java.awt.RadialGradientPaint ;
import java.awt.Rectangle ;
import java.awt.Shape ;
import java.awt.RenderingHints ;
import java.awt.Toolkit ;
import java.awt.geom.Area ;
import java.awt.geom.Ellipse2D ;
import java.awt.geom.Point2D ;
import java.awt.geom.Rectangle2D ;
import java.awt.geom.RoundRectangle2D ;
import java.awt.event.MouseAdapter ;
import java.awt.event.MouseEvent ;
import java.awt.event.MouseWheelEvent ;
import java.util.ArrayList ;
import java.util.List ;

/**
 * The mixing pane drawn as a painter's palette:
 * <pre>
 *    ╭──────────────────────────────────────────────╮
 *    │  [▆▆]   [▆▆]   [▆▆]   [┄┄]   [  ]   [  ]     │   wells, one colour each
 *    │  Ultra  Sienna  White  (drop)                │
 *    │  − 2 +  − 1 +   − 1 +                        │   parts
 *    │  ╭────────────────────────────────────────╮  │   mixing zone: the mix thinned
 *    │  │ water ░░░▒▒▒▓▓▓███ tube       ●         │  │   with water, from all water to
 *    │  ╰────────────────────────────────────────╯  │   straight from the tube
 *    │    ▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬     │   proportions
 *    ╰──────────────────────────────────────────────╯
 * </pre>
 * The puddle (●) is the strength you are working at: drag it along the
 * zone, or scroll over the zone, to add or take away water.
 *
 * Click a well to select its colour; − and + change parts (or scroll over
 * the well); × empties it. A colour not in the palette gets an amber dashed
 * ring and a "+ palette" link. Drop a colour anywhere on the board to add it.
 */
class MixingBoard extends JComponent {

    private static final int    PAD        = 10 ;
    private static final int    MIN_SLOTS  = 5 ;
    private static final double MAX_WELL   = 62 ;
    private static final double MIN_WELL   = 34 ;
    private static final int    GRADIENT_STOPS = 48 ;
    private static final double MAX_ZONE_H     = 140 ;
    private static final double ZONE_ARC       = 36 ;
    private static final double BOARD_ARC      = 44 ;
    private static final double INSET          = 22 ;    // board edge to wells and zone
    private static final double SHORT          = 240 ;   // a lower board leaves out the wells' percentages
    private static final double SHARE_LINE     = 16 ;

    /**
     * Where everything for one well is, recomputed on every paint and mouse
     * event. A well is a rounded rectangle, {@code wellW} by {@code wellH}.
     */
    private record WellLayout( int index, Ingredient ingredient, Point2D.Double centre, double wellW, double wellH,
                               Rectangle2D cell, Rectangle2D minus, Rectangle2D plus,
                               Rectangle2D remove, Rectangle2D addToPalette ) {

        /** The well's outline. */
        Shape shape() {
            return inset( 0 ) ;
        }

        /** The outline grown (negative) or shrunk (positive) by {@code by} px on every side. */
        Shape inset( double by ) {
            double ww = wellW - 2 * by, hh = wellH - 2 * by, arc = Math.max( 4, wellH * 0.42 - 2 * by ) ;
            return new RoundRectangle2D.Double( centre.x - ww / 2, centre.y - hh / 2, ww, hh, arc, arc ) ;
        }
    }

    private record Layout( Area board, RoundRectangle2D zone, Rectangle2D proportions,
                           List<WellLayout> wells ) {}

    private final StudioModel model ;
    private int     hovered = -1 ;
    private boolean draggingStrength ;

    MixingBoard( StudioModel model ) {
        this.model = model ;
        setOpaque( false ) ;
        setMinimumSize( new Dimension( 360, 260 ) ) ;
        setPreferredSize( new Dimension( 540, 360 ) ) ;
        setToolTipText( "" ) ;
        setTransferHandler( new DropHandler() ) ;

        model.addListener( e -> {
            if( e instanceof ModelEvent.MixingChanged || e instanceof ModelEvent.PaletteChanged
                || e instanceof ModelEvent.SelectionChanged ) repaint() ;
        } ) ;

        MouseAdapter mouse = new MouseAdapter() {
            @Override
            public void mousePressed( MouseEvent e ) {
                draggingStrength = model.getLiveMixFull().isPresent() && boardLayout().zone().contains( e.getX(), e.getY() ) ;
                if( draggingStrength ) setStrengthAt( e.getX() ) ;
                else                   click( e.getX(), e.getY() ) ;
            }

            @Override
            public void mouseDragged( MouseEvent e ) {
                if( draggingStrength ) setStrengthAt( e.getX() ) ;
            }

            @Override
            public void mouseReleased( MouseEvent e ) {
                draggingStrength = false ;
            }

            @Override
            public void mouseMoved( MouseEvent e ) {
                WellLayout w = wellAt( e.getX(), e.getY() ) ;
                int now = w == null ? -1 : w.index() ;
                if( now != hovered ) {
                    hovered = now ;
                    repaint() ;
                }
                boolean inZone = model.getLiveMixFull().isPresent() && boardLayout().zone().contains( e.getX(), e.getY() ) ;
                setCursor( w != null ? Cursor.getPredefinedCursor( Cursor.HAND_CURSOR )
                         : inZone   ? Cursor.getPredefinedCursor( Cursor.E_RESIZE_CURSOR )
                                    : Cursor.getDefaultCursor() ) ;
            }

            @Override
            public void mouseExited( MouseEvent e ) {
                if( hovered != -1 ) {
                    hovered = -1 ;
                    repaint() ;
                }
            }

            @Override
            public void mouseWheelMoved( MouseWheelEvent e ) {
                int step = e.getWheelRotation() < 0 ? 1 : -1 ;
                WellLayout w = wellAt( e.getX(), e.getY() ) ;
                if( w != null ) {
                    setParts( w.ingredient(), w.ingredient().parts() + step ) ;
                }
                else if( boardLayout().zone().contains( e.getX(), e.getY() ) ) {
                    double s = Math.round( model.getMixing().strength() * 20 + step ) / 20.0 ;   // 5% steps
                    model.setMixing( model.getMixing().withStrength( s ) ) ;
                }
            }
        } ;
        addMouseListener( mouse ) ;
        addMouseMotionListener( mouse ) ;
        addMouseWheelListener( mouse ) ;
    }

    // ---------------- Interaction ----------------

    private void click( int x, int y ) {
        for( WellLayout w : boardLayout().wells() ) {
            Ingredient g = w.ingredient() ;
            if( g == null ) continue ;
            if( w.remove().contains( x, y ) && w.index() == hovered ) {
                model.setMixing( model.getMixing().withRemoved( g.ref() ) ) ;
                return ;
            }
            if( w.minus().contains( x, y ) ) { setParts( g, g.parts() - 1 ) ; return ; }
            if( w.plus() .contains( x, y ) ) { setParts( g, g.parts() + 1 ) ; return ; }
            if( w.addToPalette() != null && w.addToPalette().contains( x, y ) ) {
                model.addToPalette( g.ref() ) ;
                return ;
            }
            if( w.shape().contains( x, y ) ) {
                model.setSelection( g.ref().id() ) ;
                return ;
            }
        }
    }

    /** Strength from a point along the zone: all water at the left end, the tube at the right. */
    private void setStrengthAt( int x ) {
        double[] ends = stripEnds( boardLayout().zone() ) ;
        double x0 = ends[ 0 ], x1 = ends[ 1 ] ;
        double s  = ( x - x0 ) / ( x1 - x0 ) ;
        model.setMixing( model.getMixing().withStrength( Math.round( s * 100 ) / 100.0 ) ) ;
    }

    private void setParts( Ingredient g, int parts ) {
        model.setMixing( model.getMixing().withParts( g.ref(), parts ) ) ;
    }

    private WellLayout wellAt( int x, int y ) {
        for( WellLayout w : boardLayout().wells() ) {
            if( w.ingredient() != null && w.cell().contains( x, y ) ) return w ;
        }
        return null ;
    }

    @Override
    public String getToolTipText( MouseEvent e ) {
        WellLayout w = wellAt( e.getX(), e.getY() ) ;
        if( w == null ) {
            if( model.getMixing().isEmpty() ) return null ;
            if( boardLayout().zone().contains( e.getX(), e.getY() ) ) {
                return "<html>Drag (or scroll) to thin the mix with water<br><small>Left: all water · right: straight from the tube</small></html>" ;
            }
            return "Drop a colour here to add it to the mix" ;
        }
        Ingredient g = w.ingredient() ;
        return "<html><b>" + model.displayName( g.ref() ) + "</b> · " + g.parts() + " pt"
               + "<br><small>Click to inspect · scroll or −/+ to change parts · × to remove</small></html>" ;
    }

    // ---------------- Layout ----------------

    private Layout boardLayout() {
        double w = getWidth() - 2.0 * PAD, h = getHeight() - 2.0 * PAD ;
        double x0 = PAD, y0 = PAD ;

        // Board: a rounded slab, like a porcelain palette
        RoundRectangle2D slab = new RoundRectangle2D.Double( x0, y0, w, h, BOARD_ARC, BOARD_ARC ) ;

        MixingState state = model.getMixing() ;
        List<Ingredient> ings = state.ingredients() ;
        int slots = Math.min( MixingState.MAX_INGREDIENTS, Math.max( MIN_SLOTS, ings.size() + 1 ) ) ;

        double innerX = x0 + INSET, innerW = w - 2 * INSET ;
        double cellW  = innerW / slots ;
        double d      = Math.max( MIN_WELL, Math.min( MAX_WELL, Math.min( cellW * 0.62, h * 0.2 ) ) ) ;   // well height
        double wellW  = Math.min( cellW - 14, d * 1.45 ) ;
        double wellTop = y0 + 18 ;

        boolean anyMissing = false ;
        for( Ingredient g : ings ) anyMissing |= !model.getPalette().contains( g.ref() ) ;
        double less      = h < SHORT ? SHARE_LINE : 0 ;
        double textBlock = ( anyMissing ? 64 : 50 ) - less ;
        double reach     = Math.min( 38, cellW / 2 - 1 ) ;           // − and + stay inside their own cell

        List<WellLayout> wells = new ArrayList<>() ;
        for( int i = 0; i < slots; i++ ) {
            double cx = innerX + cellW * ( i + 0.5 ) ;
            double cy = wellTop + d / 2 ;                            // one straight row
            Ingredient g = i < ings.size() ? ings.get( i ) : null ;

            double ty = cy + d / 2 + 4 ;
            Rectangle2D cell   = new Rectangle2D.Double( cx - cellW / 2, cy - d / 2 - 4, cellW, d + 8 + textBlock ) ;
            Rectangle2D minus  = new Rectangle2D.Double( cx - reach, ty + 16, 18, 17 ) ;
            Rectangle2D plus   = new Rectangle2D.Double( cx + reach - 18, ty + 16, 18, 17 ) ;
            Rectangle2D remove = new Rectangle2D.Double( cx + wellW / 2 - 10, cy - d / 2 - 6, 16, 16 ) ;
            Rectangle2D addPal = g != null && !model.getPalette().contains( g.ref() )
                                 ? new Rectangle2D.Double( cx - 32, ty + 49 - less, 64, 15 ) : null ;
            wells.add( new WellLayout( i, g, new Point2D.Double( cx, cy ), wellW, d, cell, minus, plus, remove, addPal ) ) ;
        }

        // Mixing zone below the wells, across the full width of the board
        double spaceTop   = wellTop + d + 12 + textBlock + 8 ;
        double spaceBot   = y0 + h - 40 ;                            // room for the scale and proportion bar
        double zoneH      = Math.max( 40, Math.min( MAX_ZONE_H, spaceBot - spaceTop ) ) ;
        double zoneTop    = spaceTop + Math.max( 0, ( spaceBot - spaceTop - zoneH ) / 2 ) ;
        double zoneLeft   = innerX ;
        double zoneW      = innerW ;
        double arc        = Math.min( ZONE_ARC, zoneH ) ;
        RoundRectangle2D zone = new RoundRectangle2D.Double( zoneLeft, zoneTop, zoneW, zoneH, arc, arc ) ;

        Rectangle2D proportions = new Rectangle2D.Double( zoneLeft + arc / 2, zoneTop + zoneH + 22, zoneW - arc, 8 ) ;
        return new Layout( new Area( slab ), zone, proportions, wells ) ;
    }

    // ---------------- Painting ----------------

    @Override
    protected void paintComponent( Graphics g0 ) {
        Graphics2D g = (Graphics2D) g0.create() ;
        try {
            g.setRenderingHint( RenderingHints.KEY_ANTIALIASING,      RenderingHints.VALUE_ANTIALIAS_ON ) ;
            g.setRenderingHint( RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON ) ;
            g.setRenderingHint( RenderingHints.KEY_STROKE_CONTROL,    RenderingHints.VALUE_STROKE_PURE ) ;

            Layout l = boardLayout() ;
            paintBoard( g, l ) ;
            for( WellLayout w : l.wells() ) paintWell( g, w ) ;
            paintZone( g, l ) ;
            paintProportions( g, l ) ;
        }
        finally {
            g.dispose() ;
        }
    }

    private void paintBoard( Graphics2D g, Layout l ) {
        Graphics2D s = (Graphics2D) g.create() ;
        s.translate( 0, 3 ) ;
        s.setColor( new Color( 0, 0, 0, 40 ) ) ;
        s.fill( l.board() ) ;
        s.dispose() ;

        g.setColor( UiKeys.color( UiKeys.MIX_BOARD ) ) ;
        g.fill( l.board() ) ;
        g.setColor( UiKeys.color( UiKeys.MIX_BOARD_EDGE ) ) ;
        g.setStroke( new BasicStroke( 1.4f ) ) ;
        g.draw( l.board() ) ;
    }

    private void paintWell( Graphics2D g, WellLayout w ) {
        double d = w.wellH(), cx = w.centre().x, cy = w.centre().y ;
        Shape well = w.shape() ;

        // A recessed cup: darker at the top edge, where the rim shades it
        Color shade = UiKeys.color( UiKeys.MIX_WELL_SHADE ), cup = UiKeys.color( UiKeys.MIX_WELL ) ;
        g.setPaint( new GradientPaint( 0f, (float)( cy - d / 2 ), shade, 0f, (float)( cy - d / 2 + d * 0.35 ), cup ) ) ;
        g.fill( well ) ;
        g.setColor( UiKeys.color( UiKeys.MIX_BOARD_EDGE ) ) ;
        g.setStroke( new BasicStroke( 1f ) ) ;
        g.draw( well ) ;

        Ingredient ing = w.ingredient() ;
        if( ing == null ) {
            paintEmptyWell( g, w ) ;
            return ;
        }

        Color paint = model.resolve( ing.ref() ).map( c -> c.rgb().toAwtColor() ).orElse( Color.GRAY ) ;
        Shape blob = w.inset( d * 0.13 ) ;
        double pd  = d * 0.74 ;
        g.setColor( paint ) ;
        g.fill( blob ) ;
        // A soft highlight, as on wet paint
        g.setPaint( new RadialGradientPaint( new Point2D.Double( cx - w.wellW() * 0.2, cy - pd * 0.22 ), (float)( pd * 0.45 ),
                                             new float[]{ 0f, 1f }, new Color[]{ new Color( 255, 255, 255, 70 ), new Color( 255, 255, 255, 0 ) } ) ) ;
        g.fill( blob ) ;

        boolean selected = ing.ref().id().equals( model.getSelection() ) ;
        if( selected ) {
            g.setColor( UiKeys.color( UiKeys.WHEEL_SELECTION_RING ) ) ;
            g.setStroke( new BasicStroke( 2f ) ) ;
            g.draw( w.inset( -3 ) ) ;
        }
        boolean inPalette = model.getPalette().contains( ing.ref() ) ;
        if( !inPalette ) {
            g.setColor( UiKeys.color( UiKeys.MIX_WARN_FOREGROUND ) ) ;
            g.setStroke( new BasicStroke( 2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 10f, new float[]{ 4f, 3.5f }, 0f ) ) ;
            g.draw( w.inset( -3 ) ) ;
        }

        // Text under the well: name, then − parts · share +, then "+ palette"
        Font  base  = UIManager.getFont( "Label.font" ) ;
        Font  small = base.deriveFont( base.getSize2D() - 1.5f ) ;
        Color fg    = UIManager.getColor( "Label.foreground" ) ;
        Color dim   = UIManager.getColor( "Label.disabledForeground" ) ;
        double ty   = cy + d / 2 + 4 ;

        g.setFont( small ) ;
        g.setColor( fg ) ;
        centred( g, ellipsize( g.getFontMetrics(), model.displayName( ing.ref() ), w.cell().getWidth() - 4 ), cx, ty + 11 ) ;

        int share = (int)Math.round( 100.0 * ing.parts() / Math.max( 1, model.getMixing().totalParts() ) ) ;
        g.setColor( fg ) ;
        g.setFont( small.deriveFont( Font.BOLD ) ) ;
        centred( g, ing.parts() + " pt", cx, ty + 29 ) ;
        g.setFont( small ) ;
        paintStepButton( g, w.minus(), "−", ing.parts() > 1 ) ;
        paintStepButton( g, w.plus(),  "+", ing.parts() < MixingState.MAX_PARTS ) ;
        g.setColor( dim ) ;
        if( getHeight() - 2.0 * PAD >= SHORT ) centred( g, share + "%", cx, ty + 45 ) ;

        if( w.addToPalette() != null ) {
            g.setColor( UiKeys.color( UiKeys.MIX_WARN_FOREGROUND ) ) ;
            centred( g, "+ palette", cx, w.addToPalette().getY() + 11 ) ;
        }

        if( w.index() == hovered ) {
            Rectangle2D r = w.remove() ;
            Ellipse2D   x = new Ellipse2D.Double( r.getX(), r.getY(), r.getWidth(), r.getHeight() ) ;
            g.setColor( UiKeys.color( UiKeys.MIX_BOARD ) ) ;
            g.fill( x ) ;
            g.setColor( UiKeys.color( UiKeys.MIX_BOARD_EDGE ) ) ;
            g.draw( x ) ;
            g.setColor( fg ) ;
            g.setFont( base ) ;
            centred( g, "×", r.getCenterX(), r.getCenterY() + 4.5 ) ;
        }
    }

    /** The next free well invites a drop; the rest stay quiet. */
    private void paintEmptyWell( Graphics2D g, WellLayout w ) {
        if( w.index() != model.getMixing().ingredients().size() ) return ;
        double d = w.wellH(), cx = w.centre().x, cy = w.centre().y ;
        g.setColor( UiKeys.color( UiKeys.MIX_SCALE_TEXT ) ) ;
        g.setStroke( new BasicStroke( 1.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 10f, new float[]{ 3f, 3f }, 0f ) ) ;
        g.draw( w.inset( d * 0.13 ) ) ;
        Font base = UIManager.getFont( "Label.font" ) ;
        g.setFont( base.deriveFont( Font.PLAIN, base.getSize2D() + 4 ) ) ;
        centred( g, "+", cx, cy + 6 ) ;
        g.setFont( base.deriveFont( base.getSize2D() - 1.5f ) ) ;
        centred( g, "add colour", cx, cy + d / 2 + 15 ) ;
    }

    private void paintStepButton( Graphics2D g, Rectangle2D r, String label, boolean enabled ) {
        RoundRectangle2D box = new RoundRectangle2D.Double( r.getX(), r.getY(), r.getWidth(), r.getHeight(), 6, 6 ) ;
        g.setColor( UiKeys.color( UiKeys.MIX_WELL ) ) ;
        g.fill( box ) ;
        g.setColor( UiKeys.color( UiKeys.MIX_BOARD_EDGE ) ) ;
        g.draw( box ) ;
        g.setColor( enabled ? UIManager.getColor( "Label.foreground" ) : UIManager.getColor( "Label.disabledForeground" ) ) ;
        centred( g, label, r.getCenterX(), r.getCenterY() + 4 ) ;
    }

    /**
     * The mixing zone: the mix thinned with water, from all water (bare
     * paper) on the left to straight from the tube on the right, with the
     * puddle at the strength being worked at.
     */
    private static double puddleRadius( RoundRectangle2D zone ) {
        return Math.min( 24, zone.getHeight() * 0.3 ) ;
    }

    /** x of all water (0%) and of straight from the tube (100%) along the zone. */
    private static double[] stripEnds( RoundRectangle2D zone ) {
        double in = Math.max( zone.getArcWidth() / 2, puddleRadius( zone ) + 8 ) ;
        return new double[]{ zone.getX() + in, zone.getMaxX() - in } ;
    }

    private void paintZone( Graphics2D g, Layout l ) {
        RoundRectangle2D zone = l.zone() ;
        Font  base  = UIManager.getFont( "Label.font" ) ;
        Font  small = base.deriveFont( base.getSize2D() - 1.5f ) ;
        ResolvedColor full = model.getLiveMixFull().orElse( null ) ;
        ResolvedColor live = model.getLiveMix().orElse( null ) ;

        if( full == null || live == null ) {
            g.setColor( UiKeys.color( UiKeys.MIX_WELL ) ) ;
            g.fill( zone ) ;
            g.setColor( UiKeys.color( UiKeys.MIX_BOARD_EDGE ) ) ;
            g.setStroke( new BasicStroke( 1.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 10f, new float[]{ 5f, 4f }, 0f ) ) ;
            g.draw( zone ) ;
            g.setColor( UiKeys.color( UiKeys.MIX_SCALE_TEXT ) ) ;
            g.setFont( base ) ;
            centred( g, "Mixing zone", zone.getCenterX(), zone.getCenterY() - 4 ) ;
            g.setFont( small ) ;
            centred( g, "Double-click a colour on the wheel, or drag one onto the palette",
                     zone.getCenterX(), zone.getCenterY() + 14 ) ;
            return ;
        }

        // 0% and 100% sit far enough in that the puddle stays inside the zone
        double[] ends = stripEnds( zone ) ;
        double x0 = ends[ 0 ], x1 = ends[ 1 ] ;
        float[] fractions = new float[ GRADIENT_STOPS ] ;
        Color[] colours   = new Color[ GRADIENT_STOPS ] ;
        for( int i = 0; i < GRADIENT_STOPS; i++ ) {
            double strength = i / (double)( GRADIENT_STOPS - 1 ) ;
            fractions[ i ] = (float) strength ;
            colours[ i ]   = Dilution.diluteRgb( full.rgb(), strength ).toAwtColor() ;
        }
        g.setPaint( new LinearGradientPaint( (float) x0, 0f, (float) x1, 0f, fractions, colours ) ) ;
        g.fill( zone ) ;
        g.setColor( UiKeys.color( UiKeys.MIX_BOARD_EDGE ) ) ;
        g.setStroke( new BasicStroke( 1.2f ) ) ;
        g.draw( zone ) ;

        // The puddle: the mix at the strength being worked at
        double strength = model.getMixing().strength() ;
        double mx = x0 + strength * ( x1 - x0 ) ;
        double pr = puddleRadius( zone ) ;
        double my = zone.getCenterY() ;
        Ellipse2D puddle = new Ellipse2D.Double( mx - pr, my - pr, 2 * pr, 2 * pr ) ;
        g.setColor( live.rgb().toAwtColor() ) ;
        g.fill( puddle ) ;
        g.setStroke( new BasicStroke( 3f ) ) ;
        g.setColor( UiKeys.color( UiKeys.MIX_BOARD ) ) ;
        g.draw( puddle ) ;
        g.setStroke( new BasicStroke( 1.6f ) ) ;
        g.setColor( UiKeys.color( UiKeys.MIX_LIVE ) ) ;
        g.draw( new Ellipse2D.Double( mx - pr - 2.5, my - pr - 2.5, 2 * pr + 5, 2 * pr + 5 ) ) ;

        // Scale: the two ends and the strength
        g.setFont( small ) ;
        g.setColor( UiKeys.color( UiKeys.MIX_SCALE_TEXT ) ) ;
        double sy = zone.getMaxY() + 14 ;
        FontMetrics fm = g.getFontMetrics() ;
        String water = "all water", tube = "from the tube" ;
        double waterAt   = zone.getX() + 6 ;
        double waterEnd  = waterAt + fm.stringWidth( water ) ;
        double tubeStart = zone.getMaxX() - 6 - fm.stringWidth( tube ) ;
        g.setFont( small.deriveFont( Font.BOLD ) ) ;
        String here  = strength >= 1 ? "▲ full strength" : String.format( "▲ %d%% strength", Math.round( strength * 100 ) ) ;
        double halfW = g.getFontMetrics().stringWidth( here ) / 2.0 + 10 ;
        double hx    = Math.max( waterEnd + halfW, Math.min( tubeStart - halfW, mx ) ) ;   // keep clear of the end labels
        g.setColor( UIManager.getColor( "Label.foreground" ) ) ;
        centred( g, here, hx, sy ) ;
        g.setFont( small ) ;
        g.setColor( UiKeys.color( UiKeys.MIX_SCALE_TEXT ) ) ;
        g.drawString( water, (float) waterAt, (float) sy ) ;
        g.drawString( tube,  (float) tubeStart,  (float) sy ) ;
    }

    /** One bar, a segment per well in its colour, widths by share. */
    private void paintProportions( Graphics2D g, Layout l ) {
        MixingState state = model.getMixing() ;
        if( state.isEmpty() ) return ;
        Rectangle2D bar = l.proportions() ;
        double total = state.totalParts(), x = bar.getX() ;

        Graphics2D c = (Graphics2D) g.create() ;
        c.clip( new RoundRectangle2D.Double( bar.getX(), bar.getY(), bar.getWidth(), bar.getHeight(), bar.getHeight(), bar.getHeight() ) ) ;
        for( Ingredient ing : state.ingredients() ) {
            double w = bar.getWidth() * ing.parts() / total ;
            c.setColor( model.resolve( ing.ref() ).map( r -> r.rgb().toAwtColor() ).orElse( Color.GRAY ) ) ;
            c.fill( new Rectangle2D.Double( x, bar.getY(), w + 0.5, bar.getHeight() ) ) ;
            x += w ;
        }
        c.dispose() ;
        g.setColor( UiKeys.color( UiKeys.MIX_BOARD_EDGE ) ) ;
        g.setStroke( new BasicStroke( 1f ) ) ;
        g.draw( new RoundRectangle2D.Double( bar.getX(), bar.getY(), bar.getWidth(), bar.getHeight(), bar.getHeight(), bar.getHeight() ) ) ;
    }

    private static void centred( Graphics2D g, String s, double cx, double baseline ) {
        FontMetrics fm = g.getFontMetrics() ;
        g.drawString( s, (float)( cx - fm.stringWidth( s ) / 2.0 ), (float) baseline ) ;
    }

    private static String ellipsize( FontMetrics fm, String s, double max ) {
        if( fm.stringWidth( s ) <= max ) return s ;
        String t = s ;
        while( t.length() > 1 && fm.stringWidth( t + "…" ) > max ) t = t.substring( 0, t.length() - 1 ) ;
        return t + "…" ;
    }

    // ---------------- Drop ----------------

    /** Any colour dropped on the board goes into the mix. */
    private class DropHandler extends TransferHandler {

        @Override
        public boolean canImport( TransferSupport support ) {
            return support.isDrop() && ColorTransfer.canImport( support ) ;
        }

        @Override
        public boolean importData( TransferSupport support ) {
            String id = ColorTransfer.idFrom( support ) ;
            if( id == null ) return false ;
            boolean added = model.addToMix( ColorRef.of( id ) ) ;
            if( !added ) Toolkit.getDefaultToolkit().beep() ;
            return added ;
        }
    }

    /** For tests and screenshots: the well area, in component coordinates. */
    Rectangle wellBounds( int index ) {
        List<WellLayout> wells = boardLayout().wells() ;
        return index < wells.size() ? wells.get( index ).cell().getBounds() : null ;
    }
}
