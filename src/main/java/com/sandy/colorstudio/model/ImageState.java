package com.sandy.colorstudio.model;

import com.sandy.colorstudio.image.pipeline.ImageOp ;
import com.sandy.colorstudio.image.pipeline.Pipeline ;

import java.io.File ;
import java.util.Objects ;

/**
 * The reference image as the session sees it: which file, whether the value
 * view is on, the value study (how many values; 0 when off), whether the grid
 * is drawn over it, the operations on it (crop, blurs, pixelation), the line
 * sketch (its level of detail; 0 when off), and where the eyedropper last
 * sampled. Plain values; the pixels live in an
 * {@link com.sandy.colorstudio.image.ImageDocument} that the UI loads.
 *
 * @param grid     true if the grid is drawn over the image (its columns, rows and colour are app preferences)
 * @param pipeline the operations, never null. They are non-destructive: the
 *                 file is unchanged, and everything else (sample, value
 *                 study, clusters, saving) works on their result
 * @param lineSketch 0 when off; else the line sketch's detail, 1 (only the big shapes) to 10 (fine detail)
 * @param sample   the sampled pixel, in the (cropped) image's own coordinates, or null
 */
public record ImageState( File path, boolean valueView, int valueStudy, boolean grid, Pipeline pipeline, int lineSketch,
                          Pixel sample ) {

    /** A pixel position in image coordinates. */
    public record Pixel( int x, int y ) {}

    public ImageState {
        Objects.requireNonNull( path ) ;
        if( pipeline == null ) pipeline = Pipeline.EMPTY ;
        if( valueStudy < 0 ) throw new IllegalArgumentException( "valueStudy: " + valueStudy ) ;
        if( lineSketch < 0 ) throw new IllegalArgumentException( "lineSketch: " + lineSketch ) ;
    }

    /** Cropped (or not: null), with no other operations and the line sketch off. */
    public ImageState( File path, boolean valueView, int valueStudy, boolean grid, ImageOp.Crop crop, Pixel sample ) {
        this( path, valueView, valueStudy, grid, Pipeline.EMPTY.withCrop( crop ), 0, sample ) ;
    }

    /** No operations. */
    public ImageState( File path, boolean valueView, int valueStudy, boolean grid, Pixel sample ) {
        this( path, valueView, valueStudy, grid, Pipeline.EMPTY, 0, sample ) ;
    }

    /** With the grid off. */
    public ImageState( File path, boolean valueView, int valueStudy, Pixel sample ) {
        this( path, valueView, valueStudy, false, Pipeline.EMPTY, 0, sample ) ;
    }

    /** With the value study and the grid off. */
    public ImageState( File path, boolean valueView, Pixel sample ) {
        this( path, valueView, 0, false, Pipeline.EMPTY, 0, sample ) ;
    }

    /** The crop (the part of the file's pixels in use), or null for all of them. */
    public ImageOp.Crop crop() { return pipeline.crop() ; }

    /** True if the value study is on. */
    public boolean studyOn() { return valueStudy > 0 ; }

    /** True if the line sketch is on. */
    public boolean sketchOn() { return lineSketch > 0 ; }

    public ImageState withValueView( boolean b )   { return new ImageState( path, b, valueStudy, grid, pipeline, lineSketch, sample ) ; }
    public ImageState withValueStudy( int n )      { return new ImageState( path, valueView, n, grid, pipeline, lineSketch, sample ) ; }
    public ImageState withGrid( boolean g )        { return new ImageState( path, valueView, valueStudy, g, pipeline, lineSketch, sample ) ; }
    public ImageState withPipeline( Pipeline p )   { return new ImageState( path, valueView, valueStudy, grid, p, lineSketch, sample ) ; }
    public ImageState withCrop( ImageOp.Crop c )   { return withPipeline( pipeline.withCrop( c ) ) ; }
    public ImageState withLineSketch( int d )      { return new ImageState( path, valueView, valueStudy, grid, pipeline, d, sample ) ; }
    public ImageState withSample( Pixel p )        { return new ImageState( path, valueView, valueStudy, grid, pipeline, lineSketch, p ) ; }
    public ImageState withPath( File f )           { return new ImageState( f, valueView, valueStudy, grid, pipeline, lineSketch, sample ) ; }
}
