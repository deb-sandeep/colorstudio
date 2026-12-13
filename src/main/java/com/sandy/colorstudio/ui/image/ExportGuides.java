package com.sandy.colorstudio.ui.image;

import java.awt.Graphics2D ;
import java.awt.RenderingHints ;
import java.awt.image.BufferedImage ;

/**
 * Draws the guides shown over the image (the grid, the perspective guides)
 * into a copy of it, for Export image… with "Include guides". On screen they
 * are an overlay and never part of the image; Save and Save as never use this.
 *
 * The guides are drawn as they look with the image fitted to a view of
 * about {@value #REFERENCE_SIZE} px: in a larger image their lines, markers
 * and labels are scaled up to match, so they read the same in a 6000 px
 * export as on screen, and are never thinner than on screen.
 */
public final class ExportGuides {

    /** The view size the guides are drawn for: an image this size or smaller gets them at screen size. */
    static final int REFERENCE_SIZE = 1000 ;

    private ExportGuides() {}

    /** True if there is something to draw. */
    public static boolean any( GridOptions grid, PerspectiveGuides.View perspective ) {
        return describe( grid, perspective ) != null ;
    }

    /** What would be drawn, in words: "grid", "perspective guides" or both; null for nothing. */
    public static String describe( GridOptions grid, PerspectiveGuides.View perspective ) {
        boolean g = grid != null, p = perspective != null && perspective.result() != null ;
        if( g && p ) return "grid and perspective guides" ;
        if( g ) return "grid" ;
        return p ? "perspective guides" : null ;
    }

    /**
     * A copy of the image with the grid (null for none) and the perspective
     * guides (null for none) drawn over it. The image itself is untouched.
     */
    public static BufferedImage compose( BufferedImage image, GridOptions grid, PerspectiveGuides.View perspective ) {
        int w = image.getWidth(), h = image.getHeight() ;
        BufferedImage out = new BufferedImage( w, h, image.getColorModel().hasAlpha() ? BufferedImage.TYPE_INT_ARGB
                                                                                       : BufferedImage.TYPE_INT_RGB ) ;
        Graphics2D g = out.createGraphics() ;
        try {
            g.drawImage( image, 0, 0, null ) ;
            double s = scale( w, h ) ;
            if( grid != null ) grid.paint( g, w, h, (float) s ) ;
            if( perspective != null && perspective.result() != null
                && perspective.result().width() == w && perspective.result().height() == h ) {
                // Drawn as on a canvas 1/s the image's size, then scaled up s: so in image pixels, with strokes and text s times
                Graphics2D pg = (Graphics2D) g.create() ;
                try {
                    pg.setRenderingHint( RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON ) ;
                    pg.scale( s, s ) ;
                    PerspectiveGuides.paint( pg, perspective, 1 / s, (int) Math.round( w / s ), (int) Math.round( h / s ) ) ;
                }
                finally {
                    pg.dispose() ;
                }
            }
        }
        finally {
            g.dispose() ;
        }
        return out ;
    }

    /** How much larger than on screen the guides are drawn in a w × h image (1 for an image up to the reference size). */
    static double scale( int w, int h ) {
        return Math.max( 1, Math.max( w, h ) / (double) REFERENCE_SIZE ) ;
    }
}
