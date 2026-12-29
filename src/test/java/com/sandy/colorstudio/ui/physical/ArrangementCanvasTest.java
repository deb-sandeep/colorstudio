package com.sandy.colorstudio.ui.physical;

import com.sandy.colorstudio.colorwheel.palette.PaletteColor ;
import com.sandy.colorstudio.colorwheel.palette.PaletteManager ;
import com.sandy.colorstudio.core.palette.ColorRef ;
import com.sandy.colorstudio.core.physical.Arrangement ;
import com.sandy.colorstudio.core.physical.DesignTemplates ;
import com.sandy.colorstudio.core.physical.PaletteDesign ;
import com.sandy.colorstudio.core.physical.PaletteDesign.Element ;
import com.sandy.colorstudio.core.physical.PaletteDesign.Kind ;
import com.sandy.colorstudio.model.StudioModel ;
import org.junit.Before ;
import org.junit.Test ;

import java.awt.Point ;
import java.util.List ;

import static org.junit.Assert.* ;

/** Dropping and moving colours, at the pixels where the canvas draws the wells. */
public class ArrangementCanvasTest {

    private static final ColorRef BLUE = ColorRef.of( "Blue" ), RED = ColorRef.of( "Red" ) ;

    private final StudioModel       model  = new StudioModel() ;
    private final PaletteDesign     design = DesignTemplates.all().get( 0 ) ;
    private final List<Element>     wells  = design.wellsInReadingOrder() ;
    private final Element           mixing = design.ofKind( Kind.MIXING ).get( 0 ) ;
    private final Arrangement       a      = Arrangement.on( design, "Studio" ) ;
    private ArrangementCanvas canvas ;
    private ColorRef          mix ;

    @Before
    public void setUp() {
        model.setSupply( new PaletteManager( List.of( new PaletteColor( "Blue", 1.0, 0, 0.5 ), new PaletteColor( "Red", 1.0, -120, 0.5 ) ) ) ) ;
        model.addToPalette( BLUE ) ;
        model.addToPalette( RED ) ;
        model.addToMix( BLUE ) ;
        model.addToMix( RED ) ;
        model.addLiveMixToPalette() ;
        mix = model.getPalette().members().get( 2 ) ;
        model.putArrangement( "Add", a ) ;
        canvas = new ArrangementCanvas( model ) ;
        canvas.setSize( 520, 370 ) ;
        canvas.show( a.id() ) ;
    }

    private Arrangement now()     { return model.getPalette().arrangement( a.id() ).orElseThrow() ; }
    private ColorRef in( int i )  { return now().wells().get( wells.get( i ).id() ) ; }

    /** The slab is 240 × 160 mm with 6 mm around it, centred. */
    private Point px( Element e ) {
        double s = Math.min( 520 / 252.0, 370 / 172.0 ) ;
        return new Point( (int) Math.round( 260 + ( e.x() - 120 ) * s ), (int) Math.round( 185 + ( e.y() - 80 ) * s ) ) ;
    }

    private Point px( int well ) { return px( wells.get( well ) ) ; }

    @Test
    public void thePictureIsLargeWhateverTheScreenSizeAndLeavesOutTheSelection() {
        canvas.drop( BLUE, px( 0 ), null, false ) ;
        canvas.setSize( 90, 60 ) ;
        model.setSelection( null ) ;
        java.awt.image.BufferedImage plain = canvas.picture() ;
        assertEquals( 2400, plain.getWidth() ) ;
        assertEquals( Math.round( 172 * 2400 / 252.0 ), plain.getHeight() ) ;

        model.setSelection( BLUE.id() ) ;
        java.awt.image.BufferedImage selected = canvas.picture() ;
        int w = plain.getWidth(), h = plain.getHeight() ;
        assertArrayEquals( plain.getRGB( 0, 0, w, h, null, 0, w ), selected.getRGB( 0, 0, w, h, null, 0, w ) ) ;

        canvas.show( null ) ;
        assertNull( canvas.picture() ) ;
    }

    @Test
    public void sameColourDroppedInTwoWells() {
        assertTrue( canvas.drop( BLUE, px( 0 ), null, false ) ) ;
        assertTrue( canvas.drop( BLUE, px( 9 ), null, false ) ) ;
        assertEquals( BLUE, in( 0 ) ) ;
        assertEquals( BLUE, in( 9 ) ) ;
    }

    @Test
    public void draggingMovesSwapsOrCopies() {
        canvas.drop( BLUE, px( 0 ), null, false ) ;
        canvas.drop( RED,  px( 1 ), null, false ) ;
        canvas.drop( BLUE, px( 1 ), canvas.spotAt( px( 0 ) ), false ) ;
        assertEquals( RED,  in( 0 ) ) ;
        assertEquals( BLUE, in( 1 ) ) ;
        canvas.drop( BLUE, px( 4 ), canvas.spotAt( px( 1 ) ), true ) ;
        assertEquals( BLUE, in( 1 ) ) ;
        assertEquals( BLUE, in( 4 ) ) ;
        canvas.drop( BLUE, px( 5 ), canvas.spotAt( px( 4 ) ), false ) ;
        assertNull( in( 4 ) ) ;
        assertEquals( BLUE, in( 5 ) ) ;
    }

    @Test
    public void mixingAreasTakeMixesOnly() {
        assertFalse( canvas.drop( BLUE, px( mixing ), null, false ) ) ;
        assertTrue( canvas.drop( mix, px( mixing ), null, false ) ) ;
        assertEquals( 1, now().puddles().size() ) ;

        // Move the puddle, then on into a well
        Point to = px( mixing ) ;
        to.translate( 30, 10 ) ;
        assertTrue( canvas.drop( mix, to, canvas.spotAt( px( mixing ) ), false ) ) ;
        assertEquals( 1, now().puddles().size() ) ;
        assertTrue( now().puddles().get( 0 ).x() > mixing.x() + 10 ) ;
        assertTrue( canvas.drop( mix, px( 2 ), canvas.spotAt( to ), false ) ) ;
        assertTrue( now().puddles().isEmpty() ) ;
        assertEquals( mix, in( 2 ) ) ;
    }

    @Test
    public void nothingLandsOffTheWells() {
        assertFalse( canvas.drop( BLUE, new Point( 1, 1 ), null, false ) ) ;
        assertTrue( now().placed().isEmpty() ) ;
    }
}
