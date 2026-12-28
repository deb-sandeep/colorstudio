package com.sandy.colorstudio.io;

import com.fasterxml.jackson.annotation.JsonInclude ;
import com.fasterxml.jackson.core.JsonProcessingException ;
import com.fasterxml.jackson.databind.DeserializationFeature ;
import com.fasterxml.jackson.databind.ObjectMapper ;
import com.fasterxml.jackson.databind.SerializationFeature ;
import com.sandy.colorstudio.core.mixing.MixingModels ;
import com.sandy.colorstudio.core.palette.ColorRef ;
import com.sandy.colorstudio.core.palette.CustomPalette ;
import com.sandy.colorstudio.core.palette.Ingredient ;
import com.sandy.colorstudio.core.palette.Mix ;
import com.sandy.colorstudio.core.physical.Arrangement ;

import java.io.File ;
import java.io.IOException ;
import java.nio.file.Files ;
import java.nio.file.StandardCopyOption ;
import java.util.ArrayList ;
import java.util.LinkedHashMap ;
import java.util.List ;
import java.util.Map ;
import java.util.function.Predicate ;

/**
 * Reads and writes custom palettes as {@code .palette.json}:
 * <pre>
 * {
 *   "version" : 1,
 *   "name"    : "landscape-dusk",
 *   "members" : [ "Ultramarine", "Burnt Sienna", "mix:1" ],
 *   "mixes"   : [ {
 *     "id" : "mix:1", "name" : "Dusk grey", "model" : "wheel-vector",
 *     "recipe" : [ { "id" : "Ultramarine", "parts" : 2 }, { "id" : "Burnt Sienna", "parts" : 1 } ],
 *     "strength" : 0.4
 *   } ],
 *   "arrangements" : [ {
 *     "id" : "5e6f7a8b", "name" : "Plein air", "design" : { … },      see {@link DesignFile}
 *     "wells"   : { "9f8e7d6c" : "Ultramarine", "0a1b2c3d" : "Ultramarine" },      colour by well id
 *     "puddles" : [ { "colour" : "mix:1", "x" : 60, "y" : 40, "radius" : 12 } ]    mm
 *   } ]
 * }
 * </pre>
 * "arrangements" (the palette laid out on physical palettes) is written only
 * if there are any. Each embeds its design, so the file stands alone.
 * "strength" (thinned with water, 1 = from the tube) is written only for a
 * diluted mix. Members and recipe entries are colour ids (see {@link ColorRef}). Every
 * mix the members need is embedded, so the file stands alone. Derived
 * values (hex, r, theta) are never written: they are worked out again from
 * the recipes on load.
 */
public final class PaletteFile {

    public static final int    VERSION   = 1 ;
    public static final String EXTENSION = ".palette.json" ;

    /** A palette read from a file, plus the ids that couldn't be resolved and were dropped. */
    public record Loaded( String name, CustomPalette palette, List<String> unknownIds ) {}

    @JsonInclude( JsonInclude.Include.ALWAYS )
    record Dto( int version, String name, List<String> members, List<MixDto> mixes,
                @JsonInclude( JsonInclude.Include.NON_EMPTY ) List<ArrangementDto> arrangements ) {}

    /** strength is left out (null) for an undiluted mix. */
    record MixDto( String id, String name, String model, List<PartDto> recipe,
                   @JsonInclude( JsonInclude.Include.NON_NULL ) Double strength ) {}

    record PartDto( String id, int parts ) {}

    record ArrangementDto( String id, String name, DesignFile.DesignDto design, Map<String, String> wells, List<PuddleDto> puddles ) {}

    record PuddleDto( String colour, double x, double y, double radius ) {}

    private static final ObjectMapper JSON = new ObjectMapper()
            .enable( SerializationFeature.INDENT_OUTPUT )
            .disable( DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES ) ;

    private PaletteFile() {}

    /**
     * @param isKnown true for supply paint names that exist. Members that
     *                are unknown paints, and mixes that use one (directly or
     *                through another mix), are dropped and reported in
     *                {@link Loaded#unknownIds()}
     */
    public static Loaded read( File file, Predicate<String> isKnown ) throws IOException {
        Dto dto ;
        try {
            dto = JSON.readValue( file, Dto.class ) ;
        }
        catch( IOException e ) {
            String why = e instanceof JsonProcessingException j ? j.getOriginalMessage() : e.getMessage() ;
            throw new IOException( "Could not read " + file.getName() + ": " + why, e ) ;
        }
        if( dto.version() < 1 ) {
            throw new IOException( file.getName() + " has no valid \"version\"; is it a palette file?" ) ;
        }
        if( dto.version() > VERSION ) {
            throw new IOException( file.getName() + " was written by a newer Color Studio (format version "
                                   + dto.version() + ", this one reads up to " + VERSION + ")" ) ;
        }

        List<String>     unknown = new ArrayList<>() ;
        Map<String, Mix> mixes   = readMixes( dto.mixes(), isKnown, unknown ) ;

        List<ColorRef> members = new ArrayList<>() ;
        for( String id : dto.members() == null ? List.<String>of() : dto.members() ) {
            if( id == null || id.isBlank() ) continue ;
            ColorRef ref = ColorRef.of( id ) ;
            boolean known = ref instanceof ColorRef.MixRef ? mixes.containsKey( id ) : isKnown.test( id ) ;
            if( !known ) {
                if( !unknown.contains( id ) ) unknown.add( id ) ;
            }
            else if( !members.contains( ref ) ) members.add( ref ) ;
        }
        String name = dto.name() == null || dto.name().isBlank() ? nameFromFile( file ) : dto.name() ;
        return new Loaded( name, new CustomPalette( members, mixes, readArrangements( dto.arrangements(), unknown ) ), unknown ) ;
    }

    /** The usable arrangements; one that can't be read is reported in {@code unknown}. The palette drops colours it doesn't have. */
    private static List<Arrangement> readArrangements( List<ArrangementDto> dtos, List<String> unknown ) {
        Map<String, Arrangement> out = new LinkedHashMap<>() ;
        for( ArrangementDto d : dtos == null ? List.<ArrangementDto>of() : dtos ) {
            try {
                Map<String, ColorRef> wells = new LinkedHashMap<>() ;
                if( d.wells() != null ) d.wells().forEach( ( well, colour ) -> wells.put( well, ColorRef.of( colour ) ) ) ;
                List<Arrangement.Puddle> puddles = new ArrayList<>() ;
                for( PuddleDto p : d.puddles() == null ? List.<PuddleDto>of() : d.puddles() ) {
                    puddles.add( new Arrangement.Puddle( ColorRef.of( p.colour() ), p.x(), p.y(), p.radius() ) ) ;
                }
                Arrangement a = new Arrangement( d.id(), d.name(), d.design() == null ? null : d.design().toDesign(), wells, puddles ) ;
                if( out.putIfAbsent( a.id(), a ) != null ) unknown.add( "physical palette " + a.name() + " (defined twice)" ) ;
            }
            catch( RuntimeException e ) {
                unknown.add( "physical palette " + ( d == null ? "" : d.name() ) + " (" + e.getMessage() + ")" ) ;
            }
        }
        return new ArrayList<>( out.values() ) ;
    }

    /**
     * The usable mixes: well-formed, every paint known, every nested mix
     * usable too. Mixes caught in a cycle never become usable. Problems are
     * added to {@code unknown} as "mix name (reason)".
     */
    private static Map<String, Mix> readMixes( List<MixDto> dtos, Predicate<String> isKnown, List<String> unknown ) {
        Map<String, Mix> parsed = new LinkedHashMap<>() ;
        for( MixDto d : dtos == null ? List.<MixDto>of() : dtos ) {
            try {
                List<Ingredient> recipe = new ArrayList<>() ;
                for( PartDto p : d.recipe() == null ? List.<PartDto>of() : d.recipe() ) {
                    recipe.add( new Ingredient( ColorRef.of( p.id() ), p.parts() ) ) ;
                }
                Mix m = new Mix( d.id(), d.name() == null || d.name().isBlank() ? d.id() : d.name(),
                                 MixingModels.byId( d.model() ).id(), recipe,
                                 d.strength() == null ? 1.0 : d.strength() ) ;
                if( parsed.putIfAbsent( m.id(), m ) != null ) unknown.add( d.id() + " (defined twice)" ) ;
            }
            catch( RuntimeException e ) {
                unknown.add( ( d.id() == null ? "a mix" : d.id() ) + " (" + e.getMessage() + ")" ) ;
            }
        }

        // Accept mixes whose ingredients are all known paints or accepted mixes, until nothing changes
        Map<String, Mix> usable = new LinkedHashMap<>() ;
        boolean progress = true ;
        while( progress ) {
            progress = false ;
            for( Mix m : parsed.values() ) {
                if( usable.containsKey( m.id() ) ) continue ;
                boolean ok = m.recipe().stream().allMatch( i ->
                        i.ref() instanceof ColorRef.MixRef ? usable.containsKey( i.ref().id() ) : isKnown.test( i.ref().id() ) ) ;
                if( ok ) {
                    usable.put( m.id(), m ) ;
                    progress = true ;
                }
            }
        }
        for( Mix m : parsed.values() ) {
            if( !usable.containsKey( m.id() ) ) {
                unknown.add( m.name() + " (uses a colour that is missing, or a mix that uses itself)" ) ;
            }
        }
        return usable ;
    }

    /**
     * Writes the palette, replacing the file in one step so a failed write
     * never leaves a half-written file behind.
     */
    public static void write( File file, String name, CustomPalette palette ) throws IOException {
        List<String> ids = new ArrayList<>() ;
        for( ColorRef ref : palette.members() ) ids.add( ref.id() ) ;
        List<MixDto> mixes = new ArrayList<>() ;
        for( Mix m : palette.mixList() ) {
            List<PartDto> recipe = new ArrayList<>() ;
            for( Ingredient i : m.recipe() ) recipe.add( new PartDto( i.ref().id(), i.parts() ) ) ;
            mixes.add( new MixDto( m.id(), m.name(), m.modelId(), recipe, m.strength() < 1 ? m.strength() : null ) ) ;
        }
        List<ArrangementDto> arrangements = new ArrayList<>() ;
        for( Arrangement a : palette.arrangements() ) {
            Map<String, String> wells = new LinkedHashMap<>() ;
            a.wells().forEach( ( well, ref ) -> wells.put( well, ref.id() ) ) ;
            arrangements.add( new ArrangementDto( a.id(), a.name(), DesignFile.DesignDto.of( a.design(), false ), wells,
                    a.puddles().stream().map( p -> new PuddleDto( p.ref().id(), p.x(), p.y(), p.radius() ) ).toList() ) ) ;
        }
        Dto dto = new Dto( VERSION, name, ids, mixes, arrangements ) ;

        File dir = file.getAbsoluteFile().getParentFile() ;
        File tmp = File.createTempFile( ".palette-", ".tmp", dir ) ;
        try {
            JSON.writeValue( tmp, dto ) ;
            Files.move( tmp.toPath(), file.toPath(),
                        StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE ) ;
        }
        finally {
            Files.deleteIfExists( tmp.toPath() ) ;
        }
    }

    /** "landscape-dusk.palette.json" → "landscape-dusk". */
    public static String nameFromFile( File file ) {
        String n = file.getName() ;
        if( n.endsWith( EXTENSION ) ) return n.substring( 0, n.length() - EXTENSION.length() ) ;
        int dot = n.lastIndexOf( '.' ) ;
        return dot > 0 ? n.substring( 0, dot ) : n ;
    }

    /** Adds the {@value #EXTENSION} extension if the name doesn't already end with it. */
    public static File withExtension( File file ) {
        return file.getName().endsWith( EXTENSION ) ? file
               : new File( file.getParentFile(), nameFromFile( file ) + EXTENSION ) ;
    }
}
