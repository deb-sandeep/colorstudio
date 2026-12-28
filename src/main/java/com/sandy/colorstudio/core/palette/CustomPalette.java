package com.sandy.colorstudio.core.palette;

import com.sandy.colorstudio.core.physical.Arrangement ;

import java.util.ArrayDeque ;
import java.util.ArrayList ;
import java.util.Collection ;
import java.util.Collections ;
import java.util.Comparator ;
import java.util.Deque ;
import java.util.HashMap ;
import java.util.HashSet ;
import java.util.LinkedHashMap ;
import java.util.List ;
import java.util.Map ;
import java.util.Optional ;
import java.util.Set ;

/**
 * The user's working set of colours: an ordered list of member refs, in the
 * order they were added, plus the definitions of the custom mixes they use.
 * It defines the achievable gamut and seeds the optimal-mix search.
 *
 * Mixes live only here. {@code mixes} holds every mix that a member needs:
 * member mixes, and mixes used inside their recipes (which normally are
 * members too, but may have been removed). Definitions no member needs are
 * dropped automatically, so removing a mix and undoing it is exact.
 *
 * It also holds its {@code arrangements}: the members laid out on physical
 * palettes. They only ever show members, so a colour removed from the
 * palette leaves every well and puddle it was in.
 *
 * Immutable: every edit returns a new palette, which makes undo a matter of
 * keeping the old value. The palette's name is not part of it: the name
 * comes from the file and is not something undo should change.
 *
 * @param members colour refs, no duplicates, in insertion order
 * @param mixes   mix definitions by id
 * @param arrangements layouts on physical palettes, in the order they were made
 */
public record CustomPalette( List<ColorRef> members, Map<String, Mix> mixes, List<Arrangement> arrangements ) {

    public static final CustomPalette EMPTY = new CustomPalette( List.of() ) ;

    /** By mix number, so files list mixes in creation order. */
    private static final Comparator<String> BY_NUMBER =
            Comparator.comparingInt( Mix::number ).thenComparing( Comparator.naturalOrder() ) ;

    public CustomPalette( List<ColorRef> members ) {
        this( members, Map.of() ) ;
    }

    /** With no physical arrangements. */
    public CustomPalette( List<ColorRef> members, Map<String, Mix> mixes ) {
        this( members, mixes, List.of() ) ;
    }

    public CustomPalette {
        members = List.copyOf( members ) ;
        if( members.stream().distinct().count() != members.size() ) {
            throw new IllegalArgumentException( "Palette has duplicate members: " + members ) ;
        }
        for( Map.Entry<String, Mix> e : mixes.entrySet() ) {
            if( !e.getKey().equals( e.getValue().id() ) ) {
                throw new IllegalArgumentException( "Mix stored under the wrong id: " + e.getKey() ) ;
            }
        }
        mixes = reachable( members, mixes ) ;
        Set<ColorRef> known = Set.copyOf( members ) ;
        arrangements = arrangements.stream().map( a -> a.keeping( known::contains ) ).toList() ;
        if( arrangements.stream().map( Arrangement::id ).distinct().count() != arrangements.size() ) {
            throw new IllegalArgumentException( "Two arrangements share an id" ) ;
        }
    }

    public boolean contains( ColorRef ref ) {
        return members.contains( ref ) ;
    }

    public int size() {
        return members.size() ;
    }

    public long mixCount() {
        return members.stream().filter( m -> m instanceof ColorRef.MixRef ).count() ;
    }

    public Optional<Mix> mix( String id ) {
        return Optional.ofNullable( mixes.get( id ) ) ;
    }

    /** Mix definitions in creation order. */
    public List<Mix> mixList() {
        List<Mix> list = new ArrayList<>( mixes.values() ) ;
        list.sort( Comparator.comparing( Mix::id, BY_NUMBER ) ) ;
        return list ;
    }

    /** An existing mix that makes the same colour as this recipe, if there is one. */
    public Optional<Mix> findSameRecipe( List<Ingredient> recipe, String modelId, double strength ) {
        return mixList().stream().filter( m -> m.sameRecipe( recipe, modelId, strength ) ).findFirst() ;
    }

    /** A mix id not used by this palette. */
    public String nextMixId() {
        int max = 0 ;
        for( String id : mixes.keySet() ) max = Math.max( max, Mix.number( id ) ) ;
        return ColorRef.MIX_PREFIX + ( max + 1 ) ;
    }

    /**
     * The colours a recipe uses that are not members. A nested mix that is
     * missing brings its own missing sources, all the way down; a nested mix
     * that is already a member is left as it is (its sources were the user's
     * call). Each comes before any mix that uses it.
     */
    public List<ColorRef> missingSources( List<Ingredient> recipe ) {
        List<ColorRef> missing = new ArrayList<>() ;
        collectMissing( recipe, missing, new HashSet<>() ) ;
        return missing ;
    }

    private void collectMissing( List<Ingredient> recipe, List<ColorRef> missing, Set<String> visited ) {
        for( Ingredient i : recipe ) {
            ColorRef ref = i.ref() ;
            if( !visited.add( ref.id() ) ) continue ;
            if( contains( ref ) ) continue ;
            if( ref instanceof ColorRef.MixRef ) {
                Mix m = mixes.get( ref.id() ) ;
                if( m != null ) collectMissing( m.recipe(), missing, visited ) ;
            }
            missing.add( ref ) ;
        }
    }

    /** Adds at the end; unchanged if already a member. A mix must already be defined here. */
    public CustomPalette withAdded( ColorRef ref ) {
        if( contains( ref ) ) return this ;
        if( ref instanceof ColorRef.MixRef && !mixes.containsKey( ref.id() ) ) {
            throw new IllegalArgumentException( "Unknown mix " + ref.id() ) ;
        }
        List<ColorRef> list = new ArrayList<>( members ) ;
        list.add( ref ) ;
        return new CustomPalette( list, mixes, arrangements ) ;
    }

    /**
     * Adds a new mix as a member, after adding any of its sources that are
     * missing (see {@link #missingSources}).
     */
    public CustomPalette withMix( Mix mix ) {
        if( mixes.containsKey( mix.id() ) ) throw new IllegalArgumentException( "Mix id already used: " + mix.id() ) ;
        for( Ingredient i : mix.recipe() ) {
            if( i.ref() instanceof ColorRef.MixRef && !mixes.containsKey( i.ref().id() ) ) {
                throw new IllegalArgumentException( "Mix " + mix.id() + " uses unknown mix " + i.ref().id() ) ;
            }
        }
        List<ColorRef> list = new ArrayList<>( members ) ;
        list.addAll( missingSources( mix.recipe() ) ) ;
        list.add( mix.ref() ) ;
        Map<String, Mix> defs = new HashMap<>( mixes ) ;
        defs.put( mix.id(), mix ) ;
        return new CustomPalette( list, defs, arrangements ) ;
    }

    /**
     * Replaces a mix's definition, keeping its id and place. Missing sources
     * of the new recipe are added before it, as for {@link #withMix}.
     *
     * @throws IllegalArgumentException if the new recipe would use the mix itself, directly or through other mixes
     */
    public CustomPalette withMixReplaced( Mix mix ) {
        if( !mixes.containsKey( mix.id() ) ) throw new IllegalArgumentException( "Unknown mix " + mix.id() ) ;
        Map<String, Mix> defs = new HashMap<>( mixes ) ;
        defs.put( mix.id(), mix ) ;
        List<ColorRef> list = new ArrayList<>( members ) ;
        int at = list.indexOf( mix.ref() ) ;
        List<ColorRef> missing = missingSources( mix.recipe() ) ;
        missing.remove( mix.ref() ) ;
        if( at < 0 ) list.addAll( missing ) ;
        else         list.addAll( at, missing ) ;
        return new CustomPalette( list, defs, arrangements ) ;
    }

    /** True if the mix uses {@code id}, directly or through mixes it uses. */
    public boolean dependsOn( List<Ingredient> recipe, String id ) {
        for( Ingredient i : recipe ) {
            if( i.ref().id().equals( id ) ) return true ;
            Mix inner = i.ref() instanceof ColorRef.MixRef ? mixes.get( i.ref().id() ) : null ;
            if( inner != null && dependsOn( inner.recipe(), id ) ) return true ;
        }
        return false ;
    }

    /** Unchanged if not a member. Mix definitions nothing needs any more are dropped. */
    public CustomPalette withRemoved( ColorRef ref ) {
        if( !contains( ref ) ) return this ;
        List<ColorRef> list = new ArrayList<>( members ) ;
        list.remove( ref ) ;
        return new CustomPalette( list, mixes, arrangements ) ;
    }

    /**
     * Moves a member so it ends up at index {@code to} (in the resulting
     * list). Indexes outside the list are clamped.
     */
    public CustomPalette withMoved( int from, int to ) {
        if( from < 0 || from >= members.size() ) return this ;
        List<ColorRef> list = new ArrayList<>( members ) ;
        ColorRef ref = list.remove( from ) ;
        list.add( Math.max( 0, Math.min( list.size(), to ) ), ref ) ;
        return new CustomPalette( list, mixes, arrangements ) ;
    }

    // ---------------- Physical arrangements ----------------

    public Optional<Arrangement> arrangement( String id ) {
        return arrangements.stream().filter( a -> a.id().equals( id ) ).findFirst() ;
    }

    /** Replaces the arrangement with the same id, or adds it at the end. */
    public CustomPalette withArrangement( Arrangement a ) {
        List<Arrangement> list = new ArrayList<>( arrangements ) ;
        list.replaceAll( old -> old.id().equals( a.id() ) ? a : old ) ;
        if( arrangement( a.id() ).isEmpty() ) list.add( a ) ;
        return new CustomPalette( members, mixes, list ) ;
    }

    public CustomPalette withoutArrangement( String id ) {
        return new CustomPalette( members, mixes, arrangements.stream().filter( a -> !a.id().equals( id ) ).toList() ) ;
    }

    /** No colours and no mixes; the physical palettes stay, empty. */
    public CustomPalette cleared() {
        return new CustomPalette( List.of(), Map.of(), arrangements ) ;
    }

    // ---------------- Invariants ----------------

    /**
     * The mixes the members need, checked: every mix a member or recipe
     * names must be defined, and recipes must not form a cycle.
     */
    private static Map<String, Mix> reachable( List<ColorRef> members, Map<String, Mix> all ) {
        Map<String, Mix> needed = new LinkedHashMap<>() ;
        Deque<String>    todo   = new ArrayDeque<>() ;
        for( ColorRef ref : members ) {
            if( ref instanceof ColorRef.MixRef ) todo.add( ref.id() ) ;
        }
        while( !todo.isEmpty() ) {
            String id = todo.poll() ;
            if( needed.containsKey( id ) ) continue ;
            Mix m = all.get( id ) ;
            if( m == null ) throw new IllegalArgumentException( "Unknown mix " + id ) ;
            needed.put( id, m ) ;
            for( Ingredient i : m.recipe() ) {
                if( i.ref() instanceof ColorRef.MixRef ) todo.add( i.ref().id() ) ;
            }
        }
        checkNoCycles( needed.values() ) ;
        return Collections.unmodifiableMap( needed ) ;
    }

    private static void checkNoCycles( Collection<Mix> mixes ) {
        Map<String, Mix> byId = new HashMap<>() ;
        for( Mix m : mixes ) byId.put( m.id(), m ) ;
        Set<String> done = new HashSet<>() ;
        for( Mix m : mixes ) visit( m, byId, new HashSet<>(), done ) ;
    }

    private static void visit( Mix m, Map<String, Mix> byId, Set<String> onPath, Set<String> done ) {
        if( done.contains( m.id() ) ) return ;
        if( !onPath.add( m.id() ) ) throw new IllegalArgumentException( "Mix recipes form a cycle through " + m.id() ) ;
        for( Ingredient i : m.recipe() ) {
            Mix inner = byId.get( i.ref().id() ) ;
            if( inner != null ) visit( inner, byId, onPath, done ) ;
        }
        onPath.remove( m.id() ) ;
        done.add( m.id() ) ;
    }
}
