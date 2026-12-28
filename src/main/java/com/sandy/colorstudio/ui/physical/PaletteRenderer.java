package com.sandy.colorstudio.ui.physical;

import com.sandy.colorstudio.core.physical.PaletteDesign ;
import com.sandy.colorstudio.core.physical.PaletteDesign.Element ;
import com.sandy.colorstudio.core.physical.PaletteDesign.Kind ;
import com.sandy.colorstudio.core.physical.PaletteDesign.Material ;

import java.awt.BasicStroke ;
import java.awt.Color ;
import java.awt.GradientPaint ;
import java.awt.Graphics2D ;
import java.awt.RadialGradientPaint ;
import java.awt.RenderingHints ;
import java.awt.Shape ;
import java.awt.geom.AffineTransform ;
import java.awt.geom.Area ;
import java.awt.geom.Ellipse2D ;
import java.awt.geom.Point2D ;
import java.awt.geom.Rectangle2D ;

/**
 * Draws a physical palette in its material: the slab, the hollows of its
 * wells and mixing areas, and wet paint in them. The graphics must already
 * be scaled to millimetres. The colours are the object's own, so they don't
 * change with the theme.
 */
final class PaletteRenderer {

    /** @param light top of the slab @param dark bottom @param edge rim lines @param hollow floor of a well @param shade its shaded side */
    private record Look( Color light, Color dark, Color edge, Color hollow, Color shade ) {}

    private PaletteRenderer() {}

    private static Look look( Material m ) {
        switch( m ) {
            case METAL: return new Look( new Color( 0xF7F8FA ), new Color( 0xDDE0E5 ), new Color( 0x8D939C ), new Color( 0xFFFFFF ), new Color( 0xB4B9C2 ) ) ;
            case WOOD:  return new Look( new Color( 0xD9AE77 ), new Color( 0xB98A52 ), new Color( 0x7D5830 ), new Color( 0xC99C65 ), new Color( 0x8A6236 ) ) ;
            default:    return new Look( new Color( 0xFFFEFA ), new Color( 0xEDE9DF ), new Color( 0xBDB6A6 ), new Color( 0xF8F5EC ), new Color( 0xC6BFAE ) ) ;
        }
    }

    static void hints( Graphics2D g ) {
        g.setRenderingHint( RenderingHints.KEY_ANTIALIASING,      RenderingHints.VALUE_ANTIALIAS_ON ) ;
        g.setRenderingHint( RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON ) ;
        g.setRenderingHint( RenderingHints.KEY_STROKE_CONTROL,    RenderingHints.VALUE_STROKE_PURE ) ;
        g.setRenderingHint( RenderingHints.KEY_INTERPOLATION,     RenderingHints.VALUE_INTERPOLATION_BILINEAR ) ;
    }

    /** The empty palette. */
    static void paint( Graphics2D g, PaletteDesign d ) {
        Look  k    = look( d.material() ) ;
        Area  slab = d.outline() ;
        Rectangle2D b = slab.getBounds2D() ;

        // A soft shadow on the table
        for( int i = 3; i >= 1; i-- ) {
            g.setColor( new Color( 0, 0, 0, 16 ) ) ;
            g.fill( slab.createTransformedArea( AffineTransform.getTranslateInstance( 0, i * 1.1 ) ) ) ;
        }
        if( !b.isEmpty() ) {
            g.setPaint( new GradientPaint( 0f, (float) b.getMinY(), k.light(), 0f, (float) b.getMaxY(), k.dark() ) ) ;
            g.fill( slab ) ;
        }
        if( d.material() == Material.WOOD ) grain( g, slab, b, k.edge() ) ;
        // Where body parts meet (a tin's lid and tray) their own edges show faintly
        g.setStroke( new BasicStroke( 0.35f ) ) ;
        Graphics2D c = (Graphics2D) g.create() ;
        c.clip( slab ) ;
        c.setColor( alpha( k.edge(), 110 ) ) ;
        for( Element e : d.ofKind( Kind.BODY ) ) c.draw( e.shape() ) ;
        c.dispose() ;
        g.setColor( k.edge() ) ;
        g.setStroke( new BasicStroke( 0.6f ) ) ;
        g.draw( slab ) ;

        for( Element e : d.ofKind( Kind.MIXING ) ) hollow( g, e.shape(), k, 0.7 ) ;
        for( Element e : d.ofKind( Kind.WELL ) )   hollow( g, e.shape(), k, 1.0 ) ;
    }

    /** A recess lit from above: its upper rim shades the floor, its lower rim catches the light. */
    private static void hollow( Graphics2D g, Shape s, Look k, double depth ) {
        Rectangle2D b = s.getBounds2D() ;
        g.setColor( k.hollow() ) ;
        g.fill( s ) ;
        double fade = Math.min( b.getHeight() * 0.4, 9 * depth ) ;
        g.setPaint( new GradientPaint( 0f, (float) b.getMinY(), alpha( k.shade(), (int)( 220 * depth ) ),
                                       0f, (float)( b.getMinY() + fade ), alpha( k.shade(), 0 ) ) ) ;
        g.fill( s ) ;
        g.setStroke( new BasicStroke( 0.4f ) ) ;
        g.setPaint( new GradientPaint( 0f, (float) b.getMinY(), k.edge(), 0f, (float) b.getMaxY(), alpha( Color.WHITE, 230 ) ) ) ;
        g.draw( s ) ;
        g.setColor( alpha( k.edge(), 90 ) ) ;
        g.setStroke( new BasicStroke( 0.25f ) ) ;
        g.draw( s ) ;
    }

    private static void grain( Graphics2D g0, Shape slab, Rectangle2D b, Color line ) {
        Graphics2D g = (Graphics2D) g0.create() ;
        g.clip( slab ) ;
        g.setStroke( new BasicStroke( 0.4f ) ) ;
        g.setColor( alpha( line, 45 ) ) ;
        for( double y = b.getMinY() + 2; y < b.getMaxY(); y += 4.5 ) {
            double bend = 3 * Math.sin( y * 0.37 ) ;
            g.draw( new java.awt.geom.CubicCurve2D.Double( b.getMinX(), y, b.getCenterX() - b.getWidth() / 6, y + bend,
                                                           b.getCenterX() + b.getWidth() / 6, y - bend, b.getMaxX(), y + bend / 2 ) ) ;
        }
        g.dispose() ;
    }

    /** Paint filling a well, a little short of its rim. */
    static void paintWell( Graphics2D g, Element well, Color colour ) {
        double in = Math.min( 2.2, Math.min( well.w(), well.h() ) * 0.09 ) ;
        wet( g, well.sized( well.w() - 2 * in, well.h() - 2 * in ).withCorner( Math.max( 0, well.corner() - in / 2 ) ).shape(), colour ) ;
    }

    /** A puddle. It never leaves its mixing area. */
    static void paintPuddle( Graphics2D g0, Shape area, Shape puddle, Color colour ) {
        Graphics2D g = (Graphics2D) g0.create() ;
        g.clip( area ) ;
        wet( g, puddle, colour ) ;
        g.dispose() ;
    }

    static Shape puddleShape( double x, double y, double r ) {
        Area a = new Area( new Ellipse2D.Double( x - r, y - r * 0.82, 2 * r, 1.64 * r ) ) ;
        a.add( new Area( new Ellipse2D.Double( x - r * 0.35, y - r, r * 1.2, r * 1.3 ) ) ) ;
        a.add( new Area( new Ellipse2D.Double( x - r * 0.85, y - r * 0.2, r * 1.15, r * 1.15 ) ) ) ;
        return a ;
    }

    private static void wet( Graphics2D g, Shape s, Color colour ) {
        Rectangle2D b = s.getBounds2D() ;
        g.setColor( colour ) ;
        g.fill( s ) ;
        g.setPaint( new RadialGradientPaint( new Point2D.Double( b.getX() + b.getWidth() * 0.32, b.getY() + b.getHeight() * 0.26 ),
                                             (float) Math.max( 0.5, Math.min( b.getWidth(), b.getHeight() ) * 0.42 ), new float[]{ 0f, 1f },
                                             new Color[]{ new Color( 255, 255, 255, 80 ), new Color( 255, 255, 255, 0 ) } ) ) ;
        g.fill( s ) ;
        g.setColor( new Color( 0, 0, 0, 55 ) ) ;
        g.setStroke( new BasicStroke( 0.3f ) ) ;
        g.draw( s ) ;
    }

    /** Black or white, whichever reads better on a colour. */
    static Color inkOn( Color c ) {
        return 0.299 * c.getRed() + 0.587 * c.getGreen() + 0.114 * c.getBlue() > 140 ? new Color( 0x1F1F24 ) : Color.WHITE ;
    }

    private static Color alpha( Color c, int a ) {
        return new Color( c.getRed(), c.getGreen(), c.getBlue(), Math.min( 255, a ) ) ;
    }
}
