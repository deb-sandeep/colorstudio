package com.sandy.colorstudio.ui.common;

import com.formdev.flatlaf.FlatClientProperties ;

import javax.swing.AbstractButton ;
import javax.swing.Action ;
import javax.swing.Icon ;
import javax.swing.UIManager ;
import java.awt.BasicStroke ;
import java.awt.Color ;
import java.awt.Component ;
import java.awt.Graphics ;
import java.awt.Graphics2D ;
import java.awt.RenderingHints ;
import java.awt.geom.Arc2D ;
import java.awt.geom.Ellipse2D ;
import java.awt.geom.Line2D ;
import java.awt.geom.Path2D ;
import java.awt.geom.Rectangle2D ;
import java.awt.geom.RoundRectangle2D ;
import java.beans.PropertyChangeListener ;

/**
 * The app's icons, drawn as lines in a 16 × 16 grid so they are sharp at
 * any scale and take their colour from the theme (greyed when the button is
 * disabled). {@link #iconOnly} turns a text button into an icon button whose
 * label moves to its tooltip.
 */
public final class Icons {

    public enum Glyph {
        NEW_FILE, OPEN_FOLDER, SAVE, OPEN_SESSION, SAVE_SESSION,
        UNDO, REDO, SEARCH, SUN, MOON,
        ZOOM_IN, ZOOM_OUT, FIT, OPEN_IMAGE, CLOSE,
        EYEDROPPER, PAN, VALUE, TARGET, LOCATE,
        TRASH, LIST, RESTORE, STOP, ADD_TO_PALETTE,
        ADD_TO_MIX, CHECK, SAVE_AS_NEW, RESET, MAXIMIZE,
        UNMAXIMIZE, SAVE_AS, REMOVE_FROM_PALETTE, VALUE_STUDY, EXPORT, EXTRACT_PALETTE,
        GRID, CROP, FREEFORM, ROTATE, OPTIONS, SKETCH, FADE,
        BLUR, PIXELATE, LASSO, BLUR_REGION, PIXELATE_REGION, CLEAR_SELECTION, UNDO_ALL,
        PERSPECTIVE, PHYSICAL_PALETTE, SPLIT_RIGHT, SPLIT_BELOW, EDIT, HIDE
    }

    private Icons() {}

    /** The glyph at 16 px. */
    public static Icon of( Glyph g ) {
        return new GlyphIcon( g, 16 ) ;
    }

    public static Icon of( Glyph g, int size ) {
        return new GlyphIcon( g, size ) ;
    }

    /** The action property that keeps the glyph {@link #withIcon} gave it. */
    private static final String GLYPH_KEY = "Icons.glyph" ;

    /** Gives an action an icon, so menus show it next to the text and buttons can show it alone. */
    public static Action withIcon( Action a, Glyph g ) {
        a.putValue( Action.SMALL_ICON, of( g ) ) ;
        a.putValue( GLYPH_KEY, g ) ;
        return a ;
    }

    /** The glyph {@link #withIcon} gave the action; null if it has none. */
    public static Glyph glyphOf( Action a ) {
        return (Glyph) a.getValue( GLYPH_KEY ) ;
    }

    /**
     * Makes b show only the glyph. Its label (button text, or the action's
     * name) becomes the tooltip's first line, above any description; later
     * changes to either keep the tooltip in step, so a label like
     * "Update “Storm”" still reads in full.
     */
    public static <B extends AbstractButton> B iconOnly( B b, Glyph g ) {
        b.setIcon( of( g ) ) ;
        b.putClientProperty( FlatClientProperties.BUTTON_TYPE, FlatClientProperties.BUTTON_TYPE_TOOLBAR_BUTTON ) ;
        b.setFocusable( false ) ;
        TooltipKeeper keeper = new TooltipKeeper( b ) ;
        if( b.getAction() != null ) {
            b.setHideActionText( true ) ;
            b.getAction().addPropertyChangeListener( keeper ) ;
        }
        b.addPropertyChangeListener( "text", keeper ) ;
        b.addPropertyChangeListener( "ToolTipText", keeper ) ;
        keeper.capture() ;
        return b ;
    }

    /** Keeps "label + description" in the tooltip while the button's text stays empty. */
    private static final class TooltipKeeper implements PropertyChangeListener {
        private final AbstractButton b ;
        private String  label = "" ;
        private String  description ;
        private boolean busy ;

        TooltipKeeper( AbstractButton b ) {
            this.b = b ;
        }

        void capture() {
            Action a = b.getAction() ;
            label       = a != null ? text( a.getValue( Action.NAME ) ) : text( b.getText() ) ;
            description = a != null ? (String) a.getValue( Action.SHORT_DESCRIPTION ) : b.getToolTipText() ;
            apply() ;
        }

        @Override
        public void propertyChange( java.beans.PropertyChangeEvent e ) {
            if( busy ) return ;
            String p = e.getPropertyName() ;
            if( "text".equals( p ) ) {
                String t = text( e.getNewValue() ) ;
                if( t.isEmpty() ) return ;
                label = t ;
            }
            else if( "ToolTipText".equals( p ) ) {
                description = (String) e.getNewValue() ;
            }
            else if( Action.NAME.equals( p ) ) {
                label = text( e.getNewValue() ) ;
            }
            else if( Action.SHORT_DESCRIPTION.equals( p ) ) {
                description = (String) e.getNewValue() ;
            }
            else return ;
            apply() ;
        }

        private void apply() {
            busy = true ;
            try {
                if( b.getText() != null && !b.getText().isEmpty() ) b.setText( "" ) ;
                String d = description == null ? "" : description.replaceAll( "(?i)</?html>", "" ) ;
                String tip ;
                if( label.isEmpty() )                         tip = d.isEmpty() ? null : description ;
                else if( d.isEmpty() || d.equals( label ) )   tip = label ;
                else tip = "<html><b>" + escape( label ) + "</b><br>" + d + "</html>" ;
                b.setToolTipText( tip ) ;
            }
            finally {
                busy = false ;
            }
        }

        private static String text( Object o ) {
            return o == null ? "" : o.toString().replaceAll( "(?i)</?html>", "" ).trim() ;
        }

        private static String escape( String s ) {
            return s.replace( "&", "&amp;" ).replace( "<", "&lt;" ) ;
        }
    }

    // ---------------- Drawing ----------------

    private static final class GlyphIcon implements Icon {
        private final Glyph glyph ;
        private final int   size ;

        GlyphIcon( Glyph glyph, int size ) {
            this.glyph = glyph ;
            this.size  = size ;
        }

        @Override public int getIconWidth()  { return size ; }
        @Override public int getIconHeight() { return size ; }

        @Override
        public void paintIcon( Component c, Graphics g0, int x, int y ) {
            Graphics2D g = (Graphics2D) g0.create() ;
            try {
                g.setRenderingHint( RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON ) ;
                g.setRenderingHint( RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE ) ;
                g.translate( x, y ) ;
                g.scale( size / 16.0, size / 16.0 ) ;
                boolean enabled = c == null || c.isEnabled() ;
                Color ink = UIManager.getColor( enabled ? "Button.foreground" : "Button.disabledText" ) ;
                if( ink == null ) ink = enabled ? Color.DARK_GRAY : Color.GRAY ;
                Color paper = UIManager.getColor( "Button.background" ) ;
                if( paper == null ) paper = Color.WHITE ;
                g.setColor( ink ) ;
                g.setStroke( new BasicStroke( 1.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND ) ) ;
                draw( g, glyph, ink, paper ) ;
            }
            finally {
                g.dispose() ;
            }
        }
    }

    private static void draw( Graphics2D g, Glyph glyph, Color ink, Color paper ) {
        switch( glyph ) {
            case NEW_FILE:
                page( g ) ;
                plus( g, 8, 9.5, 2.5 ) ;
                break ;
            case OPEN_FOLDER:
                folder( g ) ;
                break ;
            case SAVE:
                floppy( g ) ;
                break ;
            case OPEN_SESSION:
                folder( g ) ;
                clockBadge( g, ink, paper ) ;
                break ;
            case SAVE_SESSION:
                floppy( g ) ;
                clockBadge( g, ink, paper ) ;
                break ;
            case UNDO:
                undo( g, false ) ;
                break ;
            case REDO:
                undo( g, true ) ;
                break ;
            case UNDO_ALL:        // the undo arrow with a bar at its tip: back to the start
                undo( g, false ) ;
                g.draw( new Line2D.Double( 1.2, 2.6, 1.2, 10.4 ) ) ;
                break ;
            case SEARCH:
                magnifier( g ) ;
                break ;
            case SUN:
                g.draw( new Ellipse2D.Double( 5, 5, 6, 6 ) ) ;
                for( int i = 0; i < 8; i++ ) {
                    double a = Math.PI / 4 * i ;
                    g.draw( new Line2D.Double( 8 + 4.8 * Math.cos( a ), 8 + 4.8 * Math.sin( a ),
                                               8 + 6.6 * Math.cos( a ), 8 + 6.6 * Math.sin( a ) ) ) ;
                }
                break ;
            case MOON: {
                Path2D p = new Path2D.Double() ;
                p.append( new Arc2D.Double( 2, 2, 12, 12, 70, 260, Arc2D.OPEN ), false ) ;
                p.append( new Arc2D.Double( 5.5, 0.5, 10, 10, 250, -150, Arc2D.OPEN ), true ) ;
                g.draw( p ) ;
                break ;
            }
            case ZOOM_IN:
                magnifier( g ) ;
                g.draw( new Line2D.Double( 4.5, 6.5, 8.5, 6.5 ) ) ;
                g.draw( new Line2D.Double( 6.5, 4.5, 6.5, 8.5 ) ) ;
                break ;
            case ZOOM_OUT:
                magnifier( g ) ;
                g.draw( new Line2D.Double( 4.5, 6.5, 8.5, 6.5 ) ) ;
                break ;
            case FIT:
                polyline( g, 2, 6, 2, 2, 6, 2 ) ;
                polyline( g, 10, 2, 14, 2, 14, 6 ) ;
                polyline( g, 14, 10, 14, 14, 10, 14 ) ;
                polyline( g, 6, 14, 2, 14, 2, 10 ) ;
                g.draw( new Rectangle2D.Double( 5.5, 5.5, 5, 5 ) ) ;
                break ;
            case OPEN_IMAGE:
                g.draw( new RoundRectangle2D.Double( 1.5, 2.5, 13, 11, 2, 2 ) ) ;
                polyline( g, 2, 12, 6, 7.5, 9, 10.5, 11, 8.5, 14, 11.5 ) ;
                g.fill( new Ellipse2D.Double( 9.6, 4.4, 2.4, 2.4 ) ) ;
                break ;
            case CLOSE:
                g.draw( new Line2D.Double( 4, 4, 12, 12 ) ) ;
                g.draw( new Line2D.Double( 12, 4, 4, 12 ) ) ;
                break ;
            case EYEDROPPER: {
                g.draw( new Line2D.Double( 2.5, 13.5, 3.5, 12.5 ) ) ;
                Path2D p = new Path2D.Double() ;
                p.moveTo( 3.5, 12.5 ) ;
                p.lineTo( 3.5, 10.5 ) ;
                p.lineTo( 9, 5 ) ;
                p.lineTo( 11, 7 ) ;
                p.lineTo( 5.5, 12.5 ) ;
                p.closePath() ;
                g.draw( p ) ;
                g.draw( new Line2D.Double( 7.5, 3.5, 12.5, 8.5 ) ) ;
                g.fill( new RoundRectangle2D.Double( 9.6, 1.4, 5, 3.6, 3, 3 ) ) ;
                g.draw( new Line2D.Double( 10.5, 5.5, 13.2, 2.8 ) ) ;
                break ;
            }
            case PAN:
                g.draw( new Line2D.Double( 8, 1.5, 8, 14.5 ) ) ;
                g.draw( new Line2D.Double( 1.5, 8, 14.5, 8 ) ) ;
                polyline( g, 6, 3.5, 8, 1.5, 10, 3.5 ) ;
                polyline( g, 6, 12.5, 8, 14.5, 10, 12.5 ) ;
                polyline( g, 3.5, 6, 1.5, 8, 3.5, 10 ) ;
                polyline( g, 12.5, 6, 14.5, 8, 12.5, 10 ) ;
                break ;
            case VALUE:
                g.draw( new Ellipse2D.Double( 2, 2, 12, 12 ) ) ;
                g.fill( new Arc2D.Double( 2, 2, 12, 12, 90, 180, Arc2D.PIE ) ) ;
                break ;
            case TARGET:
                g.draw( new Ellipse2D.Double( 2, 2, 12, 12 ) ) ;
                g.draw( new Ellipse2D.Double( 5, 5, 6, 6 ) ) ;
                g.fill( new Ellipse2D.Double( 6.9, 6.9, 2.2, 2.2 ) ) ;
                break ;
            case LOCATE:
                g.draw( new Ellipse2D.Double( 3.5, 3.5, 9, 9 ) ) ;
                g.draw( new Line2D.Double( 8, 0.8, 8, 4 ) ) ;
                g.draw( new Line2D.Double( 8, 12, 8, 15.2 ) ) ;
                g.draw( new Line2D.Double( 0.8, 8, 4, 8 ) ) ;
                g.draw( new Line2D.Double( 12, 8, 15.2, 8 ) ) ;
                g.fill( new Ellipse2D.Double( 6.7, 6.7, 2.6, 2.6 ) ) ;
                break ;
            case TRASH:
                g.draw( new Line2D.Double( 2.5, 4, 13.5, 4 ) ) ;
                polyline( g, 6, 4, 6, 2, 10, 2, 10, 4 ) ;
                polyline( g, 3.8, 4, 4.6, 14, 11.4, 14, 12.2, 4 ) ;
                g.draw( new Line2D.Double( 6.7, 6.5, 6.9, 11.5 ) ) ;
                g.draw( new Line2D.Double( 9.3, 6.5, 9.1, 11.5 ) ) ;
                break ;
            case LIST:
                for( int i = 0; i < 3; i++ ) {
                    double yy = 4 + i * 4 ;
                    g.fill( new Ellipse2D.Double( 1.6, yy - 0.9, 1.8, 1.8 ) ) ;
                    g.draw( new Line2D.Double( 5, yy, 10, yy ) ) ;
                }
                polyline( g, 11.5, 10, 13.25, 12, 15, 10 ) ;
                break ;
            case RESTORE: {
                g.draw( new Arc2D.Double( 2.5, 2.5, 11, 11, 150, -300, Arc2D.OPEN ) ) ;
                polyline( g, 2.2, 2.5, 2.4, 6.3, 6, 5.6 ) ;
                polyline( g, 8, 5, 8, 8, 10.2, 9.6 ) ;
                break ;
            }
            case STOP:
                g.fill( new RoundRectangle2D.Double( 4, 4, 8, 8, 2, 2 ) ) ;
                break ;
            case ADD_TO_PALETTE:
                g.draw( new RoundRectangle2D.Double( 1.5, 1.5, 13, 13, 4, 4 ) ) ;
                plus( g, 8, 8, 3.5 ) ;
                break ;
            case ADD_TO_MIX: {
                Path2D p = new Path2D.Double() ;
                p.moveTo( 6.5, 1.5 ) ;
                p.curveTo( 6.5, 1.5, 1.5, 7.5, 1.5, 10 ) ;
                p.curveTo( 1.5, 12.8, 3.8, 14.5, 6.5, 14.5 ) ;
                p.curveTo( 9.2, 14.5, 11.5, 12.8, 11.5, 10 ) ;
                p.curveTo( 11.5, 7.5, 6.5, 1.5, 6.5, 1.5 ) ;
                g.draw( p ) ;
                plus( g, 12.5, 4, 2.3 ) ;
                break ;
            }
            case CHECK:
                polyline( g, 2.5, 8.5, 6.5, 12.5, 13.5, 3.5 ) ;
                break ;
            case SAVE_AS_NEW:
                g.draw( new RoundRectangle2D.Double( 4.5, 4.5, 10, 10, 2, 2 ) ) ;
                polyline( g, 2, 11.5, 1.5, 11.5, 1.5, 1.5, 11.5, 1.5, 11.5, 2 ) ;
                plus( g, 9.5, 9.5, 2.5 ) ;
                break ;
            case RESET: {
                g.draw( new Arc2D.Double( 2.5, 2.5, 11, 11, 120, 280, Arc2D.OPEN ) ) ;
                polyline( g, 2.3, 2.6, 3.8, 5.6, 7, 4.4 ) ;
                break ;
            }
            case SAVE_AS:     // a floppy with a pencil: save under a new name
                floppy( g ) ;
                pencilBadge( g, ink, paper ) ;
                break ;
            case REMOVE_FROM_PALETTE:
                g.draw( new RoundRectangle2D.Double( 1.5, 1.5, 13, 13, 4, 4 ) ) ;
                g.draw( new Line2D.Double( 4.5, 8, 11.5, 8 ) ) ;
                break ;
            case VALUE_STUDY: {   // a square in three value bands: dark, mid, light
                g.draw( new RoundRectangle2D.Double( 1.5, 1.5, 13, 13, 2, 2 ) ) ;
                g.fill( new Rectangle2D.Double( 1.5, 10.2, 13, 4.3 ) ) ;
                g.setColor( new Color( ink.getRed(), ink.getGreen(), ink.getBlue(), Math.max( 1, ink.getAlpha() * 2 / 5 ) ) ) ;
                g.fill( new Rectangle2D.Double( 1.5, 5.9, 13, 4.3 ) ) ;
                g.setColor( ink ) ;
                break ;
            }
            case CROP:            // two crossing L-shaped crop marks
                polyline( g, 4.5, 1, 4.5, 11.5, 15, 11.5 ) ;
                polyline( g, 1, 4.5, 11.5, 4.5, 11.5, 15 ) ;
                break ;
            case SKETCH: {        // a pencil that has drawn a wavy line
                Path2D wave = new Path2D.Double() ;
                wave.moveTo( 1.2, 13.8 ) ;
                wave.curveTo( 3, 10.5, 4.5, 15.5, 6.2, 12.6 ) ;
                g.draw( wave ) ;
                Path2D pencil = new Path2D.Double() ;
                pencil.moveTo( 6.6, 11.6 ) ;
                pencil.lineTo( 7.2, 8.8 ) ;
                pencil.lineTo( 13.2, 2.8 ) ;
                pencil.lineTo( 15.2, 4.8 ) ;
                pencil.lineTo( 9.2, 10.8 ) ;
                pencil.closePath() ;
                g.draw( pencil ) ;
                g.draw( new Line2D.Double( 11.6, 4.4, 13.6, 6.4 ) ) ;
                break ;
            }
            case FADE: {          // a square fading from solid to empty
                g.draw( new RoundRectangle2D.Double( 1.5, 1.5, 13, 13, 2, 2 ) ) ;
                for( int i = 0; i < 4; i++ ) {
                    g.setColor( new Color( ink.getRed(), ink.getGreen(), ink.getBlue(), Math.max( 1, ink.getAlpha() * ( 4 - i ) / 4 ) ) ) ;
                    g.fill( new Rectangle2D.Double( 1.5 + i * 3.25, 1.5, 3.25, 13 ) ) ;
                }
                g.setColor( ink ) ;
                break ;
            }
            case FREEFORM:        // a dashed frame with a diagonal double arrow: any shape
                g.setStroke( new BasicStroke( 1.2f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, new float[]{ 2f, 1.6f }, 0f ) ) ;
                g.draw( new Rectangle2D.Double( 1.5, 2.5, 13, 11 ) ) ;
                g.setStroke( new BasicStroke( 1.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND ) ) ;
                g.draw( new Line2D.Double( 4.5, 10.5, 11.5, 5.5 ) ) ;
                polyline( g, 8.6, 5.2, 11.5, 5.5, 11, 8.3 ) ;
                polyline( g, 4.9, 7.7, 4.5, 10.5, 7.4, 10.8 ) ;
                break ;
            case ROTATE:          // a page on its side with a quarter-turn arrow
                g.draw( new RoundRectangle2D.Double( 1.5, 7.5, 9, 6, 1.5, 1.5 ) ) ;
                g.draw( new Arc2D.Double( 5.5, 1.5, 8, 8, 90, -90, Arc2D.OPEN ) ) ;
                polyline( g, 11.7, 4, 13.5, 5.9, 15, 4 ) ;
                break ;
            case OPTIONS:         // three sliders
                for( int i = 0; i < 3; i++ ) {
                    double yy = 3.5 + i * 4.5, knob = new double[]{ 10, 5, 8.5 }[i] ;
                    g.draw( new Line2D.Double( 1.5, yy, 14.5, yy ) ) ;
                    g.setColor( paper ) ;
                    g.fill( new Ellipse2D.Double( knob - 1.8, yy - 1.8, 3.6, 3.6 ) ) ;
                    g.setColor( ink ) ;
                    g.draw( new Ellipse2D.Double( knob - 1.8, yy - 1.8, 3.6, 3.6 ) ) ;
                }
                break ;
            case BLUR: {          // a drop with soft rings round it
                Path2D drop = new Path2D.Double() ;
                drop.moveTo( 8, 2 ) ;
                drop.curveTo( 8, 2, 3.5, 7.5, 3.5, 10 ) ;
                drop.curveTo( 3.5, 12.6, 5.6, 14.5, 8, 14.5 ) ;
                drop.curveTo( 10.4, 14.5, 12.5, 12.6, 12.5, 10 ) ;
                drop.curveTo( 12.5, 7.5, 8, 2, 8, 2 ) ;
                g.draw( drop ) ;
                g.setStroke( new BasicStroke( 1f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 10f, new float[]{ 1f, 1.6f }, 0f ) ) ;
                g.draw( new Arc2D.Double( 5.6, 8, 4.8, 4.6, 180, 90, Arc2D.OPEN ) ) ;
                break ;
            }
            case PIXELATE:        // a 3 × 3 block of squares, some filled
                for( int i = 0; i < 3; i++ ) {
                    for( int j = 0; j < 3; j++ ) {
                        Rectangle2D cell = new Rectangle2D.Double( 2 + i * 4.2, 2 + j * 4.2, 3.6, 3.6 ) ;
                        if( ( i + j ) % 2 == 0 ) g.fill( cell ) ;
                        else g.draw( new Rectangle2D.Double( 2.4 + i * 4.2, 2.4 + j * 4.2, 2.8, 2.8 ) ) ;
                    }
                }
                break ;
            case LASSO: {         // a loop of rope with its tail
                g.draw( new Ellipse2D.Double( 2, 2, 12, 8 ) ) ;
                Path2D tail = new Path2D.Double() ;
                tail.moveTo( 5, 9.4 ) ;
                tail.curveTo( 4, 11.5, 6.5, 12, 5.5, 14.5 ) ;
                g.draw( tail ) ;
                break ;
            }
            case BLUR_REGION:     // a dashed frame with a soft dot inside
            case PIXELATE_REGION: // a dashed frame with squares inside
            case CLEAR_SELECTION: // a dashed frame with a cross
                g.setStroke( new BasicStroke( 1.2f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, new float[]{ 2f, 1.6f }, 0f ) ) ;
                g.draw( new Rectangle2D.Double( 1.5, 1.5, 13, 13 ) ) ;
                g.setStroke( new BasicStroke( 1.3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND ) ) ;
                if( glyph == Glyph.BLUR_REGION ) {
                    g.fill( new Ellipse2D.Double( 5.5, 5.5, 5, 5 ) ) ;
                    g.draw( new Ellipse2D.Double( 4, 4, 8, 8 ) ) ;
                }
                else if( glyph == Glyph.PIXELATE_REGION ) {
                    g.fill( new Rectangle2D.Double( 4.5, 4.5, 3.4, 3.4 ) ) ;
                    g.fill( new Rectangle2D.Double( 8.1, 8.1, 3.4, 3.4 ) ) ;
                    g.draw( new Rectangle2D.Double( 8.4, 4.8, 2.8, 2.8 ) ) ;
                    g.draw( new Rectangle2D.Double( 4.8, 8.4, 2.8, 2.8 ) ) ;
                }
                else {
                    g.draw( new Line2D.Double( 5, 5, 11, 11 ) ) ;
                    g.draw( new Line2D.Double( 11, 5, 5, 11 ) ) ;
                }
                break ;
            case PERSPECTIVE:     // a horizon with lines running to a point on it
                g.draw( new Line2D.Double( 1, 6.5, 15, 6.5 ) ) ;
                g.fill( new Ellipse2D.Double( 6.6, 5.1, 2.8, 2.8 ) ) ;
                g.draw( new Line2D.Double( 8, 6.5, 1.5, 14.5 ) ) ;
                g.draw( new Line2D.Double( 8, 6.5, 5.5, 14.5 ) ) ;
                g.draw( new Line2D.Double( 8, 6.5, 10.5, 14.5 ) ) ;
                g.draw( new Line2D.Double( 8, 6.5, 14.5, 14.5 ) ) ;
                break ;
            case PHYSICAL_PALETTE:   // a slab with wells over a mixing area
                g.draw( new RoundRectangle2D.Double( 1.5, 2.5, 13, 11, 3, 3 ) ) ;
                for( int i = 0; i < 3; i++ ) g.fill( new Ellipse2D.Double( 3.4 + i * 3.4, 4.6, 2.4, 2.4 ) ) ;
                g.draw( new RoundRectangle2D.Double( 4, 9, 8, 2.2, 1.5, 1.5 ) ) ;
                break ;
            case SPLIT_RIGHT:
                g.draw( new RoundRectangle2D.Double( 1.5, 2.5, 13, 11, 2, 2 ) ) ;
                g.fill( new Rectangle2D.Double( 8, 2.5, 6.5, 11 ) ) ;
                break ;
            case SPLIT_BELOW:
                g.draw( new RoundRectangle2D.Double( 1.5, 2.5, 13, 11, 2, 2 ) ) ;
                g.fill( new Rectangle2D.Double( 1.5, 8, 13, 5.5 ) ) ;
                break ;
            case HIDE:            // an eye struck through
                g.draw( new java.awt.geom.QuadCurve2D.Double( 1.5, 8, 8, 1.5, 14.5, 8 ) ) ;
                g.draw( new java.awt.geom.QuadCurve2D.Double( 1.5, 8, 8, 14.5, 14.5, 8 ) ) ;
                g.fill( new Ellipse2D.Double( 6.2, 6.2, 3.6, 3.6 ) ) ;
                g.draw( new Line2D.Double( 3, 13.5, 13, 2.5 ) ) ;
                break ;
            case EDIT:            // a pencil
                polyline( g, 2.5, 13.5, 3.2, 10.3, 10.8, 2.7, 13.3, 5.2, 5.7, 12.8, 2.5, 13.5 ) ;
                g.draw( new Line2D.Double( 9, 4.5, 11.5, 7 ) ) ;
                break ;
            case GRID:            // a frame split into thirds
                g.draw( new RoundRectangle2D.Double( 1.5, 1.5, 13, 13, 2, 2 ) ) ;
                g.draw( new Line2D.Double( 5.8, 1.5, 5.8, 14.5 ) ) ;
                g.draw( new Line2D.Double( 10.2, 1.5, 10.2, 14.5 ) ) ;
                g.draw( new Line2D.Double( 1.5, 5.8, 14.5, 5.8 ) ) ;
                g.draw( new Line2D.Double( 1.5, 10.2, 14.5, 10.2 ) ) ;
                break ;
            case EXTRACT_PALETTE:  // a picture above a row of three paint dots
                g.draw( new RoundRectangle2D.Double( 1.5, 1.5, 13, 8.5, 2, 2 ) ) ;
                polyline( g, 2.2, 9.2, 5.5, 5.5, 8, 8, 10, 6, 13.8, 9.2 ) ;
                for( int i = 0; i < 3; i++ ) g.fill( new Ellipse2D.Double( 2.2 + i * 4.6, 11.8, 3, 3 ) ) ;
                break ;
            case EXPORT:          // a tray with an arrow leaving it
                polyline( g, 2, 9, 2, 14, 14, 14, 14, 9 ) ;
                g.draw( new Line2D.Double( 8, 11, 8, 1.8 ) ) ;
                polyline( g, 4.8, 5, 8, 1.8, 11.2, 5 ) ;
                break ;
            case MAXIMIZE:    // arrows out to two corners
                g.draw( new Line2D.Double( 9.5, 6.5, 13.5, 2.5 ) ) ;
                polyline( g, 9.5, 2.5, 13.5, 2.5, 13.5, 6.5 ) ;
                g.draw( new Line2D.Double( 6.5, 9.5, 2.5, 13.5 ) ) ;
                polyline( g, 2.5, 9.5, 2.5, 13.5, 6.5, 13.5 ) ;
                break ;
            case UNMAXIMIZE:  // arrows in from two corners
                g.draw( new Line2D.Double( 13.5, 2.5, 9.5, 6.5 ) ) ;
                polyline( g, 9.5, 2.5, 9.5, 6.5, 13.5, 6.5 ) ;
                g.draw( new Line2D.Double( 2.5, 13.5, 6.5, 9.5 ) ) ;
                polyline( g, 2.5, 9.5, 6.5, 9.5, 6.5, 13.5 ) ;
                break ;
            default:
                throw new IllegalArgumentException( glyph.name() ) ;
        }
    }

    private static void page( Graphics2D g ) {
        polyline( g, 9.5, 1.5, 3, 1.5, 3, 14.5, 13, 14.5, 13, 5 ) ;
        polyline( g, 9.5, 1.5, 13, 5, 9.5, 5, 9.5, 1.5 ) ;
    }

    private static void folder( Graphics2D g ) {
        Path2D p = new Path2D.Double() ;
        p.moveTo( 1.5, 13.5 ) ;
        p.lineTo( 1.5, 3 ) ;
        p.lineTo( 6, 3 ) ;
        p.lineTo( 7.5, 4.5 ) ;
        p.lineTo( 13, 4.5 ) ;
        p.lineTo( 13, 6.5 ) ;
        g.draw( p ) ;
        Path2D q = new Path2D.Double() ;
        q.moveTo( 1.5, 13.5 ) ;
        q.lineTo( 4, 6.5 ) ;
        q.lineTo( 15, 6.5 ) ;
        q.lineTo( 12.5, 13.5 ) ;
        q.closePath() ;
        g.draw( q ) ;
    }

    private static void floppy( Graphics2D g ) {
        polyline( g, 1.5, 1.5, 11.5, 1.5, 14.5, 4.5, 14.5, 14.5, 1.5, 14.5, 1.5, 1.5 ) ;
        g.draw( new Rectangle2D.Double( 4.5, 1.5, 6, 4 ) ) ;
        g.draw( new Rectangle2D.Double( 4, 9, 8, 5.5 ) ) ;
    }

    /** A small clock at the bottom right: "session". */
    private static void clockBadge( Graphics2D g, Color ink, Color paper ) {
        Ellipse2D face = new Ellipse2D.Double( 8.6, 8.6, 7.2, 7.2 ) ;
        g.setColor( paper ) ;
        g.fill( face ) ;
        g.setColor( ink ) ;
        g.setStroke( new BasicStroke( 1.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND ) ) ;
        g.draw( face ) ;
        polyline( g, 12.2, 10.3, 12.2, 12.2, 13.6, 13.1 ) ;
    }

    /** A small pencil at the bottom right, on a patch of paper: "under a new name". */
    private static void pencilBadge( Graphics2D g, Color ink, Color paper ) {
        Path2D pencil = new Path2D.Double() ;
        pencil.moveTo( 8.6, 15.4 ) ;     // tip
        pencil.lineTo( 9.2, 12.8 ) ;
        pencil.lineTo( 14.0, 8.0 ) ;
        pencil.lineTo( 16.0, 10.0 ) ;
        pencil.lineTo( 11.2, 14.8 ) ;
        pencil.closePath() ;
        g.setColor( paper ) ;
        g.fill( new Rectangle2D.Double( 7.6, 7.2, 8.4, 8.8 ) ) ;
        g.setColor( ink ) ;
        g.setStroke( new BasicStroke( 1.1f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND ) ) ;
        g.draw( pencil ) ;
    }

    private static void magnifier( Graphics2D g ) {
        g.draw( new Ellipse2D.Double( 1.5, 1.5, 10, 10 ) ) ;
        g.setStroke( new BasicStroke( 2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND ) ) ;
        g.draw( new Line2D.Double( 10.2, 10.2, 14.3, 14.3 ) ) ;
        g.setStroke( new BasicStroke( 1.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND ) ) ;
    }

    private static void undo( Graphics2D g, boolean mirror ) {
        if( mirror ) {
            g.translate( 16, 0 ) ;
            g.scale( -1, 1 ) ;
        }
        Path2D p = new Path2D.Double() ;
        p.moveTo( 3, 6.5 ) ;
        p.lineTo( 10, 6.5 ) ;
        p.curveTo( 12.8, 6.5, 14.5, 8.4, 14.5, 10.5 ) ;
        p.curveTo( 14.5, 12.6, 12.8, 14, 10, 14 ) ;
        p.lineTo( 7, 14 ) ;
        g.draw( p ) ;
        polyline( g, 6, 3.2, 2.8, 6.5, 6, 9.8 ) ;
    }

    private static void plus( Graphics2D g, double cx, double cy, double r ) {
        g.draw( new Line2D.Double( cx - r, cy, cx + r, cy ) ) ;
        g.draw( new Line2D.Double( cx, cy - r, cx, cy + r ) ) ;
    }

    private static void polyline( Graphics2D g, double... xy ) {
        Path2D p = new Path2D.Double() ;
        p.moveTo( xy[0], xy[1] ) ;
        for( int i = 2; i < xy.length; i += 2 ) p.lineTo( xy[i], xy[i + 1] ) ;
        g.draw( p ) ;
    }
}
