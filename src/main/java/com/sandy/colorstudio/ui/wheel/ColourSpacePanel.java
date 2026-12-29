package com.sandy.colorstudio.ui.wheel;

import com.formdev.flatlaf.FlatClientProperties ;
import com.sandy.colorstudio.model.StudioModel ;
import com.sandy.colorstudio.model.event.ModelEvent ;
import com.sandy.colorstudio.ui.StudioActions ;
import com.sandy.colorstudio.ui.common.SectionPanel ;

import com.sandy.colorstudio.ui.common.Icons ;
import com.sandy.colorstudio.ui.common.Icons.Glyph ;
import com.sandy.colorstudio.ui.common.ImageExport ;

import javax.swing.AbstractAction ;
import javax.swing.Action ;
import javax.swing.JButton ;
import java.awt.event.ActionEvent ;
import java.util.function.Consumer ;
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
    private final Action      export ;
    private Consumer<String>  onStatus = s -> {} ;

    public ColourSpacePanel( StudioModel model, StudioActions actions ) {
        super( "Colour space" ) ;
        this.model = model ;

        setSubtitle( "r = saturation · θ = hue (blue 0°)" ) ;
        shown.putClientProperty( FlatClientProperties.STYLE_CLASS, "small" ) ;
        addHeaderControl( shown ) ;
        export = new AbstractAction( "Export colour space image…" ) {
            @Override public void actionPerformed( ActionEvent e ) {
                ImageExport.run( ColourSpacePanel.this, "Export colour space image", model.getPaletteName() + " colour space",
                                 () -> ColourWheelComponent.picture( model ), m -> onStatus.accept( m ) ) ;
            }
        } ;
        export.putValue( Action.SHORT_DESCRIPTION, "Write a picture of the wheel with its current fill, filters and labels" ) ;
        Icons.withIcon( export, Glyph.EXPORT ) ;
        addHeaderControl( Icons.iconOnly( new JButton( export ), Glyph.EXPORT ) ) ;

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

    public Action exportAction() {
        return export ;
    }

    /** Given a short message for the status bar after an export. */
    public void setOnStatus( Consumer<String> l ) {
        onStatus = l ;
    }

    private void updateShown() {
        String text = model.getMatching().size() + " of " + model.getSupply().getAll().size() + " shown" ;
        int inGamut = model.paletteWheelPoints().size() ;
        if( inGamut > 0 ) text += " · gamut from " + inGamut + " palette colour" + ( inGamut == 1 ? "" : "s" ) ;
        shown.setText( text ) ;
    }
}
