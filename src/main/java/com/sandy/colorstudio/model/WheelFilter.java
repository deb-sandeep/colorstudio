package com.sandy.colorstudio.model;

import com.sandy.colorstudio.colorwheel.HueFamily ;
import com.sandy.colorstudio.colorwheel.palette.PaletteColor ;
import com.sandy.colorstudio.colorwheel.palette.PaletteManager ;
import com.sandy.colorstudio.colorwheel.palette.PaletteQuery ;

import java.util.LinkedHashSet ;
import java.util.Collections ;
import java.util.EnumSet ;
import java.util.Set ;

/**
 * Which colours the wheel shows at full strength. Colours that don't match
 * are dimmed, never hidden. Immutable; change it with the with* methods.
 *
 * @param name      fuzzy name match (see {@link PaletteManager}); blank = any
 * @param families  hue families; a colour passes if it is in any of them. Empty means all
 * @param minR      only colours with r at least this
 * @param thetaFrom start of the hue range, degrees -180..180
 * @param thetaTo   end of the hue range; swept anticlockwise from thetaFrom,
 *                  so from &gt; to wraps through ±180
 */
public record WheelFilter( String name, Set<HueFamily> families, double minR,
                           int thetaFrom, int thetaTo ) {

    public static final WheelFilter NONE = new WheelFilter( "", Set.of(), 0, -180, 180 ) ;

    /** families: a paint passes if it is in any of them; empty (or all of them) means every family. */
    public WheelFilter {
        name     = name == null ? "" : name ;
        families = families == null || families.isEmpty() || families.size() == HueFamily.values().length
                   ? Set.of() : Collections.unmodifiableSet( EnumSet.copyOf( families ) ) ;
    }

    public boolean isNone() {
        return equals( NONE ) ;
    }

    public WheelFilter withName( String n )          { return new WheelFilter( n,    families, minR, thetaFrom, thetaTo ) ; }
    public WheelFilter withMinR( double r )          { return new WheelFilter( name, families, r,    thetaFrom, thetaTo ) ; }
    public WheelFilter withTheta( int from, int to ) { return new WheelFilter( name, families, minR, from,      to      ) ; }
    public WheelFilter withFamilies( Set<HueFamily> f ) { return new WheelFilter( name, f, minR, thetaFrom, thetaTo ) ; }

    /** Only this family (null: every family). */
    public WheelFilter withFamily( HueFamily f ) {
        return withFamilies( f == null ? Set.of() : Set.of( f ) ) ;
    }

    /** Adds the family to the selection, or takes it out if it is there. */
    public WheelFilter withFamilyToggled( HueFamily f ) {
        Set<HueFamily> s = families.isEmpty() ? EnumSet.noneOf( HueFamily.class ) : EnumSet.copyOf( families ) ;
        if( !s.remove( f ) ) s.add( f ) ;
        return withFamilies( s ) ;
    }

    /** Names of the supply paints that pass the filter, in supply order. */
    public Set<String> matchingNames( PaletteManager supply ) {
        PaletteQuery q = new PaletteQuery() ;
        if( !name.isBlank() )     q.name( name ) ;
        if( minR > 0 )            q.luminosity( minR, 1.0 ) ;
        if( hasThetaRange() )     q.angle( thetaFrom, thetaTo ) ;

        Set<String> names = new LinkedHashSet<>() ;
        for( PaletteColor c : supply.search( q ) ) {
            if( families.isEmpty() || families.contains( HueFamily.of( c.getTheta() ) ) ) {
                names.add( c.getName() ) ;
            }
        }
        return names ;
    }

    private boolean hasThetaRange() {
        return !( thetaFrom == -180 && thetaTo == 180 ) ;
    }
}
