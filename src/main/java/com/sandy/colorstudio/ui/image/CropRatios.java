package com.sandy.colorstudio.ui.image;

import java.util.ArrayList ;
import java.util.List ;
import java.util.Locale ;
import java.util.prefs.Preferences ;

/**
 * The crop tool's preset aspect ratios: a standard set the user can add to,
 * remove from and reorder in Crop options…. App preferences, the same in
 * every session.
 */
public final class CropRatios {

    /**
     * An aspect ratio, width to height, with a name for the crop tool's
     * buttons (blank: "width:height"). The crop tool can turn it on its side.
     */
    public record Ratio( String name, int width, int height ) {

        public static final int MAX = 10_000 ;

        public Ratio {
            if( width < 1 || height < 1 || width > MAX || height > MAX )
                throw new IllegalArgumentException( "ratio: " + width + ":" + height ) ;
            name = name == null || name.isBlank() ? width + ":" + height : name.strip() ;
        }

        public Ratio( int width, int height ) {
            this( null, width, height ) ;
        }

        /** Width over height. */
        public double value() {
            return width / (double) height ;
        }

        /** The ratio itself, e.g. "297:210", for tooltips when the name says something else. */
        public String proportions() {
            return width + ":" + height ;
        }
    }

    public static final List<Ratio> DEFAULTS = List.of(
            new Ratio( "1:1", 1, 1 ),
            new Ratio( "5:4", 5, 4 ),
            new Ratio( "4:3", 4, 3 ),
            new Ratio( "7:5", 7, 5 ),
            new Ratio( "3:2", 3, 2 ),
            new Ratio( "A paper", 297, 210 ),
            new Ratio( "16:9", 16, 9 ),
            new Ratio( "2:1", 2, 1 ) ) ;

    private static final String PREF_RATIOS = "cropRatios" ;

    private CropRatios() {}

    /** The ratios last saved, or the defaults. Entries that can't be read are skipped. */
    public static List<Ratio> load( Preferences prefs ) {
        String text = prefs.get( PREF_RATIOS, null ) ;
        if( text == null ) return DEFAULTS ;
        List<Ratio> out = new ArrayList<>() ;
        for( String line : text.split( "\n" ) ) {
            String[] f = line.split( "\t", -1 ) ;
            if( f.length != 3 ) continue ;
            try {
                out.add( new Ratio( f[0], Integer.parseInt( f[1].trim() ), Integer.parseInt( f[2].trim() ) ) ) ;
            }
            catch( IllegalArgumentException ignored ) {
                // a damaged entry: leave it out
            }
        }
        return List.copyOf( out ) ;
    }

    /** One line per ratio: name, width and height separated by tabs. */
    public static void save( Preferences prefs, List<Ratio> ratios ) {
        StringBuilder sb = new StringBuilder() ;
        for( Ratio r : ratios ) {
            if( !sb.isEmpty() ) sb.append( '\n' ) ;
            sb.append( r.name().replace( '\t', ' ' ).replace( '\n', ' ' ) )
              .append( '\t' ).append( r.width() ).append( '\t' ).append( r.height() ) ;
        }
        prefs.put( PREF_RATIOS, sb.toString() ) ;
    }

    /** "1.333" style, for showing a ratio's value. */
    static String decimal( double v ) {
        return String.format( Locale.ROOT, "%.3f", v ) ;
    }
}
