package com.sandy.colorstudio.ui.wheel;

import com.sandy.colorstudio.colorwheel.WheelFill ;
import com.sandy.colorstudio.colorwheel.WheelGeometry ;

import javax.swing.SwingWorker ;
import java.awt.image.BufferedImage ;
import java.util.List ;
import java.util.Objects ;

/**
 * Keeps the rendered wheel fill and rebuilds it in the background when the
 * wheel size, the fill mode or the colours it is built from change. Theme changes don't
 * need a rebuild: the fill is drawn over the themed background.
 *
 * Event-thread only. A newer request cancels a rebuild still running.
 */
public class WheelFillCache {

    /** A fill image and the wheel geometry it was rendered for (in image coordinates). */
    public record Rendered( BufferedImage image, WheelGeometry geometry ) {}

    private record Key( int size, WheelFill.Mode mode, List<WheelFill.Stop> stops, double lightness ) {}

    private final Runnable onReady ;

    private Rendered current ;
    private Key      currentKey ;
    private Key      pendingKey ;
    private SwingWorker<Rendered, Void> worker ;

    /** @param onReady called on the event thread when a new image is ready (e.g. repaint) */
    public WheelFillCache( Runnable onReady ) {
        this.onReady = onReady ;
    }

    /**
     * The best fill available now for this wheel. Starts a rebuild if the
     * cached one doesn't match; meanwhile returns the stale image (callers
     * scale it to fit) or null if there is none yet.
     */
    public Rendered get( WheelGeometry geo, WheelFill.Mode mode, List<WheelFill.Stop> stops ) {
        return get( geo, mode, stops, 0 ) ;
    }

    /** As above, for a lightness slice at {@code lightness}. */
    public Rendered get( WheelGeometry geo, WheelFill.Mode mode, List<WheelFill.Stop> stops, double lightness ) {
        int  size = (int)Math.ceil( 2 * geo.getWheelRadiusPx() ) + 2 ;
        Key  key  = new Key( size, mode, List.copyOf( stops ), lightness ) ;

        if( key.equals( currentKey ) ) return current ;
        if( !key.equals( pendingKey ) ) startBuild( key ) ;
        return Objects.equals( currentKey == null ? null : currentKey.mode(), mode ) ? current : null ;
    }

    private void startBuild( Key key ) {
        if( worker != null ) worker.cancel( false ) ;
        pendingKey = key ;

        WheelGeometry imageGeo = new WheelGeometry( key.size(), 1 ) ;

        worker = new SwingWorker<>() {
            @Override
            protected Rendered doInBackground() {
                BufferedImage img = WheelFill.render( imageGeo, key.size(), key.size(), key.mode(),
                                                      key.stops(), key.lightness(), this::isCancelled ) ;
                return img == null ? null : new Rendered( img, imageGeo ) ;
            }

            @Override
            protected void done() {
                if( isCancelled() || this != worker ) return ;
                try {
                    Rendered r = get() ;
                    if( r != null ) {
                        current    = r ;
                        currentKey = key ;
                        pendingKey = null ;
                        onReady.run() ;
                    }
                }
                catch( Exception e ) {
                    pendingKey = null ;   // let the next paint try again
                }
            }
        } ;
        worker.execute() ;
    }
}
