package com.sandy.colorstudio.image.pipeline;

import com.sandy.colorstudio.image.ImageDocument ;
import com.sandy.colorstudio.image.region.Region ;
import org.junit.Test ;

import java.awt.image.BufferedImage ;
import java.io.File ;
import java.util.List ;

import static org.junit.Assert.* ;

public class PipelineTest {

    /** 40 × 30: black left half, white right half. */
    private static BufferedImage photo() {
        BufferedImage img = new BufferedImage( 40, 30, BufferedImage.TYPE_INT_RGB ) ;
        for( int y = 0; y < 30; y++ ) for( int x = 0; x < 40; x++ ) img.setRGB( x, y, x < 20 ? 0x000000 : 0xFFFFFF ) ;
        return img ;
    }

    private static final ImageOp.Crop CROP = new ImageOp.Crop( 10, 5, 20, 20 ) ;

    @Test
    public void theCropComesFirstAndANewOneReplacesIt() {
        Pipeline p = Pipeline.EMPTY.with( new ImageOp.GlobalBlur( 2 ) ).with( CROP ) ;
        assertEquals( CROP, p.ops().get( 0 ) ) ;
        assertEquals( 2, p.size() ) ;
        ImageOp.Crop other = new ImageOp.Crop( 0, 0, 5, 5 ) ;
        p = p.withCrop( other ) ;
        assertEquals( List.of( other, new ImageOp.GlobalBlur( 2 ) ), p.ops() ) ;
        assertTrue( p.changesPixels() ) ;
        assertEquals( Pipeline.EMPTY.withCrop( other ), p.cropOnly() ) ;
        assertFalse( p.cropOnly().changesPixels() ) ;
        try {
            new Pipeline( List.of( new ImageOp.GlobalBlur( 2 ), CROP ) ) ;
            fail( "crop after a blur accepted" ) ;
        }
        catch( IllegalArgumentException expected ) {
            // the crop is always first
        }
    }

    @Test
    public void aCropThatNoLongerFitsIsDroppedAndApplyingItMovesRegions() {
        Pipeline p = Pipeline.EMPTY.withCrop( CROP ).with( new ImageOp.RegionBlur( new Region.Rect( 12, 6, 4, 4 ), 3 ) ) ;
        assertNull( p.fittedTo( 25, 30 ).crop() ) ;
        assertNull( p.fittedTo( 20, 20 ).withCrop( new ImageOp.Crop( 0, 0, 20, 20 ) ).fittedTo( 20, 20 ).crop() ) ;
        assertEquals( CROP, p.fittedTo( 40, 30 ).crop() ) ;
        Pipeline moved = p.afterCropApplied() ;
        assertEquals( List.of( new ImageOp.RegionBlur( new Region.Rect( 2, 1, 4, 4 ), 3 ) ), moved.ops() ) ;
    }

    @Test
    public void opsCheckTheirValuesAndDescribeThemselves() {
        assertEquals( "Blur σ 4 (lasso)", new ImageOp.RegionBlur( new Region.Lasso( List.of(
                new Region.Point( 0, 0 ), new Region.Point( 4, 0 ), new Region.Point( 0, 4 ) ) ), 4 ).describe() ) ;
        assertEquals( "Pixelate 8 px", new ImageOp.GlobalPixelate( 8 ).describe() ) ;
        assertEquals( "Blur σ 2.5", new ImageOp.GlobalBlur( 2.5 ).describe() ) ;
        for( Runnable bad : List.<Runnable>of( () -> new ImageOp.GlobalBlur( 0 ), () -> new ImageOp.GlobalBlur( 21 ),
                                               () -> new ImageOp.GlobalPixelate( 1 ), () -> new ImageOp.GlobalPixelate( 65 ) ) ) {
            try {
                bad.run() ;
                fail( "out of range accepted" ) ;
            }
            catch( IllegalArgumentException expected ) {
                // σ 0–20 (not 0), blocks 2–64
            }
        }
    }

    @Test
    public void theRendererCropsAtOnceAndCachesEachStep() {
        PipelineRenderer r = new PipelineRenderer( photo() ) ;
        Pipeline crop = Pipeline.EMPTY.withCrop( CROP ) ;
        BufferedImage c = r.renderIfReady( crop ).orElseThrow() ;
        assertEquals( 20, c.getWidth() ) ;
        assertEquals( 0x000000, c.getRGB( 9, 0 ) & 0xFFFFFF ) ;    // file pixel (19, 5)
        assertEquals( 0xFFFFFF, c.getRGB( 10, 0 ) & 0xFFFFFF ) ;   // file pixel (20, 5)

        Pipeline blurred = crop.with( new ImageOp.GlobalBlur( 2 ) ) ;
        assertFalse( r.isReady( blurred ) ) ;
        assertTrue( r.renderIfReady( blurred ).isEmpty() ) ;
        BufferedImage b = r.render( blurred, () -> false ) ;
        assertSame( b, r.renderIfReady( blurred ).orElseThrow() ) ;   // cached
        int mid = ( b.getRGB( 9, 10 ) >> 16 ) & 0xFF ;
        assertTrue( mid > 0 && mid < 255 ) ;

        Pipeline more = blurred.with( new ImageOp.GlobalPixelate( 4 ) ) ;
        BufferedImage m = r.render( more, () -> false ) ;
        assertEquals( m.getRGB( 2, 3 ), m.getRGB( 5, 6 ) ) ;   // one block: the grid is on the file's pixels (crop corner 10, 5)
        assertSame( b, r.renderIfReady( blurred ).orElseThrow() ) ;   // the step before is still there (undo)
        assertNull( r.render( more.with( new ImageOp.GlobalBlur( 1 ) ), () -> true ) ) ;
    }

    @Test
    public void aRegionOutsideTheCropChangesNothing() {
        BufferedImage src = photo() ;
        ImageOp op = new ImageOp.RegionBlur( new Region.Rect( 0, 0, 5, 5 ), 3 ) ;
        assertSame( src, PipelineRenderer.apply( op, src, 10, 10, () -> false ) ) ;
        BufferedImage inside = PipelineRenderer.apply( new ImageOp.RegionBlur( new Region.Rect( 15, 0, 10, 30 ), 3 ), src, 0, 0, () -> false ) ;
        assertEquals( 0x000000, inside.getRGB( 5, 10 ) & 0xFFFFFF ) ;      // outside the region
        int edge = ( inside.getRGB( 20, 10 ) >> 16 ) & 0xFF ;
        assertTrue( edge > 0 && edge < 255 ) ;                              // the edge inside it is soft
    }

    @Test
    public void aDocumentKeepsItsRendersWithTheirOwnViews() {
        ImageDocument doc = ImageDocument.of( new File( "/photos/a.png" ), photo() ) ;
        Pipeline p = Pipeline.EMPTY.with( new ImageOp.GlobalPixelate( 10 ) ) ;
        assertTrue( doc.renderIfReady( p ).isEmpty() ) ;
        ImageDocument d = doc.render( p, () -> false ).orElseThrow() ;
        assertSame( d, doc.renderIfReady( p ).orElseThrow() ) ;
        assertEquals( doc.source(), d.source() ) ;
        assertSame( doc, doc.renderIfReady( Pipeline.EMPTY ).orElseThrow() ) ;
        assertEquals( 0x000000, doc.original().getRGB( 0, 0 ) & 0xFFFFFF ) ;   // the file's pixels never change
    }
}
