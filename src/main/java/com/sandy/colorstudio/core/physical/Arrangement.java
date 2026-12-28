package com.sandy.colorstudio.core.physical;

import com.sandy.colorstudio.core.palette.ColorRef ;
import com.sandy.colorstudio.core.physical.PaletteDesign.Element ;
import com.sandy.colorstudio.core.physical.PaletteDesign.Kind ;

import java.util.ArrayList ;
import java.util.Collections ;
import java.util.HashSet ;
import java.util.LinkedHashMap ;
import java.util.List ;
import java.util.Map ;
import java.util.Set ;
import java.util.UUID ;
import java.util.function.Predicate ;

/**
 * A custom palette's colours laid out on a physical palette: which colour is
 * in which well, and the puddles of mixes on the mixing areas. One colour
 * may be in any number of wells. A custom palette can have several.
 *
 * It holds its own copy of the design, so the palette file stands alone.
 * Colours in wells the design doesn't have, and puddles that aren't on a
 * mixing area, are dropped. Immutable.
 *
 * @param wells   colour by well id
 * @param puddles in drawing order
 */
public record Arrangement( String id, String name, PaletteDesign design,
                           Map<String, ColorRef> wells, List<Puddle> puddles ) {

    /** A puddle of a mix. @param x centre, mm @param y centre, mm @param radius mm */
    public record Puddle( ColorRef ref, double x, double y, double radius ) {
        public Puddle {
            if( !Double.isFinite( x + y + radius ) ) throw new IllegalArgumentException( "A puddle has an invalid position" ) ;
            radius = Math.max( 2, Math.min( 100, radius ) ) ;
        }
        public Puddle at( double nx, double ny )   { return new Puddle( ref, nx, ny, radius ) ; }
        public Puddle withRadius( double r )       { return new Puddle( ref, x, y, r ) ; }
    }

    public Arrangement {
        if( id == null || id.isBlank() ) throw new IllegalArgumentException( "An arrangement has no id" ) ;
        if( design == null ) throw new IllegalArgumentException( "An arrangement has no design" ) ;
        design = design.withPhoto( null ) ;   // the photo is only for the designer
        if( name == null || name.isBlank() ) name = design.name() ;
        Map<String, ColorRef> kept = new LinkedHashMap<>() ;
        for( Element e : design.ofKind( Kind.WELL ) ) {
            ColorRef ref = wells.get( e.id() ) ;
            if( ref != null ) kept.put( e.id(), ref ) ;
        }
        wells   = Collections.unmodifiableMap( kept ) ;
        List<Puddle> on = new ArrayList<>() ;
        for( Puddle p : puddles ) if( design.at( Kind.MIXING, p.x(), p.y() ).isPresent() ) on.add( p ) ;
        puddles = List.copyOf( on ) ;
    }

    /** An empty arrangement on a design. */
    public static Arrangement on( PaletteDesign design, String name ) {
        return new Arrangement( newId(), name, design, Map.of(), List.of() ) ;
    }

    private static String newId() {
        return UUID.randomUUID().toString().substring( 0, 8 ) ;
    }

    public Arrangement withName( String n )            { return new Arrangement( id, n, design, wells, puddles ) ; }
    public Arrangement withDesign( PaletteDesign d )   { return new Arrangement( id, name, d, wells, puddles ) ; }
    public Arrangement copyAs( String n )              { return new Arrangement( newId(), n, design, wells, puddles ) ; }
    public Arrangement emptied()                       { return new Arrangement( id, name, design, Map.of(), List.of() ) ; }

    /** Puts a colour in a well, replacing what it held; null empties the well. */
    public Arrangement withWell( String wellId, ColorRef ref ) {
        Map<String, ColorRef> m = new LinkedHashMap<>( wells ) ;
        if( ref == null ) m.remove( wellId ) ;
        else              m.put( wellId, ref ) ;
        return new Arrangement( id, name, design, m, puddles ) ;
    }

    /** Swaps what two wells hold: a move, if the second is empty. */
    public Arrangement withSwapped( String from, String to ) {
        ColorRef a = wells.get( from ), b = wells.get( to ) ;
        return withWell( from, b ).withWell( to, a ) ;
    }

    public Arrangement withPuddle( Puddle p ) {
        List<Puddle> l = new ArrayList<>( puddles ) ;
        l.add( p ) ;
        return new Arrangement( id, name, design, wells, l ) ;
    }

    /** Replaces a puddle, which comes to the top; null takes it away. */
    public Arrangement withPuddle( int index, Puddle p ) {
        List<Puddle> l = new ArrayList<>( puddles ) ;
        l.remove( index ) ;
        if( p != null ) l.add( p ) ;
        return new Arrangement( id, name, design, wells, l ) ;
    }

    /** Puts the colours that aren't in any well yet into the empty wells, in reading order, as far as they go. */
    public Arrangement filledWith( List<ColorRef> colours ) {
        List<ColorRef> todo = new ArrayList<>( colours ) ;
        todo.removeAll( wells.values() ) ;
        Map<String, ColorRef> m = new LinkedHashMap<>( wells ) ;
        for( Element e : design.wellsInReadingOrder() ) {
            if( todo.isEmpty() ) break ;
            if( !m.containsKey( e.id() ) ) m.put( e.id(), todo.remove( 0 ) ) ;
        }
        return new Arrangement( id, name, design, m, puddles ) ;
    }

    /** Only the colours that pass; the same object if that is all of them. */
    public Arrangement keeping( Predicate<ColorRef> known ) {
        if( wells.values().stream().allMatch( known ) && puddles.stream().allMatch( p -> known.test( p.ref() ) ) ) return this ;
        Map<String, ColorRef> m = new LinkedHashMap<>( wells ) ;
        m.values().removeIf( known.negate() ) ;
        return new Arrangement( id, name, design, m, puddles.stream().filter( p -> known.test( p.ref() ) ).toList() ) ;
    }

    /** Every colour in a well or a puddle. */
    public Set<ColorRef> placed() {
        Set<ColorRef> s = new HashSet<>( wells.values() ) ;
        for( Puddle p : puddles ) s.add( p.ref() ) ;
        return s ;
    }
}
