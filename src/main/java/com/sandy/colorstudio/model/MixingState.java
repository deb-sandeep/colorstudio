package com.sandy.colorstudio.model;

import com.sandy.colorstudio.core.mixing.Dilution ;
import com.sandy.colorstudio.core.mixing.MixingModels ;
import com.sandy.colorstudio.core.palette.ColorRef ;
import com.sandy.colorstudio.core.palette.Ingredient ;

import java.util.ArrayList ;
import java.util.List ;

/**
 * What is in the mixing pane: the ingredients in their wells, the name
 * typed for the mix, the mixing model and how much water thins it. The live mix exists only here
 * until it is added to the palette. Not undoable (like the view state),
 * and saved with the session (M6), never as a mix.
 *
 * @param ingredients in well order, no colour twice, at most {@value #MAX_INGREDIENTS}
 * @param name        typed name, "" for the automatic one
 * @param modelId     mixing model id
 * @param strength    thinned with water: 1 straight from the tube, down to
 *                    {@link Dilution#MIN_STRENGTH}
 * @param editingMixId the saved mix this pane is editing ("mix:N"), or null:
 *                    set when a recipe is loaded or the live mix is saved, so
 *                    changes can update that mix or be saved as a new one
 */
public record MixingState( List<Ingredient> ingredients, String name, String modelId, double strength,
                           String editingMixId ) {

    public static final int MAX_INGREDIENTS = 8 ;
    public static final int MAX_PARTS       = 20 ;

    public static final MixingState EMPTY = new MixingState( List.of(), "", MixingModels.DEFAULT.id(), 1.0, null ) ;

    /** Undiluted. */
    public MixingState( List<Ingredient> ingredients, String name, String modelId ) {
        this( ingredients, name, modelId, 1.0, null ) ;
    }

    public MixingState {
        ingredients = List.copyOf( ingredients ) ;
        name        = name == null ? "" : name ;
        modelId     = MixingModels.byId( modelId ).id() ;
        strength    = Double.isNaN( strength ) ? 1 : Math.max( Dilution.MIN_STRENGTH, Math.min( 1, strength ) ) ;
    }

    public boolean isEmpty() { return ingredients.isEmpty() ; }
    public boolean isFull()  { return ingredients.size() >= MAX_INGREDIENTS ; }

    public int indexOf( ColorRef ref ) {
        for( int i = 0; i < ingredients.size(); i++ ) {
            if( ingredients.get( i ).ref().equals( ref ) ) return i ;
        }
        return -1 ;
    }

    public int totalParts() {
        return ingredients.stream().mapToInt( Ingredient::parts ).sum() ;
    }

    /** Adds one part of the colour: a new well, or one more part if it is already in. */
    public MixingState withAdded( ColorRef ref ) {
        int i = indexOf( ref ) ;
        if( i >= 0 ) return withParts( ref, ingredients.get( i ).parts() + 1 ) ;
        if( isFull() ) return this ;
        List<Ingredient> list = new ArrayList<>( ingredients ) ;
        list.add( new Ingredient( ref, 1 ) ) ;
        return new MixingState( list, name, modelId, strength, editingMixId ) ;
    }

    /** Sets the parts, kept within 1 .. {@value #MAX_PARTS}. */
    public MixingState withParts( ColorRef ref, int parts ) {
        int i = indexOf( ref ) ;
        if( i < 0 ) return this ;
        List<Ingredient> list = new ArrayList<>( ingredients ) ;
        list.set( i, list.get( i ).withParts( Math.max( 1, Math.min( MAX_PARTS, parts ) ) ) ) ;
        return new MixingState( list, name, modelId, strength, editingMixId ) ;
    }

    public MixingState withRemoved( ColorRef ref ) {
        List<Ingredient> list = new ArrayList<>( ingredients ) ;
        list.removeIf( g -> g.ref().equals( ref ) ) ;
        return new MixingState( list, name, modelId, strength, editingMixId ) ;
    }

    public MixingState withName( String n )       { return new MixingState( ingredients, n,    modelId, strength, editingMixId ) ; }
    public MixingState withModel( String id )     { return new MixingState( ingredients, name, id,      strength, editingMixId ) ; }
    public MixingState withStrength( double s )   { return new MixingState( ingredients, name, modelId, s, editingMixId ) ; }

    /** The same wells, now editing the given saved mix (null: editing none). */
    public MixingState editing( String mixId ) {
        return new MixingState( ingredients, name, modelId, strength, mixId ) ;
    }

    /** Empty wells, no name, no water, editing nothing; the model stays. */
    public MixingState cleared() {
        return new MixingState( List.of(), "", modelId, 1.0, null ) ;
    }
}
