package com.sandy.colorstudio.ui.image;

import com.sandy.colorstudio.image.ImageDocument ;
import com.sandy.colorstudio.image.analysis.VanishingPoints ;
import com.sandy.colorstudio.image.region.Region ;
import com.sandy.colorstudio.model.ImageSample ;
import com.sandy.colorstudio.image.sampling.Sampler ;
import com.sandy.colorstudio.ui.image.tools.CanvasTool ;

import javax.swing.JComponent ;
import javax.swing.JViewport ;
import javax.swing.Scrollable ;
import javax.swing.SwingConstants ;
import javax.swing.SwingUtilities ;
import javax.swing.SwingWorker ;
import javax.swing.UIManager ;
import java.awt.BasicStroke ;
import java.awt.Color ;
import java.awt.Dimension ;
import java.awt.Graphics ;
import java.awt.Graphics2D ;
import java.awt.Point ;
import java.awt.Rectangle ;
import java.awt.RenderingHints ;
import java.awt.event.MouseAdapter ;
import java.awt.event.MouseEvent ;
import java.awt.event.MouseWheelEvent ;
import java.awt.image.BufferedImage ;
import java.util.ArrayList ;
import java.util.List ;
import java.util.function.Consumer ;

/**
 * Draws the reference image at a zoom level inside a scroll pane, with the
 * eyedropper's sample marked, and hands the left mouse button to the active
 * {@link CanvasTool}, with the selected region outlined. The middle button, or Shift + left drag with any tool,
 * pans; the wheel scrolls, and with Ctrl / Cmd zooms around the pointer.
 *
 * Above 100% pixels are drawn as crisp squares; below, from a smoothly
 * scaled copy made in the background (a quick rough version is drawn
 * until it is ready), so a large photo never stalls the window.
 */
public class ImageCanvas extends JComponent implements Scrollable {

    public static final double MIN_ZOOM = 0.05, MAX_ZOOM = 8.0 ;

    /** The steps the zoom buttons and the zoom tool move through. */
    private static final double[] STEPS = { 0.05, 0.0625, 0.0833, 0.1, 0.125, 0.167, 0.25, 0.333, 0.5, 0.667,
                                            1, 1.5, 2, 3, 4, 6, 8 } ;

    private ImageDocument doc ;
    private BufferedImage shown ;        // the original or its value view
    private ImageSample   sample ;
    private byte[]        overlayMask ;   // image pixels to outline and dot (e.g. value-study groups); null for none
    private com.sandy.colorstudio.image.filter.RegionOverlay.Style overlayStyle =
            com.sandy.colorstudio.image.filter.RegionOverlay.Style.OUTLINE ;
    private BufferedImage overlayCache ;  // the last overlay drawn, and where
    private String        overlayCacheKey ;
    private GridOptions   grid ;         // drawn over the image; null for none
    private PerspectiveGuides.View perspective ;   // vanishing points and guides drawn over the image; null for none

    /** Told as a vanishing point's marker is dragged. */
    public interface PerspectiveDragListener {
        /**
         * @param index    the point being dragged
         * @param p        where it is now, homogeneous in image pixels: {x, y, w}
         * @param finished true when the button is let go
         */
        void pointDragged( int index, double[] p, boolean finished ) ;
    }

    private PerspectiveDragListener perspectiveDrag ;
    private int                     dragIndex = -1 ;     // the point whose marker is held; -1 for none
    private VanishingPoints.Point   dragFrom ;           // that point when it was grabbed
    private double                  dragX, dragY ;       // where it was grabbed, in canvas pixels
    private boolean                 overMarker ;         // the pointer is over a marker (the cursor shows it)
    private Region        selection ;    // outlined over the image (file pixels); null for none
    private int           originX, originY ;   // the file pixel shown at the image's (0, 0): the crop's corner
    private double        zoom = 1 ;
    private boolean       fit  = true ;  // follow the viewport's size until the user zooms
    private CanvasTool    tool ;

    private BufferedImage scaled ;       // `scaledFrom` at `scaledZoom`, for zooms below 1
    private BufferedImage scaledFrom ;
    private double        scaledZoom ;
    private SwingWorker<BufferedImage, Void> scaler ;

    private Point panFrom ;              // middle-button pan
    private final List<Consumer<Double>> zoomListeners = new ArrayList<>() ;

    public ImageCanvas() {
        setOpaque( true ) ;
        MouseAdapter mouse = new MouseAdapter() {
            @Override
            public void mousePressed( MouseEvent e ) {
                if( doc == null ) return ;
                boolean shiftPan = SwingUtilities.isLeftMouseButton( e ) && e.isShiftDown() ;
                if( SwingUtilities.isMiddleMouseButton( e ) || shiftPan ) {
                    panFrom = e.getLocationOnScreen() ;
                    setCursor( java.awt.Cursor.getPredefinedCursor( java.awt.Cursor.MOVE_CURSOR ) ) ;
                    return ;
                }
                requestFocusInWindow() ;   // for Enter / Escape, and so Undo knows the image is being worked on
                if( SwingUtilities.isLeftMouseButton( e ) && grabMarker( local( e ) ) ) return ;
                if( SwingUtilities.isLeftMouseButton( e ) && tool != null ) tool.pressed( ImageCanvas.this, local( e ) ) ;
            }

            @Override
            public void mouseDragged( MouseEvent e ) {
                if( doc == null ) return ;
                if( panFrom != null ) {
                    Point now = e.getLocationOnScreen() ;
                    scrollBy( panFrom.x - now.x, panFrom.y - now.y ) ;
                    panFrom = now ;
                    return ;
                }
                if( dragIndex >= 0 ) {
                    dragMarker( local( e ), false ) ;
                    return ;
                }
                if( SwingUtilities.isLeftMouseButton( e ) && tool != null ) tool.dragged( ImageCanvas.this, local( e ) ) ;
            }

            @Override
            public void mouseMoved( MouseEvent e ) {
                if( doc == null || panFrom != null ) return ;
                MouseEvent l = local( e ) ;
                boolean over = markerIndexAt( l.getX(), l.getY() ) >= 0 ;
                if( over != overMarker ) {
                    overMarker = over ;
                    setCursor( over ? java.awt.Cursor.getPredefinedCursor( java.awt.Cursor.HAND_CURSOR )
                                    : tool == null ? null : tool.cursor() ) ;
                }
                if( !over && tool != null ) tool.moved( ImageCanvas.this, l ) ;
            }

            @Override
            public void mouseReleased( MouseEvent e ) {
                if( panFrom != null ) {
                    panFrom = null ;
                    setCursor( tool == null ? null : tool.cursor() ) ;
                    return ;
                }
                if( dragIndex >= 0 ) {
                    dragMarker( local( e ), true ) ;
                    return ;
                }
                if( doc != null && SwingUtilities.isLeftMouseButton( e ) && tool != null ) tool.released( ImageCanvas.this, local( e ) ) ;
            }

            @Override
            public void mouseWheelMoved( MouseWheelEvent e ) {
                if( doc != null && ( e.isControlDown() || e.isMetaDown() ) ) {
                    double factor = Math.pow( 1.15, -e.getPreciseWheelRotation() ) ;
                    zoomTo( zoom * factor, e.getPoint() ) ;
                }
                else {
                    getParent().dispatchEvent( SwingUtilities.convertMouseEvent( ImageCanvas.this, e, getParent() ) ) ;
                }
            }
        } ;
        addMouseListener( mouse ) ;
        addMouseMotionListener( mouse ) ;
        addMouseWheelListener( mouse ) ;

        // Enter and Escape go to the tool (apply / cancel a crop, drop a half-drawn region)
        setFocusable( true ) ;
        getInputMap( WHEN_FOCUSED ).put( javax.swing.KeyStroke.getKeyStroke( java.awt.event.KeyEvent.VK_ENTER, 0 ), "tool-enter" ) ;
        getInputMap( WHEN_FOCUSED ).put( javax.swing.KeyStroke.getKeyStroke( java.awt.event.KeyEvent.VK_ESCAPE, 0 ), "tool-escape" ) ;
        getActionMap().put( "tool-enter", new javax.swing.AbstractAction() {
            @Override public void actionPerformed( java.awt.event.ActionEvent e ) { if( tool != null && doc != null ) tool.enter( ImageCanvas.this ) ; }
        } ) ;
        getActionMap().put( "tool-escape", new javax.swing.AbstractAction() {
            @Override public void actionPerformed( java.awt.event.ActionEvent e ) { if( tool != null && doc != null ) tool.escape( ImageCanvas.this ) ; }
        } ) ;

        // Trackpad pinch (macOS): zoom about the pointer, like ⌘ + scroll
        PinchZoom.install( this, m -> {
            if( doc == null ) return ;
            zoomTo( zoom * Math.max( 0.5, 1 + m ), getMousePosition() ) ;   // no pointer over the canvas: the view's centre
        } ) ;
    }

    // ---------------- Centring ----------------
    //
    // When the image is smaller than the view it is drawn in the middle. All
    // "canvas coordinates" in this class's API (toImage, toCanvas, the
    // events the tools get, what they paint) are measured from the image's
    // top-left corner, so nothing else needs to know about the margin: the
    // events are shifted as they come in and the painting as it goes out.

    /** The empty margin left of (and above) the image, when it is narrower (shorter) than the view. */
    int marginX() {
        return doc == null ? 0 : Math.max( 0, ( getWidth() - getPreferredSize().width ) / 2 ) ;
    }

    int marginY() {
        return doc == null ? 0 : Math.max( 0, ( getHeight() - getPreferredSize().height ) / 2 ) ;
    }

    /** The event, its point measured from the image's corner. */
    private MouseEvent local( MouseEvent e ) {
        int mx = marginX(), my = marginY() ;
        if( mx == 0 && my == 0 ) return e ;
        return new MouseEvent( e.getComponent(), e.getID(), e.getWhen(), e.getModifiersEx(),
                               e.getX() - mx, e.getY() - my, e.getXOnScreen(), e.getYOnScreen(),
                               e.getClickCount(), e.isPopupTrigger(), e.getButton() ) ;
    }

    // ---------------- Content ----------------

    /**
     * Shows this image (null for none). A new image is fitted to the view;
     * a new render of the same one (same file and size, e.g. after a blur)
     * keeps the zoom and position.
     */
    public void setDocument( ImageDocument d, BufferedImage toShow ) {
        boolean same    = d != null && d == doc ;
        boolean sameFit = d != null && doc != null && d.width() == doc.width() && d.height() == doc.height()
                          && java.util.Objects.equals( d.source(), doc.source() ) ;
        if( !same && !sameFit ) scaled = null ;
        doc = d ;
        setShown( toShow ) ;
        if( !same && !sameFit ) {
            fit = true ;
            SwingUtilities.invokeLater( this::fitIfFollowing ) ;
        }
        revalidate() ;
        repaint() ;
    }

    /** Swaps what is drawn (the original or its value view) without moving the view. */
    public void setShown( BufferedImage img ) {
        if( img == shown ) return ;
        shown = img ;
        // Keep the old smooth copy on screen until the new one is ready: drawing a
        // large new image straight to the screen stalls while it is uploaded
        if( shown == null || doc == null || scaled == null || scaled.getWidth() != (int) Math.round( doc.width() * scaledZoom ) ) {
            scaled = null ;
        }
        repaint() ;
    }

    /** What is drawn now (the original, its value view or a study); null with no image. */
    public BufferedImage getShown() {
        return shown ;
    }

    /** The image being shown, or null. */
    public ImageDocument getDocument() {
        return doc ;
    }

    /**
     * Areas to mark over the image (not part of it, so never saved): a mask
     * of the image's pixels, row by row, labelling each pixel's area (0 for
     * none), drawn in the {@link #setOverlayStyle overlay style}. Null for none.
     */
    public void setOverlayMask( byte[] mask ) {
        overlayMask     = mask ;
        overlayCache    = null ;
        overlayCacheKey = null ;
        repaint() ;
    }

    /** How the overlay marks its areas: outlined and dotted, or with the rest muted to greys. */
    public void setOverlayStyle( com.sandy.colorstudio.image.filter.RegionOverlay.Style style ) {
        if( style == null || style == overlayStyle ) return ;
        overlayStyle    = style ;
        overlayCache    = null ;
        overlayCacheKey = null ;
        repaint() ;
    }

    /** A grid to draw over the image (not part of it, so never saved); null for none. */
    /** The grid drawn over the image now; null for none. */
    public GridOptions getGrid() {
        return doc == null ? null : grid ;
    }

    /** The perspective guides drawn over the image now (they match its size); null for none. */
    public PerspectiveGuides.View getShownPerspective() {
        return perspectiveShown() ? perspective : null ;
    }

    public void setGrid( GridOptions g ) {
        if( java.util.Objects.equals( grid, g ) ) return ;
        grid = g ;
        repaint() ;
    }

    /**
     * Who is told when a vanishing point's marker is dragged; null to make
     * the markers not draggable. A press on a marker grabs it rather than
     * going to the tool.
     */
    public void setPerspectiveDragListener( PerspectiveDragListener l ) {
        perspectiveDrag = l ;
    }

    /** True while a vanishing point's marker is held. */
    public boolean isDraggingPerspective() {
        return dragIndex >= 0 ;
    }

    private boolean perspectiveShown() {
        return perspective != null && perspective.result() != null && doc != null
               && perspective.result().width() == doc.width() && perspective.result().height() == doc.height() ;
    }

    /** The point whose marker is under this canvas point; -1 for none (or if markers can't be dragged). */
    private int markerIndexAt( int x, int y ) {
        if( perspectiveDrag == null || !perspectiveShown() ) return -1 ;
        int w = (int) Math.round( doc.width() * zoom ), h = (int) Math.round( doc.height() * zoom ) ;
        return PerspectiveGuides.markerAt( perspective, zoom, w, h, x, y ) ;
    }

    /** Grabs the marker under the press, if there is one. @return true if one was grabbed */
    private boolean grabMarker( MouseEvent e ) {
        int i = markerIndexAt( e.getX(), e.getY() ) ;
        if( i < 0 ) return false ;
        dragIndex = i ;
        dragFrom  = perspective.result().points().get( i ) ;
        dragX     = e.getX() ;
        dragY     = e.getY() ;
        setCursor( java.awt.Cursor.getPredefinedCursor( java.awt.Cursor.MOVE_CURSOR ) ) ;
        return true ;
    }

    private void dragMarker( MouseEvent e, boolean finished ) {
        int i = dragIndex ;
        if( finished ) {
            dragIndex  = -1 ;
            overMarker = false ;
            setCursor( tool == null ? null : tool.cursor() ) ;
        }
        if( doc == null || perspectiveDrag == null ) return ;
        int w = (int) Math.round( doc.width() * zoom ), h = (int) Math.round( doc.height() * zoom ) ;
        perspectiveDrag.pointDragged( i, PerspectiveGuides.dragTo( dragFrom, dragX, dragY, e.getX(), e.getY(), zoom, w, h ), finished ) ;
    }

    /** Perspective guides to draw over the image (not part of it, so never saved); null for none. */
    public void setPerspective( PerspectiveGuides.View v ) {
        if( java.util.Objects.equals( perspective, v ) ) return ;
        perspective = v ;
        repaint() ;
    }

    /** A region to outline over the image (file pixels; not part of the image); null for none. */
    public void setSelection( Region r ) {
        if( java.util.Objects.equals( selection, r ) ) return ;
        selection = r ;
        repaint() ;
    }

    public Region getSelection() {
        return selection ;
    }

    /** The file pixel shown at the image's top-left corner: the crop's corner, or (0, 0). */
    public void setOrigin( int x, int y ) {
        if( x == originX && y == originY ) return ;
        originX = x ;
        originY = y ;
        repaint() ;
    }

    public int originX() { return originX ; }
    public int originY() { return originY ; }

    /** File coordinates (fractional) of a canvas point. */
    public double[] toFileCoords( Point p ) {
        return new double[]{ p.x / zoom + originX, p.y / zoom + originY } ;
    }

    /** Canvas coordinates of a file position. */
    public java.awt.geom.Point2D toCanvas( double fileX, double fileY ) {
        return new java.awt.geom.Point2D.Double( ( fileX - originX ) * zoom, ( fileY - originY ) * zoom ) ;
    }

    public void setSample( ImageSample s ) {
        sample = s ;
        repaint() ;
    }

    public void setTool( CanvasTool t ) {
        if( tool != null && tool != t ) tool.deactivated( this ) ;
        tool = t ;
        setCursor( t == null ? null : t.cursor() ) ;
    }

    /** The eyedropper's sample, or null. */
    public ImageSample getSample() {
        return sample ;
    }

    /** True if a canvas point is on the sample marker (its square or ticks), so it can be grabbed. */
    public boolean isOnSampleMarker( Point p ) {
        Rectangle r = sampleSquare() ;
        if( r == null ) return false ;
        int reach = TICK + 4 ;
        r.grow( reach, reach ) ;
        return r.contains( p ) ;
    }

    public void addZoomListener( Consumer<Double> l ) {
        zoomListeners.add( l ) ;
    }

    // ---------------- Zoom and scroll ----------------

    public double getZoom() {
        return zoom ;
    }

    public boolean isFitting() {
        return fit ;
    }

    public void zoomIn( Point at )  { zoomTo( step( +1 ), at ) ; }
    public void zoomOut( Point at ) { zoomTo( step( -1 ), at ) ; }

    /** Zoom in or out a step around the centre of the view. */
    public void zoomStep( int dir ) {
        zoomTo( step( dir ), null ) ;
    }

    /** Fits the whole image in the view, and keeps fitting as the view resizes. */
    public void fitToView() {
        fit = true ;
        fitIfFollowing() ;
    }

    /**
     * Sets the zoom, keeping the image point under {@code at} (this
     * component's own coordinates, margin included; null = the view's
     * centre) where it is.
     */
    public void zoomTo( double z, Point at ) {
        if( doc == null ) return ;
        z = Math.max( MIN_ZOOM, Math.min( MAX_ZOOM, z ) ) ;
        fit = false ;
        Rectangle view = visible() ;
        Point anchor = at != null ? at : new Point( view.x + view.width / 2, view.y + view.height / 2 ) ;
        double ix = ( anchor.x - marginX() ) / zoom, iy = ( anchor.y - marginY() ) / zoom ;   // image point under the anchor
        int    vx = anchor.x - view.x, vy = anchor.y - view.y ;        // where the anchor is in the view
        setZoomValue( z ) ;
        scrollTo( (int) Math.round( ix * zoom ) - vx, (int) Math.round( iy * zoom ) - vy ) ;
    }

    /** The image point at the centre of the view, as fractions of the image's size. */
    public double[] viewCentre() {
        if( doc == null ) return new double[]{ 0.5, 0.5 } ;
        Rectangle v = visible() ;
        return new double[]{ ( v.x + v.width / 2.0 - marginX() ) / zoom / doc.width(),
                             ( v.y + v.height / 2.0 - marginY() ) / zoom / doc.height() } ;
    }

    /** Zooms to z (0 = fit) and centres the view on (cx, cy), fractions of the image. */
    public void showAt( double z, double cx, double cy ) {
        if( doc == null ) return ;
        if( z <= 0 ) {
            fitToView() ;
            return ;
        }
        fit = false ;
        setZoomValue( Math.max( MIN_ZOOM, Math.min( MAX_ZOOM, z ) ) ) ;
        SwingUtilities.invokeLater( () -> {
            Rectangle v = visible() ;
            scrollTo( (int) Math.round( cx * doc.width() * zoom - v.width / 2.0 ),
                      (int) Math.round( cy * doc.height() * zoom - v.height / 2.0 ) ) ;
        } ) ;
    }

    public void scrollBy( int dx, int dy ) {
        Rectangle v = visible() ;
        scrollTo( v.x + dx, v.y + dy ) ;
    }

    /** Image coordinates of a canvas point, on the image or not (fractional; for dragging past an edge). */
    public double[] toImageCoords( Point p ) {
        return new double[]{ p.x / zoom, p.y / zoom } ;
    }

    /** The image pixel under a canvas point, or null if it isn't on the image. */
    public Point toImage( Point p ) {
        if( doc == null ) return null ;
        int x = (int) Math.floor( p.x / zoom ), y = (int) Math.floor( p.y / zoom ) ;
        return doc.contains( x, y ) ? new Point( x, y ) : null ;
    }

    private double step( int dir ) {
        if( dir > 0 ) {
            for( double s : STEPS ) if( s > zoom * 1.001 ) return s ;
            return MAX_ZOOM ;
        }
        for( int i = STEPS.length - 1; i >= 0; i-- ) if( STEPS[i] < zoom * 0.999 ) return STEPS[i] ;
        return MIN_ZOOM ;
    }

    private void fitIfFollowing() {
        if( !fit || doc == null ) return ;
        Rectangle v = visible() ;
        if( v.width <= 0 || v.height <= 0 ) return ;
        double z = Math.min( (double) v.width / doc.width(), (double) v.height / doc.height() ) ;
        setZoomValue( Math.max( MIN_ZOOM, Math.min( MAX_ZOOM, z ) ) ) ;
        scrollTo( 0, 0 ) ;
    }

    private void setZoomValue( double z ) {
        if( z == zoom ) {
            zoomListeners.forEach( l -> l.accept( zoom ) ) ;
            return ;
        }
        zoom = z ;
        revalidate() ;
        // The new size must be laid out before scrolling to a point in it
        if( getParent() != null ) getParent().validate() ;
        repaint() ;
        zoomListeners.forEach( l -> l.accept( zoom ) ) ;
    }

    private Rectangle visible() {
        return getParent() instanceof JViewport vp ? vp.getViewRect() : getVisibleRect() ;
    }

    private void scrollTo( int x, int y ) {
        if( !( getParent() instanceof JViewport vp ) ) return ;
        Dimension size = getPreferredSize() ;
        Rectangle v = vp.getViewRect() ;
        x = Math.max( 0, Math.min( x, size.width  - v.width  ) ) ;
        y = Math.max( 0, Math.min( y, size.height - v.height ) ) ;
        vp.setViewPosition( new Point( x, y ) ) ;
    }

    /** Called by the panel when the view is resized: re-fit if following the view. */
    void viewResized() {
        fitIfFollowing() ;
        repaint() ;
    }

    // ---------------- Painting ----------------

    @Override
    protected void paintComponent( Graphics g0 ) {
        Graphics2D g = (Graphics2D) g0.create() ;
        g.setColor( UIManager.getColor( "Panel.background" ).darker() ) ;
        g.fillRect( 0, 0, getWidth(), getHeight() ) ;
        if( doc == null || shown == null ) {
            g.dispose() ;
            return ;
        }
        int w = (int) Math.round( doc.width() * zoom ), h = (int) Math.round( doc.height() * zoom ) ;
        g.translate( marginX(), marginY() ) ;   // centred in a bigger view; from here on, image-corner coordinates

        if( zoom >= 1 ) {
            // Only the visible part, each pixel a crisp square
            Rectangle clip = g.getClipBounds() != null ? g.getClipBounds() : new Rectangle( 0, 0, w, h ) ;
            int sx0 = Math.max( 0, (int) Math.floor( clip.x / zoom ) ) ;
            int sy0 = Math.max( 0, (int) Math.floor( clip.y / zoom ) ) ;
            int sx1 = Math.min( doc.width(),  (int) Math.ceil( ( clip.x + clip.width )  / zoom ) + 1 ) ;
            int sy1 = Math.min( doc.height(), (int) Math.ceil( ( clip.y + clip.height ) / zoom ) + 1 ) ;
            g.setRenderingHint( RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR ) ;
            g.drawImage( shown, (int) Math.round( sx0 * zoom ), (int) Math.round( sy0 * zoom ),
                                (int) Math.round( sx1 * zoom ), (int) Math.round( sy1 * zoom ),
                         sx0, sy0, sx1, sy1, null ) ;
        }
        else if( scaled != null && scaledZoom == zoom ) {
            g.drawImage( scaled, 0, 0, null ) ;
            if( scaledFrom != shown ) startScaling() ;   // showing the previous image's copy for now
        }
        else {
            g.setRenderingHint( RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR ) ;
            g.drawImage( shown, 0, 0, w, h, null ) ;
            startScaling() ;
        }
        paintOverlay( g, w, h ) ;
        paintGrid( g, w, h ) ;
        if( perspectiveShown() ) {
            PerspectiveGuides.paint( g, perspective, zoom, w, h ) ;
        }
        paintSelection( g ) ;
        paintSample( g ) ;
        if( tool != null ) tool.paint( this, g ) ;
        g.dispose() ;
    }

    /** The overlay's line and dots, made at screen resolution for the part being painted. */
    private void paintOverlay( Graphics2D g, int w, int h ) {
        if( overlayMask == null || doc == null || shown == null || overlayMask.length != doc.width() * doc.height()
            || shown.getWidth() != doc.width() || shown.getHeight() != doc.height() ) return ;
        Rectangle clip = g.getClipBounds() != null ? g.getClipBounds() : new Rectangle( 0, 0, w, h ) ;
        Rectangle r = clip.intersection( new Rectangle( 0, 0, w, h ) ) ;
        if( r.isEmpty() ) return ;
        String key = System.identityHashCode( overlayMask ) + "/" + System.identityHashCode( shown ) + "/" + zoom + "/" + r + "/" + overlayStyle ;
        if( !key.equals( overlayCacheKey ) ) {
            overlayCache    = com.sandy.colorstudio.image.filter.RegionOverlay.render(
                    overlayMask, shown, doc.width(), doc.height(), zoom, r.x, r.y, r.width, r.height, overlayStyle ) ;
            overlayCacheKey = key ;
        }
        g.drawImage( overlayCache, r.x, r.y, null ) ;
    }

    /**
     * The grid: single-pixel lines splitting the image into equal columns
     * and rows, in the chosen colour, so the cells keep the image's proportions at any zoom.
     */
    private void paintGrid( Graphics2D g, int w, int h ) {
        if( grid == null || doc == null ) return ;
        grid.paint( g, w, h, 1f ) ;
    }

    /** Draws a region's outline over the image: a dotted line, black and white dots in turn, so it shows on any colour. */
    public void paintRegion( Graphics2D g, java.awt.Shape fileShape ) {
        java.awt.geom.AffineTransform t = new java.awt.geom.AffineTransform() ;
        t.scale( zoom, zoom ) ;
        t.translate( -originX, -originY ) ;
        java.awt.Shape s = t.createTransformedShape( fileShape ) ;
        Graphics2D gg = (Graphics2D) g.create() ;
        try {
            gg.setRenderingHint( RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON ) ;
            float[] dots = { 0.01f, 5f } ;   // round-capped zero-length dashes: dots 5 px apart
            gg.setStroke( new BasicStroke( 2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 10f, dots, 0f ) ) ;
            gg.setColor( Color.BLACK ) ;
            gg.draw( s ) ;
            gg.setStroke( new BasicStroke( 2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 10f, dots, 2.5f ) ) ;
            gg.setColor( Color.WHITE ) ;
            gg.draw( s ) ;
        }
        finally {
            gg.dispose() ;
        }
    }

    private void paintSelection( Graphics2D g ) {
        if( selection == null || doc == null ) return ;
        paintRegion( g, selection.shape() ) ;
    }

    private static final int TICK = 7 ;   // length of the marker's ticks

    /** The marker's square over the sampled pixels, in canvas coordinates; null with no sample. */
    private Rectangle sampleSquare() {
        if( sample == null ) return null ;
        int half = Sampler.SIZE / 2 ;
        double x0 = ( sample.x() - half ) * zoom, y0 = ( sample.y() - half ) * zoom ;
        double side = Math.max( 6, Sampler.SIZE * zoom ) ;
        double cx = ( sample.x() + 0.5 ) * zoom, cy = ( sample.y() + 0.5 ) * zoom ;
        if( side == 6 ) { x0 = cx - 3 ; y0 = cy - 3 ; }
        return new Rectangle( (int) Math.round( x0 ), (int) Math.round( y0 ),
                              (int) Math.round( side ), (int) Math.round( side ) ) ;
    }

    /** A square over the sampled pixels, with ticks so it shows on any colour. */
    private void paintSample( Graphics2D g ) {
        if( sample == null ) return ;
        g.setRenderingHint( RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON ) ;
        double cx = ( sample.x() + 0.5 ) * zoom, cy = ( sample.y() + 0.5 ) * zoom ;
        Rectangle r = sampleSquare() ;
        g.setStroke( new BasicStroke( 3f ) ) ;
        g.setColor( Color.BLACK ) ;
        g.draw( r ) ;
        g.setStroke( new BasicStroke( 1.4f ) ) ;
        g.setColor( Color.WHITE ) ;
        g.draw( r ) ;
        int t = TICK ;
        int mx = (int) Math.round( cx ), my = (int) Math.round( cy ) ;
        for( Color c : new Color[]{ Color.BLACK, Color.WHITE } ) {
            g.setColor( c ) ;
            g.setStroke( new BasicStroke( c == Color.BLACK ? 3f : 1.4f ) ) ;
            g.drawLine( mx, r.y - 2, mx, r.y - 2 - t ) ;
            g.drawLine( mx, r.y + r.height + 2, mx, r.y + r.height + 2 + t ) ;
            g.drawLine( r.x - 2, my, r.x - 2 - t, my ) ;
            g.drawLine( r.x + r.width + 2, my, r.x + r.width + 2 + t, my ) ;
        }
    }

    /** Makes a smooth copy of the image at the current zoom, in the background. */
    private void startScaling() {
        if( scaler != null ) {
            if( scalerZoom == zoom && scalerSource == shown ) return ;
            scaler.cancel( false ) ;
        }
        final double z = zoom ;
        final BufferedImage src = shown ;
        scalerZoom   = z ;
        scalerSource = src ;
        scaler = new SwingWorker<>() {
            @Override
            protected BufferedImage doInBackground() {
                return smoothScale( src, z, this::isCancelled ) ;
            }

            @Override
            protected void done() {
                if( isCancelled() ) return ;
                try {
                    BufferedImage img = get() ;
                    if( img != null && src == shown && z == zoom ) {
                        scaled     = img ;
                        scaledFrom = src ;
                        scaledZoom = z ;
                        repaint() ;
                    }
                }
                catch( Exception ignored ) {
                    // keep the rough version
                }
                finally {
                    if( scaler == this ) scaler = null ;
                }
            }
        } ;
        scaler.execute() ;
    }

    private double        scalerZoom ;
    private BufferedImage scalerSource ;

    /** Halves with bilinear filtering until close, then one last bilinear step: smooth, without moiré. */
    static BufferedImage smoothScale( BufferedImage src, double z, java.util.function.BooleanSupplier cancelled ) {
        int tw = Math.max( 1, (int) Math.round( src.getWidth() * z ) ) ;
        int th = Math.max( 1, (int) Math.round( src.getHeight() * z ) ) ;
        BufferedImage cur = src ;
        while( cur.getWidth() / 2 >= tw && cur.getHeight() / 2 >= th ) {
            if( cancelled.getAsBoolean() ) return null ;
            cur = draw( cur, cur.getWidth() / 2, cur.getHeight() / 2 ) ;
        }
        if( cancelled.getAsBoolean() ) return null ;
        return draw( cur, tw, th ) ;
    }

    private static BufferedImage draw( BufferedImage src, int w, int h ) {
        BufferedImage out = new BufferedImage( w, h, BufferedImage.TYPE_INT_RGB ) ;
        Graphics2D g = out.createGraphics() ;
        g.setRenderingHint( RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR ) ;
        g.setRenderingHint( RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY ) ;
        g.drawImage( src, 0, 0, w, h, null ) ;
        g.dispose() ;
        return out ;
    }

    // ---------------- Scrollable ----------------

    @Override
    public Dimension getPreferredSize() {
        if( doc == null ) return new Dimension( 1, 1 ) ;
        return new Dimension( (int) Math.round( doc.width() * zoom ), (int) Math.round( doc.height() * zoom ) ) ;
    }

    @Override public Dimension getPreferredScrollableViewportSize() { return new Dimension( 400, 300 ) ; }

    @Override
    public int getScrollableUnitIncrement( Rectangle visible, int orientation, int direction ) {
        return 24 ;
    }

    @Override
    public int getScrollableBlockIncrement( Rectangle visible, int orientation, int direction ) {
        return orientation == SwingConstants.VERTICAL ? visible.height - 24 : visible.width - 24 ;
    }

    /** Smaller than the view: stretch to fill it (the image stays at the top left). */
    @Override
    public boolean getScrollableTracksViewportWidth() {
        return getParent() instanceof JViewport vp && vp.getWidth() > getPreferredSize().width ;
    }

    @Override
    public boolean getScrollableTracksViewportHeight() {
        return getParent() instanceof JViewport vp && vp.getHeight() > getPreferredSize().height ;
    }
}
