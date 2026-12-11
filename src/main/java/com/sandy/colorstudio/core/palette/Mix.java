package com.sandy.colorstudio.core.palette;

import java.util.ArrayList ;
import java.util.Comparator ;
import java.util.HashSet ;
import java.util.List ;
import java.util.Set ;

/**
 * A saved custom mix: a recipe and the mixing model that turns it into a
 * colour. Its colour, r, theta and hex are never stored; they are worked
 * out from the recipe whenever needed, so they can't go stale.
 *
 * Ingredients may be paints or other mixes (nested mixes). A mix can only
 * use mixes that already exist, so recipes can't form a cycle; files are
 * checked anyway (see {@link CustomPalette}).
 *
 * @param id      "mix:N", unique within its palette
 * @param name    shown everywhere the mix appears
 * @param modelId the mixing model the colour comes from, e.g. "wheel-vector"
 * @param recipe  at least one ingredient, no colour twice
 * @param strength how much it is thinned with water: 1 straight from the
 *                 tube, down towards 0 (all water). See {@code Dilution}.
 */
public record Mix( String id, String name, String modelId, List<Ingredient> recipe, double strength ) {

    /** Undiluted. */
    public Mix( String id, String name, String modelId, List<Ingredient> recipe ) {
        this( id, name, modelId, recipe, 1.0 ) ;
    }

    public Mix {
        if( !( strength > 0 && strength <= 1 ) ) throw new IllegalArgumentException( "Mix " + id + " strength must be in (0, 1]: " + strength ) ;
        if( id == null || !id.startsWith( ColorRef.MIX_PREFIX ) ) throw new IllegalArgumentException( "Not a mix id: " + id ) ;
        if( name == null || name.isBlank() ) throw new IllegalArgumentException( "Mix " + id + " has no name" ) ;
        recipe = List.copyOf( recipe ) ;
        if( recipe.isEmpty() ) throw new IllegalArgumentException( "Mix " + id + " has an empty recipe" ) ;
        Set<ColorRef> seen = new HashSet<>() ;
        for( Ingredient i : recipe ) {
            if( !seen.add( i.ref() ) ) throw new IllegalArgumentException( "Mix " + id + " lists " + i.ref().id() + " twice" ) ;
            if( i.ref().id().equals( id ) ) throw new IllegalArgumentException( "Mix " + id + " uses itself" ) ;
        }
    }

    public ColorRef.MixRef ref() {
        return new ColorRef.MixRef( id ) ;
    }

    public int totalParts() {
        return recipe.stream().mapToInt( Ingredient::parts ).sum() ;
    }

    /** True if this mix makes the same colour as the recipe: same model, proportions and strength. */
    public boolean sameRecipe( List<Ingredient> other, String otherModelId, double otherStrength ) {
        return modelId.equals( otherModelId ) && Math.abs( strength - otherStrength ) < 0.005
               && normalised( recipe ).equals( normalised( other ) ) ;
    }

    /** As {@link #sameRecipe(List, String, double)} at full strength. */
    public boolean sameRecipe( List<Ingredient> other, String otherModelId ) {
        return sameRecipe( other, otherModelId, 1.0 ) ;
    }

    /** Parts divided by their common factor, in a fixed order: 4:2 and 2:1 compare equal. */
    public static List<Ingredient> normalised( List<Ingredient> recipe ) {
        int g = 0 ;
        for( Ingredient i : recipe ) g = gcd( g, i.parts() ) ;
        List<Ingredient> out = new ArrayList<>() ;
        for( Ingredient i : recipe ) out.add( i.withParts( i.parts() / Math.max( 1, g ) ) ) ;
        out.sort( Comparator.comparing( i -> i.ref().id() ) ) ;
        return out ;
    }

    /** The number in "mix:N", or -1 if it isn't a number. */
    public static int number( String mixId ) {
        try {
            return Integer.parseInt( mixId.substring( ColorRef.MIX_PREFIX.length() ) ) ;
        }
        catch( RuntimeException e ) {
            return -1 ;
        }
    }

    private static int gcd( int a, int b ) {
        return b == 0 ? a : gcd( b, a % b ) ;
    }
}
