package com.sandy.colorstudio.ui.wheel;

import com.sandy.colorstudio.colorwheel.WheelGeometry ;
import com.sandy.colorstudio.colorwheel.palette.PaletteColor ;
import com.sandy.colorstudio.core.mixing.ResolvedColor ;
import com.sandy.colorstudio.core.palette.ColorRef ;
import com.sandy.colorstudio.model.StudioModel ;
import com.sandy.colorstudio.ui.wheel.layers.MixesLayer ;
import com.sandy.colorstudio.ui.wheel.layers.PaintsLayer ;

import java.awt.geom.Point2D ;

/**
 * Finds the colour under the mouse. Palette mixes (drawn on top) win over
 * paints; paints that match the filter win over dimmed ones; among those,
 * the nearest centre wins.
 */
public class WheelHitTester {

    /** Extra px around a swatch that still counts as a hit; covers the ring of a palette paint. */
    private static final double SLOP_PX = PaintsLayer.RING_REACH_PX ;

    private final StudioModel model ;

    public WheelHitTester( StudioModel model ) {
        this.model = model ;
    }

    /** Id of the paint or mix at (x, y), or null. */
    public String hitId( WheelGeometry geo, double x, double y ) {
        double reach = MixesLayer.halfSide( geo ) + SLOP_PX ;
        String best  = null ;
        double bestD = Double.MAX_VALUE ;
        for( ColorRef ref : model.getPalette().members() ) {
            if( !( ref instanceof ColorRef.MixRef ) ) continue ;
            ResolvedColor c = model.resolve( ref ).orElse( null ) ;
            if( c == null ) continue ;
            Point2D.Double p = geo.toPixel( c.wheelPoint() ) ;
            double d = Math.max( Math.abs( p.x - x ), Math.abs( p.y - y ) ) ;
            if( d <= reach && d < bestD ) {
                best  = ref.id() ;
                bestD = d ;
            }
        }
        if( best != null ) return best ;
        PaletteColor paint = hit( geo, x, y ) ;
        return paint == null ? null : paint.getName() ;
    }

    /** The paint at (x, y), or null. */
    public PaletteColor hit( WheelGeometry geo, double x, double y ) {
        double reach = PaintsLayer.swatchRadius( geo ) + SLOP_PX ;

        PaletteColor best      = null ;
        boolean      bestMatch = false ;
        double       bestDist  = Double.MAX_VALUE ;

        for( PaletteColor c : model.getSupply().getAll() ) {
            Point2D.Double p = geo.toPixel( c.toWheelPoint() ) ;
            double d = p.distance( x, y ) ;
            if( d > reach ) continue ;

            boolean match = model.matchesFilter( c.getName() ) ;
            if( best == null || ( match && !bestMatch ) || ( match == bestMatch && d < bestDist ) ) {
                best      = c ;
                bestMatch = match ;
                bestDist  = d ;
            }
        }
        return best ;
    }
}
