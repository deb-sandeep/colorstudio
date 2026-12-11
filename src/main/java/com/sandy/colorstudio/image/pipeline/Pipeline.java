package com.sandy.colorstudio.image.pipeline;

import java.awt.Rectangle ;
import java.util.ArrayList ;
import java.util.List ;
import java.util.Objects ;

/**
 * The operations applied to an image, in order. Immutable: every change
 * makes a new pipeline, so an undo step is just the pipeline before.
 *
 * There is at most one {@link ImageOp.Crop}, and it always comes first: a
 * crop chooses which of the file's pixels are in use, and the other
 * operations work on those. A new crop replaces the old one (the crop tool
 * always shows the whole file). Regions are in the file's pixels, so they
 * stay put when the crop changes; a region outside the crop does nothing.
 */
public record Pipeline( List<ImageOp> ops ) {

    public static final Pipeline EMPTY = new Pipeline( List.of() ) ;

    public Pipeline {
        Objects.requireNonNull( ops ) ;
        ops = List.copyOf( ops ) ;
        for( int i = 0; i < ops.size(); i++ ) {
            if( ops.get( i ) instanceof ImageOp.Crop && i > 0 ) {
                throw new IllegalArgumentException( "a crop can only come first" ) ;
            }
        }
    }

    public boolean isEmpty() { return ops.isEmpty() ; }
    public int     size()    { return ops.size() ; }

    /** The crop, or null for all of the file's pixels. */
    public ImageOp.Crop crop() {
        return !ops.isEmpty() && ops.get( 0 ) instanceof ImageOp.Crop c ? c : null ;
    }

    /** The operations after the crop (the ones that change pixels). */
    public List<ImageOp> pixelOps() {
        return crop() == null ? ops : ops.subList( 1, ops.size() ) ;
    }

    /** True if some operation changes pixels (more than a crop). */
    public boolean changesPixels() {
        return !pixelOps().isEmpty() ;
    }

    /** With this crop (replacing any) or with none (null). */
    public Pipeline withCrop( ImageOp.Crop c ) {
        List<ImageOp> out = new ArrayList<>() ;
        if( c != null ) out.add( c ) ;
        out.addAll( pixelOps() ) ;
        return new Pipeline( out ) ;
    }

    /** With this operation added at the end (a crop replaces the crop instead). */
    public Pipeline with( ImageOp op ) {
        if( op instanceof ImageOp.Crop c ) return withCrop( c ) ;
        List<ImageOp> out = new ArrayList<>( ops ) ;
        out.add( op ) ;
        return new Pipeline( out ) ;
    }

    /** The first n operations. */
    public Pipeline prefix( int n ) {
        return n >= ops.size() ? this : new Pipeline( ops.subList( 0, n ) ) ;
    }

    /** Without any pixel operations (the crop, if any, stays). */
    public Pipeline cropOnly() {
        return prefix( crop() == null ? 0 : 1 ) ;
    }

    /** The rectangle of the file's pixels in use, for a file of this size. */
    public Rectangle bounds( int fileWidth, int fileHeight ) {
        ImageOp.Crop c = crop() ;
        return c == null ? new Rectangle( 0, 0, fileWidth, fileHeight ) : new Rectangle( c.x(), c.y(), c.width(), c.height() ) ;
    }

    /**
     * This pipeline made to suit a file of this size: a crop that no longer
     * fits (the file changed), or that is the whole file, is dropped.
     */
    public Pipeline fittedTo( int fileWidth, int fileHeight ) {
        ImageOp.Crop c = crop() ;
        if( c != null && ( !c.fits( fileWidth, fileHeight ) || c.isWhole( fileWidth, fileHeight ) ) ) return withCrop( null ) ;
        return this ;
    }

    /**
     * The pixel operations for a new file made of this crop's pixels: no
     * crop, and regions moved so they stay on the same pixels.
     */
    public Pipeline afterCropApplied() {
        ImageOp.Crop c = crop() ;
        if( c == null ) return this ;
        List<ImageOp> out = new ArrayList<>() ;
        for( ImageOp op : pixelOps() ) out.add( op.translated( -c.x(), -c.y() ) ) ;
        return new Pipeline( out ) ;
    }
}
