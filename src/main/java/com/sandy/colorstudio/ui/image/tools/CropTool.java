package com.sandy.colorstudio.ui.image.tools;

import com.formdev.flatlaf.FlatClientProperties ;
import com.sandy.colorstudio.ui.image.ToolControlPanel ;
import com.sandy.colorstudio.ui.image.CropRatios.Ratio ;
import com.sandy.colorstudio.ui.common.Icons ;
import com.sandy.colorstudio.ui.common.Icons.Glyph ;
import com.sandy.colorstudio.ui.image.GridOptions ;
import com.sandy.colorstudio.ui.image.ImageCanvas ;

import javax.swing.AbstractButton ;
import javax.swing.BorderFactory ;
import javax.swing.ButtonGroup ;
import javax.swing.JButton ;
import javax.swing.JCheckBox ;
import javax.swing.JComponent ;
import javax.swing.JLabel ;
import javax.swing.JPanel ;
import javax.swing.JSeparator ;
import javax.swing.JToggleButton ;
import javax.swing.SwingConstants ;
import java.awt.AlphaComposite ;
import java.awt.BasicStroke ;
import java.awt.Color ;
import java.awt.Component ;
import java.awt.Cursor ;
import java.awt.Dimension ;
import java.awt.Graphics2D ;
import java.awt.Insets ;
import java.awt.Rectangle ;
import java.awt.RenderingHints ;
import java.awt.event.MouseEvent ;
import java.awt.geom.Area ;
import java.awt.geom.Rectangle2D ;
import java.util.List ;

/**
 * Crop: a rectangle over the whole image, with handles. Drag inside it to
 * move it, drag a handle to resize it, or drag outside it to draw a new one.
 * With a preset aspect ratio only the corner handles show, and they scale
 * the rectangle without changing its shape; Free also has edge handles.
 *
 * The tool's controls, in the tool control panel, pick Free or a preset ratio (and turns
 * a ratio on its side), shows the size, and applies the crop: logically (the session
 * remembers it; the file is unchanged) or, with "Apply to file", to the
 * image file itself. Double-clicking inside the rectangle, or Enter, also
 * applies it; Escape cancels.
 * The rectangle is kept in the full image's pixels.
 */
public class CropTool implements CanvasTool {

    /** What the image panel does when the crop is applied, and how to edit the presets. */
    public interface Host {
        /** Crops the image to this rectangle of the file's pixels (the whole image: uncrop). */
        void applyCrop( Rectangle crop, boolean toFile ) ;
        /** Opens Crop options…. */
        void editCropRatios() ;
        /** Leaves the crop tool without changing anything. */
        void cancelCrop() ;
    }

    private static final int HANDLE = 8 ;   // handle size, screen pixels
    private static final int REACH  = 7 ;   // how near the pointer must be to grab a handle or edge

    private enum Grip { NONE, MOVE, NEW, N, S, E, W, NE, NW, SE, SW }

    private final Host host ;
    private List<Ratio> ratios ;
    private GridOptions grid = GridOptions.DEFAULT ;   // drawn inside the crop, to compose with

    // The crop, in image pixels
    private int    imageW, imageH ;
    private double x, y, w, h ;
    private Ratio  ratio ;          // null: Free
    private boolean turned ;        // the ratio on its side (height to width)

    // The drag in progress
    private Grip   grip = Grip.NONE ;
    private double anchorX, anchorY ;   // the fixed corner / edge, or the grab offset when moving

    private JPanel    bar ;
    private JPanel    ratioGrid ;   // Free and the presets
    private JLabel    sizeLabel ;
    private JToggleButton turnButton ;
    private JCheckBox toFile ;
    private final List<AbstractButton> ratioButtons = new java.util.ArrayList<>() ;   // Free, then the presets: the bar's first buttons

    public CropTool( Host host, List<Ratio> ratios ) {
        this.host   = host ;
        this.ratios = ratios ;
    }

    @Override public String name()    { return "Crop" ; }
    @Override public String tooltip() { return "Crop: drag the rectangle or its handles over the whole image, then Crop "
                                               + "(or double-click inside). Free or a preset aspect ratio is chosen above the image" ; }
    @Override public Cursor cursor()  { return Cursor.getPredefinedCursor( Cursor.CROSSHAIR_CURSOR ) ; }

    // ---------------- Setting up ----------------

    /**
     * Starts cropping an image of this size, from this crop (null: the
     * whole image). If the crop has the shape of a preset ratio, that ratio
     * is chosen; otherwise Free.
     */
    public void begin( int imageWidth, int imageHeight, Rectangle current ) {
        imageW = imageWidth ;
        imageH = imageHeight ;
        Rectangle r = current != null ? current : new Rectangle( 0, 0, imageWidth, imageHeight ) ;
        x = r.x ;
        y = r.y ;
        w = r.width ;
        h = r.height ;
        ratio  = null ;
        turned = false ;
        if( current != null ) {
            for( Ratio p : ratios ) {
                if( near( p.value(), w / h ) )            { ratio = p ; break ; }
                if( near( 1 / p.value(), w / h ) )        { ratio = p ; turned = true ; break ; }
            }
        }
        if( toFile != null ) toFile.setSelected( false ) ;
        showChoice() ;
    }

    private static boolean near( double a, double b ) {
        return Math.abs( a - b ) <= 0.005 * Math.max( a, b ) ;
    }

    /** The grid to draw inside the crop rectangle: the app's grid preferences (Grid options…). */
    public void setGrid( GridOptions g ) {
        grid = g != null ? g : GridOptions.DEFAULT ;
        if( lastCanvas != null ) lastCanvas.repaint() ;
    }

    /** The preset ratios changed (Crop options…). */
    public void setRatios( List<Ratio> ratios ) {
        this.ratios = ratios ;
        if( ratio != null && !ratios.contains( ratio ) ) ratio = null ;
        if( ratioGrid != null ) fillRatioButtons() ;
        showChoice() ;
    }

    /** The crop chosen, rounded to whole pixels and kept inside the image. */
    public Rectangle crop() {
        int x0 = (int) Math.round( x ), y0 = (int) Math.round( y ) ;
        int x1 = (int) Math.round( x + w ), y1 = (int) Math.round( y + h ) ;
        x0 = clamp( x0, 0, imageW - 1 ) ;
        y0 = clamp( y0, 0, imageH - 1 ) ;
        x1 = clamp( x1, x0 + 1, imageW ) ;
        y1 = clamp( y1, y0 + 1, imageH ) ;
        return new Rectangle( x0, y0, x1 - x0, y1 - y0 ) ;
    }

    private double aspect() {
        if( ratio == null ) return 0 ;
        return turned ? 1 / ratio.value() : ratio.value() ;
    }

    // ---------------- The bar ----------------

    @Override
    public JComponent controls() {
        if( bar == null ) buildBar() ;
        return bar ;
    }

    /**
     * The Crop section of the tool control panel: Free and the preset
     * ratios, each with an icon of its shape; Turn, Crop options… and Whole
     * image, with the crop's size; Apply to file; then Crop and Cancel.
     */
    private JPanel buildBar() {
        ratioGrid = new JPanel( new java.awt.GridLayout( 0, 2, 2, 2 ) ) ;
        ratioGrid.setOpaque( false ) ;
        fillRatioButtons() ;

        turnButton = iconButton( new JToggleButton( "Turn" ), Glyph.ROTATE, "Turn the ratio on its side (e.g. 4:3 → 3:4)" ) ;
        turnButton.addActionListener( e -> {
            turned = turnButton.isSelected() ;
            ratioGrid.repaint() ;   // the shapes turn too
            reshape() ;
        } ) ;
        JButton edit = iconButton( new JButton( "Crop options…" ), Glyph.OPTIONS, "Add, remove or reorder the preset aspect ratios" ) ;
        edit.addActionListener( e -> host.editCropRatios() ) ;
        JButton whole = iconButton( new JButton( "Whole image" ), Glyph.FIT, "Select the whole image (then Crop to remove the crop)" ) ;
        whole.addActionListener( e -> selectWhole() ) ;
        sizeLabel = ToolControlPanel.small( "" ) ;
        sizeLabel.setToolTipText( "The size of the crop, in the image's pixels" ) ;

        toFile = new JCheckBox( "Apply to file" ) ;
        toFile.setName( "Apply to file" ) ;
        toFile.putClientProperty( FlatClientProperties.STYLE_CLASS, "small" ) ;
        toFile.setFocusable( false ) ;
        toFile.setToolTipText( "<html>On: crop the image file itself (it is overwritten; this can't be undone).<br>"
                               + "Off: the crop is only remembered in the session; the file is unchanged.</html>" ) ;
        JButton apply = new JButton( "Crop", Icons.of( Glyph.CROP ) ) ;
        apply.setName( "Crop" ) ;
        apply.putClientProperty( FlatClientProperties.STYLE_CLASS, "small" ) ;
        apply.setFocusable( false ) ;
        apply.setMargin( new Insets( 2, 6, 2, 8 ) ) ;
        apply.setToolTipText( "Crop the image to the rectangle (Enter, or double-clicking inside it, does the same)" ) ;
        apply.addActionListener( e -> apply() ) ;
        JButton cancel = new JButton( "Cancel" ) ;
        cancel.setName( "Cancel" ) ;
        cancel.putClientProperty( FlatClientProperties.STYLE_CLASS, "small" ) ;
        cancel.setFocusable( false ) ;
        cancel.setToolTipText( "Leave the crop as it was and go back to Pick (Esc)" ) ;
        cancel.addActionListener( e -> host.cancelCrop() ) ;
        JPanel buttons = new JPanel( new java.awt.GridLayout( 1, 2, 4, 0 ) ) ;
        buttons.setOpaque( false ) ;
        buttons.add( apply ) ;
        buttons.add( cancel ) ;

        bar = ToolControlPanel.rows(
                ToolControlPanel.small( "Aspect ratio" ),
                ToolControlPanel.gap( 4 ),
                ToolControlPanel.fill( ratioGrid ),
                ToolControlPanel.gap( 4 ),
                ToolControlPanel.spread( ToolControlPanel.line( turnButton, edit, whole ), sizeLabel ),
                ToolControlPanel.gap( 8 ),
                ToolControlPanel.fill( toFile ),
                ToolControlPanel.gap( 6 ),
                ToolControlPanel.fill( buttons ) ) ;
        showChoice() ;
        return bar ;
    }

    /** (Re)makes Free and the preset buttons, at the start of the bar. */
    private void fillRatioButtons() {
        ratioGrid.removeAll() ;
        ratioButtons.clear() ;
        ButtonGroup group = new ButtonGroup() ;
        JToggleButton free = toolbarStyle( new JToggleButton( "Free", Icons.of( Glyph.FREEFORM ) ) ) ;
        free.setName( "Free" ) ;
        free.setIconTextGap( 3 ) ;
        free.setToolTipText( "Any shape: drag the edges or corners" ) ;
        free.addActionListener( e -> choose( null ) ) ;
        group.add( free ) ;
        ratioButtons.add( free ) ;
        ratioGrid.add( free ) ;
        for( Ratio r : ratios ) {
            JToggleButton b = toolbarStyle( new JToggleButton( r.name(), new ShapeIcon( r ) ) ) ;
            b.setName( r.name() ) ;
            b.setIconTextGap( 3 ) ;
            b.putClientProperty( Ratio.class, r ) ;
            b.setToolTipText( r.name().equals( r.proportions() ) ? "Aspect ratio " + r.proportions()
                              : r.name() + ": aspect ratio " + r.proportions() ) ;
            b.addActionListener( e -> choose( r ) ) ;
            group.add( b ) ;
            ratioGrid.add( b ) ;
            ratioButtons.add( b ) ;
        }
        ratioGrid.revalidate() ;
        ratioGrid.repaint() ;
    }

    /** Shows the chosen ratio, turn and size in the bar. */
    private void showChoice() {
        if( sizeLabel == null ) return ;   // the bar isn't built yet (it calls this once it is)
        for( AbstractButton b : ratioButtons ) {
            Object r = b.getClientProperty( Ratio.class ) ;
            b.setSelected( r == null ? ratio == null : r.equals( ratio ) ) ;
        }
        turnButton.setEnabled( ratio != null && ratio.width() != ratio.height() ) ;
        turnButton.setSelected( turned && turnButton.isEnabled() ) ;
        Rectangle r = crop() ;
        sizeLabel.setText( imageW == 0 ? "" : r.width + " × " + r.height + " px" ) ;
        bar.repaint() ;
    }

    /**
     * A ratio's shape: a rectangle of its proportions (turned with the Turn
     * button) in the button's text colour.
     */
    private final class ShapeIcon implements javax.swing.Icon {
        private final Ratio r ;

        ShapeIcon( Ratio r ) {
            this.r = r ;
        }

        @Override public int getIconWidth()  { return 16 ; }
        @Override public int getIconHeight() { return 16 ; }

        @Override
        public void paintIcon( Component c, java.awt.Graphics g0, int ix, int iy ) {
            Graphics2D g = (Graphics2D) g0.create() ;
            try {
                g.setRenderingHint( RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON ) ;
                double a = turned ? 1 / r.value() : r.value() ;
                double bw = 14, bh = 12 ;
                double sw = a >= bw / bh ? bw : bh * a, sh = sw / a ;
                Color ink = javax.swing.UIManager.getColor( c == null || c.isEnabled() ? "Button.foreground" : "Button.disabledText" ) ;
                g.setColor( ink != null ? ink : Color.DARK_GRAY ) ;
                g.setStroke( new BasicStroke( 1.3f ) ) ;
                g.draw( new Rectangle2D.Double( ix + 8 - sw / 2, iy + 8 - sh / 2, sw, sh ) ) ;
            }
            finally {
                g.dispose() ;
            }
        }
    }

    private void choose( Ratio r ) {
        ratio = r ;
        if( r == null || r.width() == r.height() ) turned = false ;
        reshape() ;
    }

    /**
     * Gives the rectangle the chosen ratio: about the same area, on the same
     * centre, inside the image.
     */
    private void reshape() {
        double a = aspect() ;
        if( a > 0 ) {
            double cx = x + w / 2, cy = y + h / 2 ;
            double nw = Math.sqrt( w * h * a ), nh = nw / a ;
            if( nw > imageW ) { nw = imageW ; nh = nw / a ; }
            if( nh > imageH ) { nh = imageH ; nw = nh * a ; }
            w = nw ;
            h = nh ;
            x = clamp( cx - w / 2, 0, imageW - w ) ;
            y = clamp( cy - h / 2, 0, imageH - h ) ;
        }
        changed() ;
    }

    private void selectWhole() {
        ratio  = null ;
        turned = false ;
        x = 0 ;
        y = 0 ;
        w = imageW ;
        h = imageH ;
        changed() ;
    }

    /** Enter applies the crop. */
    @Override
    public boolean enter( ImageCanvas canvas ) {
        if( imageW == 0 ) return false ;
        apply() ;
        return true ;
    }

    /** Escape leaves the crop as it was. */
    @Override
    public boolean escape( ImageCanvas canvas ) {
        host.cancelCrop() ;
        return true ;
    }

    private void apply() {
        if( imageW == 0 ) return ;
        host.applyCrop( crop(), toFile != null && toFile.isSelected() ) ;
    }

    private ImageCanvas lastCanvas ;

    private void changed() {
        showChoice() ;
        if( lastCanvas != null ) lastCanvas.repaint() ;
    }

    // ---------------- Mouse ----------------

    @Override
    public void pressed( ImageCanvas canvas, MouseEvent e ) {
        lastCanvas = canvas ;
        if( imageW == 0 ) return ;
        double[] p = canvas.toImageCoords( e.getPoint() ) ;
        grip = gripAt( canvas, e.getX(), e.getY() ) ;
        if( grip == Grip.MOVE && e.getClickCount() == 2 ) {
            grip = Grip.NONE ;
            apply() ;
            return ;
        }
        switch( grip ) {
            case MOVE -> { anchorX = p[0] - x ; anchorY = p[1] - y ; }
            case NONE -> {
                grip    = Grip.NEW ;
                anchorX = clamp( p[0], 0, imageW ) ;
                anchorY = clamp( p[1], 0, imageH ) ;
            }
            default -> {   // the side or corner opposite the one grabbed stays put
                anchorX = grip.name().contains( "E" ) ? x : x + w ;
                anchorY = grip.name().contains( "S" ) ? y : y + h ;
            }
        }
    }

    @Override
    public void dragged( ImageCanvas canvas, MouseEvent e ) {
        lastCanvas = canvas ;
        if( grip == Grip.NONE ) return ;
        double[] p = canvas.toImageCoords( e.getPoint() ) ;
        double px = clamp( p[0], 0, imageW ), py = clamp( p[1], 0, imageH ) ;
        double min = Math.max( 1, 12 / canvas.getZoom() ) ;   // never smaller than a grabbable size on screen
        switch( grip ) {
            case MOVE -> {
                x = clamp( p[0] - anchorX, 0, imageW - w ) ;
                y = clamp( p[1] - anchorY, 0, imageH - h ) ;
            }
            case N, S -> {
                int sy = grip == Grip.S ? 1 : -1 ;
                double nh = clamp( ( py - anchorY ) * sy, min, sy > 0 ? imageH - anchorY : anchorY ) ;
                h = nh ;
                y = sy > 0 ? anchorY : anchorY - nh ;
            }
            case E, W -> {
                int sx = grip == Grip.E ? 1 : -1 ;
                double nw = clamp( ( px - anchorX ) * sx, min, sx > 0 ? imageW - anchorX : anchorX ) ;
                w = nw ;
                x = sx > 0 ? anchorX : anchorX - nw ;
            }
            default -> {   // a corner, or a new rectangle from where the drag began
                int sx, sy ;
                if( grip == Grip.NEW ) {
                    sx = px >= anchorX ? 1 : -1 ;
                    sy = py >= anchorY ? 1 : -1 ;
                }
                else {
                    sx = grip.name().contains( "E" ) ? 1 : -1 ;
                    sy = grip.name().contains( "S" ) ? 1 : -1 ;
                }
                dragCorner( px, py, sx, sy, min ) ;
            }
        }
        changed() ;
    }

    /**
     * Sizes the rectangle from the anchor towards the pointer, in the
     * direction (sx, sy). With a ratio, the width and height keep it,
     * following whichever the pointer has moved further.
     */
    private void dragCorner( double px, double py, int sx, int sy, double min ) {
        double dx = Math.max( 0, ( px - anchorX ) * sx ), dy = Math.max( 0, ( py - anchorY ) * sy ) ;
        double maxW = sx > 0 ? imageW - anchorX : anchorX ;
        double maxH = sy > 0 ? imageH - anchorY : anchorY ;
        double a = aspect() ;
        double nw, nh ;
        if( a > 0 ) {
            nw = Math.max( dx, dy * a ) ;
            nw = Math.min( nw, Math.min( maxW, maxH * a ) ) ;
            nw = Math.max( nw, Math.min( min * Math.max( 1, a ), Math.min( maxW, maxH * a ) ) ) ;
            nh = nw / a ;
        }
        else {
            nw = clamp( dx, Math.min( min, maxW ), maxW ) ;
            nh = clamp( dy, Math.min( min, maxH ), maxH ) ;
        }
        w = nw ;
        h = nh ;
        x = sx > 0 ? anchorX : anchorX - nw ;
        y = sy > 0 ? anchorY : anchorY - nh ;
    }

    @Override
    public void released( ImageCanvas canvas, MouseEvent e ) {
        grip = Grip.NONE ;
        changed() ;
    }

    @Override
    public void moved( ImageCanvas canvas, MouseEvent e ) {
        lastCanvas = canvas ;
        canvas.setCursor( Cursor.getPredefinedCursor( switch( gripAt( canvas, e.getX(), e.getY() ) ) {
            case MOVE -> Cursor.MOVE_CURSOR ;
            case N    -> Cursor.N_RESIZE_CURSOR ;
            case S    -> Cursor.S_RESIZE_CURSOR ;
            case E    -> Cursor.E_RESIZE_CURSOR ;
            case W    -> Cursor.W_RESIZE_CURSOR ;
            case NE   -> Cursor.NE_RESIZE_CURSOR ;
            case NW   -> Cursor.NW_RESIZE_CURSOR ;
            case SE   -> Cursor.SE_RESIZE_CURSOR ;
            case SW   -> Cursor.SW_RESIZE_CURSOR ;
            default   -> Cursor.CROSSHAIR_CURSOR ;
        } ) ) ;
    }

    /** What is under a canvas point: a handle (corners first), an edge (Free only), the inside, or nothing. */
    private Grip gripAt( ImageCanvas canvas, int sx, int sy ) {
        if( imageW == 0 ) return Grip.NONE ;
        double z = canvas.getZoom() ;
        double l = x * z, t = y * z, r = ( x + w ) * z, b = ( y + h ) * z ;
        boolean nearL = Math.abs( sx - l ) <= REACH, nearR = Math.abs( sx - r ) <= REACH ;
        boolean nearT = Math.abs( sy - t ) <= REACH, nearB = Math.abs( sy - b ) <= REACH ;
        if( nearT && nearL ) return Grip.NW ;
        if( nearT && nearR ) return Grip.NE ;
        if( nearB && nearL ) return Grip.SW ;
        if( nearB && nearR ) return Grip.SE ;
        boolean withinX = sx > l - REACH && sx < r + REACH, withinY = sy > t - REACH && sy < b + REACH ;
        if( ratio == null ) {
            if( nearT && withinX ) return Grip.N ;
            if( nearB && withinX ) return Grip.S ;
            if( nearL && withinY ) return Grip.W ;
            if( nearR && withinY ) return Grip.E ;
        }
        if( sx > l && sx < r && sy > t && sy < b ) return Grip.MOVE ;
        return Grip.NONE ;
    }

    // ---------------- Painting ----------------

    /**
     * Dims the image outside the crop, outlines it with the app's grid inside
     * (its columns, rows and colour, for composing), and draws the handles: corners, plus edge middles for Free.
     */
    @Override
    public void paint( ImageCanvas canvas, Graphics2D g0 ) {
        lastCanvas = canvas ;
        if( imageW == 0 ) return ;
        Graphics2D g = (Graphics2D) g0.create() ;
        try {
            double z = canvas.getZoom() ;
            Rectangle2D image = new Rectangle2D.Double( 0, 0, imageW * z, imageH * z ) ;
            Rectangle2D c = new Rectangle2D.Double( Math.round( x * z ), Math.round( y * z ),
                                                    Math.round( ( x + w ) * z ) - Math.round( x * z ),
                                                    Math.round( ( y + h ) * z ) - Math.round( y * z ) ) ;
            Area outside = new Area( image ) ;
            outside.subtract( new Area( c ) ) ;
            g.setComposite( AlphaComposite.getInstance( AlphaComposite.SRC_OVER, 0.55f ) ) ;
            g.setColor( Color.BLACK ) ;
            g.fill( outside ) ;
            g.setComposite( AlphaComposite.SrcOver ) ;

            g.setRenderingHint( RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF ) ;
            g.setStroke( new BasicStroke( 1f ) ) ;
            g.setColor( grid.color() ) ;
            for( int i = 1; i < grid.columns(); i++ ) {
                int gx = (int) Math.round( c.getX() + c.getWidth() * i / grid.columns() ) ;
                g.drawLine( gx, (int) c.getY(), gx, (int) c.getMaxY() - 1 ) ;
            }
            for( int i = 1; i < grid.rows(); i++ ) {
                int gy = (int) Math.round( c.getY() + c.getHeight() * i / grid.rows() ) ;
                g.drawLine( (int) c.getX(), gy, (int) c.getMaxX() - 1, gy ) ;
            }
            int cx = (int) c.getX(), cy = (int) c.getY(), cw = (int) c.getWidth(), ch = (int) c.getHeight() ;
            g.setColor( new Color( 0, 0, 0, 160 ) ) ;
            g.drawRect( cx - 1, cy - 1, cw + 1, ch + 1 ) ;
            g.setColor( Color.WHITE ) ;
            g.drawRect( cx, cy, cw - 1, ch - 1 ) ;

            double[][] spots = ratio == null
                    ? new double[][]{ { 0, 0 }, { 0.5, 0 }, { 1, 0 }, { 1, 0.5 }, { 1, 1 }, { 0.5, 1 }, { 0, 1 }, { 0, 0.5 } }
                    : new double[][]{ { 0, 0 }, { 1, 0 }, { 1, 1 }, { 0, 1 } } ;
            for( double[] s : spots ) {
                int hx = (int) Math.round( c.getX() + c.getWidth() * s[0] ) - HANDLE / 2 ;
                int hy = (int) Math.round( c.getY() + c.getHeight() * s[1] ) - HANDLE / 2 ;
                g.setColor( Color.WHITE ) ;
                g.fillRect( hx, hy, HANDLE, HANDLE ) ;
                g.setColor( Color.DARK_GRAY ) ;
                g.drawRect( hx, hy, HANDLE - 1, HANDLE - 1 ) ;
            }
        }
        finally {
            g.dispose() ;
        }
    }

    // ---------------- Helpers ----------------

    private static double clamp( double v, double lo, double hi ) {
        return Math.max( lo, Math.min( hi, v ) ) ;
    }

    private static int clamp( int v, int lo, int hi ) {
        return Math.max( lo, Math.min( hi, v ) ) ;
    }

    private static <B extends AbstractButton> B toolbarStyle( B b ) {
        b.putClientProperty( FlatClientProperties.BUTTON_TYPE, FlatClientProperties.BUTTON_TYPE_TOOLBAR_BUTTON ) ;
        b.putClientProperty( FlatClientProperties.STYLE_CLASS, "small" ) ;
        b.setFocusable( false ) ;
        b.setMargin( new Insets( 2, 4, 2, 4 ) ) ;
        return b ;
    }

    /** An icon-only toolbar button; its text becomes the tooltip's first line, above the description. */
    private static <B extends AbstractButton> B iconButton( B b, Glyph g, String tip ) {
        b.setName( b.getText() ) ;
        b.setToolTipText( tip ) ;
        return Icons.iconOnly( b, g ) ;
    }

    private static JSeparator divider() {
        JSeparator s = new JSeparator( SwingConstants.VERTICAL ) ;
        s.setPreferredSize( new Dimension( 6, 20 ) ) ;
        return s ;
    }

    private static JLabel small( String text ) {
        JLabel l = new JLabel( text ) ;
        l.putClientProperty( FlatClientProperties.STYLE_CLASS, "small" ) ;
        return l ;
    }
}
