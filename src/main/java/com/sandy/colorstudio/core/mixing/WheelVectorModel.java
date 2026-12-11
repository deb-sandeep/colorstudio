package com.sandy.colorstudio.core.mixing;

import com.sandy.colorstudio.colorwheel.WheelMapper ;
import com.sandy.colorstudio.colorwheel.WheelMapper.Placement ;
import com.sandy.colorstudio.colorwheel.WheelPoint ;

import java.util.List ;

/**
 * The default model. Each colour is the vector r·(cos θ, sin θ) on the
 * wheel; the mix is the parts-weighted average of the vectors, and its
 * lightness the parts-weighted average of the lightnesses.
 *
 * Opposite hues cancel, so mixing complements gives a grey near the centre,
 * as it does with paint. The mix always lies inside the gamut of its
 * ingredients, which is why the gamut is their convex hull.
 */
public final class WheelVectorModel implements MixingModel {

    public static final String ID = "wheel-vector" ;

    @Override public String id()          { return ID ; }
    @Override public String displayName() { return "Wheel vector" ; }

    @Override
    public String lightnessNote() {
        return "the parts-weighted average of the ingredients' L" ;
    }

    @Override
    public ResolvedColor mix( List<Part> parts ) {
        double x = 0, y = 0, L = 0, total = 0 ;
        for( Part p : parts ) {
            double a = Math.toRadians( p.color().theta() ) ;
            x     += p.weight() * p.color().r() * Math.cos( a ) ;
            y     += p.weight() * p.color().r() * Math.sin( a ) ;
            L     += p.weight() * p.color().lightness() ;
            total += p.weight() ;
        }
        x /= total ; y /= total ; L /= total ;

        double r     = Math.min( 1, Math.hypot( x, y ) ) ;
        double theta = r < 1e-9 ? parts.get( 0 ).color().theta()
                                : WheelPoint.normaliseAngle( Math.toDegrees( Math.atan2( y, x ) ) ) ;
        Placement placement = new Placement( r, theta, L ) ;
        return new ResolvedColor( placement, WheelMapper.toRgb( placement ) ) ;
    }
}
