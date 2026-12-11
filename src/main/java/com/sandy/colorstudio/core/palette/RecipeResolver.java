package com.sandy.colorstudio.core.palette;

import java.util.ArrayList ;
import java.util.LinkedHashMap ;
import java.util.List ;
import java.util.Map ;

/**
 * Flattens a recipe to supply paints: nested mixes are replaced by their
 * own recipes, scaled by their share. "2 Ultramarine + 1 (mix of 1 Ultramarine
 * + 1 Burnt Sienna)" becomes 83% Ultramarine, 17% Burnt Sienna.
 */
public final class RecipeResolver {

    private RecipeResolver() {}

    /**
     * Supply paint shares, largest first, summing to 1.
     *
     * @param mixes definitions for any mixes the recipe uses
     * @throws IllegalArgumentException for an unknown mix or a cycle
     */
    public static Map<String, Double> supplyShares( List<Ingredient> recipe, Map<String, Mix> mixes ) {
        Map<String, Double> shares = new LinkedHashMap<>() ;
        add( recipe, 1.0, mixes, shares, new ArrayList<>() ) ;

        List<Map.Entry<String, Double>> sorted = new ArrayList<>( shares.entrySet() ) ;
        sorted.sort( ( a, b ) -> Double.compare( b.getValue(), a.getValue() ) ) ;
        Map<String, Double> out = new LinkedHashMap<>() ;
        for( Map.Entry<String, Double> e : sorted ) out.put( e.getKey(), e.getValue() ) ;
        return out ;
    }

    private static void add( List<Ingredient> recipe, double scale, Map<String, Mix> mixes,
                             Map<String, Double> shares, List<String> path ) {
        double total = recipe.stream().mapToInt( Ingredient::parts ).sum() ;
        for( Ingredient i : recipe ) {
            double share = scale * i.parts() / total ;
            if( i.ref() instanceof ColorRef.MixRef ) {
                String id = i.ref().id() ;
                Mix m = mixes.get( id ) ;
                if( m == null )         throw new IllegalArgumentException( "Unknown mix " + id ) ;
                if( path.contains( id ) ) throw new IllegalArgumentException( "Mix recipes form a cycle through " + id ) ;
                path.add( id ) ;
                add( m.recipe(), share, mixes, shares, path ) ;
                path.remove( path.size() - 1 ) ;
            }
            else {
                shares.merge( i.ref().id(), share, Double::sum ) ;
            }
        }
    }
}
