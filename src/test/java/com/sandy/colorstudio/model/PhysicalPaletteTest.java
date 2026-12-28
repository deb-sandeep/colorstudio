package com.sandy.colorstudio.model;

import com.sandy.colorstudio.colorwheel.palette.PaletteColor ;
import com.sandy.colorstudio.colorwheel.palette.PaletteManager ;
import com.sandy.colorstudio.core.palette.ColorRef ;
import com.sandy.colorstudio.core.physical.Arrangement ;
import com.sandy.colorstudio.core.physical.DesignTemplates ;
import com.sandy.colorstudio.core.physical.PaletteDesign ;
import org.junit.Before ;
import org.junit.Test ;

import java.io.File ;
import java.util.List ;

import static org.junit.Assert.* ;

public class PhysicalPaletteTest {

    private static final ColorRef BLUE = ColorRef.of( "Blue" ), RED = ColorRef.of( "Red" ) ;

    private final StudioModel   model  = new StudioModel() ;
    private final PaletteDesign design = DesignTemplates.all().get( 0 ) ;
    private final Arrangement   a      = Arrangement.on( design, "Studio" ) ;
    private final String        well   = design.wellsInReadingOrder().get( 0 ).id() ;

    @Before
    public void setUp() {
        model.setSupply( new PaletteManager( List.of( new PaletteColor( "Blue", 1.0, 0, 0.5 ), new PaletteColor( "Red", 1.0, -120, 0.5 ) ) ) ) ;
        model.addToPalette( BLUE ) ;
        model.putArrangement( "Add Studio", a ) ;
        model.paletteSaved( "x", new File( "/tmp/x.palette.json" ) ) ;
    }

    private Arrangement now() { return model.getPalette().arrangement( a.id() ).orElseThrow() ; }

    @Test
    public void placingAColourFromOutsideAddsItInOneStep() {
        model.placeOnArrangement( a.id(), RED, x -> x.withWell( well, RED ) ) ;
        assertTrue( model.getPalette().contains( RED ) ) ;
        assertEquals( RED, now().wells().get( well ) ) ;
        assertTrue( model.isPaletteDirty() ) ;
        model.getCommands().undo() ;
        assertFalse( model.getPalette().contains( RED ) ) ;
        assertTrue( now().wells().isEmpty() ) ;
        assertFalse( model.isPaletteDirty() ) ;
    }

    @Test
    public void removingAndUndoingBringsTheWellBack() {
        model.placeOnArrangement( a.id(), BLUE, x -> x.withWell( well, BLUE ) ) ;
        model.removeFromPalette( BLUE ) ;
        assertTrue( now().wells().isEmpty() ) ;
        model.getCommands().undo() ;
        assertEquals( BLUE, now().wells().get( well ) ) ;
    }

    @Test
    public void newVersionOfADesignReachesOnlyItsArrangements() {
        Arrangement other = Arrangement.on( DesignTemplates.all().get( 1 ), "Tin" ) ;
        model.putArrangement( "Add Tin", other ) ;
        model.updateDesign( design.withMaterial( PaletteDesign.Material.WOOD ) ) ;
        assertEquals( PaletteDesign.Material.WOOD, now().design().material() ) ;
        assertEquals( other, model.getPalette().arrangement( other.id() ).orElseThrow() ) ;
    }
}
