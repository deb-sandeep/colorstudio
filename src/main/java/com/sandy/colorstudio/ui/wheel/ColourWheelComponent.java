package com.sandy.colorstudio.ui.wheel;

import com.sandy.colorstudio.colorwheel.WheelGeometry ;
import com.sandy.colorstudio.colorwheel.WheelPoint ;
import com.sandy.colorstudio.colorwheel.layers.Layer ;
import com.sandy.colorstudio.model.StudioModel ;
import com.sandy.colorstudio.model.Target ;
import com.sandy.colorstudio.model.event.ModelEvent ;
import com.sandy.colorstudio.ui.StudioActions ;
import com.sandy.colorstudio.model.ColorInfo ;
import com.sandy.colorstudio.ui.common.ColorMenu ;
import com.sandy.colorstudio.ui.common.ColorTransfer ;
import com.sandy.colorstudio.ui.wheel.layers.GamutLayer ;
import com.sandy.colorstudio.ui.wheel.layers.LiveMixLayer ;
import com.sandy.colorstudio.ui.wheel.layers.MixesLayer ;
import com.sandy.colorstudio.ui.wheel.layers.PaintsLayer ;
import com.sandy.colorstudio.ui.wheel.layers.TargetLayer ;
import com.sandy.colorstudio.ui.wheel.layers.WheelBackgroundLayer ;
import com.sandy.colorstudio.ui.wheel.layers.WheelFillLayer ;
import com.sandy.colorstudio.ui.wheel.layers.WheelFrameLayer ;

import javax.swing.JComponent ;
import javax.swing.TransferHandler ;
import javax.swing.UIManager ;
import java.awt.Point ;
import java.awt.datatransfer.Transferable ;
import java.awt.Cursor ;
import java.awt.Dimension ;
import java.awt.Graphics ;
import java.awt.Graphics2D ;
import java.awt.RenderingHints ;
import java.awt.Toolkit ;
import java.awt.event.MouseAdapter ;
import java.awt.event.MouseEvent ;
import java.awt.image.BufferedImage ;
import java.util.List ;
import java.util.function.Supplier ;

/**
 * The colour wheel, drawn as a stack of {@link Layer}s (bottom first):
 * background, fill, frame, achievable gamut, paints, palette mixes, live
 * mix. Later milestones add image clusters and the target.
 *
 * Click a colour to select it, double-click to put it in the mix or take it
 * out again, Ctrl-Shift-click to add one more part, Ctrl-click to add it to the palette, Option-Shift-click
 * anywhere to make that colour the target, drag it to the mixing pane or the
 * palette list, right-click for a menu. Hover for its name, r and theta.
 */
public class ColourWheelComponent extends JComponent {

    /** Room around the wheel for angle and hue-name labels, as a fraction of the square side. */
    private static final double MARGIN_FRAC = 0.11 ;

    private static final int DRAG_START_PX = 6 ;

    private final StudioModel    model ;
    private final WheelHitTester hits ;
    private final List<Layer>    layers ;
    private final LocatePulse    locate = new LocatePulse( this::repaint ) ;

    private String pressedId ;
    private Point  pressedPoint ;

    /** Set while the target ring is pressed: where it was grabbed, and where it is being dragged to. */
    private Point      targetGrab ;
    private WheelPoint targetDrag ;

    public ColourWheelComponent( StudioModel model, StudioActions actions ) {
        this.model = model ;
        this.hits  = new WheelHitTester( model ) ;
        ColorMenu paintMenu = new ColorMenu( model, true ) ;

        layers = layers( model, new WheelFillCache( this::repaint ), model::getSelection, () -> targetDrag ) ;
        setTransferHandler( new DragOut() ) ;

        setOpaque( false ) ;
        setMinimumSize( new Dimension( 200, 200 ) ) ;
        setPreferredSize( new Dimension( 520, 520 ) ) ;
        setToolTipText( "" ) ;   // Registers with the tooltip manager; text comes from getToolTipText(MouseEvent)

        model.addListener( e -> {
            if( e instanceof ModelEvent.LocateRequested l ) locate.start( l.point() ) ;
            if( e instanceof ModelEvent.SelectionChanged ||
                e instanceof ModelEvent.FilterChanged    ||
                e instanceof ModelEvent.ViewChanged      ||
                e instanceof ModelEvent.PaletteChanged   ||
                e instanceof ModelEvent.MixingChanged    ||
                e instanceof ModelEvent.TargetChanged    ||
                e instanceof ModelEvent.SupplyLoaded ) {
                repaint() ;
            }
        } ) ;

        MouseAdapter mouse = new MouseAdapter() {
            // Handled on press. The button is checked directly rather than
            // isPopupTrigger(), because on macOS Ctrl-click is also a popup
            // trigger and here Ctrl-click means "add to palette".
            @Override
            public void mousePressed( MouseEvent e ) {
                pressedId    = null ;
                targetGrab   = null ;
                targetDrag   = null ;
                // A plain press on the target ring grabs it, to drag it somewhere else
                if( e.getButton() == MouseEvent.BUTTON1 && e.getClickCount() == 1 && !e.isAltDown()
                    && !e.isShiftDown() && !e.isControlDown() && !e.isMetaDown() && onTarget( e.getPoint() ) ) {
                    targetGrab = e.getPoint() ;
                    return ;
                }
                // Option-Shift-click anywhere on the wheel: that colour becomes the target
                if( e.getButton() == MouseEvent.BUTTON1 && e.isAltDown() && e.isShiftDown() ) {
                    targetAt( e ) ;
                    return ;
                }
                String id = idAt( e ) ;
                if( id == null ) return ;

                if( e.getButton() == MouseEvent.BUTTON3 ) {
                    paintMenu.show( id, ColourWheelComponent.this, e.getX(), e.getY() ) ;
                }
                else if( e.getButton() == MouseEvent.BUTTON1 ) {
                    if( e.isControlDown() && e.isShiftDown() ) paintMenu.addToMix( id ) ;
                    else if( e.isControlDown() )               paintMenu.addToPalette( id ) ;
                    else if( e.getClickCount() == 2 )          paintMenu.toggleInMix( id ) ;   // the first click already selected it
                    else {
                        model.setSelection( id ) ;
                        pressedId    = id ;          // a drag from here carries the colour
                        pressedPoint = e.getPoint() ;
                    }
                }
            }

            @Override
            public void mouseDragged( MouseEvent e ) {
                if( targetGrab != null ) {
                    if( targetDrag == null && targetGrab.distance( e.getPoint() ) <= DRAG_START_PX ) return ;
                    WheelPoint w = geometry().toWheel( e.getX(), e.getY() ) ;
                    targetDrag = new WheelPoint( w.getAngle(), Math.min( 1, w.getRadius() ) ) ;   // stays on the wheel
                    setCursor( Cursor.getPredefinedCursor( Cursor.MOVE_CURSOR ) ) ;
                    repaint() ;
                    return ;
                }
                if( pressedId != null && pressedPoint.distance( e.getPoint() ) > DRAG_START_PX ) {
                    getTransferHandler().exportAsDrag( ColourWheelComponent.this, e, TransferHandler.COPY ) ;
                    pressedPoint = new Point( Integer.MIN_VALUE / 2, 0 ) ;   // once per press
                }
            }

            @Override
            public void mouseReleased( MouseEvent e ) {
                if( targetGrab == null ) return ;
                WheelPoint to = targetDrag ;
                targetGrab = null ;
                targetDrag = null ;
                if( to != null ) {
                    // Let go: that point becomes the target, at the target's lightness (and the search starts)
                    double L = model.getTarget().map( t -> t.placement().lightness() ).orElse( model.nextPickLightness() ) ;
                    model.setTarget( Target.atWheel( to.getRadius(), to.getAngle(), L ) ) ;
                }
                else {
                    // A click on the ring without moving: select what's underneath, as a click would
                    String id = idAt( e ) ;
                    if( id != null ) model.setSelection( id ) ;
                }
                mouseMoved( e ) ;
                repaint() ;
            }

            @Override
            public void mouseMoved( MouseEvent e ) {
                Cursor c = onTarget( e.getPoint() ) ? Cursor.getPredefinedCursor( Cursor.MOVE_CURSOR )
                         : idAt( e ) != null        ? Cursor.getPredefinedCursor( Cursor.HAND_CURSOR )
                                                    : Cursor.getDefaultCursor() ;
                setCursor( c ) ;
            }
        } ;
        addMouseListener( mouse ) ;
        addMouseMotionListener( mouse ) ;
    }

    private static List<Layer> layers( StudioModel model, WheelFillCache fill, Supplier<String> selection, Supplier<WheelPoint> targetDrag ) {
        return List.of(
                new WheelBackgroundLayer(),
                new WheelFillLayer( model, fill ),
                new WheelFrameLayer(),
                new GamutLayer( model ),
                new PaintsLayer( model, selection ),
                new MixesLayer( model, selection ),
                new LiveMixLayer( model ),
                new TargetLayer( model, targetDrag ) ) ;
    }

    /** Side of an exported picture, in wheel pixels (which set how big the dots and names are), and image px for each. */
    private static final int EXPORT_SIDE = 800, EXPORT_SCALE = 3 ;

    /**
     * The wheel as a picture, {@value #EXPORT_SIDE} × {@value #EXPORT_SCALE} px square whatever
     * size it is on screen: the current fill, filters, labels and theme, without the selection ring.
     */
    public static BufferedImage picture( StudioModel model ) {
        int           px  = EXPORT_SIDE * EXPORT_SCALE ;
        BufferedImage img = new BufferedImage( px, px, BufferedImage.TYPE_INT_RGB ) ;
        Graphics2D    g   = img.createGraphics() ;
        try {
            g.setColor( UIManager.getColor( "Panel.background" ) ) ;
            g.fillRect( 0, 0, px, px ) ;
            g.scale( EXPORT_SCALE, EXPORT_SCALE ) ;
            // The fill is a smooth gradient, so it is made at wheel size and scaled up: much quicker, and looks the same
            render( g, WheelGeometry.forBounds( EXPORT_SIDE, EXPORT_SIDE, MARGIN_FRAC ),
                    layers( model, WheelFillCache.immediate( 1 ), () -> null, () -> null ) ) ;
        }
        finally {
            g.dispose() ;
        }
        return img ;
    }

    private static void render( Graphics2D g, WheelGeometry geo, List<Layer> layers ) {
        g.setRenderingHint( RenderingHints.KEY_ANTIALIASING,      RenderingHints.VALUE_ANTIALIAS_ON ) ;
        g.setRenderingHint( RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON ) ;
        g.setRenderingHint( RenderingHints.KEY_STROKE_CONTROL,    RenderingHints.VALUE_STROKE_PURE ) ;
        g.setRenderingHint( RenderingHints.KEY_INTERPOLATION,     RenderingHints.VALUE_INTERPOLATION_BILINEAR ) ;
        for( Layer layer : layers ) {
            Graphics2D lg = (Graphics2D) g.create() ;   // Layers can't leak state into each other
            try {
                layer.render( lg, geo ) ;
            }
            finally {
                lg.dispose() ;
            }
        }
    }

    /**
     * The target from an Option-Shift-click: a paint or mix under the pointer
     * gives its own colour; elsewhere on the wheel, the point at the lightness
     * the last target had.
     */
    private void targetAt( MouseEvent e ) {
        ColorInfo c = model.describe( idAt( e ) ).orElse( null ) ;
        if( c != null ) {
            model.setTarget( Target.ofColour( c.name(), c.color() ) ) ;
            return ;
        }
        WheelPoint w = geometry().toWheel( e.getX(), e.getY() ) ;
        if( w.getRadius() > 1.04 ) {   // a little slack at the rim
            Toolkit.getDefaultToolkit().beep() ;
            return ;
        }
        model.setTarget( Target.atWheel( w.getRadius(), w.getAngle(), model.nextPickLightness() ) ) ;
    }

    /** Whether the point is on the target's ring (or inside it), with a little slack for the ticks. */
    private boolean onTarget( Point pt ) {
        Target t = model.getTarget().orElse( null ) ;
        if( t == null ) return false ;
        WheelGeometry geo = geometry() ;
        return geo.toPixel( t.wheelPoint() ).distance( pt ) <= TargetLayer.ringRadius( geo ) + 6 ;
    }

    /** The wheel's geometry at the current size. */
    public WheelGeometry geometry() {
        return WheelGeometry.forBounds( getWidth(), getHeight(), MARGIN_FRAC ) ;
    }

    @Override
    public String getToolTipText( MouseEvent e ) {
        if( targetGrab == null && onTarget( e.getPoint() ) ) {
            Target t = model.getTarget().get() ;
            return "<html>Target: " + t.describe() + "<br><small>Drag to move it; the search runs again when you let go</small></html>" ;
        }
        ColorInfo c = model.describe( idAt( e ) ).orElse( null ) ;
        if( c == null ) return null ;
        return String.format( "<html>%s%s · r %.2f · θ %d°<br><small>%s · Ctrl-click: add to palette · ⌥⇧-click: set as target · "
                              + "drag to the mix or palette · right-click: more</small></html>",
                              c.name(), c.isMix() ? " (mix)" : "", c.color().r(), Math.round( c.color().theta() ),
                              model.isInMix( c.ref().id() ) ? "Double-click: remove from mix" : "Double-click: add to mix" ) ;
    }

    @Override
    protected void paintComponent( Graphics g0 ) {
        Graphics2D g = (Graphics2D) g0.create() ;
        try {
            WheelGeometry geo = geometry() ;
            render( g, geo, layers ) ;
            locate.paint( g, geo ) ;
        }
        finally {
            g.dispose() ;
        }
    }

    private String idAt( MouseEvent e ) {
        return hits.hitId( geometry(), e.getX(), e.getY() ) ;
    }

    /** Drags carry the pressed colour to the mixing pane or the palette list. */
    private class DragOut extends TransferHandler {
        @Override
        public int getSourceActions( JComponent c ) {
            return COPY ;
        }

        @Override
        protected Transferable createTransferable( JComponent c ) {
            return pressedId == null ? null : new ColorTransfer( pressedId, ColourWheelComponent.this ) ;
        }
    }
}
