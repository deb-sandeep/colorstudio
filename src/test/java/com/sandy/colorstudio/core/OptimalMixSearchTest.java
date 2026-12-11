package com.sandy.colorstudio.core;

import com.sandy.colorstudio.colorwheel.RgbColor ;
import com.sandy.colorstudio.colorwheel.palette.PaletteColor ;
import com.sandy.colorstudio.core.mixing.Dilution ;
import com.sandy.colorstudio.core.mixing.MixingModel ;
import com.sandy.colorstudio.core.mixing.OkLab ;
import com.sandy.colorstudio.core.mixing.OptimalMixSearch ;
import com.sandy.colorstudio.core.mixing.OptimalMixSearch.Candidate ;
import com.sandy.colorstudio.core.mixing.OptimalMixSearch.Result ;
import com.sandy.colorstudio.core.mixing.OptimalMixSearch.Settings ;
import com.sandy.colorstudio.core.mixing.ResolvedColor ;
import com.sandy.colorstudio.core.mixing.WheelVectorModel ;
import com.sandy.colorstudio.core.palette.ColorRef ;
import com.sandy.colorstudio.core.palette.Ingredient ;
import org.junit.Test ;

import java.util.ArrayList ;
import java.util.HashSet ;
import java.util.List ;
import java.util.Set ;
import java.util.concurrent.CancellationException ;

import static org.junit.Assert.* ;

public class OptimalMixSearchTest {

    private static final MixingModel MODEL = new WheelVectorModel() ;

    private static Candidate paint( String name, double r, double theta, double L, boolean inPalette ) {
        return new Candidate( ColorRef.of( name ), ResolvedColor.of( new PaletteColor( name, r, theta, L ) ), inPalette ) ;
    }

    private static final List<Candidate> POOL = List.of(
            paint( "Blue",   0.85,    0, 0.42, true ),
            paint( "Yellow", 0.90,  125, 0.88, true ),
            paint( "Red",    0.85, -115, 0.58, true ),
            paint( "Green",  0.70,   70, 0.55, false ),
            paint( "Umber",  0.30, -165, 0.38, false ) ) ;

    private static RgbColor mixOf( List<Ingredient> recipe, double strength ) {
        List<MixingModel.Part> parts = new ArrayList<>() ;
        for( Ingredient i : recipe ) {
            Candidate c = POOL.stream().filter( p -> p.ref().equals( i.ref() ) ).findFirst().get() ;
            parts.add( new MixingModel.Part( c.color(), i.parts() ) ) ;
        }
        return Dilution.diluteRgb( MODEL.mix( parts ).rgb(), strength ) ;
    }

    private static List<Result> search( RgbColor target, Settings s ) {
        return new OptimalMixSearch( MODEL, POOL, s ).search( target, 5, () -> false, p -> {} ) ;
    }

    @Test
    public void findsAnExactRecipe() {
        List<Ingredient> recipe = List.of( new Ingredient( ColorRef.of( "Blue" ), 2 ), new Ingredient( ColorRef.of( "Yellow" ), 3 ) ) ;
        RgbColor target = mixOf( recipe, 1 ) ;
        Result best = search( target, new Settings( 3, 0.6, 0, false ) ).get( 0 ) ;
        assertTrue( "ΔE " + best.deltaE(), best.deltaE() < 0.5 ) ;
        assertEquals( Set.of( ColorRef.of( "Blue" ), ColorRef.of( "Yellow" ) ), refs( best ) ) ;
    }

    @Test
    public void usesWaterForAPaleTarget() {
        RgbColor target = mixOf( List.of( new Ingredient( ColorRef.of( "Red" ), 1 ) ), 0.3 ) ;
        Result best = search( target, Settings.defaults( false ) ).get( 0 ) ;
        assertEquals( Set.of( ColorRef.of( "Red" ) ), refs( best ) ) ;
        assertEquals( 0.3, best.strength(), 0.03 ) ;
        assertTrue( best.deltaE() < 1 ) ;

        Result dry = search( target, new Settings( 3, 0.6, 0, false ) ).get( 0 ) ;
        assertEquals( 1.0, dry.strength(), 0 ) ;
        assertTrue( dry.deltaE() > best.deltaE() + 5 ) ;
    }

    @Test
    public void resultsAreReportedAsThePaneWouldShowThem() {
        RgbColor target = new RgbColor( 120, 140, 90 ) ;
        for( Result r : search( target, Settings.defaults( true ) ) ) {
            RgbColor shown = mixOf( r.recipe(), r.strength() ) ;
            assertEquals( shown.toHex(), r.color().rgb().toHex() ) ;
            assertEquals( OkLab.display( OkLab.deltaE( shown, target ) ), r.deltaE(), 1e-9 ) ;
        }
    }

    @Test
    public void alternativesAreBestFirstWithDistinctColours() {
        List<Result> all = search( new RgbColor( 120, 140, 90 ), Settings.defaults( true ) ) ;
        assertEquals( 5, all.size() ) ;
        Set<Set<ColorRef>> sets = new HashSet<>() ;
        for( int i = 0; i < all.size(); i++ ) {
            assertTrue( sets.add( refs( all.get( i ) ) ) ) ;
            if( i > 0 ) assertTrue( all.get( i - 1 ).cost() <= all.get( i ).cost() ) ;
        }
    }

    @Test
    public void respectsMaxColoursAndLowestTerms() {
        for( Result r : search( new RgbColor( 90, 70, 60 ), new Settings( 2, 0, 0, true ) ) ) {
            assertTrue( r.recipe().size() <= 2 ) ;
            if( r.recipe().size() == 2 ) {
                int a = r.recipe().get( 0 ).parts(), b = r.recipe().get( 1 ).parts() ;
                assertEquals( 1, java.math.BigInteger.valueOf( a ).gcd( java.math.BigInteger.valueOf( b ) ).intValue() ) ;
                assertTrue( a <= 8 && b <= 8 ) ;
            }
        }
    }

    @Test
    public void preferringThePaletteAvoidsOffPaletteColoursWhenCloseEnough() {
        // Green is just reachable from Blue + Yellow; with the palette preferred, those win
        RgbColor target = mixOf( List.of( new Ingredient( ColorRef.of( "Green" ), 1 ) ), 1 ) ;
        Result free      = search( target, Settings.defaults( false ) ).get( 0 ) ;
        Result preferred = search( target, new Settings( 3, 0.6, 20, true ) ).get( 0 ) ;
        assertEquals( Set.of( ColorRef.of( "Green" ) ), refs( free ) ) ;
        for( Ingredient i : preferred.recipe() ) assertFalse( i.ref().id().equals( "Green" ) || i.ref().id().equals( "Umber" ) ) ;
    }

    @Test( expected = CancellationException.class )
    public void cancels() {
        new OptimalMixSearch( MODEL, POOL, Settings.defaults( true ) ).search( new RgbColor( 1, 2, 3 ), 5, () -> true, p -> {} ) ;
    }

    @Test
    public void ratiosAreInLowestTerms() {
        List<int[]> pairs = ratiosOf( 2, 8 ) ;
        assertTrue( pairs.stream().noneMatch( p -> p[0] == 2 && p[1] == 2 ) ) ;
        assertTrue( pairs.stream().anyMatch( p -> p[0] == 3 && p[1] == 8 ) ) ;
        assertEquals( 115, ratiosOf( 3, 5 ).size() ) ;
    }

    private static List<int[]> ratiosOf( int k, int max ) {
        try {
            var m = OptimalMixSearch.class.getDeclaredMethod( "ratios", int.class, int.class ) ;
            m.setAccessible( true ) ;
            @SuppressWarnings( "unchecked" ) List<int[]> out = (List<int[]>) m.invoke( null, k, max ) ;
            return out ;
        }
        catch( ReflectiveOperationException e ) { throw new AssertionError( e ) ; }
    }

    private static Set<ColorRef> refs( Result r ) {
        Set<ColorRef> s = new HashSet<>() ;
        for( Ingredient i : r.recipe() ) s.add( i.ref() ) ;
        return s ;
    }
}
