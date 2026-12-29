package com.sandy.colorstudio.io;

import com.fasterxml.jackson.annotation.JsonInclude ;
import com.fasterxml.jackson.core.JsonProcessingException ;
import com.fasterxml.jackson.databind.DeserializationFeature ;
import com.fasterxml.jackson.databind.JsonNode ;
import com.fasterxml.jackson.databind.ObjectMapper ;
import com.fasterxml.jackson.databind.SerializationFeature ;
import com.fasterxml.jackson.databind.node.ObjectNode ;

import java.io.File ;
import java.io.IOException ;
import java.nio.file.Files ;
import java.nio.file.Path ;
import java.nio.file.StandardCopyOption ;
import java.util.List ;

/**
 * A session: the working state around a palette, so reopening it gives back
 * the same screen. It names the palette file but never holds mixes (those
 * live only in the palette), and it saves the mixing pane as plain state.
 *
 * <pre>
 * { "version": 1,
 *   "paletteFile": "dusk.palette.json",        the active palette, relative to the session file when it can be
 *   "palettes": [ "dusk.palette.json", … ],   every open palette with a file, in tab order (absent in older sessions)
 *   "mixing":  { ingredients, name, model, strength, editingMixId },
 *   "target":  { hex, r, theta, lightness, source, label }   or null
 *   "search":  { maxColours, preferPalette, allowWater },
 *   "view":    { fillMode, fillStrength, labels, gamut, paletteSort, sliceLightness },
 *   "filter":  { name, families, minR, thetaFrom, thetaTo },
 *   "selection": "Burnt Sienna",
 *   "results": { recipes, beforeSearch, lastFilled }   the last search, or null
 *   "layout":  { theme, column1Fraction, column3Width, inspectorHeight, imageFraction,
 *                imageZoom, imageCentreX, imageCentreY, hiddenPanels, imageMaximized },
 *   "image":   { path, valueView, valueStudy, grid, crop: { x, y, width, height }, lineSketch, sampleX, sampleY,
 *                ops: [ { op: "blur", sigma, region }, { op: "pixelate", block, region }, … ] }
 *              or null; zoom and position are in "layout"; grid, crop, lineSketch and ops absent in older sessions;
 *              an op's region is { rect: [x, y, w, h] } or { lasso: [x1, y1, x2, y2, …] } in the file's pixels,
 *              absent for the whole image }
 * </pre>
 *
 * Plain data only: the UI turns it into model state and back.
 */
public final class SessionFile {

    public static final int    VERSION   = 1 ;
    public static final String EXTENSION = ".session.json" ;

    @JsonInclude( JsonInclude.Include.ALWAYS )
    public record Session( String paletteFile, Mixing mixing, TargetData target, Search search,
                           View view, Filter filter, String selection, Results results,
                           Layout layout, ImageData image, List<String> palettes ) {

        /** With only the active palette open. */
        public Session( String paletteFile, Mixing mixing, TargetData target, Search search,
                        View view, Filter filter, String selection, Results results,
                        Layout layout, ImageData image ) {
            this( paletteFile, mixing, target, search, view, filter, selection, results, layout, image, null ) ;
        }

        public Session( String paletteFile, Mixing mixing, TargetData target, Search search,
                        View view, Filter filter, String selection, ImageData image ) {
            this( paletteFile, mixing, target, search, view, filter, selection, null, null, image, null ) ;
        }

        /**
         * The palette files to open, in tab order: {@link #palettes()}, or
         * just {@link #paletteFile()} for a session from before there were tabs.
         */
        public List<String> openPalettes() {
            if( palettes != null && !palettes.isEmpty() ) return palettes ;
            return paletteFile == null ? List.of() : List.of( paletteFile ) ;
        }

        /** The same session without the selection and layout, which don't by themselves make a session unsaved. */
        public Session withoutPresentation() {
            return new Session( paletteFile, mixing, target, search, view, filter, null, results, null, image, palettes ) ;
        }

        public Session withLayout( Layout l ) {
            return new Session( paletteFile, mixing, target, search, view, filter, selection, results, l, image, palettes ) ;
        }
    }

    /** The last search: its recipes in order, and the pane before / after its result filled it. */
    public record Results( List<Recipe> recipes, Mixing beforeSearch, Mixing lastFilled ) {}

    public record Recipe( List<Part> parts, double strength, double deltaE, double cost ) {}

    /**
     * The window: theme, and the panel sizes. Column 1's share of the width
     * and the image's share of column 2 are fractions; the palette column
     * and the inspector keep their size in pixels. Also which panels are
     * hidden (names of {@code ui.StudioPanel}; null or empty for none) and
     * whether the image fills the window.
     */
    public record Layout( String theme, double column1Fraction, int column3Width,
                          int inspectorHeight, double imageFraction,
                          Double imageZoom, double imageCentreX, double imageCentreY,
                          List<String> hiddenPanels, boolean imageMaximized ) {

        /** The same layout without the image's zoom and position (they belong to one image). */
        public Layout withoutImageView() {
            return new Layout( theme, column1Fraction, column3Width, inspectorHeight, imageFraction,
                               null, 0.5, 0.5, hiddenPanels, imageMaximized ) ;
        }

        /** With every panel showing. */
        public Layout( String theme, double column1Fraction, int column3Width, int inspectorHeight, double imageFraction,
                       Double imageZoom, double imageCentreX, double imageCentreY ) {
            this( theme, column1Fraction, column3Width, inspectorHeight, imageFraction,
                  imageZoom, imageCentreX, imageCentreY, null, false ) ;
        }

        /** Without an image view (imageZoom null: nothing to restore). */
        public Layout( String theme, double column1Fraction, int column3Width, int inspectorHeight, double imageFraction ) {
            this( theme, column1Fraction, column3Width, inspectorHeight, imageFraction, null, 0.5, 0.5 ) ;
        }
    }

    /**
     * The reference image: its file (relative to the session file when it can
     * be), whether the value view is on, the value study's number of values
     * (null or absent when off, as in older sessions), the grid over the
     * image is on (null or absent in older sessions: off; its columns, rows
     * and colour are app preferences), the crop (the rectangle of the file's
     * pixels in use; null or absent for none: the file itself is never
     * changed by it), the line sketch's detail (null or absent when off),
     * the eyedropper's last sample (pixels of the cropped image; null
     * for none), and the operations after the crop, in order (null or
     * absent for none).
     */
    public record ImageData( String path, boolean valueView, Integer valueStudy, Boolean grid, CropData crop,
                             Integer lineSketch, Integer sampleX, Integer sampleY, List<OpData> ops ) {

        /** No operations besides the crop. */
        public ImageData( String path, boolean valueView, Integer valueStudy, Boolean grid, CropData crop,
                          Integer lineSketch, Integer sampleX, Integer sampleY ) {
            this( path, valueView, valueStudy, grid, crop, lineSketch, sampleX, sampleY, null ) ;
        }

        /** Without a line sketch. */
        public ImageData( String path, boolean valueView, Integer valueStudy, Boolean grid, CropData crop,
                          Integer sampleX, Integer sampleY ) {
            this( path, valueView, valueStudy, grid, crop, null, sampleX, sampleY ) ;
        }

        /** Not cropped. */
        public ImageData( String path, boolean valueView, Integer valueStudy, Boolean grid,
                          Integer sampleX, Integer sampleY ) {
            this( path, valueView, valueStudy, grid, null, sampleX, sampleY ) ;
        }

        /** Without a grid. */
        public ImageData( String path, boolean valueView, Integer valueStudy, Integer sampleX, Integer sampleY ) {
            this( path, valueView, valueStudy, null, null, sampleX, sampleY ) ;
        }

        /** With the value study off and no grid. */
        public ImageData( String path, boolean valueView, Integer sampleX, Integer sampleY ) {
            this( path, valueView, null, null, null, sampleX, sampleY ) ;
        }
    }

    /** A rectangle of the image file's pixels. */
    public record CropData( int x, int y, int width, int height ) {}

    /**
     * One image operation: "blur" with sigma, or "pixelate" with block, over
     * a region or (region null) the whole image.
     */
    @JsonInclude( JsonInclude.Include.NON_NULL )
    public record OpData( String op, Double sigma, Integer block, RegionData region ) {}

    /** A rectangle [x, y, width, height] or a lasso [x1, y1, x2, y2, …], in the image file's pixels; one of the two. */
    @JsonInclude( JsonInclude.Include.NON_NULL )
    public record RegionData( List<Integer> rect, List<Integer> lasso ) {}

    public record Part( String id, int parts ) {}

    public record Mixing( List<Part> ingredients, String name, String model, double strength,
                          String editingMixId ) {}

    public record TargetData( String hex, double r, double theta, double lightness,
                              String source, String label ) {}

    public record Search( int maxColours, boolean preferPalette, boolean allowWater ) {}

    /**
     * @param labels    true if every colour is named; what sessions held before {@code labelMode}
     * @param labelMode which colours are named; null in older sessions, where {@code labels} decides
     */
    public record View( String fillMode, double fillStrength, boolean labels, boolean gamut,
                        String paletteSort, double sliceLightness, String labelMode ) {}

    public record Filter( String name, List<String> families, double minR, int thetaFrom, int thetaTo ) {}

    @JsonInclude( JsonInclude.Include.ALWAYS )
    record Dto( int version, String paletteFile, Mixing mixing, TargetData target, Search search,
                View view, Filter filter, String selection, Results results, Layout layout,
                ImageData image, List<String> palettes ) {}

    private static final ObjectMapper JSON = new ObjectMapper()
            .enable( SerializationFeature.INDENT_OUTPUT )
            .disable( DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES ) ;

    private SessionFile() {}

    /** A layout as JSON text, e.g. for keeping it in the app's preferences. */
    public static String layoutToJson( Layout l ) {
        try {
            return JSON.writeValueAsString( l ) ;
        }
        catch( JsonProcessingException e ) {
            throw new IllegalStateException( "a layout always converts to JSON", e ) ;
        }
    }

    /** A layout from {@link #layoutToJson}; null if the text is missing or not a layout. */
    public static Layout layoutFromJson( String json ) {
        if( json == null || json.isBlank() ) return null ;
        try {
            return JSON.readValue( json, Layout.class ) ;
        }
        catch( JsonProcessingException e ) {
            return null ;
        }
    }

    /** Reads a session; its palette path comes back absolute. */
    public static Session read( File file ) throws IOException {
        Dto dto ;
        try {
            JsonNode tree = JSON.readTree( file ) ;
            if( !( tree instanceof ObjectNode root ) ) throw new IOException( "not a JSON object" ) ;
            int version = root.path( "version" ).asInt( 0 ) ;
            if( version < 1 ) {
                throw new IOException( file.getName() + " has no valid \"version\"; is it a session file?" ) ;
            }
            if( version > VERSION ) {
                throw new IOException( file.getName() + " was written by a newer Color Studio (format version "
                                       + version + ", this one reads up to " + VERSION + ")" ) ;
            }
            dto = JSON.treeToValue( Migrations.toCurrent( root, version, file.getName() ), Dto.class ) ;
        }
        catch( JsonProcessingException e ) {
            throw new IOException( "Could not read " + file.getName() + ": " + e.getOriginalMessage(), e ) ;
        }

        String palette = dto.paletteFile() == null || dto.paletteFile().isBlank() ? null
                       : dir( file ).resolve( dto.paletteFile() ).normalize().toString() ;
        List<String> palettes = null ;
        if( dto.palettes() != null ) {
            palettes = new java.util.ArrayList<>() ;
            for( String p : dto.palettes() ) {
                if( p != null && !p.isBlank() ) palettes.add( dir( file ).resolve( p ).normalize().toString() ) ;
            }
            palettes = List.copyOf( palettes ) ;
        }
        return new Session( palette, dto.mixing(), dto.target(), dto.search(), dto.view(), dto.filter(),
                            dto.selection(), dto.results(), dto.layout(),
                            image( dto.image(), p -> dir( file ).resolve( p ).normalize().toString() ), palettes ) ;
    }

    /**
     * Writes the session, replacing the file in one step. The palette path is
     * stored relative to the session file when they share a root, so the two
     * can be moved together.
     */
    public static void write( File file, Session s ) throws IOException {
        String palette = s.paletteFile() == null ? null : relative( file, s.paletteFile() ) ;
        List<String> palettes = null ;
        if( s.palettes() != null ) {
            palettes = new java.util.ArrayList<>() ;
            for( String p : s.palettes() ) palettes.add( relative( file, p ) ) ;
        }
        Dto dto = new Dto( VERSION, palette, s.mixing(), s.target(), s.search(), s.view(), s.filter(),
                           s.selection(), s.results(), s.layout(),
                           image( s.image(), p -> relative( file, p ) ), palettes ) ;

        File tmp = File.createTempFile( ".session-", ".tmp", dir( file ).toFile() ) ;
        try {
            JSON.writeValue( tmp, dto ) ;
            Files.move( tmp.toPath(), file.toPath(),
                        StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE ) ;
        }
        finally {
            Files.deleteIfExists( tmp.toPath() ) ;
        }
    }

    /** The image with its path changed (absolute on read, relative on write); null for none. */
    private static ImageData image( ImageData d, java.util.function.UnaryOperator<String> path ) {
        if( d == null || d.path() == null || d.path().isBlank() ) return null ;
        return new ImageData( path.apply( d.path() ), d.valueView(), d.valueStudy(), d.grid(), d.crop(),
                              d.lineSketch(), d.sampleX(), d.sampleY(), d.ops() ) ;
    }

    /** "study.session.json" → "study". */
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

    private static Path dir( File file ) {
        Path parent = file.getAbsoluteFile().toPath().getParent() ;
        return parent != null ? parent : Path.of( "." ).toAbsolutePath() ;
    }

    private static String relative( File sessionFile, String palettePath ) {
        Path palette = Path.of( palettePath ).toAbsolutePath().normalize() ;
        Path dir     = dir( sessionFile ).normalize() ;
        if( palette.getRoot() == null || !palette.getRoot().equals( dir.getRoot() ) ) return palette.toString() ;
        return dir.relativize( palette ).toString() ;
    }
}
