package com.sandy.colorstudio.image.pipeline;

import com.sandy.colorstudio.image.filter.GaussianBlur ;
import com.sandy.colorstudio.image.filter.Pixelate ;
import com.sandy.colorstudio.image.region.Region ;
import com.sandy.colorstudio.image.region.RegionMask ;

import java.awt.Graphics2D ;
import java.awt.Rectangle ;
import java.awt.image.BufferedImage ;
import java.util.Iterator ;
import java.util.LinkedHashMap ;
import java.util.Map ;
import java.util.Optional ;
import java.util.function.BooleanSupplier ;

/**
 * Turns a file's pixels and a {@link Pipeline} into the pixels in use.
 *
 * Every intermediate result is cached (by the pipeline up to that step), so
 * adding an operation renders only that one on top of the last result, and
 * undo and redo are usually instant. The cache keeps the most recently used
 * rasters up to a budget of a few full images. The zoom levels are cached
 * by the canvas, which scales whatever this gives it.
 *
 * Safe to use from several threads: rendering runs in the background while
 * the event thread asks {@link #renderIfReady}.
 */
public final class PipelineRenderer {

    /** How many full images' worth of pixels the cache may hold. */
    static final int BUDGET_IMAGES = 6 ;

    private final BufferedImage original ;
    private final long          budget ;
    private final Map<Pipeline, BufferedImage> cache = new LinkedHashMap<>( 16, 0.75f, true ) ;
    private long cached ;   // pixels held

    public PipelineRenderer( BufferedImage original ) {
        this.original = original ;
        this.budget   = (long) BUDGET_IMAGES * original.getWidth() * original.getHeight() ;
    }

    /**
     * The result, if it can be had at once: from the cache, or with no
     * operation beyond a crop (copying a rectangle is quick).
     */
    public Optional<BufferedImage> renderIfReady( Pipeline p ) {
        if( p.isEmpty() ) return Optional.of( original ) ;
        synchronized( this ) {
            BufferedImage hit = cache.get( p ) ;
            if( hit != null ) return Optional.of( hit ) ;
        }
        if( !p.changesPixels() ) return Optional.of( remember( p, crop( p.crop() ) ) ) ;
        return Optional.empty() ;
    }

    /** True if {@link #renderIfReady} would give the result at once. */
    public synchronized boolean isReady( Pipeline p ) {
        return p.isEmpty() || !p.changesPixels() || cache.containsKey( p ) ;
    }

    /**
     * The result of the pipeline: starts from the longest part of it already
     * made and applies the rest. Slow for a large image; run it in the
     * background.
     *
     * @return the pixels (TYPE_INT_RGB, the crop's size), or null if cancelled
     */
    public BufferedImage render( Pipeline p, BooleanSupplier cancelled ) {
        if( p.isEmpty() ) return original ;
        int start = p.size() ;
        BufferedImage img = null ;
        synchronized( this ) {
            for( ; start > 0; start-- ) {
                img = cache.get( p.prefix( start ) ) ;
                if( img != null ) break ;
            }
        }
        if( img == null ) {   // nothing made yet: begin with the crop (or the whole file)
            ImageOp.Crop c = p.crop() ;
            img   = c == null ? original : remember( p.prefix( 1 ), crop( c ) ) ;
            start = c == null ? 0 : 1 ;
        }
        Rectangle in = p.bounds( original.getWidth(), original.getHeight() ) ;
        for( int i = start; i < p.size(); i++ ) {
            if( cancelled.getAsBoolean() ) return null ;
            BufferedImage next = apply( p.ops().get( i ), img, in.x, in.y, cancelled ) ;
            if( next == null ) return null ;
            img = remember( p.prefix( i + 1 ), next ) ;
        }
        return img ;
    }

    /**
     * One operation on a raster whose (0, 0) is the file's (originX, originY).
     * Gives back the same raster if the operation changes nothing there
     * (e.g. a region outside the crop). Null if cancelled.
     */
    public static BufferedImage apply( ImageOp op, BufferedImage img, int originX, int originY, BooleanSupplier cancelled ) {
        if( op instanceof ImageOp.Crop c ) {
            throw new IllegalArgumentException( "a crop is applied first, by the renderer" ) ;
        }
        if( op instanceof ImageOp.GlobalBlur b ) return GaussianBlur.of( img, b.sigma(), cancelled ) ;
        if( op instanceof ImageOp.GlobalPixelate px ) {
            return Pixelate.of( img, px.block(), originX, originY, new Rectangle( 0, 0, img.getWidth(), img.getHeight() ), cancelled ) ;
        }
        if( op instanceof ImageOp.RegionBlur rb ) {
            RegionMask m = RegionMask.of( rb.region(), originX, originY, img.getWidth(), img.getHeight() ) ;
            if( m.isEmpty() ) return img ;
            BufferedImage blurred = GaussianBlur.of( img, rb.sigma(), m.bounds(), cancelled ) ;
            return blurred == null ? null : m.blend( img, blurred ) ;
        }
        if( op instanceof ImageOp.RegionPixelate rp ) {
            Region r = rp.region() ;
            RegionMask m = RegionMask.of( r, originX, originY, img.getWidth(), img.getHeight() ) ;
            if( m.isEmpty() ) return img ;
            BufferedImage blocks = Pixelate.of( img, rp.block(), originX, originY, m.bounds(), cancelled ) ;
            return blocks == null ? null : m.blend( img, blocks ) ;
        }
        throw new IllegalArgumentException( "unknown operation " + op ) ;
    }

    private BufferedImage crop( ImageOp.Crop c ) {
        if( !c.fits( original.getWidth(), original.getHeight() ) ) {
            throw new IllegalArgumentException( "crop outside the image: " + c ) ;
        }
        BufferedImage part = new BufferedImage( c.width(), c.height(), BufferedImage.TYPE_INT_RGB ) ;
        Graphics2D g = part.createGraphics() ;
        g.drawImage( original, 0, 0, c.width(), c.height(), c.x(), c.y(), c.x() + c.width(), c.y() + c.height(), null ) ;
        g.dispose() ;
        return part ;
    }

    /** Keeps a result, dropping the least recently used ones over the budget (never the newest). */
    private synchronized BufferedImage remember( Pipeline p, BufferedImage img ) {
        BufferedImage old = cache.put( p, img ) ;
        if( old != null ) cached -= pixels( old ) ;
        cached += pixels( img ) ;
        Iterator<Map.Entry<Pipeline, BufferedImage>> it = cache.entrySet().iterator() ;
        while( cached > budget && cache.size() > 1 && it.hasNext() ) {
            Map.Entry<Pipeline, BufferedImage> e = it.next() ;
            if( e.getKey().equals( p ) ) continue ;
            cached -= pixels( e.getValue() ) ;
            it.remove() ;
        }
        return img ;
    }

    private static long pixels( BufferedImage img ) {
        return (long) img.getWidth() * img.getHeight() ;
    }

    /** How many results are cached (for tests). */
    synchronized int cachedCount() {
        return cache.size() ;
    }
}
