package com.sandy.colorstudio.colorwheel.palette;

import java.io.File ;
import java.io.FileInputStream ;
import java.io.IOException ;
import java.io.InputStream ;
import java.util.ArrayList ;
import java.util.List ;

import com.fasterxml.jackson.annotation.JsonCreator ;
import com.fasterxml.jackson.annotation.JsonProperty ;
import com.fasterxml.jackson.databind.DeserializationFeature ;
import com.fasterxml.jackson.databind.ObjectMapper ;

/**
 * Loads {@link PaletteColor}s from a JSON configuration file of the form:
 *
 * <pre>
 * {
 *   "colors" : [
 *     { "name": "Prussian Blue", "r": 0.35, "theta": 10 },
 *     ...
 *   ]
 * }
 * </pre>
 *
 * Unknown fields are rejected so that typos in the config don't go unnoticed.
 */
public class PaletteConfigReader {

    /** Palette bundled on the classpath. */
    public static final String DEFAULT_RESOURCE = "/colorstudio/colorwheel/palette.json" ;

    private static final ObjectMapper MAPPER = new ObjectMapper()
            .enable( DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES ) ;

    /** Top level shape of the JSON file. */
    private static class PaletteFile {
        final List<PaletteColor> colors ;

        @JsonCreator
        PaletteFile( @JsonProperty( value = "colors", required = true )
                     List<PaletteColor> colors ) {
            this.colors = colors ;
        }
    }

    public static List<PaletteColor> loadDefault() throws IOException {
        return loadFromResource( DEFAULT_RESOURCE ) ;
    }

    public static List<PaletteColor> loadFromResource( String resourcePath )
        throws IOException {

        try( InputStream in = PaletteConfigReader.class.getResourceAsStream( resourcePath ) ) {
            if( in == null ) {
                throw new IOException( "Palette resource " + resourcePath + " not found on classpath" ) ;
            }
            return load( in, resourcePath ) ;
        }
    }

    public static List<PaletteColor> loadFromFile( File file ) throws IOException {
        try( InputStream in = new FileInputStream( file ) ) {
            return load( in, file.getAbsolutePath() ) ;
        }
    }

    private static List<PaletteColor> load( InputStream in, String source )
        throws IOException {

        PaletteFile pf ;
        try {
            pf = MAPPER.readValue( in, PaletteFile.class ) ;
        }
        catch( IOException e ) {
            // Jackson wraps PaletteColor's validation errors; surface the source too.
            throw new IOException( "Invalid palette config " + source + " : " + originalMessage( e ), e ) ;
        }
        return new ArrayList<>( pf.colors ) ;
    }

    private static String originalMessage( Throwable t ) {
        Throwable root = t ;
        while( root.getCause() != null && root.getCause() != root ) {
            root = root.getCause() ;
        }
        return root.getMessage() ;
    }
}
