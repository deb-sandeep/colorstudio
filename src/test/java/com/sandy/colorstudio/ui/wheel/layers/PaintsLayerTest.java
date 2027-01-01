package com.sandy.colorstudio.ui.wheel.layers;

import com.sandy.colorstudio.colorwheel.palette.PaletteManager ;
import com.sandy.colorstudio.core.palette.ColorRef ;
import com.sandy.colorstudio.model.StudioModel ;
import com.sandy.colorstudio.model.ViewSettings.LabelMode ;
import org.junit.Before ;
import org.junit.Test ;

import static org.junit.Assert.* ;

public class PaintsLayerTest {

    private final StudioModel model = new StudioModel() ;
    private final PaintsLayer layer = new PaintsLayer( model ) ;

    @Before
    public void setUp() throws Exception {
        model.setSupply( PaletteManager.fromDefaultConfig() ) ;
        model.addToPalette( ColorRef.of( "Ultramarine" ) ) ;
        model.addToPalette( ColorRef.of( "Scarlet" ) ) ;
    }

    private boolean labelled( String paint ) {
        return layer.isLabelled( model.findPaint( paint ).orElseThrow() ) ;
    }

    @Test
    public void labelsNothingAllOrOnlyThePalette() {
        model.setView( model.getView().withLabels( LabelMode.OFF ) ) ;
        assertFalse( labelled( "Ultramarine" ) ) ;

        model.setView( model.getView().withLabels( LabelMode.PALETTE ) ) ;
        assertTrue ( labelled( "Ultramarine" ) ) ;
        assertFalse( labelled( "Prussian Blue" ) ) ;

        model.setView( model.getView().withLabels( LabelMode.ALL ) ) ;
        assertTrue( labelled( "Ultramarine" ) ) ;
        assertTrue( labelled( "Prussian Blue" ) ) ;
    }

    @Test
    public void filteredOutPaintsAreNotLabelled() {
        model.setView( model.getView().withLabels( LabelMode.PALETTE ) ) ;
        model.setFilter( model.getFilter().withName( "Ultramarine" ) ) ;
        assertTrue ( labelled( "Ultramarine" ) ) ;
        assertFalse( labelled( "Scarlet" ) ) ;
    }
}
