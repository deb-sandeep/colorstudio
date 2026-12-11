package com.sandy.colorstudio.ui.wheel.layers;

import com.sandy.colorstudio.colorwheel.WheelFill ;
import com.sandy.colorstudio.colorwheel.WheelGeometry ;
import com.sandy.colorstudio.colorwheel.layers.Layer ;
import com.sandy.colorstudio.core.palette.ColorRef ;
import com.sandy.colorstudio.model.StudioModel ;
import com.sandy.colorstudio.model.ViewSettings ;
import com.sandy.colorstudio.ui.wheel.WheelFillCache ;

import java.awt.AlphaComposite ;
import java.awt.Graphics2D ;
import java.util.ArrayList ;
import java.util.List ;

/**
 * The continuous colour field, at the chosen strength.
 * <ul>
 *   <li>Hue anchors: the ideal wheel at one lightness.</li>
 *   <li>Lightness slice: every colour at the slice's lightness, which is
 *       the target's; what a click there picks.</li>
 *   <li>Gamut fill: true colour from the palette's colours (paints and
 *       mixes), only inside the achievable gamut.</li>
 * </ul> The image comes
 * from {@link WheelFillCache}, which renders it in the background; until a
 * fresh one is ready the previous image is stretched to fit.
 */
public class WheelFillLayer implements Layer {

    private final StudioModel    model ;
    private final WheelFillCache cache ;

    public WheelFillLayer( StudioModel model, WheelFillCache cache ) {
        this.model = model ;
        this.cache = cache ;
    }

    @Override
    public String getName() {
        return "Fill" ;
    }

    /** The gamut fill is built from the palette's colours. */
    private List<WheelFill.Stop> stops() {
        List<WheelFill.Stop> stops = new ArrayList<>() ;
        for( ColorRef ref : model.getPalette().members() ) {
            model.resolve( ref ).ifPresent( c -> stops.add( new WheelFill.Stop( c.r(), c.theta(), c.lightness() ) ) ) ;
        }
        return stops ;
    }

    @Override
    public void render( Graphics2D g, WheelGeometry geo ) {
        ViewSettings view = model.getView() ;
        if( view.fillMode() == ViewSettings.FillMode.OFF ) return ;

        // Gamut fill: the palette's own colours, only inside the gamut
        boolean gamutOnly = view.fillMode() == ViewSettings.FillMode.GAMUT ;
        if( gamutOnly ) {
            if( model.getGamut().cornerCount() < 3 ) return ;   // no area to fill
            g.clip( GamutLayer.path( model.getGamut(), geo ) ) ;
        }
        WheelFillCache.Rendered fill = switch( view.fillMode() ) {
            case HUE_ANCHORS     -> cache.get( geo, WheelFill.Mode.HUE_ANCHORS, List.of() ) ;
            case LIGHTNESS_SLICE -> cache.get( geo, WheelFill.Mode.SLICE, List.of(), view.sliceLightness() ) ;
            default              -> cache.get( geo, WheelFill.Mode.TRUE_COLOUR, stops() ) ;
        } ;
        if( fill == null ) return ;

        // Map the image's wheel onto the current wheel (identity once the cache is fresh)
        double scale = geo.getWheelRadiusPx() / fill.geometry().getWheelRadiusPx() ;
        double dx    = geo.getCenterX() - fill.geometry().getCenterX() * scale ;
        double dy    = geo.getCenterY() - fill.geometry().getCenterY() * scale ;

        g.setComposite( AlphaComposite.getInstance( AlphaComposite.SRC_OVER, (float) view.fillStrength() ) ) ;
        g.drawImage( fill.image(), (int)Math.round( dx ), (int)Math.round( dy ),
                     (int)Math.round( fill.image().getWidth()  * scale ),
                     (int)Math.round( fill.image().getHeight() * scale ), null ) ;
    }
}
