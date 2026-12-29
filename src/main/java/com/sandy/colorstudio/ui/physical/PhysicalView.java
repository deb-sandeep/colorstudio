package com.sandy.colorstudio.ui.physical;

import com.formdev.flatlaf.FlatClientProperties ;
import com.sandy.colorstudio.core.palette.ColorRef ;
import com.sandy.colorstudio.core.palette.CustomPalette ;
import com.sandy.colorstudio.core.physical.Arrangement ;
import com.sandy.colorstudio.core.physical.DesignTemplates ;
import com.sandy.colorstudio.core.physical.PaletteDesign ;
import com.sandy.colorstudio.core.physical.PaletteDesign.Kind ;
import com.sandy.colorstudio.io.DesignLibrary ;
import com.sandy.colorstudio.model.StudioModel ;
import com.sandy.colorstudio.model.event.ModelEvent ;
import com.sandy.colorstudio.ui.common.Icons ;
import com.sandy.colorstudio.ui.common.Icons.Glyph ;
import com.sandy.colorstudio.ui.common.PlaceholderBody ;

import com.sandy.colorstudio.ui.common.ImageExport ;
import javax.swing.AbstractAction ;
import javax.swing.Action ;
import java.awt.event.ActionEvent ;
import javax.swing.BorderFactory ;
import javax.swing.DefaultListCellRenderer ;
import javax.swing.JButton ;
import javax.swing.JComboBox ;
import javax.swing.JLabel ;
import javax.swing.JList ;
import javax.swing.JMenu ;
import javax.swing.JMenuItem ;
import javax.swing.JOptionPane ;
import javax.swing.JPanel ;
import javax.swing.JPopupMenu ;
import javax.swing.SwingUtilities ;
import javax.swing.event.MenuEvent ;
import javax.swing.event.MenuListener ;
import java.awt.BorderLayout ;
import java.awt.CardLayout ;
import java.awt.Component ;
import java.awt.Dimension ;
import java.awt.FlowLayout ;
import java.io.IOException ;
import java.util.LinkedHashSet ;
import java.util.List ;
import java.util.Set ;
import java.util.function.Consumer ;

/**
 * The physical side of the custom palette, shown beside its list: one of the
 * palette's arrangements, a chooser when there are several, and the commands
 * to add, design and arrange physical palettes. The same commands are in the
 * Palette menu ({@link #fillMenu}).
 */
public class PhysicalView extends JPanel {

    /** Extra panel width to ask for when shown to the right of the list, px. */
    public static final int WIDTH_WANTED = 400 ;

    private static final String NONE = "none", SHOWN = "shown" ;

    private final StudioModel       model ;
    private final DesignLibrary     library ;
    private final ArrangementCanvas canvas ;
    private final JComboBox<Arrangement> chooser = new JComboBox<>() ;
    private final JLabel            count   = new JLabel() ;
    private final JButton           edit    = new JButton( "Edit this palette's design" ) ;
    private final CardLayout        cards   = new CardLayout() ;
    private final JPanel            middle  = new JPanel( cards ) ;
    private final Set<String>       recent  = new LinkedHashSet<>() ;   // ids shown, latest last: which to show on coming back to a tab
    private Runnable reveal = () -> {} ;
    private Runnable onShown = () -> {} ;
    private Consumer<String> onStatus = s -> {} ;
    private final Action export ;
    private boolean  syncing ;

    public PhysicalView( StudioModel model, DesignLibrary library ) {
        super( new BorderLayout() ) ;
        this.model   = model ;
        this.library = library ;
        canvas = new ArrangementCanvas( model ) ;

        chooser.setMinimumSize( new Dimension( 60, 10 ) ) ;
        chooser.setPrototypeDisplayValue( null ) ;
        chooser.setToolTipText( "The physical palettes this palette is laid out on" ) ;
        chooser.setRenderer( new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent( JList<?> list, Object v, int i, boolean sel, boolean focus ) {
                return super.getListCellRendererComponent( list, v instanceof Arrangement a ? a.name() : "", i, sel, focus ) ;
            }
        } ) ;
        chooser.addActionListener( e -> {
            if( !syncing && chooser.getSelectedItem() instanceof Arrangement a ) show( a.id() ) ;
        } ) ;

        JButton add = new JButton( "Add a physical palette" ) ;
        add.setToolTipText( "Lay this palette's colours out on another physical palette" ) ;
        Icons.iconOnly( add, Glyph.NEW_FILE ) ;
        add.addActionListener( e -> popup( add, m -> addDesigns( m, this::use ) ) ) ;
        Icons.iconOnly( edit, Glyph.EDIT ) ;
        edit.setToolTipText( "Open it in the palette designer" ) ;
        edit.addActionListener( e -> current().ifPresent( a -> editDesign( latest( a.design() ) ) ) ) ;
        export = new AbstractAction( "Export physical palette image…" ) {
            @Override public void actionPerformed( ActionEvent e ) { exportImage() ; }
        } ;
        export.putValue( Action.SHORT_DESCRIPTION, "Write a picture of the palette with its colours in their wells" ) ;
        Icons.withIcon( export, Glyph.EXPORT ) ;
        JButton more = new JButton( "More" ) ;
        more.setToolTipText( "Fill, empty, rename, copy, remove; design palettes" ) ;
        Icons.iconOnly( more, Glyph.OPTIONS ) ;
        more.addActionListener( e -> popup( more, this::fillMenu ) ) ;

        JPanel buttons = new JPanel( new FlowLayout( FlowLayout.RIGHT, 2, 0 ) ) ;
        for( JButton b : new JButton[]{ add, edit, Icons.iconOnly( new JButton( export ), Glyph.EXPORT ), more } ) buttons.add( b ) ;
        JPanel top = new JPanel( new BorderLayout( 6, 0 ) ) ;
        top.setBorder( BorderFactory.createEmptyBorder( 4, 8, 4, 4 ) ) ;
        top.add( chooser, BorderLayout.CENTER ) ;
        top.add( buttons, BorderLayout.EAST ) ;

        count.putClientProperty( FlatClientProperties.STYLE_CLASS, "small" ) ;
        count.setBorder( BorderFactory.createEmptyBorder( 3, 10, 6, 10 ) ) ;
        JPanel none = new JPanel( new BorderLayout() ) ;
        none.add( new PlaceholderBody( "<html><center>Lay these colours out on a palette like your own</center></html>" ), BorderLayout.CENTER ) ;
        JButton start = new JButton( "Choose a physical palette…" ) ;
        start.addActionListener( e -> popup( start, m -> addDesigns( m, this::use ) ) ) ;
        JPanel startRow = new JPanel( new FlowLayout( FlowLayout.CENTER, 0, 16 ) ) ;
        startRow.add( start ) ;
        none.add( startRow, BorderLayout.SOUTH ) ;
        middle.add( none,   NONE ) ;
        middle.add( canvas, SHOWN ) ;

        add( top,    BorderLayout.NORTH ) ;
        add( middle, BorderLayout.CENTER ) ;
        add( count,  BorderLayout.SOUTH ) ;
        setMinimumSize( new Dimension( 160, 140 ) ) ;

        refresh() ;
        model.addListener( e -> { if( e instanceof ModelEvent.PaletteChanged ) refresh() ; } ) ;
    }

    /** Run when a command needs this view on screen (it may be switched off). */
    public void setReveal( Runnable r ) {
        reveal = r ;
    }

    /** Given a short message for the status bar after an export. */
    public void setOnStatus( Consumer<String> l ) {
        onStatus = l ;
    }

    /** Exports the arrangement being shown; disabled while there is none. */
    public Action exportAction() {
        return export ;
    }

    private void exportImage() {
        current().ifPresent( a -> ImageExport.run( this, "Export physical palette image", model.getPaletteName() + " on " + a.name(),
                                                   canvas::picture, m -> onStatus.accept( m ) ) ) ;
    }

    /** Run when another arrangement is chosen, so {@link #placed} may differ. (Edits arrive as palette changes.) */
    public void setOnShown( Runnable r ) {
        onShown = r ;
    }

    /** The colours on the arrangement being shown, in wells or puddles; none if there is no arrangement. */
    public Set<ColorRef> placed() {
        return current().map( Arrangement::placed ).orElse( Set.of() ) ;
    }

    // ---------------- What is shown ----------------

    private java.util.Optional<Arrangement> current() {
        return chooser.getSelectedItem() instanceof Arrangement a ? model.getPalette().arrangement( a.id() ) : java.util.Optional.empty() ;
    }

    private void show( String id ) {
        recent.remove( id ) ;
        recent.add( id ) ;
        refresh() ;
        onShown.run() ;
    }

    private void refresh() {
        CustomPalette p = model.getPalette() ;
        Arrangement shown = null ;
        for( String id : recent ) shown = p.arrangement( id ).orElse( shown ) ;
        if( shown == null && !p.arrangements().isEmpty() ) shown = p.arrangements().get( 0 ) ;
        syncing = true ;
        try {
            chooser.removeAllItems() ;
            p.arrangements().forEach( chooser::addItem ) ;
            chooser.setSelectedItem( shown ) ;
            chooser.setVisible( shown != null ) ;
        }
        finally {
            syncing = false ;
        }
        edit.setEnabled( shown != null ) ;
        export.setEnabled( shown != null ) ;
        canvas.show( shown == null ? null : shown.id() ) ;
        cards.show( middle, shown == null ? NONE : SHOWN ) ;
        count.setVisible( shown != null ) ;
        if( shown != null ) {
            int wells = shown.design().ofKind( Kind.WELL ).size() ;
            count.setText( shown.placed().size() + " of " + p.size() + " colours placed · " + ( wells - shown.wells().size() ) + " of " + wells + " wells free" ) ;
        }
    }

    // ---------------- Commands ----------------

    private void use( PaletteDesign d ) {
        Set<String> taken = new LinkedHashSet<>() ;
        for( Arrangement a : model.getPalette().arrangements() ) taken.add( a.name() ) ;
        Arrangement a = Arrangement.on( d, free( d.name(), taken ) ) ;
        model.putArrangement( "Add " + a.name(), a ) ;
        show( a.id() ) ;
        reveal.run() ;
    }

    private static String free( String name, Set<String> taken ) {
        String n = name ;
        for( int i = 2; taken.contains( n ); i++ ) n = name + " " + i ;
        return n ;
    }

    /** The library's version of a design if it has one (it also keeps the tracing photo). */
    private PaletteDesign latest( PaletteDesign d ) {
        return library.find( d.id() ).orElse( d ) ;
    }

    private void editDesign( PaletteDesign d ) {
        open( d, null ) ;
    }

    private void newDesign( PaletteDesign d ) {
        open( d, "Save and use with " + model.getPaletteName() ) ;
    }

    private void open( PaletteDesign d, String useLabel ) {
        new PaletteDesigner( SwingUtilities.getWindowAncestor( this ), library, d, useLabel, model::updateDesign, this::use ).setVisible( true ) ;
    }

    private void deleteDesign( PaletteDesign d ) {
        int answer = JOptionPane.showConfirmDialog( this, "Delete the design \"" + d.name() + "\"?\nPalettes already laid out on it keep their own copy.",
                                                    "Delete design", JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE ) ;
        if( answer != JOptionPane.OK_OPTION ) return ;
        try {
            library.delete( d.id() ) ;
        }
        catch( IOException e ) {
            JOptionPane.showMessageDialog( this, "Could not delete the design:\n" + e.getMessage(), "Delete design", JOptionPane.ERROR_MESSAGE ) ;
        }
    }

    private void rename( Arrangement a ) {
        Object n = JOptionPane.showInputDialog( this, "Name for this arrangement:", "Rename", JOptionPane.PLAIN_MESSAGE, null, null, a.name() ) ;
        if( n != null && !n.toString().isBlank() ) model.putArrangement( "Rename " + a.name(), a.withName( n.toString().trim() ) ) ;
    }

    private void duplicate( Arrangement a ) {
        Arrangement copy = a.copyAs( a.name() + " copy" ) ;
        model.putArrangement( "Duplicate " + a.name(), copy ) ;
        show( copy.id() ) ;
    }

    // ---------------- Menus ----------------

    private static void popup( Component by, Consumer<JMenu> fill ) {
        JMenu m = new JMenu() ;
        fill.accept( m ) ;
        JPopupMenu p = new JPopupMenu() ;
        for( Component c : m.getMenuComponents() ) p.add( c ) ;
        p.show( by, 0, by.getHeight() ) ;
    }

    /** The Physical palette submenu for the Palette menu, filled each time it opens. */
    public JMenu buildMenu( JMenuItem... toggles ) {
        JMenu menu = new JMenu( "Physical palette" ) ;
        menu.addMenuListener( new MenuListener() {
            @Override public void menuSelected( MenuEvent e ) {
                menu.removeAll() ;
                for( JMenuItem t : toggles ) menu.add( t ) ;
                menu.addSeparator() ;
                fillMenu( menu ) ;
            }
            @Override public void menuDeselected( MenuEvent e ) {}
            @Override public void menuCanceled( MenuEvent e )   {}
        } ) ;
        return menu ;
    }

    private void fillMenu( JMenu m ) {
        Arrangement a = current().orElse( null ) ;
        List<PaletteDesign> mine = library.list() ;

        item( m, a != null, "Fill the empty wells with unplaced colours", () ->
                model.putArrangement( "Fill wells", a.filledWith( model.getPalette().members() ) ) ) ;
        item( m, a != null && !a.placed().isEmpty(), "Empty every well", () -> model.putArrangement( "Empty wells", a.emptied() ) ) ;
        item( m, a != null, "Rename…",   () -> rename( a ) ) ;
        item( m, a != null, "Duplicate", () -> duplicate( a ) ) ;
        boolean older = a != null && mine.stream().anyMatch( d -> d.id().equals( a.design().id() ) && !d.withPhoto( null ).equals( a.design() ) ) ;
        if( older ) item( m, true, "Use the latest version of its design", () -> model.updateDesign( latest( a.design() ) ) ) ;
        item( m, a != null, "Remove from this palette", () -> model.removeArrangement( a.id() ) ) ;
        m.add( export ) ;
        m.addSeparator() ;

        JMenu add = new JMenu( "Add a physical palette" ) ;
        addDesigns( add, this::use ) ;
        m.add( add ) ;
        JMenu create = new JMenu( "Design a new one" ) ;
        item( create, true, "From a blank slab", () -> newDesign( DesignTemplates.blank() ) ) ;
        create.addSeparator() ;
        for( PaletteDesign d : DesignTemplates.all() ) item( create, true, "From " + d.name(), () -> newDesign( d ) ) ;
        if( !mine.isEmpty() ) create.addSeparator() ;
        for( PaletteDesign d : mine ) item( create, true, "From " + d.name(), () -> newDesign( d.copyAs( d.name() + " copy" ) ) ) ;
        m.add( create ) ;
        m.add( each( "Edit a design",   mine, this::editDesign ) ) ;
        m.add( each( "Delete a design", mine, this::deleteDesign ) ) ;
    }

    /** The user's designs, then the ready-made ones, then designing a new one. */
    private void addDesigns( JMenu m, Consumer<PaletteDesign> use ) {
        List<PaletteDesign> mine = library.list() ;
        for( PaletteDesign d : mine ) item( m, true, d.name(), () -> use.accept( d ) ) ;
        if( !mine.isEmpty() ) m.addSeparator() ;
        for( PaletteDesign d : DesignTemplates.all() ) item( m, true, d.name(), () -> use.accept( d ) ) ;
        m.addSeparator() ;
        item( m, true, "Design a new one…", () -> newDesign( DesignTemplates.blank() ) ) ;
    }

    private static JMenu each( String title, List<PaletteDesign> designs, Consumer<PaletteDesign> run ) {
        JMenu m = new JMenu( title ) ;
        m.setEnabled( !designs.isEmpty() ) ;
        for( PaletteDesign d : designs ) item( m, true, d.name() + "…", () -> run.accept( d ) ) ;
        return m ;
    }

    private static void item( JMenu m, boolean enabled, String text, Runnable run ) {
        JMenuItem i = new JMenuItem( text ) ;
        i.setEnabled( enabled ) ;
        i.addActionListener( e -> run.run() ) ;
        m.add( i ) ;
    }

    /** For tests: the drawing colours are dropped on. */
    ArrangementCanvas canvas() {
        return canvas ;
    }
}
