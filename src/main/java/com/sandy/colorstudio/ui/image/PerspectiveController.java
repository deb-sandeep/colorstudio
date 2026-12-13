package com.sandy.colorstudio.ui.image;

import com.sandy.colorstudio.image.ImageDocument ;
import com.sandy.colorstudio.image.analysis.VanishingPoints ;
import com.sandy.colorstudio.ui.common.LatestTask ;

import javax.swing.JComponent ;
import java.util.List ;
import java.util.prefs.Preferences ;

/**
 * The image panel's perspective guides: whether they are on, the options
 * (app preferences), the vanishing points found for the image shown, and
 * the points the user has locked. Looks for the points in the background,
 * shows them on the canvas and in the Perspective section of the tool
 * panel, and handles that section's commands and the dragging of a point's
 * marker on the canvas.
 *
 * The points locked on an image file at a size are kept across the image's
 * operations (a blur makes a new document) and new searches, and dropped
 * for another image or a crop. A view, like the grid: never saved.
 */
final class PerspectiveController {

    /** What the controller needs from the panel it is in. */
    interface Host {
        /** The image shown (cropped and with its operations), or null with none. */
        ImageDocument document() ;

        /** True while the crop tool shows the whole file: no guides then. */
        boolean cropping() ;

        /** A short message for the status bar. */
        void status( String message ) ;
    }

    private final Host                host ;
    private final ImageCanvas         canvas ;
    private final Preferences         prefs ;
    private final PerspectiveControls controls ;
    private       PerspectiveOptions  options ;
    private       boolean             on ;

    private final LatestTask<VanishingPoints.Result> search = new LatestTask<>( false ) ;

    // The last points found, on which document and with which options (null after Search again: look again)
    private VanishingPoints.Result   result ;
    private ImageDocument            resultDoc ;
    private PerspectiveOptions       resultFor ;
    private VanishingPoints.Settings linesFor ;   // the settings result's lines were found with

    private List<VanishingPoints.Lock> locks = List.of() ;
    private String                     locksKey ;   // the image file and size the locks belong to

    PerspectiveController( Host host, ImageCanvas canvas, Preferences prefs ) {
        this.host    = host ;
        this.canvas  = canvas ;
        this.prefs   = prefs ;
        this.options = PerspectiveOptions.load( prefs ) ;
        this.controls = new PerspectiveControls( options, new PerspectiveControls.Listener() {
            @Override public void optionsChanged( PerspectiveOptions o )   { optionsChosen( o ) ; }
            @Override public void hiddenChanged()                          { refresh() ; }
            @Override public void lockChanged( int index, boolean locked ) { lock( index, locked ) ; }
            @Override public void searchAgain()                            { searchAnew( false ) ; }
            @Override public void unlockAll()                              { searchAnew( true ) ; }
        } ) ;
        canvas.setPerspectiveDragListener( this::pointDragged ) ;
    }

    /** True while the guides are on. */
    boolean isOn() {
        return on ;
    }

    void setOn( boolean on ) {
        this.on = on ;
        refresh() ;
    }

    /** The Perspective section's controls. */
    JComponent component() {
        return controls.component() ;
    }

    /**
     * Brings the guides on the canvas in step: none while they are off,
     * while cropping or with no image; the points found for this image and
     * these options if there are some; else looks for them in the
     * background (a newer image or option cancels the search), keeping the
     * points locked on this image where they are. The lines found are used
     * again when only how the points are found has changed.
     */
    void refresh() {
        ImageDocument doc = host.document() ;
        if( canvas.isDraggingPerspective() ) return ;   // the drag shows the guides as it goes
        if( !on || doc == null || host.cropping() || canvas.getDocument() != doc ) {
            canvas.setPerspective( null ) ;
            if( !on || doc == null ) search.cancel() ;
            return ;
        }
        PerspectiveOptions o = options ;
        if( result != null && resultDoc == doc && o.sameDetection( resultFor ) ) {
            showOnCanvas() ;
            return ;
        }
        canvas.setPerspective( null ) ;
        VanishingPoints.Settings settings = o.detection() ;
        List<Object> key = List.of( doc, settings ) ;   // documents compare by identity
        if( search.isRunning( key ) ) return ;
        controls.showWorking() ;
        List<VanishingPoints.Lock> keep = locksKey( doc ).equals( locksKey ) ? locks : List.of() ;
        // The lines found last are used again if only how the points are found has changed (or for Search again)
        List<VanishingPoints.Segment> knownLines =
                result != null && resultDoc == doc && settings.sameSegments( linesFor ) ? result.segments() : null ;
        search.start( key,
                      cancelled -> knownLines != null
                                   ? VanishingPoints.detect( knownLines, doc.width(), doc.height(), settings, keep, cancelled )
                                   : VanishingPoints.detect( doc.original(), settings, keep, cancelled ),
                      r -> {
                          if( r == null ) return ;
                          result    = r ;
                          resultDoc = doc ;
                          resultFor = o ;
                          linesFor  = settings ;
                          controls.showResult( r ) ;
                          int n = r.points().size() ;
                          host.status( n == 0 ? "No vanishing points found"
                                              : "Found " + n + ( n == 1 ? " vanishing point" : " vanishing points" ) ) ;
                          refresh() ;
                      },
                      e -> {
                          controls.showResult( null ) ;
                          host.status( "Could not find vanishing points: " + e.getMessage() ) ;
                          refresh() ;
                      } ) ;
    }

    private void showOnCanvas() {
        canvas.setPerspective( new PerspectiveGuides.View( result, options, controls.hidden() ) ) ;
    }

    /** The Perspective section changed its options: kept, and shown (looking for the points again if need be). */
    private void optionsChosen( PerspectiveOptions o ) {
        options = o ;
        o.save( prefs ) ;
        refresh() ;
    }

    /** A point's Lock tick changed: it stays where it is (or is let go) at the next search. */
    private void lock( int index, boolean locked ) {
        if( result == null || index < 0 || index >= result.points().size() ) return ;
        result = VanishingPoints.lock( result, index, locked ) ;
        rememberLocks() ;
        controls.showResult( result, true ) ;
        refresh() ;
    }

    /**
     * Looks for the points again: keeping the locked ones where they are,
     * or, with {@code unlock}, letting every point go first.
     */
    private void searchAnew( boolean unlock ) {
        if( unlock ) {
            locks    = List.of() ;
            locksKey = null ;
        }
        search.cancel() ;
        resultFor = null ;   // the segments stay with the result, to be used again
        refresh() ;
    }

    /**
     * A point's marker is being dragged on the image: the point follows,
     * taking the lines that run to its new place, and the horizon is worked
     * out again. When the button is let go the point is locked there.
     */
    private void pointDragged( int index, double[] p, boolean finished ) {
        VanishingPoints.Result r = result ;
        if( r == null || index < 0 || index >= r.points().size() ) return ;
        result = VanishingPoints.move( r, index, p[0], p[1], p[2], options.detection() ) ;
        if( resultFor != null ) showOnCanvas() ;
        if( !finished ) return ;
        rememberLocks() ;
        controls.showResult( result, true ) ;
        VanishingPoints.Point moved = result.points().get( index ) ;
        host.status( "Point " + ( index + 1 ) + " locked " + PerspectiveControls.describe( moved, r.width(), r.height() )
                     + " (" + moved.segments().size() + " lines run to it)" ) ;
        refresh() ;
    }

    /** Keeps the locked points of the result shown, for the next search on this image. */
    private void rememberLocks() {
        ImageDocument doc = host.document() ;
        locks    = List.copyOf( VanishingPoints.locks( result ) ) ;
        locksKey = doc == null ? null : locksKey( doc ) ;
    }

    /** Locked points belong to an image file at a size (a crop changes where everything is). */
    private static String locksKey( ImageDocument doc ) {
        return ( doc.source() == null ? "" : doc.source().getAbsolutePath() ) + "|" + doc.width() + "x" + doc.height() ;
    }
}
