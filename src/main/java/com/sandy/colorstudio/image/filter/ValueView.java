package com.sandy.colorstudio.image.filter;

import com.sandy.colorstudio.image.sampling.Sampler ;

import java.awt.image.BufferedImage ;
import java.util.function.BooleanSupplier ;

/**
 * The value (greyscale) view of an image: each pixel becomes the grey with
 * the same OKLab lightness, so values read as a painter judges them (a
 * yellow stays light, a blue goes dark), not as a plain channel average.
 * A pure function of the pixels.
 */
public final class ValueView {

    private static final int L_STEPS = 4096 ;
    private static final int[] GREY = new int[ L_STEPS + 1 ] ;   // OKLab L → sRGB grey level
    static {
        for( int i = 0; i <= L_STEPS; i++ ) {
            double L = (double) i / L_STEPS ;
            int g = toSrgb( L * L * L ) ;   // a grey's OKLab L is the cube root of its linear value
            GREY[i] = ( g << 16 ) | ( g << 8 ) | g ;
        }
    }

    private ValueView() {}

    /** @return the greyscale image, or null if cancelled (checked once per row) */
    public static BufferedImage of( BufferedImage src, BooleanSupplier cancelled ) {
        int w = src.getWidth(), h = src.getHeight() ;
        BufferedImage out = new BufferedImage( w, h, BufferedImage.TYPE_INT_RGB ) ;
        int[] row = new int[ w ] ;
        for( int y = 0; y < h; y++ ) {
            if( cancelled.getAsBoolean() ) return null ;
            src.getRGB( 0, y, w, 1, row, 0, w ) ;
            for( int x = 0; x < w; x++ ) {
                int p = row[x] ;
                row[x] = GREY[ (int) Math.round( lightness( p ) * L_STEPS ) ] ;
            }
            out.setRGB( 0, y, w, 1, row, 0, w ) ;
        }
        return out ;
    }

    /** The packed sRGB grey whose OKLab lightness is L (0–1). */
    public static int grey( double L ) {
        return GREY[ (int) Math.round( Math.max( 0, Math.min( 1, L ) ) * L_STEPS ) ] ;
    }

    /** OKLab lightness of a packed sRGB pixel, 0–1. */
    public static double lightness( int rgb ) {
        double r = Sampler.toLinear( rgb >> 16 ), g = Sampler.toLinear( rgb >> 8 ), b = Sampler.toLinear( rgb ) ;
        double l = Math.cbrt( 0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b ) ;
        double m = Math.cbrt( 0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b ) ;
        double s = Math.cbrt( 0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b ) ;
        return Math.max( 0, Math.min( 1, 0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s ) ) ;
    }

    private static int toSrgb( double linear ) {
        double c = linear <= 0.0031308 ? 12.92 * linear : 1.055 * Math.pow( linear, 1 / 2.4 ) - 0.055 ;
        return (int) Math.round( Math.max( 0, Math.min( 1, c ) ) * 255 ) ;
    }
}
