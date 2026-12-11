package com.sandy.colorstudio.ui.image;

import com.formdev.flatlaf.FlatClientProperties ;
import com.sandy.colorstudio.ui.common.Icons ;
import com.sandy.colorstudio.ui.common.Icons.Glyph ;

import javax.swing.BorderFactory ;
import javax.swing.Box ;
import javax.swing.BoxLayout ;
import javax.swing.Icon ;
import javax.swing.JComponent ;
import javax.swing.JLabel ;
import javax.swing.JPanel ;
import javax.swing.JScrollPane ;
import javax.swing.Scrollable ;
import javax.swing.ScrollPaneConstants ;
import javax.swing.SwingConstants ;
import javax.swing.UIManager ;
import java.awt.BasicStroke ;
import java.awt.BorderLayout ;
import java.awt.Component ;
import java.awt.Cursor ;
import java.awt.Dimension ;
import java.awt.FlowLayout ;
import java.awt.Font ;
import java.awt.Graphics ;
import java.awt.Graphics2D ;
import java.awt.Rectangle ;
import java.awt.RenderingHints ;
import java.awt.event.MouseAdapter ;
import java.awt.event.MouseEvent ;
import java.awt.geom.Path2D ;
import java.util.ArrayList ;
import java.util.HashMap ;
import java.util.List ;
import java.util.Map ;
import java.util.prefs.Preferences ;

/**
 * The tool control panel: a column between the tool rail and the image
 * holding the settings of whatever needs them just now, each in its own
 * collapsible section under a shaded title bar: the active tool's (Crop, Blur / pixelate), then the views' that
 * are on (Value study, Line sketch, Grid). Clicking a section's header folds it
 * away; which sections are folded is an app preference. A section's close
 * button hides it until it next goes away by itself (another tool is
 * picked, or the view is turned off) and comes back. The column scrolls
 * if the sections are taller than the view, and is hidden while there are
 * none.
 *
 * The static helpers lay out a section's body: rows down the column, each
 * as wide as the column.
 */
public class ToolControlPanel {

    /** The column's width, scroll bar included. */
    public static final int COLUMN_WIDTH = 232 ;

    /** One section: its key (for the folded preference), header and body. */
    public record Section( String key, String title, Glyph glyph, JComponent body ) {}

    private static final String PREF_FOLDED = "toolPanelFolded." ;

    private final Preferences             prefs ;
    private final JPanel                  column ;
    private final JScrollPane             scroll ;
    private final Map<String, SectionView> views = new HashMap<>() ;
    private       List<SectionView>       shown  = List.of() ;
    private       List<Section>           wanted = List.of() ;               // what was asked for, closed ones included
    private final java.util.Set<String>   closed = new java.util.HashSet<>() ;

    public ToolControlPanel( Preferences prefs ) {
        this.prefs = prefs ;
        column = new ColumnPanel() ;
        column.setLayout( new BoxLayout( column, BoxLayout.Y_AXIS ) ) ;
        scroll = new JScrollPane( column, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
                                          ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER ) ;
        scroll.setBorder( BorderFactory.createMatteBorder( 0, 1, 0, 1, UIManager.getColor( "Component.borderColor" ) ) ) ;
        scroll.getVerticalScrollBar().setUnitIncrement( 16 ) ;
        scroll.setPreferredSize( new Dimension( COLUMN_WIDTH, 100 ) ) ;
        scroll.setVisible( false ) ;
    }

    public JComponent component() {
        return scroll ;
    }

    /** Shows these sections, in this order (none: the panel hides). */
    public void show( List<Section> sections ) {
        wanted = List.copyOf( sections ) ;
        // A closed section stays closed only while it is still wanted: once it goes, it may come back
        closed.retainAll( sections.stream().map( Section::key ).toList() ) ;
        List<SectionView> next = new ArrayList<>() ;
        for( Section s : sections ) {
            if( closed.contains( s.key() ) ) continue ;
            SectionView v = views.computeIfAbsent( s.key(), k -> new SectionView( s ) ) ;
            v.setBody( s.body() ) ;
            next.add( v ) ;
        }
        if( next.equals( shown ) ) return ;   // e.g. a slider being dragged: leave everything in place
        shown = next ;
        column.removeAll() ;
        for( SectionView v : next ) column.add( v ) ;
        column.add( Box.createVerticalGlue() ) ;
        scroll.setVisible( !next.isEmpty() ) ;
        column.revalidate() ;
        column.repaint() ;
        if( scroll.getParent() != null ) {
            scroll.getParent().revalidate() ;
            scroll.getParent().repaint() ;
        }
    }

    /** The keys of the sections shown, in order. */
    public List<String> shownKeys() {
        return shown.stream().map( v -> v.key ).toList() ;
    }

    /** Hides a section (its close button) until it is next asked for afresh. */
    public void close( String key ) {
        closed.add( key ) ;
        show( wanted ) ;
    }

    /**
     * Shows a section again if it was closed, and opens it if folded (e.g.
     * from a menu item); it appears once it is asked for, if it isn't yet.
     */
    public void reopen( String key ) {
        closed.remove( key ) ;
        if( isFolded( key ) ) setFolded( key, false ) ;
        show( wanted ) ;
    }

    public boolean isFolded( String key ) {
        return prefs.getBoolean( PREF_FOLDED + key, false ) ;
    }

    /** Folds (or opens) a section; remembered. */
    public void setFolded( String key, boolean folded ) {
        prefs.putBoolean( PREF_FOLDED + key, folded ) ;
        SectionView v = views.get( key ) ;
        if( v != null ) v.showFolded() ;
    }

    // ---------------- A section ----------------

    private final class SectionView extends JPanel {

        private final String key ;
        private final JLabel chevron ;
        private final JPanel holder = new JPanel( new BorderLayout() ) ;
        private JComponent   body ;

        SectionView( Section s ) {
            super( new BorderLayout() ) ;
            this.key = s.key() ;
            setBorder( BorderFactory.createMatteBorder( 0, 0, 1, 0, UIManager.getColor( "Component.borderColor" ) ) ) ;
            setAlignmentX( Component.LEFT_ALIGNMENT ) ;

            // The title bar: shaded, with a line under it, so it reads as the section's title
            JPanel header = new JPanel( new BorderLayout() ) ;
            header.setBorder( BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder( 0, 0, 1, 0, UIManager.getColor( "Component.borderColor" ) ),
                    BorderFactory.createEmptyBorder( 5, 8, 5, 8 ) ) ) ;
            header.setBackground( titleBackground() ) ;
            header.setCursor( Cursor.getPredefinedCursor( Cursor.HAND_CURSOR ) ) ;
            header.setToolTipText( "Click to fold or open " + s.title() ) ;
            JLabel title = new JLabel( s.title(), s.glyph() == null ? null : Icons.of( s.glyph() ), SwingConstants.LEFT ) ;
            title.setName( "section:" + s.key() ) ;
            title.setIconTextGap( 6 ) ;
            title.setFont( title.getFont().deriveFont( Font.BOLD ) ) ;
            header.add( title, BorderLayout.CENTER ) ;
            chevron = new JLabel() ;
            javax.swing.JButton close = Icons.iconOnly( new javax.swing.JButton( "Close" ), Glyph.CLOSE ) ;
            close.setName( "close:" + s.key() ) ;
            close.putClientProperty( FlatClientProperties.BUTTON_TYPE, FlatClientProperties.BUTTON_TYPE_TOOLBAR_BUTTON ) ;
            close.setFocusable( false ) ;
            close.setMargin( new java.awt.Insets( 0, 2, 0, 2 ) ) ;
            close.setToolTipText( "Close " + s.title() + " (it comes back the next time "
                                  + ( s.key().startsWith( "tool" ) || s.key().equals( "operations" ) ? "the tool is picked)" : "it is turned on)" ) ) ;
            close.addActionListener( e -> close( key ) ) ;
            JPanel east = new JPanel( new FlowLayout( FlowLayout.RIGHT, 2, 0 ) ) ;
            east.setOpaque( false ) ;
            east.add( chevron ) ;
            east.add( close ) ;
            header.add( east, BorderLayout.EAST ) ;
            header.addMouseListener( new MouseAdapter() {
                @Override public void mouseClicked( MouseEvent e ) {
                    setFolded( key, !isFolded( key ) ) ;
                }
            } ) ;
            add( header, BorderLayout.NORTH ) ;

            holder.setOpaque( false ) ;
            holder.setBorder( BorderFactory.createEmptyBorder( 8, 10, 10, 10 ) ) ;
            add( holder, BorderLayout.CENTER ) ;
            showFolded() ;
        }

        void setBody( JComponent b ) {
            if( b == body ) return ;
            holder.removeAll() ;
            body = b ;
            if( b != null ) holder.add( b, BorderLayout.CENTER ) ;
            holder.revalidate() ;
        }

        void showFolded() {
            boolean folded = isFolded( key ) ;
            chevron.setIcon( new Chevron( !folded ) ) ;
            holder.setVisible( !folded ) ;
            revalidate() ;
            repaint() ;
        }

        @Override
        public Dimension getMaximumSize() {   // as wide as the column, as tall as it needs
            return new Dimension( Integer.MAX_VALUE, getPreferredSize().height ) ;
        }
    }

    /** The panel's background moved a little toward its text colour: a quiet shade in light and dark themes. */
    private static java.awt.Color titleBackground() {
        java.awt.Color bg = UIManager.getColor( "Panel.background" ), fg = UIManager.getColor( "Label.foreground" ) ;
        if( bg == null || fg == null ) return bg ;
        double t = 0.07 ;
        return new java.awt.Color( (int) Math.round( bg.getRed()   + ( fg.getRed()   - bg.getRed()   ) * t ),
                                   (int) Math.round( bg.getGreen() + ( fg.getGreen() - bg.getGreen() ) * t ),
                                   (int) Math.round( bg.getBlue()  + ( fg.getBlue()  - bg.getBlue()  ) * t ) ) ;
    }

    /** A small chevron: pointing down when the section is open, right when folded. */
    private record Chevron( boolean open ) implements Icon {
        @Override public int getIconWidth()  { return 12 ; }
        @Override public int getIconHeight() { return 12 ; }

        @Override
        public void paintIcon( Component c, Graphics g0, int x, int y ) {
            Graphics2D g = (Graphics2D) g0.create() ;
            g.setRenderingHint( RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON ) ;
            g.setColor( UIManager.getColor( "Label.disabledForeground" ) ) ;
            g.setStroke( new BasicStroke( 1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND ) ) ;
            g.translate( x, y ) ;
            Path2D p = new Path2D.Double() ;
            if( open ) { p.moveTo( 2.5, 4.5 ) ; p.lineTo( 6, 8 ) ; p.lineTo( 9.5, 4.5 ) ; }
            else       { p.moveTo( 4.5, 2.5 ) ; p.lineTo( 8, 6 ) ; p.lineTo( 4.5, 9.5 ) ; }
            g.draw( p ) ;
            g.dispose() ;
        }
    }

    /** The scrolled column: always as wide as the view, so the sections never scroll sideways. */
    private static final class ColumnPanel extends JPanel implements Scrollable {
        @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize() ; }
        @Override public int getScrollableUnitIncrement( Rectangle r, int o, int d )  { return 16 ; }
        @Override public int getScrollableBlockIncrement( Rectangle r, int o, int d ) { return Math.max( 16, r.height - 32 ) ; }
        @Override public boolean getScrollableTracksViewportWidth()  { return true ; }
        @Override public boolean getScrollableTracksViewportHeight() {
            return getParent() != null && getParent().getHeight() > getPreferredSize().height ;
        }
    }

    // ---------------- Laying out a body ----------------

    /** A body: these rows one under another, each as wide as the column. */
    public static JPanel rows( Component... rows ) {
        JPanel p = new JPanel() ;
        p.setLayout( new BoxLayout( p, BoxLayout.Y_AXIS ) ) ;
        p.setOpaque( false ) ;
        for( Component c : rows ) add( p, c ) ;
        return p ;
    }

    /** Adds a row to a body made by {@link #rows}. */
    public static void add( JPanel rows, Component c ) {
        if( c instanceof JComponent j ) j.setAlignmentX( Component.LEFT_ALIGNMENT ) ;
        rows.add( c ) ;
    }

    /** A row filled by one component (a slider, a grid of buttons). */
    public static JPanel fill( Component c ) {
        JPanel p = new Row( new BorderLayout() ) ;
        p.add( c, BorderLayout.CENTER ) ;
        return p ;
    }

    /** A row of components side by side, from the left. */
    public static JPanel line( Component... parts ) {
        JPanel p = new Row( new FlowLayout( FlowLayout.LEFT, 4, 0 ) ) ;
        for( Component c : parts ) p.add( c ) ;
        // FlowLayout's own gap at the left would indent the row from the others
        p.setBorder( BorderFactory.createEmptyBorder( 0, -4, 0, 0 ) ) ;
        return p ;
    }

    /** A row with one component at the left and one at the right (e.g. a slider's name and value). */
    public static JPanel spread( Component left, Component right ) {
        JPanel p = new Row( new BorderLayout( 6, 0 ) ) ;
        if( left  != null ) p.add( left,  BorderLayout.WEST ) ;
        if( right != null ) p.add( right, BorderLayout.EAST ) ;
        return p ;
    }

    /** Space between rows. */
    public static Component gap( int height ) {
        return Box.createVerticalStrut( height ) ;
    }

    /** Small, quiet text: a heading over a group of controls, or a hint. */
    public static JLabel caption( String text ) {
        JLabel l = new JLabel( text ) ;
        l.putClientProperty( FlatClientProperties.STYLE_CLASS, "small" ) ;
        l.setForeground( UIManager.getColor( "Label.disabledForeground" ) ) ;
        return l ;
    }

    /** Small text. */
    public static JLabel small( String text ) {
        JLabel l = new JLabel( text ) ;
        l.putClientProperty( FlatClientProperties.STYLE_CLASS, "small" ) ;
        return l ;
    }

    /** A row: as wide as the column, no taller than it needs. */
    private static final class Row extends JPanel {
        Row( java.awt.LayoutManager l ) {
            super( l ) ;
            setOpaque( false ) ;
            setAlignmentX( Component.LEFT_ALIGNMENT ) ;
        }

        @Override
        public Dimension getMaximumSize() {
            return new Dimension( Integer.MAX_VALUE, getPreferredSize().height ) ;
        }
    }
}
