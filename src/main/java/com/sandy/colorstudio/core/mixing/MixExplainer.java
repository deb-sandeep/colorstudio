package com.sandy.colorstudio.core.mixing;

import com.sandy.colorstudio.colorwheel.HueFamily ;
import com.sandy.colorstudio.core.palette.ColorRef ;
import com.sandy.colorstudio.core.palette.Ingredient ;
import com.sandy.colorstudio.core.palette.RecipeResolver ;

import java.util.ArrayList ;
import java.util.List ;
import java.util.Locale ;
import java.util.Map ;
import java.util.Optional ;
import java.util.function.Function ;

/**
 * Explains a mix in two levels: a one-line summary of what you get, and
 * details on why (hue, saturation, lightness and the recipe in supply paints).
 */
public final class MixExplainer {

    /**
     * @param summary one or two sentences
     * @param details a few short lines, each about one aspect
     */
    public record Explanation( String summary, List<String> details ) {}

    /** Below this fraction of saturation lost, cancellation isn't worth mentioning. */
    private static final double NOTABLE_LOSS = 0.25 ;

    private MixExplainer() {}

    /**
     * @param names display name for a ref
     */
    public static Explanation explain( List<Ingredient> recipe, ResolvedColor result, MixingModel model,
                                       ColorResolver resolver, Function<ColorRef, String> names ) {
        return explain( recipe, result, result, 1.0, model, resolver, names ) ;
    }

    /**
     * @param result  the mix straight from the tube: hue and saturation are explained from it
     * @param diluted the mix at {@code strength}; the same as result at strength 1
     */
    public static Explanation explain( List<Ingredient> recipe, ResolvedColor result, ResolvedColor diluted,
                                       double strength, MixingModel model,
                                       ColorResolver resolver, Function<ColorRef, String> names ) {
        int total = recipe.stream().mapToInt( Ingredient::parts ).sum() ;

        // The main ingredient (most parts; first on a tie) and the paints' average saturation
        Ingredient main = recipe.get( 0 ) ;
        double avgR = 0, maxApart = 0 ;
        List<ResolvedColor> colours = new ArrayList<>() ;
        for( Ingredient i : recipe ) {
            if( i.parts() > main.parts() ) main = i ;
            ResolvedColor c = resolver.resolve( i.ref() ).orElse( result ) ;
            colours.add( c ) ;
            avgR += c.r() * i.parts() / total ;
        }
        for( int a = 0; a < colours.size(); a++ ) {
            for( int b = a + 1; b < colours.size(); b++ ) {
                if( colours.get( a ).r() < 0.05 || colours.get( b ).r() < 0.05 ) continue ;   // greys have no hue
                maxApart = Math.max( maxApart, HueFamily.angularDistance( colours.get( a ).theta(), colours.get( b ).theta() ) ) ;
            }
        }
        double loss = avgR < 1e-6 ? 0 : Math.max( 0, 1 - result.r() / avgR ) ;
        ResolvedColor mainColour = resolver.resolve( main.ref() ).orElse( result ) ;
        String mainName = names.apply( main.ref() ) ;

        String summary = summary( recipe, result, loss, mainName, mainColour ) ;
        if( strength < 1 ) {
            summary += String.format( Locale.ROOT, " Thinned to %d%% strength, it is %s.", Math.round( strength * 100 ),
                                      strength < 0.35 ? "a pale wash" : strength < 0.7 ? "a mid wash" : "a little lighter" ) ;
        }

        List<String> details = new ArrayList<>() ;
        if( recipe.size() > 1 ) {
            double shift = HueFamily.angularDistance( result.theta(), mainColour.theta() ) ;
            details.add( String.format( Locale.ROOT, "Hue θ %d°: %s", Math.round( result.theta() ),
                         result.r() < 0.05 ? "too grey for the hue to matter."
                         : shift < 3 ? "the same as " + mainName + ", the main paint."
                         : String.format( Locale.ROOT, "%d° away from %s, the main paint.", Math.round( shift ), mainName ) ) ) ;

            String sat = String.format( Locale.ROOT, "Saturation r %.2f: the paints average %.2f", result.r(), avgR ) ;
            if( loss >= 0.02 ) {
                sat += String.format( Locale.ROOT, "; %d%% of that cancels%s.", Math.round( loss * 100 ),
                       maxApart > 0 ? String.format( Locale.ROOT, " because their hues are up to %d° apart", Math.round( maxApart ) ) : "" ) ;
            }
            else {
                sat += ", and almost none of it cancels." ;
            }
            details.add( sat ) ;
        }
        details.add( String.format( Locale.ROOT, "Lightness L %.2f: %s (%s model).",
                                    result.lightness(), model.lightnessNote(), model.displayName().toLowerCase( Locale.ROOT ) ) ) ;

        if( strength < 1 ) {
            double drift = HueFamily.angularDistance( diluted.theta(), result.theta() ) ;
            details.add( String.format( Locale.ROOT,
                    "Water: at %d%% strength the wash lightens from L %.2f to %.2f and r reads %.2f instead of %.2f. "
                    + "Thinning lets the white paper through rather than greying the paint%s.",
                    Math.round( strength * 100 ), result.lightness(), diluted.lightness(), diluted.r(), result.r(),
                    drift < 3 ? ", so the hue stays put"
                              : String.format( Locale.ROOT, "; the hue drifts %d° (θ %d° → %d°), as thin washes do",
                                               Math.round( drift ), Math.round( result.theta() ), Math.round( diluted.theta() ) ) ) ) ;
        }

        boolean nested = recipe.stream().anyMatch( i -> i.ref() instanceof ColorRef.MixRef ) ;
        if( nested ) {
            try {
                Map<String, Double> shares = RecipeResolver.supplyShares( recipe, resolver.mixes() ) ;
                List<String> bits = new ArrayList<>() ;
                shares.forEach( ( name, share ) -> bits.add( Math.round( share * 100 ) + "% " + name ) ) ;
                details.add( "In supply paints: " + String.join( " · ", bits ) + "." ) ;
            }
            catch( IllegalArgumentException e ) {
                // An unresolvable nested mix: nothing useful to add
            }
        }
        return new Explanation( summary, details ) ;
    }

    private static String summary( List<Ingredient> recipe, ResolvedColor result, double loss,
                                   String mainName, ResolvedColor mainColour ) {
        if( recipe.size() == 1 ) return "Just " + mainName + ", unmixed." ;

        String colour = saturationWord( result.r() ) + " "
                        + ( result.r() < 0.12 ? "grey" : HueFamily.of( result.theta() ).getDisplayName().toLowerCase( Locale.ROOT ) ) ;
        colour = Character.toUpperCase( colour.charAt( 0 ) ) + colour.substring( 1 ) ;

        double dL = result.lightness() - mainColour.lightness() ;
        String light = Math.abs( dL ) < 0.03 ? "about as light as " + mainName
                     : ( dL > 0 ? "lighter than " : "darker than " ) + mainName ;
        String s = colour + ", " + light + "." ;
        if( loss >= NOTABLE_LOSS ) s += " The hues partly cancel, so it is duller than its paints." ;
        return s ;
    }

    static String saturationWord( double r ) {
        if( r < 0.12 ) return "near-neutral" ;
        if( r < 0.35 ) return "muted" ;
        if( r < 0.65 ) return "moderate" ;
        return "vivid" ;
    }

    /** First colour in the recipe that can't be resolved, if any. */
    public static Optional<ColorRef> unresolved( List<Ingredient> recipe, ColorResolver resolver ) {
        for( Ingredient i : recipe ) {
            if( resolver.resolve( i.ref() ).isEmpty() ) return Optional.of( i.ref() ) ;
        }
        return Optional.empty() ;
    }
}
