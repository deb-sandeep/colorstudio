package com.sandy.colorstudio.image;

import com.sandy.colorstudio.colorwheel.RgbColor ;
import com.sandy.colorstudio.image.filter.ValueView ;
import com.sandy.colorstudio.image.sampling.Sampler ;
import org.junit.Test ;

import javax.imageio.ImageIO ;
import java.awt.image.BufferedImage ;
import java.io.File ;
import java.nio.file.Files ;

import static org.junit.Assert.* ;

public class ImageDocumentTest {

    private static BufferedImage filled( int w, int h, int rgb ) {
        BufferedImage img = new BufferedImage( w, h, BufferedImage.TYPE_INT_RGB ) ;
        for( int y = 0; y < h; y++ ) for( int x = 0; x < w; x++ ) img.setRGB( x, y, rgb ) ;
        return img ;
    }

    @Test
    public void aFlatAreaSamplesToItsOwnColour() {
        ImageDocument d = ImageDocument.of( new File( "x.png" ), filled( 20, 10, 0x8A5A3C ) ) ;
        assertEquals( "#8A5A3C", d.sample( 10, 5 ).toHex() ) ;
        assertEquals( "#8A5A3C", d.sample( 0, 0 ).toHex() ) ;   // corner: only the pixels inside count
    }

    @Test
    public void speckleAveragesInLinearLight() {
        // A 5×5 checkerboard of black and white looks mid grey from afar: linear 0.5, not sRGB 128
        BufferedImage img = new BufferedImage( 5, 5, BufferedImage.TYPE_INT_RGB ) ;
        for( int y = 0; y < 5; y++ ) for( int x = 0; x < 5; x++ ) img.setRGB( x, y, ( x + y ) % 2 == 0 ? 0xFFFFFF : 0 ) ;
        RgbColor c = Sampler.average( img, 2, 2, 5 ) ;   // 13 white, 12 black
        assertEquals( 191, c.getRed(), 1 ) ;               // linear 0.52 → sRGB ~0.75
        assertEquals( c.getRed(), c.getGreen() ) ;
    }

    @Test( expected = IllegalArgumentException.class )
    public void samplingOutsideFails() {
        Sampler.average( filled( 4, 4, 0 ), 4, 0, 5 ) ;
    }

    @Test
    public void valueViewKeepsLightnessAndDropsColour() {
        BufferedImage src = new BufferedImage( 3, 1, BufferedImage.TYPE_INT_RGB ) ;
        src.setRGB( 0, 0, 0xF2D21A ) ;   // a yellow: light
        src.setRGB( 1, 0, 0x2A1BB3 ) ;   // an ultramarine: dark
        src.setRGB( 2, 0, 0x808080 ) ;   // a grey stays itself
        BufferedImage v = ValueView.of( src, () -> false ) ;
        for( int x = 0; x < 3; x++ ) {
            int p = v.getRGB( x, 0 ) ;
            assertEquals( "grey", ( p >> 16 ) & 0xFF, p & 0xFF ) ;
            assertEquals( ValueView.lightness( src.getRGB( x, 0 ) ), ValueView.lightness( p ), 0.005 ) ;
        }
        assertEquals( 0x80, v.getRGB( 2, 0 ) & 0xFF, 1 ) ;
        assertTrue( ( v.getRGB( 0, 0 ) & 0xFF ) > ( v.getRGB( 1, 0 ) & 0xFF ) + 100 ) ;
        assertNull( ValueView.of( src, () -> true ) ) ;
    }

    @Test
    public void loadsAFileAndPutsTransparencyOnWhite() throws Exception {
        BufferedImage argb = new BufferedImage( 4, 4, BufferedImage.TYPE_INT_ARGB ) ;   // fully transparent
        File f = Files.createTempFile( "doc", ".png" ).toFile() ;
        try {
            ImageIO.write( argb, "png", f ) ;
            ImageDocument d = ImageDocument.load( f ) ;
            assertEquals( 4, d.width() ) ;
            assertEquals( "#FFFFFF", d.sample( 1, 1 ).toHex() ) ;
            assertEquals( f, d.source() ) ;
        }
        finally {
            f.delete() ;
        }
    }

    @Test
    public void refusesAFileThatIsNotAnImage() throws Exception {
        File f = Files.createTempFile( "doc", ".png" ).toFile() ;
        try {
            Files.writeString( f.toPath(), "not an image" ) ;
            ImageDocument.load( f ) ;
            fail() ;
        }
        catch( java.io.IOException e ) {
            assertTrue( e.getMessage(), e.getMessage().contains( "not an image" ) ) ;
        }
        finally {
            f.delete() ;
        }
    }

    @Test
    public void writesARasterAndReadsItBack() throws Exception {
        File dir = Files.createTempDirectory( "cs-img" ).toFile() ;
        BufferedImage img = filled( 6, 4, 0x8A5A3C ) ;
        img.setRGB( 5, 3, 0x123456 ) ;
        File png = new File( dir, "study.png" ) ;
        ImageDocument.write( img, png ) ;
        ImageDocument back = ImageDocument.load( png ) ;
        assertEquals( 6, back.width() ) ;
        assertEquals( 0x123456, back.original().getRGB( 5, 3 ) & 0xFFFFFF ) ;
        assertEquals( 0x8A5A3C, back.original().getRGB( 0, 0 ) & 0xFFFFFF ) ;

        ImageDocument.write( filled( 6, 4, 0xFFFFFF ), png ) ;   // replaces it
        assertEquals( 0xFFFFFF, ImageDocument.load( png ).original().getRGB( 5, 3 ) & 0xFFFFFF ) ;

        File jpg = new File( dir, "copy.JPG" ) ;
        ImageDocument.write( img, jpg ) ;
        assertEquals( 6, ImageDocument.load( jpg ).width() ) ;
        assertEquals( 2, dir.listFiles().length ) ;                // no temporary files left behind
    }

    @Test
    public void refusesTypesItCantWrite() {
        assertNull( ImageDocument.formatFor( new File( "a.tif" ) ) ) ;
        assertNull( ImageDocument.formatFor( new File( "noext" ) ) ) ;
        assertEquals( "jpeg", ImageDocument.formatFor( new File( "a.jpg" ) ) ) ;
        try {
            ImageDocument.write( filled( 2, 2, 0 ), new File( "a.tif" ) ) ;
            fail() ;
        }
        catch( java.io.IOException expected ) {
            // fine
        }
    }
}
