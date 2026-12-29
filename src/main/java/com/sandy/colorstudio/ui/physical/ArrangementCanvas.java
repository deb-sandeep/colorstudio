package com.sandy.colorstudio.ui.physical;

import com.sandy.colorstudio.core.palette.ColorRef ;
import com.sandy.colorstudio.core.physical.Arrangement ;
import com.sandy.colorstudio.core.physical.Arrangement.Puddle ;
import com.sandy.colorstudio.core.physical.PaletteDesign.Element ;
import com.sandy.colorstudio.core.physical.PaletteDesign.Kind ;
import com.sandy.colorstudio.model.StudioModel ;
import com.sandy.colorstudio.model.event.ModelEvent ;
import com.sandy.colorstudio.ui.common.ColorMenu ;
import com.sandy.colorstudio.ui.common.ColorTransfer ;

import javax.swing.AbstractAction ;
import javax.swing.JComponent ;
import javax.swing.JMenuItem ;
import javax.swing.KeyStroke ;
import javax.swing.SwingUtilities ;
import javax.swing.TransferHandler ;
import javax.swing.UIManager ;
import java.awt.BasicStroke ;
import java.awt.Color ;
import java.awt.Cursor ;
import java.awt.Dimension ;
import java.awt.Font ;
import java.awt.FontMetrics ;
import java.awt.Graphics ;
import java.awt.Graphics2D ;
import java.awt.Point ;
import java.awt.Shape ;
import java.awt.datatransfer.Transferable ;
import java.awt.dnd.DropTargetAdapter ;
import java.awt.dnd.DropTargetDropEvent ;
import java.awt.dnd.DropTargetEvent ;
import java.awt.event.ActionEvent ;
import java.awt.event.KeyEvent ;
import java.awt.event.MouseAdapter ;
import java.awt.event.MouseEvent ;
import java.awt.geom.AffineTransform ;
import java.awt.geom.Point2D ;
import java.awt.geom.Rectangle2D ;
import java.awt.image.BufferedImage ;
import java.util.ArrayList ;
import java.util.List ;
import java.util.TooManyListenersException ;

/**
 * One arrangement, drawn as the palette it is on, scaled to fit.
 *
 * Drop a colour (from the list or the wheel) on a well to fill it; the same
 * colour can go in any number of wells. Drop a mix on a mixing area to leave
 * a puddle. Drag paint to another well to move it (swapping with what is
 * there) or with Alt to put it in both; it also drags to the mixing pane.
 * Delete, or the right-click menu, empties a well.
 */
class ArrangementCanvas extends JComponent {

    private static final double MARGIN = 6 ;   // mm

    /** What is at a point: a well (maybe empty), or a puddle, or a bare spot of a mixing area. */
    record Spot( Element well, int puddle, Element mixing ) {}

    private final StudioModel model ;
    private final ColorMenu   menu ;
    private String arrangementId ;

    private Spot  picked ;       // the well or puddle last pressed: what Delete empties
    private Spot  dragged ;      // being dragged out of here
    private Shape dropTarget ;   // mm; outlined while a colour hovers over it
    private Point pressedAt ;

    ArrangementCanvas( StudioModel model ) {
        this.model = model ;
        this.menu  = new ColorMenu( model, false ) ;
        setFocusable( true ) ;
        setToolTipText( "" ) ;
        setMinimumSize( new Dimension( 120, 90 ) ) ;
        setPreferredSize( new Dimension( 380, 260 ) ) ;
        setTransferHandler( new Handler() ) ;
        clearHighlightWhenDragLeaves() ;

        model.addListener( e -> {
            if( e instanceof ModelEvent.SelectionChanged || e instanceof ModelEvent.SupplyLoaded ) repaint() ;
        } ) ;

        MouseAdapter mouse = new MouseAdapter() {
            @Override
            public void mousePressed( MouseEvent e ) {
                requestFocusInWindow() ;
                picked = spotAt( e.getPoint() ) ;
                ColorRef ref = refAt( picked ) ;
                if( ref != null ) model.setSelection( ref.id() ) ;
                pressedAt = ref != null && SwingUtilities.isLeftMouseButton( e ) && !e.isPopupTrigger() ? e.getPoint() : null ;
                popup( e ) ;
            }

            @Override
            public void mouseReleased( MouseEvent e ) {
                pressedAt = null ;
                popup( e ) ;
            }

            @Override
            public void mouseDragged( MouseEvent e ) {
                if( pressedAt == null || pressedAt.distance( e.getPoint() ) < 5 ) return ;
                pressedAt = null ;
                dragged = picked ;
                getTransferHandler().exportAsDrag( ArrangementCanvas.this, e, e.isAltDown() ? TransferHandler.COPY : TransferHandler.MOVE ) ;
            }

            @Override
            public void mouseMoved( MouseEvent e ) {
                setCursor( Cursor.getPredefinedCursor( refAt( spotAt( e.getPoint() ) ) != null ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR ) ) ;
            }

            private void popup( MouseEvent e ) {
                ColorRef ref = refAt( picked ) ;
                if( e.isPopupTrigger() && ref != null ) menu.show( ref.id(), ArrangementCanvas.this, e.getX(), e.getY(), itemsFor( picked ) ) ;
            }
        } ;
        addMouseListener( mouse ) ;
        addMouseMotionListener( mouse ) ;

        for( int key : new int[]{ KeyEvent.VK_DELETE, KeyEvent.VK_BACK_SPACE } ) {
            getInputMap( WHEN_FOCUSED ).put( KeyStroke.getKeyStroke( key, 0 ), "empty" ) ;
        }
        getActionMap().put( "empty", new AbstractAction() {
            @Override public void actionPerformed( ActionEvent e ) { empty( picked ) ; }
        } ) ;
    }

    /** Shows this arrangement of the active palette; null for none. */
    void show( String id ) {
        arrangementId = id ;
        picked  = null ;
        repaint() ;
    }

    private Arrangement arrangement() {
        return arrangementId == null ? null : model.getPalette().arrangement( arrangementId ).orElse( null ) ;
    }

    // ---------------- Editing ----------------

    private List<JMenuItem> itemsFor( Spot s ) {
        List<JMenuItem> items = new ArrayList<>() ;
        items.add( ColorMenu.item( s.well() != null ? "Empty this well" : "Wipe away this puddle", () -> empty( s ) ) ) ;
        if( s.well() == null ) {
            items.add( ColorMenu.item( "Bigger puddle",  () -> resizePuddle( s, 1.25 ) ) ) ;
            items.add( ColorMenu.item( "Smaller puddle", () -> resizePuddle( s, 0.8 ) ) ) ;
        }
        return items ;
    }

    private void empty( Spot s ) {
        Arrangement a = arrangement() ;
        if( a == null || refAt( s ) == null ) return ;
        if( s.well() != null ) model.putArrangement( "Empty well", a.withWell( s.well().id(), null ) ) ;
        else                   model.putArrangement( "Wipe puddle", a.withPuddle( s.puddle(), null ) ) ;
        picked = null ;
    }

    private void resizePuddle( Spot s, double factor ) {
        Arrangement a = arrangement() ;
        if( a == null || s.puddle() >= a.puddles().size() ) return ;
        Puddle p = a.puddles().get( s.puddle() ) ;
        model.putArrangement( "Resize puddle", a.withPuddle( s.puddle(), p.withRadius( p.radius() * factor ) ) ) ;
    }

    /**
     * Puts a colour where it was dropped.
     *
     * @param from where in this arrangement it was dragged from; null if from elsewhere
     * @param copy leave the paint where it came from as well
     * @return false if it can't go there
     */
    boolean drop( ColorRef ref, Point at, Spot from, boolean copy ) {
        Arrangement a  = arrangement() ;
        Spot        to = spotAt( at ) ;
        if( a == null || !accepts( ref, to ) ) return false ;
        Point2D mm = toMm( at ) ;

        if( to.well() != null ) {
            String well = to.well().id() ;
            if( from == null || copy )     model.placeOnArrangement( a.id(), ref, x -> x.withWell( well, ref ) ) ;
            else if( from.well() != null ) model.putArrangement( "Move " + model.displayName( ref ), a.withSwapped( from.well().id(), well ) ) ;
            else                           model.putArrangement( "Move " + model.displayName( ref ), a.withPuddle( from.puddle(), null ).withWell( well, ref ) ) ;
            return true ;
        }
        double r = Math.min( to.mixing().w(), to.mixing().h() ) * 0.2 ;
        if( from != null && from.well() == null ) {
            Puddle p = a.puddles().get( from.puddle() ).at( mm.getX(), mm.getY() ) ;
            model.putArrangement( copy ? "Copy puddle" : "Move puddle", copy ? a.withPuddle( p ) : a.withPuddle( from.puddle(), p ) ) ;
        }
        else {
            // From a well, the well keeps its paint: a puddle is a dab of it
            model.placeOnArrangement( a.id(), ref, x -> x.withPuddle( new Puddle( ref, mm.getX(), mm.getY(), r ) ) ) ;
        }
        return true ;
    }

    /** Any colour goes in a well; only mixes go on a mixing area. */
    private static boolean accepts( ColorRef ref, Spot s ) {
        return s != null && ( s.well() != null || ref instanceof ColorRef.MixRef ) ;
    }

    // ---------------- Geometry ----------------

    /** Millimetres to pixels: the whole palette, centred. */
    private AffineTransform transform() {
        Arrangement a = arrangement() ;
        Rectangle2D b = a == null ? new Rectangle2D.Double( 0, 0, 1, 1 ) : a.design().bounds() ;
        double w = b.getWidth() + 2 * MARGIN, h = b.getHeight() + 2 * MARGIN ;
        double s = Math.max( 0.01, Math.min( getWidth() / w, getHeight() / h ) ) ;
        AffineTransform t = AffineTransform.getTranslateInstance( getWidth() / 2.0, getHeight() / 2.0 ) ;
        t.scale( s, s ) ;
        t.translate( -b.getCenterX(), -b.getCenterY() ) ;
        return t ;
    }

    private Point2D toMm( Point p ) {
        try { return transform().inverseTransform( p, null ) ; }
        catch( java.awt.geom.NoninvertibleTransformException e ) { throw new IllegalStateException( e ) ; }
    }

    Spot spotAt( Point p ) {
        Arrangement a = arrangement() ;
        if( a == null ) return null ;
        Point2D mm = toMm( p ) ;
        double  x  = mm.getX(), y = mm.getY() ;
        Element well = a.design().at( Kind.WELL, x, y ).orElse( null ) ;
        if( well != null ) return new Spot( well, -1, null ) ;
        Element mixing = a.design().at( Kind.MIXING, x, y ).orElse( null ) ;
        if( mixing == null ) return null ;
        for( int i = a.puddles().size() - 1; i >= 0; i-- ) {
            Puddle q = a.puddles().get( i ) ;
            if( PaletteRenderer.puddleShape( q.x(), q.y(), q.radius() ).contains( x, y ) ) return new Spot( null, i, mixing ) ;
        }
        return new Spot( null, -1, mixing ) ;
    }

    private ColorRef refAt( Spot s ) {
        Arrangement a = arrangement() ;
        if( a == null || s == null ) return null ;
        if( s.well() != null ) return a.wells().get( s.well().id() ) ;
        return s.puddle() >= 0 && s.puddle() < a.puddles().size() ? a.puddles().get( s.puddle() ).ref() : null ;
    }

    @Override
    public String getToolTipText( MouseEvent e ) {
        Spot s = spotAt( e.getPoint() ) ;
        if( s == null ) return null ;
        ColorRef ref = refAt( s ) ;
        if( ref != null ) {
            return "<html><b>" + model.displayName( ref ) + "</b><br><small>Drag to move · Alt-drag to copy · Delete to "
                   + ( s.well() != null ? "empty the well" : "wipe it away" ) + "</small></html>" ;
        }
        return s.well() != null ? "Drop a colour here" : "Drop one of your mixes here" ;
    }

    // ---------------- Painting ----------------

    @Override
    protected void paintComponent( Graphics g0 ) {
        Arrangement a = arrangement() ;
        if( a == null ) return ;
        Graphics2D g = (Graphics2D) g0.create() ;
        try {
            AffineTransform t = transform() ;
            paint( g, a, t, model.getSelection() ) ;
            if( dropTarget != null ) ring( g, t.createTransformedShape( dropTarget ) ) ;
        }
        finally {
            g.dispose() ;
        }
    }

    /** An exported picture's longest side, in px. */
    private static final int    EXPORT_PX = 2400 ;
    /** An exported picture is laid out so that its narrowest well is this wide at the names' font size: names fit. */
    private static final double EXPORT_WELL_WIDTH = 92 ;

    /**
     * The arrangement being shown, as a picture on white, {@value #EXPORT_PX} px on its longest side
     * whatever size it is on screen, without the selection ring; null if none is shown.
     */
    BufferedImage picture() {
        Arrangement a = arrangement() ;
        if( a == null ) return null ;
        Rectangle2D b = a.design().bounds() ;
        double w = b.getWidth() + 2 * MARGIN, h = b.getHeight() + 2 * MARGIN ;

        double narrowest = a.design().ofKind( Kind.WELL ).stream().mapToDouble( x -> x.shape().getBounds2D().getWidth() ).min().orElse( 20 ) ;
        double layout    = EXPORT_WELL_WIDTH / Math.max( 1, narrowest ) ;   // layout px per mm
        double pxPerMm   = EXPORT_PX / Math.max( w, h ) ;

        BufferedImage img = new BufferedImage( (int)Math.round( w * pxPerMm ), (int)Math.round( h * pxPerMm ), BufferedImage.TYPE_INT_RGB ) ;
        Graphics2D    g   = img.createGraphics() ;
        try {
            g.setColor( Color.WHITE ) ;
            g.fillRect( 0, 0, img.getWidth(), img.getHeight() ) ;
            g.scale( pxPerMm / layout, pxPerMm / layout ) ;
            AffineTransform t = AffineTransform.getScaleInstance( layout, layout ) ;
            t.translate( MARGIN - b.getX(), MARGIN - b.getY() ) ;
            paint( g, a, t, null ) ;
        }
        finally {
            g.dispose() ;
        }
        return img ;
    }

    /**
     * @param t        millimetres to g's units
     * @param selected id of the colour to ring wherever it is; null for none
     */
    private void paint( Graphics2D g, Arrangement a, AffineTransform t, String selected ) {
        PaletteRenderer.hints( g ) ;
        Graphics2D mm = (Graphics2D) g.create() ;
        mm.transform( t ) ;
        PaletteRenderer.paint( mm, a.design() ) ;
        for( Element w : a.design().ofKind( Kind.WELL ) ) {
            ColorRef ref = a.wells().get( w.id() ) ;
            if( ref != null ) PaletteRenderer.paintWell( mm, w, colourOf( ref ) ) ;
        }
        for( Puddle p : a.puddles() ) {
            a.design().at( Kind.MIXING, p.x(), p.y() ).ifPresent( m ->
                    PaletteRenderer.paintPuddle( mm, m.shape(), PaletteRenderer.puddleShape( p.x(), p.y(), p.radius() ), colourOf( p.ref() ) ) ) ;
        }
        mm.dispose() ;

        for( Element w : a.design().ofKind( Kind.WELL ) ) {
            ColorRef ref = a.wells().get( w.id() ) ;
            if( ref == null ) continue ;
            paintName( g, model.displayName( ref ), t.createTransformedShape( w.shape() ).getBounds2D(), PaletteRenderer.inkOn( colourOf( ref ) ) ) ;
            if( ref.id().equals( selected ) ) ring( g, t.createTransformedShape( w.shape() ) ) ;
        }
        for( Puddle p : a.puddles() ) {
            if( p.ref().id().equals( selected ) ) {
                ring( g, t.createTransformedShape( PaletteRenderer.puddleShape( p.x(), p.y(), p.radius() ) ) ) ;
            }
        }
    }

    private Color colourOf( ColorRef ref ) {
        return model.resolve( ref ).map( c -> c.rgb().toAwtColor() ).orElse( Color.GRAY ) ;
    }

    /** A ring that shows on any paint: accent colour with a white line inside it. */
    private static void ring( Graphics2D g, Shape s ) {
        g.setStroke( new BasicStroke( 4.5f ) ) ;
        g.setColor( Color.WHITE ) ;
        g.draw( s ) ;
        g.setStroke( new BasicStroke( 2.4f ) ) ;
        Color accent = UIManager.getColor( "Component.focusColor" ) ;
        g.setColor( accent == null ? Color.BLUE : new Color( accent.getRGB() ).darker() ) ;
        g.draw( s ) ;
    }

    /** The colour's name along the foot of its well, on up to two lines, if the well is big enough to read it. */
    private void paintName( Graphics2D g, String name, Rectangle2D b, Color ink ) {
        Font base = UIManager.getFont( "Label.font" ) ;
        g.setFont( base.deriveFont( base.getSize2D() - 3f ) ) ;
        FontMetrics fm = g.getFontMetrics() ;
        double max = b.getWidth() - 10 ;
        if( max < 34 || b.getHeight() < fm.getHeight() * 2 ) return ;
        List<String> lines = new ArrayList<>() ;
        String line = "" ;
        for( String word : name.split( " " ) ) {
            String longer = line.isEmpty() ? word : line + " " + word ;
            if( line.isEmpty() || fm.stringWidth( longer ) <= max ) line = longer ;
            else { lines.add( line ) ; line = word ; }
        }
        lines.add( line ) ;
        if( lines.size() > 2 ) lines = List.of( lines.get( 0 ), lines.get( 1 ) + "…" ) ;
        g.setColor( ink ) ;
        double y = b.getMaxY() - 7 - ( lines.size() - 1 ) * fm.getHeight() ;
        for( String l : lines ) {
            while( l.length() > 2 && fm.stringWidth( l ) > max ) l = l.substring( 0, l.length() - 2 ) + "…" ;
            g.drawString( l, (float)( b.getCenterX() - fm.stringWidth( l ) / 2.0 ), (float) y ) ;
            y += fm.getHeight() ;
        }
    }

    // ---------------- Drag and drop ----------------

    private void highlight( Shape s ) {
        if( s == dropTarget ) return ;
        dropTarget = s ;
        repaint() ;
    }

    private void clearHighlightWhenDragLeaves() {
        if( getDropTarget() == null ) return ;   // headless
        try {
            getDropTarget().addDropTargetListener( new DropTargetAdapter() {
                @Override public void dragExit( DropTargetEvent e )   { highlight( null ) ; }
                @Override public void drop( DropTargetDropEvent e )   { highlight( null ) ; }
            } ) ;
        }
        catch( TooManyListenersException ignored ) {
            // only the highlight is lost
        }
    }

    private class Handler extends TransferHandler {

        @Override
        public int getSourceActions( JComponent c ) {
            return COPY_OR_MOVE ;
        }

        @Override
        protected Transferable createTransferable( JComponent c ) {
            ColorRef ref = refAt( dragged ) ;
            return ref == null ? null : new ColorTransfer( ref.id(), ArrangementCanvas.this ) ;
        }

        @Override
        protected void exportDone( JComponent source, Transferable data, int action ) {
            dragged = null ;
            highlight( null ) ;
        }

        @Override
        public boolean canImport( TransferSupport s ) {
            if( !s.isDrop() || !ColorTransfer.canImport( s ) ) return false ;
            Spot   spot = spotAt( s.getDropLocation().getDropPoint() ) ;
            String id   = ColorTransfer.idFrom( s ) ;
            boolean ok  = spot != null && ( id == null || accepts( ColorRef.of( id ), spot ) ) ;
            highlight( !ok ? null : spot.well() != null ? spot.well().shape() : spot.mixing().shape() ) ;
            return ok ;
        }

        @Override
        public boolean importData( TransferSupport s ) {
            String  id   = ColorTransfer.idFrom( s ) ;
            boolean here = ColorTransfer.dragSource() == ArrangementCanvas.this ;
            highlight( null ) ;
            return id != null && drop( ColorRef.of( id ), s.getDropLocation().getDropPoint(), here ? dragged : null,
                                       s.getDropAction() == COPY ) ;
        }
    }
}
