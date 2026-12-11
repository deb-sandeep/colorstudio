package com.sandy.colorstudio.image.pipeline;

import com.sandy.colorstudio.image.filter.GaussianBlur ;
import com.sandy.colorstudio.image.filter.Pixelate ;
import com.sandy.colorstudio.image.region.Region ;

import java.util.Locale ;
import java.util.Objects ;

/**
 * One step of an image's {@link Pipeline}: a non-destructive operation on
 * the pixels. Immutable values; positions are in the original file's pixels.
 */
public sealed interface ImageOp
        permits ImageOp.Crop, ImageOp.GlobalBlur, ImageOp.GlobalPixelate, ImageOp.RegionBlur, ImageOp.RegionPixelate {

    /** A short name for the Edit menu and the operations list, e.g. "Blur σ 4 (lasso)". */
    String describe() ;

    /** The same operation with its region (if any) moved by (dx, dy). */
    default ImageOp translated( int dx, int dy ) { return this ; }

    /** Keeps only this rectangle of the file's pixels. */
    record Crop( int x, int y, int width, int height ) implements ImageOp {
        public Crop {
            if( x < 0 || y < 0 || width < 1 || height < 1 )
                throw new IllegalArgumentException( "crop: " + x + "," + y + " " + width + "×" + height ) ;
        }

        /** True if it lies within an image of this size. */
        public boolean fits( int imageWidth, int imageHeight ) {
            return x + width <= imageWidth && y + height <= imageHeight ;
        }

        /** True if it is the whole of an image of this size (so no crop at all). */
        public boolean isWhole( int imageWidth, int imageHeight ) {
            return x == 0 && y == 0 && width == imageWidth && height == imageHeight ;
        }

        @Override public String describe() { return "Crop to " + width + " × " + height ; }
    }

    /** Blurs the whole image. */
    record GlobalBlur( double sigma ) implements ImageOp {
        public GlobalBlur {
            checkSigma( sigma ) ;
        }

        @Override public String describe() { return "Blur σ " + fmt( sigma ) ; }
    }

    /** Pixelates the whole image. */
    record GlobalPixelate( int block ) implements ImageOp {
        public GlobalPixelate {
            checkBlock( block ) ;
        }

        @Override public String describe() { return "Pixelate " + block + " px" ; }
    }

    /** Blurs inside a region. */
    record RegionBlur( Region region, double sigma ) implements ImageOp {
        public RegionBlur {
            Objects.requireNonNull( region ) ;
            checkSigma( sigma ) ;
        }

        @Override public String describe() { return "Blur σ " + fmt( sigma ) + " (" + kind( region ) + ")" ; }
        @Override public ImageOp translated( int dx, int dy ) { return new RegionBlur( region.translated( dx, dy ), sigma ) ; }
    }

    /** Pixelates inside a region. */
    record RegionPixelate( Region region, int block ) implements ImageOp {
        public RegionPixelate {
            Objects.requireNonNull( region ) ;
            checkBlock( block ) ;
        }

        @Override public String describe() { return "Pixelate " + block + " px (" + kind( region ) + ")" ; }
        @Override public ImageOp translated( int dx, int dy ) { return new RegionPixelate( region.translated( dx, dy ), block ) ; }
    }

    private static void checkSigma( double sigma ) {
        if( !( sigma > 0 && sigma <= GaussianBlur.MAX_SIGMA ) ) throw new IllegalArgumentException( "σ: " + sigma ) ;
    }

    private static void checkBlock( int block ) {
        if( block < 2 || block > Pixelate.MAX_BLOCK ) throw new IllegalArgumentException( "block: " + block ) ;
    }

    private static String kind( Region r ) {
        return r instanceof Region.Lasso ? "lasso" : "rectangle" ;
    }

    private static String fmt( double v ) {
        return v == Math.rint( v ) ? Integer.toString( (int) v ) : String.format( Locale.ROOT, "%.1f", v ) ;
    }
}
