package com.sandy.colorstudio.image.sampling;

import com.sandy.colorstudio.colorwheel.RgbColor ;

import java.awt.image.BufferedImage ;

/**
 * Reads a colour off an image the way an eye would: the average of a small
 * square of pixels, taken in linear light so a speckled area averages to
 * the colour it looks from a distance (averaging the sRGB numbers would come
 * out too dark).
 */
public final class Sampler {

    /** The default square: 5×5 pixels. */
    public static final int SIZE = 5 ;

    private static final double[] TO_LINEAR = new double[ 256 ] ;
    static {
        for( int i = 0; i < 256; i++ ) {
            double c = i / 255.0 ;
            TO_LINEAR[i] = c <= 0.04045 ? c / 12.92 : Math.pow( ( c + 0.055 ) / 1.055, 2.4 ) ;
        }
    }

    private Sampler() {}

    /**
     * The average colour of the size×size square centred on (x, y); near an
     * edge only the pixels inside the image count.
     *
     * @throws IllegalArgumentException if (x, y) is outside the image
     */
    public static RgbColor average( BufferedImage img, int x, int y, int size ) {
        if( x < 0 || y < 0 || x >= img.getWidth() || y >= img.getHeight() ) {
            throw new IllegalArgumentException( "(" + x + ", " + y + ") is outside the image" ) ;
        }
        int half = Math.max( 0, size / 2 ) ;
        int x0 = Math.max( 0, x - half ), x1 = Math.min( img.getWidth()  - 1, x + half ) ;
        int y0 = Math.max( 0, y - half ), y1 = Math.min( img.getHeight() - 1, y + half ) ;

        double r = 0, g = 0, b = 0 ;
        int    n = 0 ;
        for( int yy = y0; yy <= y1; yy++ ) {
            for( int xx = x0; xx <= x1; xx++ ) {
                int p = img.getRGB( xx, yy ) ;
                r += TO_LINEAR[ ( p >> 16 ) & 0xFF ] ;
                g += TO_LINEAR[ ( p >>  8 ) & 0xFF ] ;
                b += TO_LINEAR[   p         & 0xFF ] ;
                n++ ;
            }
        }
        return new RgbColor( toSrgb( r / n ), toSrgb( g / n ), toSrgb( b / n ) ) ;
    }

    static int toSrgb( double linear ) {
        double c = linear <= 0.0031308 ? 12.92 * linear : 1.055 * Math.pow( linear, 1 / 2.4 ) - 0.055 ;
        return (int) Math.round( Math.max( 0, Math.min( 1, c ) ) * 255 ) ;
    }

    /** sRGB 0–255 to linear light 0–1. */
    public static double toLinear( int srgb ) {
        return TO_LINEAR[ srgb & 0xFF ] ;
    }
}
