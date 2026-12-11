package com.sandy.colorstudio.core.mixing;

import com.sandy.colorstudio.colorwheel.palette.PaletteColor ;
import com.sandy.colorstudio.core.palette.ColorRef ;
import com.sandy.colorstudio.core.palette.Ingredient ;
import com.sandy.colorstudio.core.palette.Mix ;

import java.util.ArrayList ;
import java.util.HashMap ;
import java.util.HashSet ;
import java.util.List ;
import java.util.Map ;
import java.util.Optional ;
import java.util.Set ;
import java.util.function.Function ;

/**
 * Works out the actual colour of any ref: a paint's from the supply, a
 * mix's from its recipe and model. A nested mix enters its parent as its
 * own (resolved) colour. Results are remembered, so build a new resolver
 * when the supply or the palette's mixes change.
 *
 * A colour that can't be worked out (a paint missing from the supply, or a
 * mix that uses one) resolves to empty.
 */
public final class ColorResolver {

    private final Function<String, Optional<PaletteColor>> paints ;
    private final Map<String, Mix>                          mixes ;
    private final Map<String, Optional<ResolvedColor>>      cache    = new HashMap<>() ;
    private final Set<String>                               resolving = new HashSet<>() ;

    /**
     * @param paints supply paint by name
     * @param mixes  mix definitions by id
     */
    public ColorResolver( Function<String, Optional<PaletteColor>> paints, Map<String, Mix> mixes ) {
        this.paints = paints ;
        this.mixes  = mixes ;
    }

    public Optional<ResolvedColor> resolve( ColorRef ref ) {
        if( ref instanceof ColorRef.PaintRef p ) {
            return paints.apply( p.name() ).map( ResolvedColor::of ) ;
        }
        String id = ref.id() ;
        Optional<ResolvedColor> known = cache.get( id ) ;
        if( known != null ) return known ;

        Mix m = mixes.get( id ) ;
        Optional<ResolvedColor> result = Optional.empty() ;
        if( m != null && resolving.add( id ) ) {   // a cycle resolves to empty rather than looping
            try {
                result = mix( m.recipe(), MixingModels.byId( m.modelId() ) )
                         .map( full -> Dilution.dilute( full, m.strength() ) ) ;
            }
            finally {
                resolving.remove( id ) ;
            }
        }
        cache.put( id, result ) ;
        return result ;
    }

    /** The colour of a recipe under a model, straight from the tube; empty if any ingredient can't be resolved. */
    public Optional<ResolvedColor> mix( List<Ingredient> recipe, MixingModel model ) {
        if( recipe.isEmpty() ) return Optional.empty() ;
        List<MixingModel.Part> parts = new ArrayList<>() ;
        for( Ingredient i : recipe ) {
            Optional<ResolvedColor> c = resolve( i.ref() ) ;
            if( c.isEmpty() ) return Optional.empty() ;
            parts.add( new MixingModel.Part( c.get(), i.parts() ) ) ;
        }
        return Optional.of( model.mix( parts ) ) ;
    }

    public Map<String, Mix> mixes() {
        return mixes ;
    }
}
