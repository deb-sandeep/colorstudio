package com.sandy.colorstudio.ui.physical;

import com.sandy.colorstudio.core.physical.PaletteDesign ;
import com.sandy.colorstudio.core.physical.PaletteDesign.Element ;
import com.sandy.colorstudio.core.physical.PaletteDesign.Form ;
import com.sandy.colorstudio.core.physical.PaletteDesign.Kind ;
import com.sandy.colorstudio.core.physical.PaletteDesign.Photo ;

import javax.swing.JComponent ;
import javax.swing.SwingUtilities ;
import javax.swing.UIManager ;
import java.awt.AlphaComposite ;
import java.awt.BasicStroke ;
import java.awt.Color ;
import java.awt.Cursor ;
import java.awt.Dimension ;
import java.awt.Graphics ;
import java.awt.Graphics2D ;
import java.awt.Point ;
import java.awt.Shape ;
import java.awt.Toolkit ;
import java.awt.event.MouseAdapter ;
import java.awt.event.MouseEvent ;
import java.awt.event.MouseWheelEvent ;
import java.awt.geom.AffineTransform ;
import java.awt.geom.Ellipse2D ;
import java.awt.geom.Line2D ;
import java.awt.geom.Point2D ;
import java.awt.geom.Rectangle2D ;
import java.awt.image.BufferedImage ;
import java.util.ArrayList ;
import java.util.EnumMap ;
import java.util.LinkedHashSet ;
import java.util.List ;
import java.util.Map ;
import java.util.OptionalDouble ;
import java.util.Set ;
import java.util.function.Consumer ;
import java.util.function.DoubleConsumer ;

/**
 * The designer's drawing area. Parts are drawn, moved, resized and turned
 * here with the mouse; every finished drag is one undo step in the
 * {@link DesignEditor}. Scroll zooms at the pointer; the middle button or
 * Alt + drag pans.
 *
 * Shift- or ⌘/Ctrl-click adds a part to the selection or takes it out, over
 * any handles, and also while a drawing tool is chosen. Dragging on the slab
 * or on nothing draws a selection box; a selected slab moves by the knob in
 * its middle.
 *
 * Crosshairs follow the pointer across the whole drawing. They, and parts
 * being moved or resized, snap to the sides and centres of the other parts;
 * a line snapped to is shown in the accent colour.
 */
class DesignerCanvas extends JComponent {

    enum Tool { SELECT, BODY, WELL, MIXING, HOLE, MOVE_PHOTO, MEASURE_PHOTO }

    private enum Drag { NONE, MOVE, RESIZE, ROTATE, MARQUEE, DRAW, PAN, PHOTO, MEASURE }

    private static final double SNAP_PX = 6 ;      // how near a line pulls, px
    private static final Color  INK    = new Color( 0x0B1B33 ) ;   // outlines and crosshairs, over any photo
    private static final Color  SEVERAL = new Color( 0xD9480F ) ;  // outlines while several parts are selected
    private static final double HANDLE = 4.5 ;     // half a handle, px
    private static final double KNOB   = 11 ;      // radius of a slab's move knob, px
    private static final int    ADD_KEY = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx() ;   // ⌘ on a Mac, else Ctrl
    private static final float  EDGE   = 6 ;       // how near a body's edge takes hold of it, px
    private static final double ROTATE_ARM = 24 ;  // px above the part

    private final DesignEditor editor ;
    private final Map<Kind, Element> last = new EnumMap<>( Kind.class ) ;   // the part of each kind last drawn or changed
    private PaletteDesign seen ;                // the design when last looked at for changes

    private Tool    tool = Tool.SELECT ;
    private boolean snap = true ;
    private boolean snapToParts = true ;
    private double  photoMix = 0.5 ;            // 0: only the design, 1: only the photo
    private BufferedImage photo ;               // as read, before its turns
    private Consumer<Tool>  toolListener = t -> {} ;
    private DoubleConsumer  measured     = d -> {} ;
    private Runnable        beforePress  = () -> {} ;

    private double scale = 3, originX, originY ;   // px per mm; the view's top left, mm
    private boolean fitted ;

    private Drag          drag = Drag.NONE ;
    private Point         pressPx ;
    private Point2D       press, now ;          // mm
    private PaletteDesign before ;
    private Element       grabbed ;             // the part being resized or turned, as it was
    private int           hx, hy ;
    private boolean       moved ;
    private boolean       adding ;              // this press adds to the selection

    private Point2D       cross ;               // where the crosshairs are, mm; null when the pointer is away
    private Point2D       pressCross ;          // the crosshairs when the button went down: where a drawn part starts
    private boolean       onX, onY ;            // the vertical / horizontal line is snapped to a part

    DesignerCanvas( DesignEditor editor ) {
        this.editor = editor ;
        setPreferredSize( new Dimension( 820, 600 ) ) ;
        setMinimumSize( new Dimension( 300, 240 ) ) ;
        setFocusable( true ) ;
        seen = editor.design() ;
        for( Element e : seen.elements() ) last.put( e.kind(), e ) ;
        editor.addListener( () -> {
            followChanges() ;
            repaint() ;
        } ) ;

        MouseAdapter mouse = new MouseAdapter() {
            @Override public void mousePressed( MouseEvent e )           { beforePress.run() ; requestFocusInWindow() ; aim( e.getPoint() ) ; press( e ) ; }
            @Override public void mouseDragged( MouseEvent e )           { drag( e ) ; }
            @Override public void mouseReleased( MouseEvent e )          { release( e ) ; }
            @Override public void mouseMoved( MouseEvent e )             { showCursor( e ) ; aim( e.getPoint() ) ; }
            @Override public void mouseExited( MouseEvent e )            { if( drag == Drag.NONE ) { cross = null ; repaint() ; } }
            @Override public void mouseWheelMoved( MouseWheelEvent e )   { zoom( Math.pow( 1.1, -e.getPreciseWheelRotation() ), e.getPoint() ) ; }
        } ;
        addMouseListener( mouse ) ;
        addMouseMotionListener( mouse ) ;
        addMouseWheelListener( mouse ) ;
    }

    // ---------------- Settings ----------------

    Tool getTool()                                 { return tool ; }
    void setToolListener( Consumer<Tool> l )       { toolListener = l ; }
    /** Told the measured length (mm at the photo's present size) after a drag with Measure. */
    void setMeasured( DoubleConsumer l )           { measured = l ; }
    /** Run before each press changes anything, e.g. to take in a number still being typed for the selected part. */
    void setBeforePress( Runnable r )              { beforePress = r ; }
    void setSnap( boolean s )                      { snap = s ; }
    void setSnapToParts( boolean s )               { snapToParts = s ; }
    void setPhotoMix( double m )                   { photoMix = m ; repaint() ; }
    void setPhotoImage( BufferedImage img )        { photo = img ; repaint() ; }

    void setTool( Tool t ) {
        tool = t ;
        toolListener.accept( t ) ;
        repaint() ;
    }

    /** The kind of part the tool draws; null if it doesn't draw. */
    Kind drawing() {
        switch( tool ) {
            case BODY: case WELL: case MIXING: case HOLE: return Kind.valueOf( tool.name() ) ;
            default:                                      return null ;
        }
    }

    /** The part a plain click adds, wherever it is; a drawn one has its shape. */
    Element next( Kind kind ) {
        Element e = last.get( kind ) ;
        return e != null ? e : Element.of( kind, kind == Kind.HOLE ? Form.OVAL : Form.RECTANGLE, 0, 0, 24, 24, kind == Kind.BODY ? 8 : 3 ) ;
    }

    /** Sets the shape of the parts drawn from now on, leaving those there as they are. */
    void setNextForm( Kind kind, Form form ) {
        last.put( kind, next( kind ).withForm( form ) ) ;
        repaint() ;
    }

    /** Parts drawn next take after a selected part that is new or has changed shape, size or angle. */
    private void followChanges() {
        PaletteDesign was = seen ;
        seen = editor.design() ;
        if( seen == was ) return ;
        for( Element e : editor.selection() ) {
            Element old = was.element( e.id() ).orElse( null ) ;
            if( old == null || !old.at( e.x(), e.y() ).equals( e ) ) last.put( e.kind(), e ) ;
        }
    }

    /** Shows the whole design (and photo) with a margin. */
    void fit() {
        Rectangle2D b = editor.design().bounds() ;
        Rectangle2D p = photoBounds() ;
        if( p != null ) b = b.isEmpty() ? p : b.createUnion( p ) ;
        if( b.isEmpty() ) b = new Rectangle2D.Double( 0, 0, 200, 140 ) ;
        if( getWidth() == 0 || getHeight() == 0 ) return ;
        scale   = Math.max( 0.2, Math.min( ( getWidth() - 60 ) / b.getWidth(), ( getHeight() - 60 ) / b.getHeight() ) ) ;
        originX = b.getCenterX() - getWidth()  / ( 2 * scale ) ;
        originY = b.getCenterY() - getHeight() / ( 2 * scale ) ;
        fitted  = true ;
        repaint() ;
    }

    private void zoom( double factor, Point at ) {
        Point2D fixed = toMm( at ) ;
        scale   = Math.max( 0.3, Math.min( 40, scale * factor ) ) ;
        originX = fixed.getX() - at.x / scale ;
        originY = fixed.getY() - at.y / scale ;
        repaint() ;
    }

    private Point2D toMm( Point p ) {
        return new Point2D.Double( originX + p.x / scale, originY + p.y / scale ) ;
    }

    private Point2D toPx( double x, double y ) {
        return new Point2D.Double( ( x - originX ) * scale, ( y - originY ) * scale ) ;
    }

    private double snapped( double mm ) {
        return snap ? Math.round( mm ) : mm ;
    }

    // ---------------- Snapping ----------------

    /** Puts the crosshairs at a point, on a nearby line of another part if there is one. */
    private void aim( Point p ) {
        aim( toMm( p ), List.of() ) ;
    }

    private void aim( Point2D mm, List<Element> except ) {
        boolean photoTool = tool == Tool.MOVE_PHOTO || tool == Tool.MEASURE_PHOTO ;
        OptionalDouble lx = photoTool ? OptionalDouble.empty() : line( true,  mm.getX(), except ) ;
        OptionalDouble ly = photoTool ? OptionalDouble.empty() : line( false, mm.getY(), except ) ;
        onX   = lx.isPresent() ;
        onY   = ly.isPresent() ;
        cross = photoTool ? mm : new Point2D.Double( lx.orElse( snapped( mm.getX() ) ), ly.orElse( snapped( mm.getY() ) ) ) ;
        repaint() ;
    }

    /** A line of another part near enough to a position to snap to. */
    private OptionalDouble line( boolean across, double at, List<Element> except ) {
        if( !snapToParts ) return OptionalDouble.empty() ;
        List<Element> others = editor.design().elements().stream()
                .filter( e -> except.stream().noneMatch( x -> x.id().equals( e.id() ) ) ).toList() ;
        return DesignEditor.nearestLine( others, across, at, SNAP_PX / scale ) ;
    }

    /**
     * How far to move parts along one axis: so that a side or centre of the
     * box around them meets a line of another part, else in whole millimetres.
     * Leaves the line met in {@link #cross}.
     */
    private double snappedMove( List<Element> moving, Rectangle2D box, boolean across, double by ) {
        double lo = across ? box.getMinX() : box.getMinY(), hi = across ? box.getMaxX() : box.getMaxY() ;
        double best = Double.NaN, met = 0 ;
        for( double side : new double[]{ lo, ( lo + hi ) / 2, hi } ) {
            OptionalDouble l = line( across, side + by, moving ) ;
            if( l.isPresent() && !( Math.abs( l.getAsDouble() - side - by ) >= Math.abs( best - by ) ) ) {
                best = l.getAsDouble() - side ;
                met  = l.getAsDouble() ;
            }
        }
        boolean on = !Double.isNaN( best ) ;
        if( across ) { onX = on ; cross = new Point2D.Double( met, cross.getY() ) ; }
        else         { onY = on ; cross = new Point2D.Double( cross.getX(), met ) ; }
        return on ? best : snapped( by ) ;
    }

    // ---------------- Mouse ----------------

    private void press( MouseEvent e ) {
        if( drag != Drag.NONE ) return ;
        pressPx = e.getPoint() ;
        press   = now = toMm( pressPx ) ;
        pressCross = cross ;
        before  = editor.design() ;
        moved   = false ;
        adding  = false ;
        if( SwingUtilities.isMiddleMouseButton( e ) || e.isAltDown() && SwingUtilities.isLeftMouseButton( e ) ) { drag = Drag.PAN ; return ; }
        if( !SwingUtilities.isLeftMouseButton( e ) ) return ;

        if( adds( e ) && tool != Tool.SELECT && tool != Tool.MOVE_PHOTO && tool != Tool.MEASURE_PHOTO ) {
            Element hit = hit( press ) ;
            if( hit != null && hit.kind() != Kind.BODY ) setTool( Tool.SELECT ) ;   // picking parts, not drawing
        }
        switch( tool ) {
            case MOVE_PHOTO:    drag = before.photo() == null ? Drag.NONE : Drag.PHOTO ;   return ;
            case MEASURE_PHOTO: drag = before.photo() == null ? Drag.NONE : Drag.MEASURE ; return ;
            case SELECT:        pressSelect( e ) ; return ;
            default:            drag = Drag.DRAW ;
        }
    }

    private void pressSelect( MouseEvent e ) {
        if( adds( e ) ) {      // before the handles: they reach over the neighbouring parts
            adding = true ;
            drag   = Drag.MARQUEE ;
            return ;
        }
        if( grabHandle( pressPx ) ) return ;
        Element hit = hit( press ) ;
        if( grabBodyEdge( pressPx ) ) {
            editor.select( List.of( grabbed.id() ) ) ;
            return ;
        }
        // A body lies under everything: dragging on it draws a selection box, unless it is one of several selected
        if( hit == null || hit.kind() == Kind.BODY && !movesFromInside( hit ) ) {
            drag = Drag.MARQUEE ;
            return ;
        }
        if( !editor.isSelected( hit.id() ) ) editor.select( List.of( hit.id() ) ) ;
        drag = Drag.MOVE ;
    }

    private static boolean adds( MouseEvent e ) {
        return e.isShiftDown() || ( e.getModifiersEx() & ADD_KEY ) != 0 ;
    }

    private boolean movesFromInside( Element body ) {
        return editor.isSelected( body.id() ) && editor.selection().size() > 1 ;
    }

    private void drag( MouseEvent e ) {
        if( drag == Drag.NONE ) return ;
        if( !moved && pressPx.distance( e.getPoint() ) < 3 ) return ;
        moved = true ;
        if( drag == Drag.PAN ) {
            originX -= ( e.getX() - pressPx.x ) / scale ;
            originY -= ( e.getY() - pressPx.y ) / scale ;
            pressPx = e.getPoint() ;
            repaint() ;
            return ;
        }
        now = toMm( e.getPoint() ) ;
        double dx = now.getX() - press.getX(), dy = now.getY() - press.getY() ;
        switch( drag ) {
            case MOVE: {
                List<Element> moving = before.elements().stream().filter( p -> editor.isSelected( p.id() ) ).toList() ;
                Rectangle2D box = DesignEditor.boundsOf( moving ) ;
                double sx = snappedMove( moving, box, true, dx ), sy = snappedMove( moving, box, false, dy ) ;
                editor.preview( before.withElements( before.elements().stream()
                        .map( p -> editor.isSelected( p.id() ) ? p.movedBy( sx, sy ) : p ).toList() ) ) ;
                break ;
            }
            case RESIZE: {
                boolean upright = grabbed.rotation() % 90 == 0 ;   // a slanted side can't lie on a line
                aim( now, List.of( grabbed ) ) ;
                boolean sideways = grabbed.rotation() % 180 != 0 ;
                onX &= upright && ( sideways ? hy : hx ) != 0 ;
                onY &= upright && ( sideways ? hx : hy ) != 0 ;
                editor.preview( replaced( DesignEditor.resized( grabbed, hx, hy, onX ? cross.getX() : now.getX(), onY ? cross.getY() : now.getY(),
                                                                snap && !( sideways ? onY : onX ), snap && !( sideways ? onX : onY ) ) ) ) ;
                break ;
            }
            case ROTATE: {
                double a = Math.toDegrees( Math.atan2( now.getX() - grabbed.x(), grabbed.y() - now.getY() ) ) ;
                editor.preview( replaced( grabbed.withRotation( snap ? Math.round( a / 5 ) * 5 : a ) ) ) ;
                break ;
            }
            case PHOTO: {
                Photo p = before.photo() ;
                editor.preview( before.withPhoto( new Photo( p.path(), p.x() + dx, p.y() + dy, p.width(), p.turns() ) ) ) ;
                break ;
            }
            default:
                aim( e.getPoint() ) ;   // a box or line being drawn
        }
    }

    private void release( MouseEvent e ) {
        Drag was = drag ;
        drag = Drag.NONE ;
        switch( was ) {
            case MOVE: case RESIZE: case ROTATE: case PHOTO:
                editor.commit() ;
                if( !moved && was != Drag.PHOTO ) {   // a plain click: on one of several, or on a part under a handle
                    Element hit = hit( press ) ;
                    if( hit != null && ( was == Drag.MOVE || hit.kind() != Kind.BODY ) ) editor.select( List.of( hit.id() ) ) ;
                }
                break ;
            case MARQUEE:
                if( moved ) selectInside( box() ) ;
                else {
                    Element hit = hit( press ) ;
                    if( !adding )          editor.select( hit == null ? List.of() : List.of( hit.id() ) ) ;
                    else if( hit != null ) editor.toggle( hit.id() ) ;
                }
                break ;
            case DRAW:
                draw() ;
                break ;
            case MEASURE:
                if( moved ) measured.accept( press.distance( now ) ) ;
                break ;
            default:
        }
        aim( e.getPoint() ) ;
    }

    /** Selects the parts the box touches. A slab counts only if it is all inside, with nothing else in the box. */
    private void selectInside( Rectangle2D box ) {
        Set<String> ids = new LinkedHashSet<>() ;
        if( adding ) editor.selection().forEach( p -> ids.add( p.id() ) ) ;
        List<Element> parts = editor.design().elements() ;
        List<Element> on = parts.stream().filter( p -> p.kind() != Kind.BODY && p.shape().intersects( box ) ).toList() ;
        if( on.isEmpty() ) on = parts.stream().filter( p -> p.kind() == Kind.BODY && box.contains( p.bounds() ) ).toList() ;
        on.forEach( p -> ids.add( p.id() ) ) ;
        editor.select( ids ) ;
    }

    /** Adds the part just drawn; a plain click adds one like the last of its kind. */
    private void draw() {
        Element made ;
        if( moved ) {
            Rectangle2D b = snappedBox() ;
            boolean circle = next( drawing() ).form() == Form.CIRCLE ;      // needs only one side
            double  least  = circle ? Math.max( b.getWidth(), b.getHeight() ) : Math.min( b.getWidth(), b.getHeight() ) ;
            if( least < PaletteDesign.MIN_SIZE ) return ;
            made = drawn() ;
        }
        else made = next( drawing() ).copy().at( pressCross.getX(), pressCross.getY() ) ;
        editor.add( List.of( made ) ) ;
    }

    private Rectangle2D box() {
        Rectangle2D r = new Rectangle2D.Double() ;
        r.setFrameFromDiagonal( press, now ) ;
        return r ;
    }

    private Rectangle2D snappedBox() {
        Rectangle2D r = new Rectangle2D.Double() ;
        r.setFrameFromDiagonal( pressCross, cross ) ;
        return r ;
    }

    /** The part being drawn. A circle is as wide as the longer side of the drag, away from where it began. */
    private Element drawn() {
        Rectangle2D b = snappedBox() ;
        Element like = next( drawing() ) ;
        double w = b.getWidth(), h = b.getHeight(), x = b.getCenterX(), y = b.getCenterY() ;
        if( like.form() == Form.CIRCLE ) {
            w = h = Math.max( w, h ) ;
            x = pressCross.getX() + ( cross.getX() < pressCross.getX() ? -w : w ) / 2 ;
            y = pressCross.getY() + ( cross.getY() < pressCross.getY() ? -h : h ) / 2 ;
        }
        return Element.of( like.kind(), like.form(), x, y, w, h, like.corner() ) ;
    }

    private PaletteDesign replaced( Element e ) {
        return before.withElements( before.elements().stream().map( p -> p.id().equals( e.id() ) ? e : p ).toList() ) ;
    }

    /** The part at a point: wells and holes over mixing areas over bodies. */
    private Element hit( Point2D p ) {
        for( Kind k : new Kind[]{ Kind.WELL, Kind.HOLE, Kind.MIXING, Kind.BODY } ) {
            Element e = editor.design().at( k, p.getX(), p.getY() ).orElse( null ) ;
            if( e != null ) return e ;
        }
        return null ;
    }

    // ---------------- Handles ----------------

    private Element single() {
        List<Element> s = editor.selection() ;
        return s.size() == 1 && tool == Tool.SELECT ? s.get( 0 ) : null ;
    }

    /** A point of the part's own box, in px. fx, fy: −1 .. 1 from the centre. */
    private Point2D onBox( Element e, double fx, double fy, double upPx ) {
        Point2D c = toPx( e.x(), e.y() ) ;
        AffineTransform t = AffineTransform.getRotateInstance( Math.toRadians( e.rotation() ), c.getX(), c.getY() ) ;
        return t.transform( new Point2D.Double( c.getX() + fx * e.w() * scale / 2, c.getY() + fy * e.h() * scale / 2 - upPx ), null ) ;
    }

    private boolean grabHandle( Point p ) {
        Element e = single() ;
        if( e == null ) return false ;
        grabbed = e ;
        if( onBox( e, 0, -1, ROTATE_ARM ).distance( p ) <= HANDLE + 4 ) {
            drag = Drag.ROTATE ;
            return true ;
        }
        if( e.kind() == Kind.BODY && onBox( e, 0, 0, 0 ).distance( p ) <= KNOB + 2 ) {
            drag = Drag.MOVE ;
            return true ;
        }
        for( int y = -1; y <= 1; y++ ) {
            for( int x = -1; x <= 1; x++ ) {
                if( ( x != 0 || y != 0 ) && onBox( e, x, y, 0 ).distance( p ) <= HANDLE + 3 ) {
                    hx = x ;
                    hy = y ;
                    drag = Drag.RESIZE ;
                    return true ;
                }
            }
        }
        return false ;
    }

    /** Takes hold of a body's edge or corner, selected or not, unless another part is there. */
    private boolean grabBodyEdge( Point p ) {
        Element over = hit( toMm( p ) ) ;
        if( over != null && over.kind() != Kind.BODY ) return false ;
        List<Element> bodies = editor.design().ofKind( Kind.BODY ) ;
        for( int i = bodies.size() - 1; i >= 0; i-- ) {
            Element e = bodies.get( i ) ;
            Shape edge = new BasicStroke( 2 * EDGE ).createStrokedShape( onScreen( e.shape() ) ) ;
            if( !edge.contains( p ) ) continue ;
            // Which side: where the pointer is in the part's own frame, −1 .. 1 from its centre
            Point2D c = toPx( e.x(), e.y() ) ;
            Point2D q = AffineTransform.getRotateInstance( -Math.toRadians( e.rotation() ), c.getX(), c.getY() ).transform( p, null ) ;
            double fx = ( q.getX() - c.getX() ) / ( e.w() * scale / 2 ), fy = ( q.getY() - c.getY() ) / ( e.h() * scale / 2 ) ;
            double corner = e.form() != Form.RECTANGLE ? 0.5 : 0.88 ;
            hx = Math.abs( fx ) >= Math.min( corner, Math.abs( fy ) ) ? (int) Math.signum( fx ) : 0 ;
            hy = Math.abs( fy ) >= Math.min( corner, Math.abs( fx ) ) ? (int) Math.signum( fy ) : 0 ;
            grabbed = e ;
            drag    = Drag.RESIZE ;
            return true ;
        }
        return false ;
    }

    private void showCursor( MouseEvent e ) {
        int c = Cursor.DEFAULT_CURSOR ;
        if( tool == Tool.MOVE_PHOTO ) c = Cursor.MOVE_CURSOR ;
        else if( tool != Tool.SELECT ) c = Cursor.CROSSHAIR_CURSOR ;
        else {
            boolean onHandle = grabHandle( e.getPoint() ) || grabBodyEdge( e.getPoint() ) ;   // only to ask: nothing is pressed
            drag = Drag.NONE ;
            Element hit = hit( toMm( e.getPoint() ) ) ;
            if( onHandle ) c = Cursor.HAND_CURSOR ;
            else if( hit != null && ( hit.kind() != Kind.BODY || movesFromInside( hit ) ) ) c = Cursor.MOVE_CURSOR ;
        }
        setCursor( Cursor.getPredefinedCursor( c ) ) ;
    }

    // ---------------- Painting ----------------

    private Rectangle2D photoBounds() {
        Photo p = editor.design().photo() ;
        if( p == null || photo == null ) return null ;
        double ratio = p.turns() % 2 == 0 ? (double) photo.getHeight() / photo.getWidth() : (double) photo.getWidth() / photo.getHeight() ;
        return new Rectangle2D.Double( p.x(), p.y(), p.width(), p.width() * ratio ) ;
    }

    @Override
    protected void paintComponent( Graphics g0 ) {
        if( !fitted ) fit() ;
        Graphics2D g = (Graphics2D) g0.create() ;
        try {
            PaletteRenderer.hints( g ) ;
            g.setColor( UIManager.getColor( "TextField.background" ) ) ;
            g.fillRect( 0, 0, getWidth(), getHeight() ) ;
            paintGrid( g ) ;

            Graphics2D mm = (Graphics2D) g.create() ;
            mm.scale( scale, scale ) ;
            mm.translate( -originX, -originY ) ;
            Rectangle2D pb = photoBounds() ;
            if( pb != null ) {
                paintPhoto( mm, pb ) ;
                mm.setComposite( AlphaComposite.SrcOver.derive( (float)( 1 - photoMix ) ) ) ;
            }
            PaletteRenderer.paint( mm, editor.design() ) ;
            mm.dispose() ;

            Color accent = accent() ;
            boolean several = editor.selection().size() > 1 ;
            for( Element e : editor.design().elements() ) {
                boolean sel = editor.isSelected( e.id() ) ;
                if( !sel && pb == null ) continue ;
                line( g, onScreen( e.shape() ), !sel ? INK : several ? SEVERAL : accent.darker(), sel && !several ? 2.6f : 1.8f ) ;
            }
            if( several ) paintReference( g ) ;
            paintCross( g, accent ) ;
            if( single() != null ) paintHandles( g, single(), accent ) ;
            paintDrag( g, accent ) ;
        }
        finally {
            g.dispose() ;
        }
    }

    /** A line with a pale edge, so it shows on dark and light parts of a photo. */
    private static void line( Graphics2D g, Shape s, Color c, float width ) {
        g.setColor( new Color( 255, 255, 255, 150 ) ) ;
        g.setStroke( new BasicStroke( width + 2 ) ) ;
        g.draw( s ) ;
        g.setColor( c ) ;
        g.setStroke( new BasicStroke( width ) ) ;
        g.draw( s ) ;
    }

    /** A dot in the middle of the part the others are made the size of. */
    private void paintReference( Graphics2D g ) {
        Element r = editor.reference() ;
        Point2D c = toPx( r.x(), r.y() ) ;
        Shape dot = new Ellipse2D.Double( c.getX() - 3.5, c.getY() - 3.5, 7, 7 ) ;
        line( g, dot, SEVERAL, 1f ) ;
        g.fill( dot ) ;
    }

    /** The crosshairs right across the drawing; while parts are moved, only the lines they have met. */
    private void paintCross( Graphics2D g, Color accent ) {
        if( cross == null || drag == Drag.PAN || drag == Drag.ROTATE || drag == Drag.PHOTO ) return ;
        boolean onlyMet = drag == Drag.MOVE ;
        Point2D p = toPx( cross.getX(), cross.getY() ) ;
        if( onX || !onlyMet ) crossLine( g, new Line2D.Double( p.getX(), 0, p.getX(), getHeight() ), onX, accent ) ;
        if( onY || !onlyMet ) crossLine( g, new Line2D.Double( 0, p.getY(), getWidth(), p.getY() ), onY, accent ) ;
    }

    private static void crossLine( Graphics2D g, Line2D l, boolean met, Color accent ) {
        if( met ) line( g, l, accent, 1.6f ) ;
        else {
            Color c = UIManager.getColor( "Label.foreground" ) ;
            g.setColor( new Color( c.getRed(), c.getGreen(), c.getBlue(), 130 ) ) ;
            g.setStroke( new BasicStroke( 1f ) ) ;
            g.draw( l ) ;
        }
    }

    private static Color accent() {
        Color c = UIManager.getColor( "Component.accentColor" ) ;
        return c != null ? new Color( c.getRGB() ) : new Color( 0x2675BF ) ;
    }

    private Shape onScreen( Shape mm ) {
        AffineTransform t = AffineTransform.getScaleInstance( scale, scale ) ;
        t.translate( -originX, -originY ) ;
        return t.createTransformedShape( mm ) ;
    }

    /** A line every centimetre. */
    private void paintGrid( Graphics2D g ) {
        Color line = UIManager.getColor( "Component.borderColor" ) ;
        g.setColor( new Color( line.getRed(), line.getGreen(), line.getBlue(), 90 ) ) ;
        g.setStroke( new BasicStroke( 1f ) ) ;
        double step = scale < 1 ? 50 : 10 ;
        for( double x = Math.ceil( originX / step ) * step; ( x - originX ) * scale < getWidth(); x += step ) {
            g.draw( new Line2D.Double( ( x - originX ) * scale, 0, ( x - originX ) * scale, getHeight() ) ) ;
        }
        for( double y = Math.ceil( originY / step ) * step; ( y - originY ) * scale < getHeight(); y += step ) {
            g.draw( new Line2D.Double( 0, ( y - originY ) * scale, getWidth(), ( y - originY ) * scale ) ) ;
        }
    }

    private void paintPhoto( Graphics2D g, Rectangle2D b ) {
        int turns = editor.design().photo().turns() ;
        AffineTransform t = AffineTransform.getTranslateInstance( b.getCenterX(), b.getCenterY() ) ;
        double s = b.getWidth() / ( turns % 2 == 0 ? photo.getWidth() : photo.getHeight() ) ;
        t.scale( s, s ) ;
        t.quadrantRotate( turns ) ;
        t.translate( -photo.getWidth() / 2.0, -photo.getHeight() / 2.0 ) ;
        g.drawImage( photo, t, null ) ;
    }

    private void paintHandles( Graphics2D g, Element e, Color accent ) {
        List<Point2D> at = new ArrayList<>() ;
        for( int y = -1; y <= 1; y++ ) for( int x = -1; x <= 1; x++ ) if( x != 0 || y != 0 ) at.add( onBox( e, x, y, 0 ) ) ;
        Point2D top = onBox( e, 0, -1, 0 ), turn = onBox( e, 0, -1, ROTATE_ARM ) ;
        g.setStroke( new BasicStroke( 1.4f ) ) ;
        g.setColor( accent ) ;
        g.draw( new Line2D.Double( top, turn ) ) ;
        for( Point2D p : at ) knob( g, new Rectangle2D.Double( p.getX() - HANDLE, p.getY() - HANDLE, 2 * HANDLE, 2 * HANDLE ), accent ) ;
        if( e.kind() == Kind.BODY ) {      // the knob that moves it: a circle with a cross
            Point2D c = onBox( e, 0, 0, 0 ) ;
            knob( g, new Ellipse2D.Double( c.getX() - KNOB, c.getY() - KNOB, 2 * KNOB, 2 * KNOB ), accent ) ;
            g.draw( new Line2D.Double( c.getX() - KNOB + 4, c.getY(), c.getX() + KNOB - 4, c.getY() ) ) ;
            g.draw( new Line2D.Double( c.getX(), c.getY() - KNOB + 4, c.getX(), c.getY() + KNOB - 4 ) ) ;
        }
        knob( g, new Ellipse2D.Double( turn.getX() - HANDLE - 1, turn.getY() - HANDLE - 1, 2 * HANDLE + 2, 2 * HANDLE + 2 ), accent ) ;
    }

    private static void knob( Graphics2D g, Shape s, Color accent ) {
        g.setColor( Color.WHITE ) ;
        g.fill( s ) ;
        g.setColor( accent ) ;
        g.draw( s ) ;
    }

    private void paintDrag( Graphics2D g, Color accent ) {
        if( !moved ) return ;
        g.setColor( accent ) ;
        g.setStroke( new BasicStroke( 1.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 10f, new float[]{ 5f, 4f }, 0f ) ) ;
        String size = null ;
        if( drag == Drag.MARQUEE ) g.draw( onScreen( box() ) ) ;
        else if( drag == Drag.DRAW ) {
            Element e = drawn() ;
            line( g, onScreen( e.shape() ), INK, 1.8f ) ;
            size = e.form() == Form.CIRCLE ? String.format( "%.0f mm across", e.w() ) : String.format( "%.0f × %.0f mm", e.w(), e.h() ) ;
        }
        else if( drag == Drag.MEASURE ) {
            g.setStroke( new BasicStroke( 2f ) ) ;
            g.draw( onScreen( new Line2D.Double( press, now ) ) ) ;
            size = String.format( "%.1f mm", press.distance( now ) ) ;
        }
        if( size != null ) {
            Point2D p = toPx( now.getX(), now.getY() ) ;
            g.setFont( UIManager.getFont( "Label.font" ) ) ;
            Rectangle2D t = g.getFontMetrics().getStringBounds( size, g ) ;
            g.setColor( new Color( 255, 255, 255, 220 ) ) ;
            g.fill( new Rectangle2D.Double( p.getX() + 6, p.getY() - 8 + t.getY(), t.getWidth() + 8, t.getHeight() + 4 ) ) ;
            g.setColor( INK ) ;
            g.drawString( size, (float) p.getX() + 10, (float) p.getY() - 6 ) ;
        }
    }
}
