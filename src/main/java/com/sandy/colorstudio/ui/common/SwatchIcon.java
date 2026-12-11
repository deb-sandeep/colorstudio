package com.sandy.colorstudio.ui.common;

import javax.swing.Icon ;
import javax.swing.UIManager ;
import java.awt.BasicStroke ;
import java.awt.Color ;
import java.awt.Component ;
import java.awt.Graphics ;
import java.awt.Graphics2D ;
import java.awt.RenderingHints ;
import java.awt.Shape ;
import java.awt.geom.Ellipse2D ;
import java.awt.geom.RoundRectangle2D ;
import java.util.function.Supplier ;

/**
 * A colour swatch: a circle for a supply paint, a rounded square for a mix.
 * The fill is read when painting, so a theme colour (e.g. a family dot)
 * follows theme changes. A thin outline keeps pale swatches visible.
 */
public class SwatchIcon implements Icon {

    public enum Shape { CIRCLE, ROUNDED_SQUARE }

    private final int             size ;
    private final Supplier<Color> fill ;
    private final Shape           shape ;

    public SwatchIcon( int size, Supplier<Color> fill, Shape shape ) {
        this.size  = size ;
        this.fill  = fill ;
        this.shape = shape ;
    }

    public static SwatchIcon circle( int size, Color fill ) {
        return new SwatchIcon( size, () -> fill, Shape.CIRCLE ) ;
    }

    /** Mixes are drawn as rounded squares everywhere, paints as circles. */
    public static SwatchIcon of( int size, Color fill, boolean mix ) {
        return new SwatchIcon( size, () -> fill, mix ? Shape.ROUNDED_SQUARE : Shape.CIRCLE ) ;
    }

    @Override
    public void paintIcon( Component c, Graphics g0, int x, int y ) {
        Graphics2D g = (Graphics2D) g0.create() ;
        try {
            g.setRenderingHint( RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON ) ;
            double d = size - 1 ;
            java.awt.Shape s = ( shape == Shape.CIRCLE )
                    ? new Ellipse2D.Double( x + 0.5, y + 0.5, d, d )
                    : new RoundRectangle2D.Double( x + 0.5, y + 0.5, d, d, size * 0.3, size * 0.3 ) ;
            g.setColor( fill.get() ) ;
            g.fill( s ) ;
            Color edge = UIManager.getColor( "Component.borderColor" ) ;
            if( edge != null ) {
                g.setColor( edge ) ;
                g.setStroke( new BasicStroke( 1f ) ) ;
                g.draw( s ) ;
            }
        }
        finally {
            g.dispose() ;
        }
    }

    @Override public int getIconWidth()  { return size ; }
    @Override public int getIconHeight() { return size ; }
}
