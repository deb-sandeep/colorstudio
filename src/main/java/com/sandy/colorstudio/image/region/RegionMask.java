package com.sandy.colorstudio.image.region;

import java.awt.Color ;
import java.awt.Graphics2D ;
import java.awt.Rectangle ;
import java.awt.RenderingHints ;
import java.awt.geom.AffineTransform ;
import java.awt.image.BufferedImage ;
import java.awt.image.DataBufferByte ;

/**
 * How much of each pixel of a raster a {@link Region} covers, 0–255, with
 * anti-aliased edges, so an operation blends in smoothly at the region's
 * edge. Only the part of the raster the region touches is stored.
 *
 * The raster's pixel (0, 0) is the file's pixel (originX, originY): a
 * cropped image's raster has the crop's corner as its origin.
 */
public final class RegionMask {

    private final Rectangle bounds ;   // in raster pixels; empty if the region misses the raster
    private final byte[]    alpha ;    // bounds.width × bounds.height, row by row

    private RegionMask( Rectangle bounds, byte[] alpha ) {
        this.bounds = bounds ;
        this.alpha  = alpha ;
    }

    /** The mask of a region over a raster of this size whose (0, 0) is the file's (originX, originY). */
    public static RegionMask of( Region region, int originX, int originY, int width, int height ) {
        Rectangle b = region.bounds() ;
        b.translate( -originX, -originY ) ;
        b.grow( 1, 1 ) ;   // room for the anti-aliased edge
        b = b.intersection( new Rectangle( 0, 0, width, height ) ) ;
        if( b.isEmpty() ) return new RegionMask( new Rectangle(), new byte[0] ) ;

        BufferedImage m = new BufferedImage( b.width, b.height, BufferedImage.TYPE_BYTE_GRAY ) ;
        Graphics2D g = m.createGraphics() ;
        try {
            g.setRenderingHint( RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON ) ;
            g.setRenderingHint( RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE ) ;
            g.setColor( Color.WHITE ) ;
            g.fill( AffineTransform.getTranslateInstance( -originX - b.x, -originY - b.y )
                                   .createTransformedShape( region.shape() ) ) ;
        }
        finally {
            g.dispose() ;
        }
        byte[] a = ( (DataBufferByte) m.getRaster().getDataBuffer() ).getData() ;
        // Trim to what is actually covered
        int x0 = b.width, y0 = b.height, x1 = -1, y1 = -1 ;
        for( int y = 0; y < b.height; y++ ) {
            for( int x = 0; x < b.width; x++ ) {
                if( a[ y * b.width + x ] != 0 ) {
                    if( x < x0 ) x0 = x ;
                    if( x > x1 ) x1 = x ;
                    if( y < y0 ) y0 = y ;
                    if( y > y1 ) y1 = y ;
                }
            }
        }
        if( x1 < 0 ) return new RegionMask( new Rectangle(), new byte[0] ) ;
        int tw = x1 - x0 + 1, th = y1 - y0 + 1 ;
        byte[] t = new byte[ tw * th ] ;
        for( int y = 0; y < th; y++ ) System.arraycopy( a, ( y0 + y ) * b.width + x0, t, y * tw, tw ) ;
        return new RegionMask( new Rectangle( b.x + x0, b.y + y0, tw, th ), t ) ;
    }

    /** The covered part of the raster (raster pixels); empty if the region misses it. */
    public Rectangle bounds() {
        return new Rectangle( bounds ) ;
    }

    public boolean isEmpty() {
        return bounds.isEmpty() ;
    }

    /** How much of raster pixel (x, y) the region covers: 0 (none) to 255 (all). */
    public int alpha( int x, int y ) {
        if( !bounds.contains( x, y ) ) return 0 ;
        return alpha[ ( y - bounds.y ) * bounds.width + ( x - bounds.x ) ] & 0xFF ;
    }

    /**
     * Puts {@code changed} over {@code base} where the region covers it
     * (blended at the edges), into a copy of base. Both rasters are the
     * same size, TYPE_INT_RGB.
     */
    public BufferedImage blend( BufferedImage base, BufferedImage changed ) {
        int w = base.getWidth(), h = base.getHeight() ;
        BufferedImage out = copy( base ) ;
        if( isEmpty() ) return out ;
        int[] a = new int[ bounds.width ], c = new int[ bounds.width ] ;
        for( int y = bounds.y; y < bounds.y + bounds.height && y < h; y++ ) {
            out    .getRGB( bounds.x, y, bounds.width, 1, a, 0, bounds.width ) ;
            changed.getRGB( bounds.x, y, bounds.width, 1, c, 0, bounds.width ) ;
            int row = ( y - bounds.y ) * bounds.width ;
            for( int i = 0; i < bounds.width && bounds.x + i < w; i++ ) {
                int k = alpha[ row + i ] & 0xFF ;
                if( k == 0 ) continue ;
                if( k == 255 ) { a[i] = c[i] ; continue ; }
                a[i] = mix( a[i], c[i], k ) ;
            }
            out.setRGB( bounds.x, y, bounds.width, 1, a, 0, bounds.width ) ;
        }
        return out ;
    }

    private static int mix( int p, int q, int k ) {
        int r = ( ( ( p >> 16 ) & 0xFF ) * ( 255 - k ) + ( ( q >> 16 ) & 0xFF ) * k + 127 ) / 255 ;
        int g = ( ( ( p >>  8 ) & 0xFF ) * ( 255 - k ) + ( ( q >>  8 ) & 0xFF ) * k + 127 ) / 255 ;
        int b = ( (   p         & 0xFF ) * ( 255 - k ) + (   q         & 0xFF ) * k + 127 ) / 255 ;
        return ( r << 16 ) | ( g << 8 ) | b ;
    }

    /** A TYPE_INT_RGB copy. */
    public static BufferedImage copy( BufferedImage src ) {
        BufferedImage out = new BufferedImage( src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_RGB ) ;
        Graphics2D g = out.createGraphics() ;
        g.drawImage( src, 0, 0, null ) ;
        g.dispose() ;
        return out ;
    }
}
