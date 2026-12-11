package com.sandy.colorstudio.image.filter;

import com.sandy.colorstudio.image.sampling.Sampler ;

import java.awt.Rectangle ;
import java.awt.image.BufferedImage ;
import java.util.function.BooleanSupplier ;

/**
 * Pixelate: the image in square blocks, each the average colour of its
 * pixels taken in linear light (so a block reads as the colour its area
 * looks from a distance). A pure function of the pixels.
 *
 * The blocks sit on a grid with a given phase, so a crop or a region
 * doesn't move them: pass the raster's position in the file.
 */
public final class Pixelate {

    public static final int MIN_BLOCK = 1, MAX_BLOCK = 64 ;

    private Pixelate() {}

    /** The whole image in blocks of this size, the grid starting at the raster's corner. Null if cancelled. */
    public static BufferedImage of( BufferedImage src, int block, BooleanSupplier cancelled ) {
        return of( src, block, 0, 0, new Rectangle( 0, 0, src.getWidth(), src.getHeight() ), cancelled ) ;
    }

    /**
     * A copy of the image with the blocks that touch {@code area} filled
     * with their average colour (all the block's pixels in the image count,
     * also those outside the area); other pixels unchanged. The grid's lines
     * fall where (x + originX) and (y + originY) are multiples of the block
     * size. Null if cancelled.
     */
    public static BufferedImage of( BufferedImage src, int block, int originX, int originY, Rectangle area,
                                    BooleanSupplier cancelled ) {
        int w = src.getWidth(), h = src.getHeight() ;
        int[] px = src.getRGB( 0, 0, w, h, null, 0, w ) ;
        BufferedImage out = new BufferedImage( w, h, BufferedImage.TYPE_INT_RGB ) ;
        Rectangle a = area.intersection( new Rectangle( 0, 0, w, h ) ) ;
        if( block > 1 && !a.isEmpty() ) {
            int bx0 = start( a.x, originX, block ), by0 = start( a.y, originY, block ) ;
            for( int by = by0; by < a.y + a.height; by += block ) {
                if( cancelled.getAsBoolean() ) return null ;
                int y0 = Math.max( 0, by ), y1 = Math.min( h, by + block ) ;
                for( int bx = bx0; bx < a.x + a.width; bx += block ) {
                    int x0 = Math.max( 0, bx ), x1 = Math.min( w, bx + block ) ;
                    double r = 0, g = 0, b = 0 ;
                    for( int y = y0; y < y1; y++ ) {
                        for( int x = x0; x < x1; x++ ) {
                            int p = px[ y * w + x ] ;
                            r += Sampler.toLinear( p >> 16 ) ;
                            g += Sampler.toLinear( p >> 8 ) ;
                            b += Sampler.toLinear( p ) ;
                        }
                    }
                    int n = ( x1 - x0 ) * ( y1 - y0 ) ;
                    int c = ( toSrgb( r / n ) << 16 ) | ( toSrgb( g / n ) << 8 ) | toSrgb( b / n ) ;
                    for( int y = y0; y < y1; y++ ) java.util.Arrays.fill( px, y * w + x0, y * w + x1, c ) ;
                }
            }
        }
        out.setRGB( 0, 0, w, h, px, 0, w ) ;
        return out ;
    }

    /** The raster x of the grid line at or before x. */
    private static int start( int x, int origin, int block ) {
        int f = Math.floorMod( x + origin, block ) ;
        return x - f ;
    }

    private static int toSrgb( double linear ) {
        double c = linear <= 0.0031308 ? 12.92 * linear : 1.055 * Math.pow( linear, 1 / 2.4 ) - 0.055 ;
        return (int) Math.round( Math.max( 0, Math.min( 1, c ) ) * 255 ) ;
    }
}
