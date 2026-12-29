package com.sandy.colorstudio.ui.wheel;

import com.formdev.flatlaf.FlatClientProperties ;
import com.sandy.colorstudio.ui.theme.UiKeys ;

import javax.swing.BorderFactory ;
import javax.swing.Icon ;
import javax.swing.JLabel ;
import javax.swing.JPanel ;
import java.awt.BasicStroke ;
import java.awt.Color ;
import java.awt.Component ;
import java.awt.FlowLayout ;
import java.awt.Graphics ;
import java.awt.Graphics2D ;
import java.awt.RenderingHints ;
import java.awt.geom.Ellipse2D ;

/**
 * Key to the marks on the wheel. Entries are added as later milestones add
 * marks (custom mix, live mix, image cluster, gamut, target).
 */
public class WheelLegend extends JPanel {

    private static final Color SAMPLE = new Color( 0x8C, 0x8C, 0x94 ) ;

    public WheelLegend() {
        super( new FlowLayout( FlowLayout.CENTER, 8, 2 ) ) ;
        setBorder( BorderFactory.createEmptyBorder( 2, 8, 8, 8 ) ) ;
        add( entry( "Supply paint",       new Mark( (Color) null, 1f ) ) ) ;
        add( entry( "In palette",         new Mark( SAMPLE, 1f ) ) ) ;
        add( entry( "Selected",           new Mark( UiKeys.WHEEL_SELECTION_RING, 1f ) ) ) ;
        add( entry( "Filtered out",       new Mark( (Color) null, 0.25f ) ) ) ;
        add( entry( "Custom mix",         new Shape( false ) ) ) ;
        add( entry( "Live mix",           new Shape( true ) ) ) ;
        add( entry( "Gamut",              new GamutMark() ) ) ;
        add( entry( "Target",             new TargetMark() ) ) ;
    }

    private static JLabel entry( String text, Icon icon ) {
        JLabel l = new JLabel( text, icon, JLabel.LEADING ) ;
        l.setIconTextGap( 6 ) ;
        l.putClientProperty( FlatClientProperties.STYLE_CLASS, "small" ) ;
        return l ;
    }

    /** A short dotted line in the gamut colour. */
    /** The target's dashed magenta ring. */
    private static class TargetMark implements Icon {
        @Override
        public void paintIcon( Component c, Graphics g0, int x, int y ) {
            Graphics2D g = (Graphics2D) g0.create() ;
            g.setRenderingHint( RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON ) ;
            g.setColor( UiKeys.color( UiKeys.TARGET_COLOR ) ) ;
            g.setStroke( new BasicStroke( 1.6f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 10f, new float[]{ 3f, 2.5f }, 0f ) ) ;
            g.drawOval( x + 3, y + 1, 13, 13 ) ;
            g.dispose() ;
        }

        @Override public int getIconWidth()  { return 20 ; }
        @Override public int getIconHeight() { return 16 ; }
    }

    private static class GamutMark implements Icon {
        @Override
        public void paintIcon( Component c, Graphics g0, int x, int y ) {
            Graphics2D g = (Graphics2D) g0.create() ;
            g.setRenderingHint( RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON ) ;
            g.setColor( UiKeys.color( UiKeys.WHEEL_GAMUT_STROKE ) ) ;
            g.setStroke( new BasicStroke( 1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 10f, new float[]{ 0.1f, 4f }, 0f ) ) ;
            g.drawLine( x + 1, y + 8, x + 19, y + 8 ) ;
            g.dispose() ;
        }

        @Override public int getIconWidth()  { return 20 ; }
        @Override public int getIconHeight() { return 16 ; }
    }

    /** A mix square, or the live mix's diamond. */
    private static class Shape implements Icon {
        private final boolean diamond ;

        Shape( boolean diamond ) {
            this.diamond = diamond ;
        }

        @Override
        public void paintIcon( Component c, Graphics g0, int x, int y ) {
            Graphics2D g = (Graphics2D) g0.create() ;
            g.setRenderingHint( RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON ) ;
            double cx = x + 8, cy = y + 8 ;
            java.awt.Shape s ;
            if( diamond ) {
                java.awt.geom.Path2D.Double d = new java.awt.geom.Path2D.Double() ;
                d.moveTo( cx, cy - 6 ) ; d.lineTo( cx + 6, cy ) ; d.lineTo( cx, cy + 6 ) ; d.lineTo( cx - 6, cy ) ; d.closePath() ;
                s = d ;
            }
            else {
                s = new java.awt.geom.RoundRectangle2D.Double( cx - 5, cy - 5, 10, 10, 3, 3 ) ;
            }
            g.setColor( SAMPLE ) ;
            g.fill( s ) ;
            g.setStroke( new BasicStroke( 1.3f ) ) ;
            g.setColor( UiKeys.color( diamond ? UiKeys.MIX_LIVE : UiKeys.WHEEL_SELECTION_RING ) ) ;
            g.draw( s ) ;
            g.dispose() ;
        }

        @Override public int getIconWidth()  { return 16 ; }
        @Override public int getIconHeight() { return 16 ; }
    }

    /** A small paint dot, optionally ringed or faded, as drawn on the wheel. */
    private static class Mark implements Icon {
        private final java.util.function.Supplier<Color> ring ;   // asked at each paint, so it follows the theme
        private final float                              alpha ;

        /** @param ring colour of the ring, or null for none */
        Mark( Color ring, float alpha ) {
            this.ring  = () -> ring ;
            this.alpha = alpha ;
        }

        /** @param ringKey theme key of the ring's colour */
        Mark( String ringKey, float alpha ) {
            this.ring  = () -> UiKeys.color( ringKey ) ;
            this.alpha = alpha ;
        }

        @Override
        public void paintIcon( Component c, Graphics g0, int x, int y ) {
            Graphics2D g = (Graphics2D) g0.create() ;
            g.setRenderingHint( RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON ) ;
            double cx = x + 8, cy = y + 8, r = 5 ;
            g.setComposite( java.awt.AlphaComposite.getInstance( java.awt.AlphaComposite.SRC_OVER, alpha ) ) ;
            g.setColor( SAMPLE ) ;
            g.fill( new Ellipse2D.Double( cx - r, cy - r, 2 * r, 2 * r ) ) ;
            Color ringColour = ring.get() ;
            if( ringColour != null ) {
                g.setStroke( new BasicStroke( 1.5f ) ) ;
                g.setColor( ringColour ) ;
                g.draw( new Ellipse2D.Double( cx - r - 2.5, cy - r - 2.5, 2 * r + 5, 2 * r + 5 ) ) ;
            }
            g.dispose() ;
        }

        @Override public int getIconWidth()  { return 16 ; }
        @Override public int getIconHeight() { return 16 ; }
    }
}
