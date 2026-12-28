package com.sandy.colorstudio.io;

import com.fasterxml.jackson.annotation.JsonInclude ;
import com.fasterxml.jackson.core.JsonProcessingException ;
import com.fasterxml.jackson.databind.DeserializationFeature ;
import com.fasterxml.jackson.databind.ObjectMapper ;
import com.fasterxml.jackson.databind.SerializationFeature ;
import com.sandy.colorstudio.core.physical.PaletteDesign ;
import com.sandy.colorstudio.core.physical.PaletteDesign.Element ;
import com.sandy.colorstudio.core.physical.PaletteDesign.Photo ;

import java.io.File ;
import java.io.IOException ;
import java.nio.file.Files ;
import java.nio.file.StandardCopyOption ;
import java.util.ArrayList ;
import java.util.List ;

/**
 * Reads and writes one physical palette design as {@code .physical.json}:
 * <pre>
 * { "version": 1, "design": {
 *     "id": "travel-tin-1a2b3c4d", "name": "Travel tin", "material": "METAL",
 *     "elements": [ { "id": "9f8e7d6c", "kind": "WELL", "form": "RECTANGLE",
 *                     "x": 20, "y": 30, "w": 15, "h": 30, "corner": 1.5, "rotation": 0 }, … ],
 *     "photo": { "path": "/…/tin.jpg", "x": 0, "y": 0, "width": 220, "turns": 0 } } }   photo only if there is one
 * </pre>
 * Sizes are millimetres; x and y are a part's centre. Palette files embed
 * the same "design" object in each arrangement (without the photo).
 */
public final class DesignFile {

    public static final int    VERSION   = 1 ;
    public static final String EXTENSION = ".physical.json" ;

    record Dto( int version, DesignDto design ) {}

    @JsonInclude( JsonInclude.Include.NON_NULL )
    record DesignDto( String id, String name, PaletteDesign.Material material, List<ElementDto> elements, PhotoDto photo ) {

        static DesignDto of( PaletteDesign d, boolean withPhoto ) {
            List<ElementDto> l = new ArrayList<>() ;
            for( Element e : d.elements() ) {
                l.add( new ElementDto( e.id(), e.kind(), e.form(), e.x(), e.y(), e.w(), e.h(), e.corner(), e.rotation() ) ) ;
            }
            Photo p = withPhoto ? d.photo() : null ;
            return new DesignDto( d.id(), d.name(), d.material(), l,
                                  p == null ? null : new PhotoDto( p.path(), p.x(), p.y(), p.width(), p.turns() ) ) ;
        }

        /** @throws IllegalArgumentException if it isn't a usable design */
        PaletteDesign toDesign() {
            List<Element> l = new ArrayList<>() ;
            for( ElementDto e : elements == null ? List.<ElementDto>of() : elements ) {
                l.add( new Element( e.id(), e.kind(), e.form(), e.x(), e.y(), e.w(), e.h(), e.corner(), e.rotation() ) ) ;
            }
            return new PaletteDesign( id, name, material, l,
                                      photo == null ? null : new Photo( photo.path(), photo.x(), photo.y(), photo.width(), photo.turns() ) ) ;
        }
    }

    record ElementDto( String id, PaletteDesign.Kind kind, PaletteDesign.Form form, double x, double y, double w, double h,
                       double corner, double rotation ) {}

    record PhotoDto( String path, double x, double y, double width, int turns ) {}

    private static final ObjectMapper JSON = new ObjectMapper()
            .enable( SerializationFeature.INDENT_OUTPUT )
            .disable( DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES ) ;

    private DesignFile() {}

    public static PaletteDesign read( File file ) throws IOException {
        try {
            Dto dto = JSON.readValue( file, Dto.class ) ;
            if( dto.version() < 1 || dto.design() == null ) throw new IOException( "it is not a physical palette file" ) ;
            if( dto.version() > VERSION ) throw new IOException( "it was written by a newer Color Studio" ) ;
            return dto.design().toDesign() ;
        }
        catch( IOException | IllegalArgumentException e ) {
            String why = e instanceof JsonProcessingException j ? j.getOriginalMessage() : e.getMessage() ;
            throw new IOException( "Could not read " + file.getName() + ": " + why, e ) ;
        }
    }

    /** Writes the design, replacing the file in one step. */
    public static void write( File file, PaletteDesign design ) throws IOException {
        File dir = file.getAbsoluteFile().getParentFile() ;
        Files.createDirectories( dir.toPath() ) ;
        File tmp = File.createTempFile( ".design-", ".tmp", dir ) ;
        try {
            JSON.writeValue( tmp, new Dto( VERSION, DesignDto.of( design, true ) ) ) ;
            Files.move( tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE ) ;
        }
        finally {
            Files.deleteIfExists( tmp.toPath() ) ;
        }
    }
}
