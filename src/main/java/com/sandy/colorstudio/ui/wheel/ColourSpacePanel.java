package com.sandy.colorstudio.ui.wheel;

import com.formdev.flatlaf.FlatClientProperties ;
import com.sandy.colorstudio.model.StudioModel ;
import com.sandy.colorstudio.model.event.ModelEvent ;
import com.sandy.colorstudio.ui.StudioActions ;
import com.sandy.colorstudio.ui.common.SectionPanel ;

import javax.swing.JLabel ;
import javax.swing.JPanel ;
import java.awt.BorderLayout ;

/**
 * Column 1: filter bar, colour wheel and legend. The header shows how many
 * supply paints pass the filter and how many palette colours make the gamut.
 */
public class ColourSpacePanel extends SectionPanel {

    private final StudioModel model ;
    private final JLabel      shown = new JLabel() ;

    public ColourSpacePanel( StudioModel model, StudioActions actions ) {
        super( "Colour space" ) ;
        this.model = model ;

        setSubtitle( "r = saturation · θ = hue (blue 0°)" ) ;
        shown.putClientProperty( FlatClientProperties.STYLE_CLASS, "small" ) ;
        addHeaderControl( shown ) ;

        JPanel body = new JPanel( new BorderLayout() ) ;
        body.add( new FilterBar( model ),            BorderLayout.NORTH ) ;
        body.add( new ColourWheelComponent( model, actions ), BorderLayout.CENTER ) ;
        body.add( new WheelLegend(),                 BorderLayout.SOUTH ) ;
        setBody( body ) ;

        updateShown() ;
        model.addListener( e -> {
            if( e instanceof ModelEvent.FilterChanged || e instanceof ModelEvent.SupplyLoaded
                || e instanceof ModelEvent.PaletteChanged ) updateShown() ;
        } ) ;
    }

    private void updateShown() {
        String text = model.getMatching().size() + " of " + model.getSupply().getAll().size() + " shown" ;
        int inGamut = model.paletteWheelPoints().size() ;
        if( inGamut > 0 ) text += " · gamut from " + inGamut + " palette colour" + ( inGamut == 1 ? "" : "s" ) ;
        shown.setText( text ) ;
    }
}
