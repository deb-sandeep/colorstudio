package com.sandy.colorstudio.image;

import com.sandy.colorstudio.colorwheel.RgbColor ;
import com.sandy.colorstudio.image.analysis.ColourClusters ;
import com.sandy.colorstudio.image.filter.LineSketch ;
import com.sandy.colorstudio.image.filter.ValueStudy ;
import com.sandy.colorstudio.image.filter.ValueView ;
import com.sandy.colorstudio.image.pipeline.Pipeline ;
import com.sandy.colorstudio.image.pipeline.PipelineRenderer ;
import com.sandy.colorstudio.image.sampling.Sampler ;

import javax.imageio.ImageIO ;
import java.awt.Color ;
import java.awt.Graphics2D ;
import java.awt.image.BufferedImage ;
import java.io.File ;
import java.io.IOException ;
import java.nio.file.Files ;
import java.nio.file.StandardCopyOption ;
import java.util.List ;
import java.util.Locale ;
import java.util.Objects ;
import java.util.Optional ;
import java.util.function.BooleanSupplier ;

/**
 * A reference image: where it came from and its pixels, plus renders made
 * from it (the value view and the last value study). The way into the image subsystem for the
 * rest of the app.
 *
 * The pixels are never changed: operations (crop, blur, pixelate) are
 * renders on top, through {@link #render(Pipeline, BooleanSupplier)}, each
 * result an ImageDocument of its own (with its own value view and studies).
 * Loading and rendering are synchronous; the UI runs them in the background.
 */
public final class ImageDocument {

    private final File          source ;
    private final BufferedImage original ;   // TYPE_INT_RGB; treat as read-only
    private volatile BufferedImage value ;   // the value view, made on first use
    private volatile byte[]        bins ;    // lightness bin of each pixel, for value studies
    private volatile ValueStudy    study ;   // the last value study made
    private volatile List<ColourClusters.Cluster> clusters ;   // the last clusters made, and their k
    private volatile int           clustersK ;
    private volatile LineSketch.Edges edges ;        // the last sketch's lines, and their detail
    private volatile int              edgesDetail ;
    private volatile BufferedImage sketch ;          // the last line sketch drawn, its detail and smoothness
    private volatile int           sketchDetail, sketchSmoothness ;
    private PipelineRenderer       renderer ;        // made on first use
    private final java.util.Map<Pipeline, ImageDocument> rendered =
            new java.util.LinkedHashMap<>( 8, 0.75f, true ) ;   // the last few results, kept with their own renders
    private static final int KEEP_RENDERED = 4 ;

    private ImageDocument( File source, BufferedImage original ) {
        this.source   = source ;
        this.original = original ;
    }

    /**
     * Reads an image file (anything ImageIO reads: PNG, JPEG, GIF, BMP…).
     * Transparent parts are put over white, like paper.
     */
    public static ImageDocument load( File file ) throws IOException {
        BufferedImage img ;
        try {
            img = ImageIO.read( file ) ;
        }
        catch( IOException e ) {
            throw new IOException( "Could not read " + file.getName() + ": " + e.getMessage(), e ) ;
        }
        if( img == null ) throw new IOException( file.getName() + " is not an image this app can read" ) ;
        return of( file, img ) ;
    }

    /** An image already in memory (for tests and tools). */
    public static ImageDocument of( File source, BufferedImage img ) {
        Objects.requireNonNull( img ) ;
        return new ImageDocument( source, toRgb( img ) ) ;
    }

    /**
     * A copy of part of the image (its own pixels, renders made afresh),
     * keeping the source file: a logical crop.
     */
    public ImageDocument cropped( int x, int y, int w, int h ) {
        if( x < 0 || y < 0 || w < 1 || h < 1 || x + w > width() || y + h > height() )
            throw new IllegalArgumentException( "crop outside the image: " + x + "," + y + " " + w + "×" + h ) ;
        BufferedImage part = new BufferedImage( w, h, BufferedImage.TYPE_INT_RGB ) ;
        Graphics2D g = part.createGraphics() ;
        g.drawImage( original, 0, 0, w, h, x, y, x + w, y + h, null ) ;
        g.dispose() ;
        return new ImageDocument( source, part ) ;
    }

    // ---------------- Operations ----------------

    /**
     * The image with these operations applied, as a document of its own
     * (same source file). An empty pipeline gives this document. Slow for
     * a large image with blurs or pixelation: run it in the background.
     *
     * @return the result, or empty if cancelled
     * @throws IllegalArgumentException if the pipeline's crop doesn't fit this image
     */
    public Optional<ImageDocument> render( Pipeline p, BooleanSupplier cancelled ) {
        ImageDocument ready = renderIfReady( p ).orElse( null ) ;
        if( ready != null ) return Optional.of( ready ) ;
        BufferedImage img = renderer().render( p, cancelled ) ;
        if( img == null ) return Optional.empty() ;
        return Optional.of( keep( p, img ) ) ;
    }

    /**
     * The image with these operations applied if that can be had at once:
     * made before (and still kept), or only a crop.
     */
    public Optional<ImageDocument> renderIfReady( Pipeline p ) {
        if( p.isEmpty() ) return Optional.of( this ) ;
        synchronized( rendered ) {
            ImageDocument d = rendered.get( p ) ;
            if( d != null ) return Optional.of( d ) ;
        }
        return renderer().renderIfReady( p ).map( img -> keep( p, img ) ) ;
    }

    private synchronized PipelineRenderer renderer() {
        if( renderer == null ) renderer = new PipelineRenderer( original ) ;
        return renderer ;
    }

    private ImageDocument keep( Pipeline p, BufferedImage img ) {
        synchronized( rendered ) {
            ImageDocument d = rendered.get( p ) ;
            if( d != null && d.original == img ) return d ;
            d = new ImageDocument( source, img ) ;
            rendered.put( p, d ) ;
            java.util.Iterator<Pipeline> it = rendered.keySet().iterator() ;
            while( rendered.size() > KEEP_RENDERED && it.hasNext() ) {
                if( !it.next().equals( p ) ) it.remove() ;
            }
            return d ;
        }
    }

    public File source() {
        return source ;
    }

    public int width()  { return original.getWidth() ;  }
    public int height() { return original.getHeight() ; }

    /** The pixels. Shared, not copied: don't draw into it. */
    public BufferedImage original() {
        return original ;
    }

    /**
     * The value (greyscale) view: each pixel a grey of the same perceived
     * lightness. Made on first call, which takes a moment on a large image.
     *
     * @return the image, or empty if cancelled
     */
    public Optional<BufferedImage> valueImage( BooleanSupplier cancelled ) {
        BufferedImage v = value ;
        if( v == null ) {
            v = ValueView.of( original, cancelled ) ;
            if( v == null ) return Optional.empty() ;
            value = v ;
        }
        return Optional.of( v ) ;
    }

    /** The value view if it has been made already. */
    public Optional<BufferedImage> valueImageIfReady() {
        return Optional.ofNullable( value ) ;
    }

    /**
     * The image as line art at this level of detail
     * ({@link LineSketch#MIN_DETAIL}–{@link LineSketch#MAX_DETAIL}) and
     * smoothness; the last one drawn is kept, and so are its lines, so a new
     * smoothness at the same detail is only a redraw. Empty if cancelled.
     */
    public Optional<BufferedImage> lineSketch( int detail, int smoothness, BooleanSupplier cancelled ) {
        BufferedImage s = lineSketchIfReady( detail, smoothness ).orElse( null ) ;
        if( s != null ) return Optional.of( s ) ;
        LineSketch.Edges e ;
        synchronized( this ) {
            e = edges != null && edgesDetail == detail ? edges : null ;
        }
        if( e == null ) {
            e = LineSketch.edges( original, detail, cancelled ) ;
            if( e == null ) return Optional.empty() ;
            synchronized( this ) {
                edges       = e ;
                edgesDetail = detail ;
            }
        }
        s = LineSketch.draw( e, smoothness, cancelled ) ;
        if( s == null ) return Optional.empty() ;
        synchronized( this ) {
            sketch           = s ;
            sketchDetail     = detail ;
            sketchSmoothness = smoothness ;
        }
        return Optional.of( s ) ;
    }

    /** The line sketch at this detail and smoothness, if it has been drawn. */
    public synchronized Optional<BufferedImage> lineSketchIfReady( int detail, int smoothness ) {
        return sketch != null && sketchDetail == detail && sketchSmoothness == smoothness ? Optional.of( sketch ) : Optional.empty() ;
    }

    /**
     * A value study in this many groups, in colour or in greys. The first
     * study takes a moment on a large image (every pixel's lightness is
     * worked out); after that, other group counts are quick. Only the last
     * study is kept.
     *
     * @return the study, or empty if cancelled
     */
    public synchronized Optional<ValueStudy> valueStudy( int levels, boolean grey, BooleanSupplier cancelled ) {
        ValueStudy s = study ;
        if( s != null && s.levels() == levels && s.grey() == grey ) return Optional.of( s ) ;
        byte[] b = bins ;
        if( b == null ) {
            b = ValueStudy.lightnessBins( original, cancelled ) ;
            if( b == null ) return Optional.empty() ;
            bins = b ;
        }
        s = ValueStudy.of( original, b, levels, grey, cancelled ) ;
        if( s == null ) return Optional.empty() ;
        study = s ;
        return Optional.of( s ) ;
    }

    /** The value study with these settings if it is the one already made. */
    public Optional<ValueStudy> valueStudyIfReady( int levels, boolean grey ) {
        ValueStudy s = study ;
        return s != null && s.levels() == levels && s.grey() == grey ? Optional.of( s ) : Optional.empty() ;
    }

    /**
     * A value study with this many groups, for reading its groups: the one
     * already made if it has that many (in colour or grey; the groups are the
     * same either way), else made now, which takes a moment on a large image.
     */
    public ValueStudy studyFor( int levels ) {
        ValueStudy s = study ;
        if( s != null && s.levels() == levels ) return s ;
        return valueStudy( levels, s != null && s.grey(), () -> false ).orElseThrow() ;
    }

    /**
     * The image's k main colours, largest first (see {@link ColourClusters}).
     * Only the last set is kept.
     *
     * @return the clusters, or empty if cancelled
     */
    public Optional<List<ColourClusters.Cluster>> clusters( int k, BooleanSupplier cancelled ) {
        List<ColourClusters.Cluster> c = clusters ;
        if( c != null && clustersK == k ) return Optional.of( c ) ;
        c = ColourClusters.of( original, k, cancelled ) ;
        if( c == null ) return Optional.empty() ;
        clustersK = k ;
        clusters  = c ;
        return Optional.of( c ) ;
    }

    /** True if (x, y) is a pixel of the image. */
    public boolean contains( int x, int y ) {
        return x >= 0 && y >= 0 && x < width() && y < height() ;
    }

    /**
     * The colour at (x, y): the average of the {@value Sampler#SIZE}×{@value Sampler#SIZE}
     * pixels around it, always from the original pixels (never the value view).
     */
    public RgbColor sample( int x, int y ) {
        return Sampler.average( original, x, y, Sampler.SIZE ) ;
    }

    // ---------------- Writing ----------------

    /** The file types {@link #write} can make, by extension. */
    public static final java.util.List<String> WRITABLE = java.util.List.of( "png", "jpg", "jpeg", "bmp", "gif" ) ;

    /** The ImageIO format for a file name's extension, or null if it isn't one {@link #write} makes. */
    public static String formatFor( File file ) {
        String n = file.getName() ;
        int dot = n.lastIndexOf( '.' ) ;
        if( dot < 0 ) return null ;
        String ext = n.substring( dot + 1 ).toLowerCase( Locale.ROOT ) ;
        if( !WRITABLE.contains( ext ) ) return null ;
        return ext.equals( "jpg" ) ? "jpeg" : ext ;
    }

    /**
     * Writes a raster to an image file, its type taken from the extension
     * (PNG, JPEG, BMP or GIF). Writes a temporary file beside it and moves it
     * into place, so a failed write never leaves a half-written file and
     * never damages the file being replaced.
     */
    public static void write( BufferedImage img, File file ) throws IOException {
        String format = formatFor( file ) ;
        if( format == null ) throw new IOException( "Can't save as " + file.getName() + ": use .png, .jpg, .bmp or .gif" ) ;
        File target = file.getAbsoluteFile() ;
        File tmp = File.createTempFile( ".colorstudio-", ".tmp", target.getParentFile() ) ;
        try {
            if( !ImageIO.write( toRgb( img ), format, tmp ) ) throw new IOException( "No writer for " + format ) ;
            Files.move( tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE ) ;
        }
        finally {
            Files.deleteIfExists( tmp.toPath() ) ;
        }
    }

    private static BufferedImage toRgb( BufferedImage img ) {
        if( img.getType() == BufferedImage.TYPE_INT_RGB ) return img ;
        BufferedImage out = new BufferedImage( img.getWidth(), img.getHeight(), BufferedImage.TYPE_INT_RGB ) ;
        Graphics2D g = out.createGraphics() ;
        g.setColor( Color.WHITE ) ;
        g.fillRect( 0, 0, out.getWidth(), out.getHeight() ) ;
        g.drawImage( img, 0, 0, null ) ;
        g.dispose() ;
        return out ;
    }
}
