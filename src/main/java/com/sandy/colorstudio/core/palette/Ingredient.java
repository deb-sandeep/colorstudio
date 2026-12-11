package com.sandy.colorstudio.core.palette;

/**
 * One line of a recipe: a colour (paint or mix) and how many parts of it.
 *
 * @param ref   the colour
 * @param parts whole parts, at least 1
 */
public record Ingredient( ColorRef ref, int parts ) {

    public Ingredient {
        if( ref == null ) throw new IllegalArgumentException( "Ingredient has no colour" ) ;
        if( parts < 1 )   throw new IllegalArgumentException( "Parts must be at least 1: " + parts ) ;
    }

    public Ingredient withParts( int p ) {
        return new Ingredient( ref, p ) ;
    }
}
