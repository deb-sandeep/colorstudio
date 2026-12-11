package com.sandy.colorstudio.ui.wheel;

import com.sandy.colorstudio.colorwheel.WheelGeometry ;
import com.sandy.colorstudio.colorwheel.WheelPoint ;
import com.sandy.colorstudio.ui.theme.UiKeys ;

import javax.swing.Timer ;
import java.awt.BasicStroke ;
import java.awt.Color ;
import java.awt.Graphics2D ;
import java.awt.geom.Ellipse2D ;
import java.awt.geom.Point2D ;

/** "Locate on wheel": three rings shrink onto the point, over about a second and a half. */
class LocatePulse {

    private static final int DURATION_MS = 1500 ;

    private final Runnable repaint ;
    private final Timer    timer ;
    private WheelPoint point ;
    private long       startedAt ;

    LocatePulse( Runnable repaint ) {
        this.repaint = repaint ;
        this.timer   = new Timer( 30, e -> {
            if( System.currentTimeMillis() - startedAt > DURATION_MS ) {
                ( (Timer) e.getSource() ).stop() ;
                point = null ;
            }
            repaint.run() ;
        } ) ;
    }

    void start( WheelPoint p ) {
        point     = p ;
        startedAt = System.currentTimeMillis() ;
        timer.restart() ;
    }

    void paint( Graphics2D g, WheelGeometry geo ) {
        if( point == null ) return ;
        double t = Math.min( 1, ( System.currentTimeMillis() - startedAt ) / (double) DURATION_MS ) ;
        Point2D.Double p = geo.toPixel( point ) ;
        Color c = UiKeys.color( UiKeys.MIX_LIVE ) ;
        g.setStroke( new BasicStroke( 2.5f ) ) ;
        for( int i = 0; i < 3; i++ ) {
            double phase = ( t * 2 + i / 3.0 ) % 1.0 ;              // each ring shrinks from 60 px to 10 px
            double r     = 60 - 50 * phase ;
            int    alpha = (int)( 220 * ( 1 - t ) * phase ) ;
            g.setColor( new Color( c.getRed(), c.getGreen(), c.getBlue(), Math.max( 0, alpha ) ) ) ;
            g.draw( new Ellipse2D.Double( p.x - r, p.y - r, 2 * r, 2 * r ) ) ;
        }
    }
}
