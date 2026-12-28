package com.sandy.colorstudio.io;

import com.sandy.colorstudio.core.physical.PaletteDesign ;

import java.io.File ;
import java.io.IOException ;
import java.nio.file.Files ;
import java.util.ArrayList ;
import java.util.Comparator ;
import java.util.List ;
import java.util.Optional ;

/**
 * The user's physical palette designs: one file each, named by the design's
 * id, in {@code ~/.colorstudio/physical-palettes}. Read afresh every time,
 * so files copied in or out by hand just work.
 */
public final class DesignLibrary {

    private final File dir ;

    public DesignLibrary( File dir ) {
        this.dir = dir ;
    }

    public static DesignLibrary inHome() {
        return new DesignLibrary( new File( System.getProperty( "user.home" ), ".colorstudio/physical-palettes" ) ) ;
    }

    public File dir() {
        return dir ;
    }

    /** Every readable design, by name. */
    public List<PaletteDesign> list() {
        List<PaletteDesign> out = new ArrayList<>() ;
        File[] files = dir.listFiles( ( d, n ) -> n.endsWith( DesignFile.EXTENSION ) ) ;
        if( files != null ) {
            for( File f : files ) {
                try { out.add( DesignFile.read( f ) ) ; }
                catch( IOException e ) { System.err.println( "Color Studio: " + e.getMessage() ) ; }
            }
        }
        out.sort( Comparator.comparing( PaletteDesign::name, String.CASE_INSENSITIVE_ORDER ) ) ;
        return out ;
    }

    public Optional<PaletteDesign> find( String id ) {
        return list().stream().filter( d -> d.id().equals( id ) ).findFirst() ;
    }

    public void save( PaletteDesign d ) throws IOException {
        DesignFile.write( fileOf( d.id() ), d ) ;
    }

    public void delete( String id ) throws IOException {
        Files.deleteIfExists( fileOf( id ).toPath() ) ;
    }

    private File fileOf( String id ) {
        return new File( dir, id + DesignFile.EXTENSION ) ;
    }
}
