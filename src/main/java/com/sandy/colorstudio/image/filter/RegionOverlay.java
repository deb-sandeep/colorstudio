package com.sandy.colorstudio.image.filter ;

import java.awt.image.BufferedImage ;

/**
 * Draws a mask of image pixels (e.g. the chosen value-study groups) as an
 * overlay, in one of two {@link Style}s. {@link Style#OUTLINE}: a one-pixel
 * line round each area and sparse dots inside. {@link Style#MUTE}: the areas
 * are left as they are and everything else is covered in light greys, each
 * keeping the order of the values under it, so the chosen areas stand out. The mask
 * labels each pixel's area (0 for none), so two areas that touch keep the
 * line between them. Each
 * dot is the colour under it, moved towards white on dark colours and
 * towards black on light ones, so it shows gently on any area.
 *
 * <p>Drawn at screen resolution for the part in view, so the line is one
 * screen pixel wide at any zoom. A screen pixel is in an area if the image
 * pixel under it is; it is on the line if it is in an area and a neighbour
 * (left, right, above, below) is in no area or off the image, or is in an
 * area with a lower label (so between two areas the line is drawn once). Dots sit on a
 * grid in the zoomed image's coordinates, so they stay put when panning.
 */
public final class RegionOverlay {

    /** How the chosen areas are marked. */
    public enum Style {
        /** A line round each area and sparse dots inside. */
        OUTLINE,
        /** The rest of the image in light greys; the areas untouched. */
        MUTE
    }

    /** Muted pixels take OKLab lightness MUTE_FLOOR + (1 − MUTE_FLOOR) × L: light, but still ordered by value. */
    public static final double MUTE_FLOOR = 0.6 ;

    /** The line: a vivid magenta that shows on any colour. */
    public static final int LINE = 0xFFFF2BD6 ;
    /** How far a dot moves from the colour under it towards white or black (0–1). */
    public static final double DOT_CONTRAST = 0.35 ;
    /** Colours lighter than this (OKLab L) get darker dots, the rest lighter ones. */
    public static final double DOT_PIVOT = 0.6 ;
    /** Dot spacing, in screen pixels. */
    public static final int DOT_STEP = 6 ;

    private RegionOverlay() {}

    /**
     * @param mask  the image's pixels, row by row: which area each is in, 0 for none
     * @param shown what is drawn under the overlay (the image's size), for the dots' colour
     * @param w     the image's width
     * @param h     the image's height
     * @param zoom  screen pixels per image pixel
     * @param x0    the left of the part to draw, in zoomed-image (screen) coordinates
     * @param y0    its top
     * @param cw    its width, in screen pixels
     * @param ch    its height
     * @return a transparent ARGB image cw × ch, to draw at (x0, y0)
     */
    public static BufferedImage render( byte[] mask, BufferedImage shown, int w, int h, double zoom,
                                        int x0, int y0, int cw, int ch ) {
        return render( mask, shown, w, h, zoom, x0, y0, cw, ch, Style.OUTLINE ) ;
    }

    /** As {@link #render(byte[], BufferedImage, int, int, double, int, int, int, int)}, in the given style. */
    public static BufferedImage render( byte[] mask, BufferedImage shown, int w, int h, double zoom,
                                        int x0, int y0, int cw, int ch, Style style ) {
        if( style == Style.MUTE ) return renderMuted( mask, shown, w, h, zoom, x0, y0, cw, ch ) ;
        BufferedImage out = new BufferedImage( Math.max( 1, cw ), Math.max( 1, ch ), BufferedImage.TYPE_INT_ARGB ) ;
        if( cw <= 0 || ch <= 0 ) return out ;
        // Image column of each screen column, one either side; -1 when off the image
        int[] col = new int[ cw + 2 ] ;
        for( int i = 0; i < cw + 2; i++ ) col[i] = imageCoord( x0 + i - 1, zoom, w ) ;
        int[] rowAbove = new int[ cw ], rowHere = new int[ cw ] ;
        int[] px = new int[ cw ] ;
        for( int j = 0; j < ch; j++ ) {
            int sy = y0 + j ;
            int iy = imageCoord( sy, zoom, h ), iyUp = imageCoord( sy - 1, zoom, h ), iyDown = imageCoord( sy + 1, zoom, h ) ;
            boolean dotRow = Math.floorMod( sy, DOT_STEP ) == DOT_STEP / 2 ;
            for( int i = 0; i < cw; i++ ) {
                int ix = col[ i + 1 ] ;
                int a = at( mask, w, ix, iy ) ;
                if( a == 0 ) { px[i] = 0 ; continue ; }
                boolean edge = bounds( a, at( mask, w, col[i], iy ) ) || bounds( a, at( mask, w, col[ i + 2 ], iy ) )
                               || bounds( a, at( mask, w, ix, iyUp ) ) || bounds( a, at( mask, w, ix, iyDown ) ) ;
                if( edge ) px[i] = LINE ;
                else if( dotRow && Math.floorMod( x0 + i, DOT_STEP ) == DOT_STEP / 2 ) px[i] = dotOn( shown.getRGB( ix, iy ) ) ;
                else px[i] = 0 ;
            }
            out.setRGB( 0, j, cw, 1, px, 0, cw ) ;
        }
        return out ;
    }

    /** The MUTE style: pixels outside every area become light greys, the areas stay clear. */
    private static BufferedImage renderMuted( byte[] mask, BufferedImage shown, int w, int h, double zoom,
                                              int x0, int y0, int cw, int ch ) {
        BufferedImage out = new BufferedImage( Math.max( 1, cw ), Math.max( 1, ch ), BufferedImage.TYPE_INT_ARGB ) ;
        if( cw <= 0 || ch <= 0 ) return out ;
        int[] col = new int[ cw ] ;
        for( int i = 0; i < cw; i++ ) col[i] = imageCoord( x0 + i, zoom, w ) ;
        int[] px = new int[ cw ] ;
        int lastY = -2 ;
        for( int j = 0; j < ch; j++ ) {
            int iy = imageCoord( y0 + j, zoom, h ) ;
            if( iy != lastY ) {   // when zoomed in, screen rows repeat an image row
                int lastX = -2, lastPx = 0 ;
                for( int i = 0; i < cw; i++ ) {
                    int ix = col[i] ;
                    if( ix != lastX ) {
                        lastX  = ix ;
                        lastPx = ix < 0 || iy < 0 || mask[ iy * w + ix ] != 0 ? 0 : muted( shown.getRGB( ix, iy ) ) ;
                    }
                    px[i] = lastPx ;
                }
                lastY = iy ;
            }
            out.setRGB( 0, j, cw, 1, px, 0, cw ) ;
        }
        return out ;
    }

    /** A muted pixel's colour: an opaque light grey, lighter where rgb is lighter. */
    public static int muted( int rgb ) {
        return 0xFF000000 | ValueView.grey( MUTE_FLOOR + ( 1 - MUTE_FLOOR ) * ValueView.lightness( rgb ) ) ;
    }

    /** A dot's colour on a pixel of colour rgb: a little lighter or darker, opaque. */
    public static int dotOn( int rgb ) {
        int target = ValueView.lightness( rgb ) > DOT_PIVOT ? 0 : 255 ;
        int r = mix( ( rgb >> 16 ) & 0xFF, target ), g = mix( ( rgb >> 8 ) & 0xFF, target ), b = mix( rgb & 0xFF, target ) ;
        return 0xFF000000 | r << 16 | g << 8 | b ;
    }

    private static int mix( int c, int target ) {
        return (int) Math.round( c + ( target - c ) * DOT_CONTRAST ) ;
    }

    private static int imageCoord( int screen, double zoom, int size ) {
        if( screen < 0 ) return -1 ;
        int c = (int) Math.floor( screen / zoom ) ;
        return c >= size ? -1 : c ;
    }

    /**
     * Whether area a draws the line against neighbour n: against nothing
     * (0), or against a touching area with a lower label, so where two areas
     * meet only one of them draws it and the line stays one pixel.
     */
    private static boolean bounds( int a, int n ) {
        return n != a && ( n == 0 || n < a ) ;
    }

    /** The area at (x, y), 0 off the image or in none. */
    private static int at( byte[] mask, int w, int x, int y ) {
        return x >= 0 && y >= 0 ? mask[ y * w + x ] : 0 ;
    }
}
