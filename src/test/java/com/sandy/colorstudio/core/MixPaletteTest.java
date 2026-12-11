package com.sandy.colorstudio.core;

import com.sandy.colorstudio.core.palette.ColorRef ;
import com.sandy.colorstudio.core.palette.CustomPalette ;
import com.sandy.colorstudio.core.palette.Ingredient ;
import com.sandy.colorstudio.core.palette.Mix ;
import com.sandy.colorstudio.core.palette.RecipeResolver ;
import org.junit.Test ;

import java.util.List ;
import java.util.Map ;

import static org.junit.Assert.* ;

public class MixPaletteTest {

    private static final ColorRef U = ColorRef.of( "Ultramarine" ) ;
    private static final ColorRef S = ColorRef.of( "Burnt Sienna" ) ;
    private static final ColorRef W = ColorRef.of( "Titanium White" ) ;

    private static Mix mix( String id, String name, Ingredient... recipe ) {
        return new Mix( id, name, "wheel-vector", List.of( recipe ) ) ;
    }

    @Test
    public void addingAMixAddsMissingSourcesFirst() {
        CustomPalette p = new CustomPalette( List.of( U ) ) ;
        Mix grey = mix( "mix:1", "Grey", new Ingredient( U, 2 ), new Ingredient( S, 1 ) ) ;
        assertEquals( List.of( S ), p.missingSources( grey.recipe() ) ) ;

        CustomPalette after = p.withMix( grey ) ;
        assertEquals( List.of( U, S, grey.ref() ), after.members() ) ;
        assertEquals( 1, after.mixCount() ) ;
        assertEquals( "mix:2", after.nextMixId() ) ;
    }

    @Test
    public void missingSourcesFollowNestedMixes() {
        Mix grey  = mix( "mix:1", "Grey", new Ingredient( U, 1 ), new Ingredient( S, 1 ) ) ;
        CustomPalette p = CustomPalette.EMPTY.withMix( grey ) ;          // U, S, grey
        p = p.withRemoved( U ).withRemoved( grey.ref() ) ;               // grey's definition goes: nothing needs it
        assertTrue( p.mixes().isEmpty() ) ;

        p = CustomPalette.EMPTY.withMix( grey ).withRemoved( U ) ;       // grey stays, U is gone
        Mix light = mix( "mix:2", "Light grey", new Ingredient( grey.ref(), 1 ), new Ingredient( W, 3 ) ) ;
        assertEquals( List.of( W ), p.missingSources( light.recipe() ) ) ;   // grey is a member; U is not needed directly…

        CustomPalette q = p.withRemoved( grey.ref() ) ;                 // …but once grey isn't a member
        // its definition is gone too, so test the case where grey is kept by another mix instead:
        CustomPalette r = p.withMix( light ).withRemoved( grey.ref() ) ;
        assertTrue( r.mix( "mix:1" ).isPresent() ) ;                     // still needed by "Light grey"
        assertEquals( List.of( U, grey.ref() ), r.missingSources( List.of( new Ingredient( grey.ref(), 1 ) ) ) ) ;
        assertTrue( q.mixes().isEmpty() ) ;
    }

    @Test
    public void undoIsExactBecausePalettesAreValues() {
        Mix grey = mix( "mix:1", "Grey", new Ingredient( U, 1 ), new Ingredient( S, 1 ) ) ;
        CustomPalette before = new CustomPalette( List.of( U, S ) ) ;
        CustomPalette after  = before.withMix( grey ) ;
        assertEquals( before, after.withRemoved( grey.ref() ) ) ;
    }

    @Test
    public void sameRecipeIgnoresScaleAndOrder() {
        Mix grey = mix( "mix:1", "Grey", new Ingredient( U, 2 ), new Ingredient( S, 1 ) ) ;
        assertTrue ( grey.sameRecipe( List.of( new Ingredient( S, 2 ), new Ingredient( U, 4 ) ), "wheel-vector" ) ) ;
        assertFalse( grey.sameRecipe( List.of( new Ingredient( S, 1 ), new Ingredient( U, 1 ) ), "wheel-vector" ) ) ;
        assertFalse( grey.sameRecipe( List.of( new Ingredient( U, 2 ), new Ingredient( S, 1 ) ), "linear-rgb" ) ) ;
    }

    @Test( expected = IllegalArgumentException.class )
    public void cyclesAreRejected() {
        Mix a = mix( "mix:1", "A", new Ingredient( U, 1 ), new Ingredient( ColorRef.of( "mix:2" ), 1 ) ) ;
        Mix b = mix( "mix:2", "B", new Ingredient( S, 1 ), new Ingredient( ColorRef.of( "mix:1" ), 1 ) ) ;
        new CustomPalette( List.of( a.ref() ), Map.of( a.id(), a, b.id(), b ) ) ;
    }

    @Test
    public void supplySharesFlattenNestedMixes() {
        Mix grey = mix( "mix:1", "Grey", new Ingredient( U, 1 ), new Ingredient( S, 1 ) ) ;
        Map<String, Double> shares = RecipeResolver.supplyShares(
                List.of( new Ingredient( U, 2 ), new Ingredient( grey.ref(), 1 ) ), Map.of( grey.id(), grey ) ) ;
        assertEquals( List.of( "Ultramarine", "Burnt Sienna" ), List.copyOf( shares.keySet() ) ) ;   // largest first
        assertEquals( 5 / 6.0, shares.get( "Ultramarine" ), 1e-9 ) ;
        assertEquals( 1 / 6.0, shares.get( "Burnt Sienna" ), 1e-9 ) ;
    }
}
