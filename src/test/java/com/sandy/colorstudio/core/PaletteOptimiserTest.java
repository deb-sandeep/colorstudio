package com.sandy.colorstudio.core;

import com.sandy.colorstudio.colorwheel.RgbColor ;
import com.sandy.colorstudio.colorwheel.palette.PaletteColor ;
import com.sandy.colorstudio.core.mixing.MixingModel ;
import com.sandy.colorstudio.core.mixing.OptimalMixSearch ;
import com.sandy.colorstudio.core.mixing.OptimalMixSearch.Candidate ;
import com.sandy.colorstudio.core.mixing.PaletteOptimiser ;
import com.sandy.colorstudio.core.mixing.PaletteOptimiser.Target ;
import com.sandy.colorstudio.core.mixing.ResolvedColor ;
import com.sandy.colorstudio.core.mixing.WheelVectorModel ;
import com.sandy.colorstudio.core.palette.ColorRef ;
import org.junit.Test ;

import java.util.List ;
import java.util.concurrent.CancellationException ;

import static org.junit.Assert.* ;

public class PaletteOptimiserTest {

    private static final MixingModel MODEL = new WheelVectorModel() ;
    private static final OptimalMixSearch.Settings SETTINGS = OptimalMixSearch.Settings.defaults( false ) ;

    private static Candidate paint( String name, double r, double theta, double L ) {
        return new Candidate( ColorRef.of( name ), ResolvedColor.of( new PaletteColor( name, r, theta, L ) ), false ) ;
    }

    private static final Candidate BLUE   = paint( "Blue",   0.85,    0, 0.42 ) ;
    private static final Candidate YELLOW = paint( "Yellow", 0.90,  125, 0.88 ) ;
    private static final Candidate RED    = paint( "Red",    0.85, -115, 0.58 ) ;
    private static final Candidate GREEN  = paint( "Green",  0.70,   70, 0.55 ) ;
    private static final Candidate UMBER  = paint( "Umber",  0.30, -165, 0.38 ) ;
    private static final List<Candidate> POOL = List.of( BLUE, YELLOW, RED, GREEN, UMBER ) ;

    private static RgbColor rgb( Candidate c ) {
        return c.color().rgb() ;
    }

    private static List<String> names( List<Candidate> cs ) {
        return cs.stream().map( c -> c.ref().id() ).toList() ;
    }

    @Test
    public void picksThePaintsTheImageIsMadeOf() {
        // The image is mostly red and blue: those two (in either order) cover it exactly
        List<Target> targets = List.of( new Target( rgb( RED ), 0.6 ), new Target( rgb( BLUE ), 0.4 ) ) ;
        PaletteOptimiser.Outcome o = new PaletteOptimiser( MODEL, SETTINGS ).optimise( targets, POOL, List.of(), 2, () -> false, p -> {} ) ;
        assertEquals( List.of( "Red", "Blue" ), names( o.added() ) ) ;   // the bigger share first
        assertEquals( 0, o.meanDeltaE(), 0.5 ) ;
        assertEquals( PaletteOptimiser.CAP, o.startDeltaE(), 1e-9 ) ;
        for( PaletteOptimiser.Coverage c : o.coverage() ) assertTrue( c.deltaE() < 0.5 ) ;
    }

    @Test
    public void stopsWhenMorePaintsWouldNotHelp() {
        List<Target> targets = List.of( new Target( rgb( YELLOW ), 1 ) ) ;
        PaletteOptimiser.Outcome o = new PaletteOptimiser( MODEL, SETTINGS ).optimise( targets, POOL, List.of(), 4, () -> false, p -> {} ) ;
        assertEquals( List.of( "Yellow" ), names( o.added() ) ) ;
        assertTrue( o.stoppedEarly() ) ;
    }

    @Test
    public void buildsOnTheStartingPaints() {
        Candidate red = new Candidate( RED.ref(), RED.color(), true ) ;
        List<Target> targets = List.of( new Target( rgb( RED ), 0.5 ), new Target( rgb( GREEN ), 0.5 ) ) ;
        PaletteOptimiser.Outcome o = new PaletteOptimiser( MODEL, SETTINGS ).optimise( targets, POOL, List.of( red ), 3, () -> false, p -> {} ) ;
        assertFalse( "the palette's own paint isn't suggested again", names( o.added() ).contains( "Red" ) ) ;
        assertEquals( "Green", names( o.added() ).get( 0 ) ) ;
        assertTrue( o.startDeltaE() > o.meanDeltaE() ) ;
        assertEquals( "Red", o.coverage().get( 0 ).best().recipe().get( 0 ).ref().id() ) ;
    }

    @Test
    public void bestWithMatchesTheFullSearch() {
        OptimalMixSearch s = new OptimalMixSearch( MODEL, POOL, SETTINGS ) ;
        RgbColor target = new RgbColor( 120, 140, 60 ) ;
        OptimalMixSearch.Result full = s.search( target, 1, () -> false, p -> {} ).get( 0 ) ;
        assertEquals( full.cost(), s.bestWith( target, -1 ).cost(), 1e-9 ) ;
        // Forced to use Umber: every ingredient list contains it, and it can't beat the free search
        OptimalMixSearch.Result withUmber = s.bestWith( target, 4 ) ;
        assertTrue( withUmber.recipe().stream().anyMatch( i -> i.ref().id().equals( "Umber" ) ) ) ;
        assertTrue( withUmber.cost() >= full.cost() - 1e-9 ) ;
    }

    @Test( expected = CancellationException.class )
    public void cancels() {
        new PaletteOptimiser( MODEL, SETTINGS ).optimise( List.of( new Target( rgb( RED ), 1 ) ), POOL, List.of(), 2, () -> true, p -> {} ) ;
    }
}
