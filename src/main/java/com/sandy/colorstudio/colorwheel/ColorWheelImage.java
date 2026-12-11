package com.sandy.colorstudio.colorwheel;

import java.awt.Graphics2D ;
import java.awt.RenderingHints ;
import java.awt.image.BufferedImage ;
import java.io.File ;
import java.io.IOException ;
import java.util.ArrayList ;
import java.util.Collections ;
import java.util.List ;

import javax.imageio.ImageIO ;

import com.sandy.colorstudio.colorwheel.layers.Layer ;

/**
 * The color wheel image as an ordered stack of layers. Index 0 is the
 * bottom-most layer. Layers are painted bottom-up when the image is rendered.
 */
public class ColorWheelImage {

    private final WheelGeometry geometry ;
    private final List<Layer>   layers = new ArrayList<>() ;

    public ColorWheelImage( WheelGeometry geometry ) {
        this.geometry = geometry ;
    }

    public WheelGeometry getGeometry() {
        return geometry ;
    }

    public ColorWheelImage addLayer( Layer layer ) {
        layers.add( layer ) ;
        return this ;
    }

    public List<Layer> getLayers() {
        return Collections.unmodifiableList( layers ) ;
    }

    public BufferedImage render() {
        int size = geometry.getImageSize() ;
        BufferedImage image = new BufferedImage( size, size, BufferedImage.TYPE_INT_ARGB ) ;
        Graphics2D g = image.createGraphics() ;
        try {
            g.setRenderingHint( RenderingHints.KEY_ANTIALIASING,
                                RenderingHints.VALUE_ANTIALIAS_ON ) ;
            g.setRenderingHint( RenderingHints.KEY_TEXT_ANTIALIASING,
                                RenderingHints.VALUE_TEXT_ANTIALIAS_ON ) ;
            g.setRenderingHint( RenderingHints.KEY_STROKE_CONTROL,
                                RenderingHints.VALUE_STROKE_PURE ) ;

            for( int i = 0; i < layers.size(); i++ ) {
                Layer layer = layers.get( i ) ;
                System.out.println( "Rendering layer " + i + " : " + layer.getName() ) ;

                // Each layer gets its own Graphics2D so stroke/color/font
                // changes in one layer can't leak into the next.
                Graphics2D lg = (Graphics2D) g.create() ;
                try {
                    layer.render( lg, geometry ) ;
                }
                finally {
                    lg.dispose() ;
                }
            }
        }
        finally {
            g.dispose() ;
        }
        return image ;
    }

    public void exportPng( File file ) throws IOException {
        File parent = file.getAbsoluteFile().getParentFile() ;
        if( parent != null && !parent.exists() ) {
            parent.mkdirs() ;
        }
        ImageIO.write( render(), "png", file ) ;
        System.out.println( "Color wheel written to " + file.getAbsolutePath() ) ;
    }
}
