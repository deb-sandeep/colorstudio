package com.sandy.colorstudio.core;

import com.sandy.colorstudio.core.palette.ColorRef ;
import com.sandy.colorstudio.core.palette.CustomPalette ;
import com.sandy.colorstudio.core.physical.Arrangement ;
import com.sandy.colorstudio.core.physical.DesignTemplates ;
import com.sandy.colorstudio.core.physical.PaletteDesign ;
import com.sandy.colorstudio.core.physical.PaletteDesign.Element ;
import com.sandy.colorstudio.core.physical.PaletteDesign.Kind ;
import org.junit.Test ;

import java.util.HashSet ;
import java.util.List ;

import static org.junit.Assert.* ;

public class ArrangementTest {

    private static final ColorRef A = ColorRef.of( "A" ), B = ColorRef.of( "B" ), C = ColorRef.of( "C" ) ;

    private final PaletteDesign design = DesignTemplates.all().get( 0 ) ;
    private final List<Element> wells  = design.wellsInReadingOrder() ;
    private final Arrangement   empty  = Arrangement.on( design, "Studio" ) ;

    private String well( int i ) { return wells.get( i ).id() ; }

    @Test
    public void sameColourInSeveralWells() {
        Arrangement a = empty.withWell( well( 0 ), A ).withWell( well( 5 ), A ) ;
        assertEquals( 2, a.wells().size() ) ;
        assertEquals( 1, a.placed().size() ) ;
    }

    @Test
    public void draggingToAFullWellSwaps() {
        Arrangement a = empty.withWell( well( 0 ), A ).withWell( well( 1 ), B ) ;
        Arrangement s = a.withSwapped( well( 0 ), well( 1 ) ) ;
        assertEquals( B, s.wells().get( well( 0 ) ) ) ;
        assertEquals( A, s.wells().get( well( 1 ) ) ) ;
        Arrangement m = a.withSwapped( well( 0 ), well( 3 ) ) ;
        assertNull( m.wells().get( well( 0 ) ) ) ;
        assertEquals( A, m.wells().get( well( 3 ) ) ) ;
        assertEquals( a, a.withSwapped( well( 0 ), well( 0 ) ) ) ;
    }

    @Test
    public void fillsEmptyWellsWithUnplacedColoursInReadingOrder() {
        Arrangement a = empty.withWell( well( 0 ), B ).filledWith( List.of( A, B, C ) ) ;
        assertEquals( B, a.wells().get( well( 0 ) ) ) ;
        assertEquals( A, a.wells().get( well( 1 ) ) ) ;
        assertEquals( C, a.wells().get( well( 2 ) ) ) ;
        assertEquals( 3, a.wells().size() ) ;
        assertTrue( wells.get( 0 ).x() < wells.get( 1 ).x() && wells.get( 0 ).y() < wells.get( 7 ).y() ) ;
    }

    @Test
    public void redesignKeepsColoursOfWellsThatStay() {
        Arrangement a = empty.withWell( well( 0 ), A ).withWell( well( 1 ), B ) ;
        PaletteDesign fewer = design.withElements( design.elements().stream()
                .filter( e -> !e.id().equals( well( 1 ) ) ).map( e -> e.movedBy( 10, 0 ) ).toList() ) ;
        Arrangement after = a.withDesign( fewer ) ;
        assertEquals( 1, after.wells().size() ) ;
        assertEquals( A, after.wells().get( well( 0 ) ) ) ;
    }

    @Test
    public void puddlesOnlyOnMixingAreas() {
        Element m = design.ofKind( Kind.MIXING ).get( 0 ) ;
        assertEquals( 1, empty.withPuddle( new Arrangement.Puddle( A, m.x(), m.y(), 8 ) ).puddles().size() ) ;
        assertEquals( 0, empty.withPuddle( new Arrangement.Puddle( A, -50, -50, 8 ) ).puddles().size() ) ;
    }

    @Test
    public void removedColourLeavesItsWells() {
        CustomPalette p = new CustomPalette( List.of( A, B ) )
                .withArrangement( empty.withWell( well( 0 ), A ).withWell( well( 1 ), A ).withWell( well( 2 ), B ) ) ;
        CustomPalette after = p.withRemoved( A ) ;
        assertEquals( 1, after.arrangements().get( 0 ).wells().size() ) ;
        assertEquals( 1, after.withMoved( 0, 0 ).arrangements().size() ) ;
        assertEquals( 1, p.cleared().arrangements().size() ) ;
        assertTrue( p.cleared().arrangements().get( 0 ).placed().isEmpty() ) ;
    }

    @Test
    public void severalArrangementsPerPalette() {
        Arrangement other = Arrangement.on( DesignTemplates.all().get( 1 ), "Travel" ) ;
        CustomPalette p = CustomPalette.EMPTY.withArrangement( empty ).withArrangement( other ) ;
        assertEquals( 2, p.arrangements().size() ) ;
        assertEquals( List.of( other ), p.withoutArrangement( empty.id() ).arrangements() ) ;
        assertEquals( "Big", p.withArrangement( empty.withName( "Big" ) ).arrangements().get( 0 ).name() ) ;
    }

    @Test
    public void templatesHaveUniquePartsInsideTheirBody() {
        for( PaletteDesign d : DesignTemplates.all() ) {
            assertEquals( d.elements().size(), new HashSet<>( d.elements().stream().map( Element::id ).toList() ).size() ) ;
            assertEquals( d.ofKind( Kind.WELL ).size(), d.wellsInReadingOrder().size() ) ;
            for( Element e : d.elements() ) assertTrue( d.name(), d.outline().getBounds2D().contains( e.shape().getBounds2D() ) ) ;
        }
    }
}
