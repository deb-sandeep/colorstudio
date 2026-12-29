package com.sandy.colorstudio.ui.palette;

import java.util.function.Consumer ;
import javax.swing.JTabbedPane ;
import java.util.function.IntConsumer ;

import com.formdev.flatlaf.FlatClientProperties ;
import com.sandy.colorstudio.core.mixing.ResolvedColor ;
import com.sandy.colorstudio.core.palette.ColorRef ;
import com.sandy.colorstudio.core.palette.CustomPalette ;
import com.sandy.colorstudio.model.StudioModel ;
import com.sandy.colorstudio.model.ViewSettings.PaletteSort ;
import com.sandy.colorstudio.model.event.ModelEvent ;
import com.sandy.colorstudio.ui.StudioActions ;
import com.sandy.colorstudio.ui.StudioActions.Id ;
import com.sandy.colorstudio.ui.common.ColorMenu ;
import com.sandy.colorstudio.ui.common.ColorTransfer ;
import com.sandy.colorstudio.ui.common.Icons ;
import com.sandy.colorstudio.ui.common.Icons.Glyph ;
import com.sandy.colorstudio.ui.common.PlaceholderBody ;
import com.sandy.colorstudio.ui.common.SectionPanel ;
import com.sandy.colorstudio.ui.physical.PhysicalView ;
import com.sandy.colorstudio.io.DesignLibrary ;

import javax.swing.Action ;
import javax.swing.BorderFactory ;
import javax.swing.DefaultListModel ;
import javax.swing.DropMode ;
import javax.swing.JButton ;
import javax.swing.JCheckBoxMenuItem ;
import javax.swing.JMenu ;
import javax.swing.JSplitPane ;
import javax.swing.JToggleButton ;
import javax.swing.SwingUtilities ;
import javax.swing.JComboBox ;
import javax.swing.JComponent ;
import javax.swing.JLabel ;
import javax.swing.JList ;
import javax.swing.JPanel ;
import javax.swing.JScrollPane ;
import javax.swing.JToolBar ;
import javax.swing.KeyStroke ;
import javax.swing.ListSelectionModel ;
import javax.swing.TransferHandler ;
import java.awt.BorderLayout ;
import java.awt.CardLayout ;
import java.awt.Dimension ;
import java.awt.Point ;
import java.awt.Rectangle ;
import java.awt.datatransfer.Transferable ;
import java.awt.event.ActionEvent ;
import java.awt.event.KeyEvent ;
import java.awt.event.MouseAdapter ;
import java.awt.event.MouseEvent ;
import java.util.ArrayList ;
import java.util.Comparator ;
import java.util.List ;
import java.util.Set ;
import java.util.prefs.Preferences ;

/**
 * Column 2, bottom right (beside the mixing pane): the custom palette. Rows can be sorted by θ, r or a custom order,
 * which the user sets by dragging rows (new colours go at the end). Rows also
 * drag to the mixing pane, and a colour dragged here from the wheel joins
 * the palette. Click a row
 * to select the colour everywhere; × or Delete removes it; right-click for
 * the colour's menu (add to mix, remove, copy, …).
 *
 * A toolbar under the header holds the Palette menu's commands as icons:
 * New, Open, Save, Save as · Add selected, Remove selected · Clear.
 *
 * Under it, a tab for each open palette (• marks unsaved changes; × closes
 * it). The selected tab is the active palette: the list, the wheel, the
 * gamut and every palette command work on it.
 *
 * A switch in the toolbar shows the {@link PhysicalView} beside the list (or
 * below it): the same colours laid out on a physical palette. Rows drag from
 * the list into its wells. The list always stays. While the physical view is
 * on, rows whose colour is on the arrangement it shows get a ✓, and can be
 * hidden to leave only the colours still to be placed.
 */
public class PaletteListPanel extends SectionPanel {

    private static final String EMPTY = "empty" ;
    private static final String LIST  = "list" ;
    private static final String ALL_PLACED = "allPlaced" ;

    private final StudioModel             model ;
    private final DefaultListModel<ColorRef> rows = new DefaultListModel<>() ;
    private final JList<ColorRef>          list = new JList<>( rows ) ;
    private final JComboBox<PaletteSort>   sort = new JComboBox<>( PaletteSort.values() ) ;
    private final JLabel                   file = new JLabel() ;
    private final CardLayout               cards = new CardLayout() ;
    private final JPanel                   cardPanel = new JPanel( cards ) ;
    private final JTabbedPane              tabs = new JTabbedPane() ;

    private static final String PREF_PHYSICAL = "physicalView", PREF_BELOW = "physicalBelow",
                                PREF_HIDE = "hidePlaced" ;
    private static final int    LIST_WIDTH   = 270 ;

    private final Preferences   prefs = Preferences.userNodeForPackage( PaletteListPanel.class ) ;
    private final PhysicalView  physical ;
    private final JPanel        content = new JPanel( new BorderLayout() ) ;   // the list, or the list and the physical view
    private final JToggleButton physicalSwitch = new JToggleButton( "Physical palette" ) ;
    private final JButton       side = new JButton() ;
    private final JToggleButton hidePlaced = new JToggleButton( "Hide placed colours" ) ;
    private IntConsumer         widen = w -> {} ;
    private boolean             below ;
    private Set<ColorRef>       placedNow = Set.of() ;   // as of the last rebuild

    /** True while the list is being set from the model, so its listeners don't write back. */
    private boolean syncing ;

    /**
     * @param closeTab closes the open palette at an index (asking about unsaved changes)
     * @param designs  the user's physical palette designs
     */
    public PaletteListPanel( StudioModel model, StudioActions actions, IntConsumer closeTab, DesignLibrary designs ) {
        super( "Custom palette" ) ;
        this.model = model ;
        physical   = new PhysicalView( model, designs ) ;

        tabs.setTabLayoutPolicy( JTabbedPane.SCROLL_TAB_LAYOUT ) ;
        tabs.putClientProperty( FlatClientProperties.TABBED_PANE_TAB_CLOSABLE, true ) ;
        tabs.putClientProperty( FlatClientProperties.TABBED_PANE_TAB_CLOSE_TOOLTIPTEXT, "Close this palette" ) ;
        tabs.putClientProperty( FlatClientProperties.TABBED_PANE_TAB_CLOSE_CALLBACK, closeTab ) ;
        tabs.putClientProperty( FlatClientProperties.TABBED_PANE_SHOW_CONTENT_SEPARATOR, false ) ;
        tabs.putClientProperty( FlatClientProperties.STYLE_CLASS, "small" ) ;
        tabs.addChangeListener( e -> {
            if( !syncing && tabs.getSelectedIndex() >= 0 ) model.activatePalette( tabs.getSelectedIndex() ) ;
        } ) ;

        JLabel sortLabel = new JLabel( "Sort:" ) ;
        sortLabel.putClientProperty( FlatClientProperties.STYLE_CLASS, "small" ) ;
        addHeaderControl( sortLabel ) ;
        addHeaderControl( sort ) ;
        sort.setToolTipText( "Choose “" + PaletteSort.ADDED + "” to arrange the colours by dragging rows" ) ;
        sort.addActionListener( e -> {
            if( !syncing ) model.setView( model.getView().withPaletteSort( (PaletteSort) sort.getSelectedItem() ) ) ;
        } ) ;

        file.putClientProperty( FlatClientProperties.STYLE_CLASS, "small" ) ;
        file.setBorder( BorderFactory.createEmptyBorder( 6, 10, 6, 10 ) ) ;

        configureList() ;
        JScrollPane scroll = new JScrollPane( list ) ;
        scroll.setBorder( null ) ;
        cardPanel.add( new PlaceholderBody( "<html><center>Select a colour and use<br>“Add to palette” in the inspector</center></html>" ), EMPTY ) ;
        cardPanel.add( scroll, LIST ) ;
        cardPanel.add( new PlaceholderBody( "<html><center>Every colour is on the physical palette</center></html>" ), ALL_PLACED ) ;

        JPanel top = new JPanel( new BorderLayout() ) ;
        JToolBar bar = toolBar( actions ) ;
        addPhysicalControls( bar ) ;
        top.add( bar,                BorderLayout.NORTH ) ;
        top.add( tabs,               BorderLayout.CENTER ) ;
        top.add( file,               BorderLayout.SOUTH ) ;
        JPanel body = new JPanel( new BorderLayout() ) ;
        body.add( top,     BorderLayout.NORTH ) ;
        body.add( content, BorderLayout.CENTER ) ;
        layOut() ;
        setBody( body ) ;

        rebuild() ;
        rebuildTabs() ;
        showDocument( model.getPaletteName(), model.getPaletteFile(), model.isPaletteDirty() ) ;

        model.addListener( e -> {
            if( e instanceof ModelEvent.PaletteChanged || e instanceof ModelEvent.SupplyLoaded ) rebuild() ;
            else if( e instanceof ModelEvent.ViewChanged ) rebuild() ;
            else if( e instanceof ModelEvent.SelectionChanged ) syncSelection() ;
            else if( e instanceof ModelEvent.PaletteDocumentChanged d ) showDocument( d.name(), d.file(), d.dirty() ) ;
            else if( e instanceof ModelEvent.OpenPalettesChanged ) rebuildTabs() ;
        } ) ;
    }

    // ---------------- Physical view ----------------

    private void addPhysicalControls( JToolBar bar ) {
        below = prefs.getBoolean( PREF_BELOW, false ) ;
        physicalSwitch.setSelected( prefs.getBoolean( PREF_PHYSICAL, false ) ) ;
        physicalSwitch.setToolTipText( "Show these colours on a physical palette, next to the list" ) ;
        Icons.iconOnly( physicalSwitch, Glyph.PHYSICAL_PALETTE ) ;
        physicalSwitch.addActionListener( e -> showPhysical( physicalSwitch.isSelected() ) ) ;
        physical.setReveal( () -> showPhysical( true ) ) ;
        Icons.iconOnly( side, Glyph.SPLIT_BELOW ) ;
        side.addActionListener( e -> {
            below = !below ;
            prefs.putBoolean( PREF_BELOW, below ) ;
            widen.accept( below ? -PhysicalView.WIDTH_WANTED : PhysicalView.WIDTH_WANTED ) ;
            layOut() ;
        } ) ;
        hidePlaced.setSelected( prefs.getBoolean( PREF_HIDE, false ) ) ;
        hidePlaced.setToolTipText( "List only the colours that are not on the physical palette yet" ) ;
        Icons.iconOnly( hidePlaced, Glyph.HIDE ) ;
        hidePlaced.addActionListener( e -> {
            prefs.putBoolean( PREF_HIDE, hidePlaced.isSelected() ) ;
            rebuild() ;
        } ) ;
        physical.setOnShown( this::rebuild ) ;
        bar.addSeparator() ;
        bar.add( physicalSwitch ) ;
        bar.add( side ) ;
        bar.add( hidePlaced ) ;
    }

    private void showPhysical( boolean on ) {
        physicalSwitch.setSelected( on ) ;
        if( on == prefs.getBoolean( PREF_PHYSICAL, false ) && on == ( physical.getParent() != null ) ) return ;
        prefs.putBoolean( PREF_PHYSICAL, on ) ;
        if( !below ) widen.accept( on ? PhysicalView.WIDTH_WANTED : -PhysicalView.WIDTH_WANTED ) ;
        layOut() ;
        rebuild() ;
    }

    /** The colours to mark: those on the arrangement being shown, while the physical view is on. */
    private Set<ColorRef> placed() {
        return physicalSwitch.isSelected() ? physical.placed() : Set.of() ;
    }

    /** Called with how much wider (or, negative, narrower) the panel would like to be when the physical view comes or goes. */
    public void setWiden( IntConsumer w ) {
        widen = w ;
    }

    /** Given a short message for the status bar after an export. */
    public void setOnStatus( Consumer<String> l ) {
        physical.setOnStatus( l ) ;
    }

    /** Exports a picture of the physical palette being shown. */
    public Action exportPhysicalAction() {
        return physical.exportAction() ;
    }

    /** The Physical palette submenu of the Palette menu. */
    public JMenu buildPhysicalMenu() {
        JCheckBoxMenuItem show = new JCheckBoxMenuItem( "Show beside the list" ) ;
        show.setModel( physicalSwitch.getModel() ) ;
        show.addActionListener( e -> showPhysical( physicalSwitch.isSelected() ) ) ;
        JCheckBoxMenuItem hide = new JCheckBoxMenuItem( "Hide placed colours in the list" ) ;
        hide.setModel( hidePlaced.getModel() ) ;
        return physical.buildMenu( show, hide ) ;
    }

    private void layOut() {
        content.removeAll() ;
        boolean on = physicalSwitch.isSelected() ;
        if( on ) {
            JSplitPane split = new JSplitPane( below ? JSplitPane.VERTICAL_SPLIT : JSplitPane.HORIZONTAL_SPLIT, true, cardPanel, physical ) ;
            split.setBorder( null ) ;
            split.setDividerSize( 8 ) ;
            split.setResizeWeight( below ? 0.4 : 0 ) ;   // to the right, the list keeps its width
            cardPanel.setMinimumSize( new Dimension( 140, 60 ) ) ;
            if( !below ) split.setDividerLocation( LIST_WIDTH ) ;
            content.add( split, BorderLayout.CENTER ) ;
        }
        else content.add( cardPanel, BorderLayout.CENTER ) ;
        side.setVisible( on ) ;
        hidePlaced.setVisible( on ) ;
        side.setText( below ? "Put it to the right of the list" : "Put it below the list" ) ;
        side.setIcon( Icons.of( below ? Glyph.SPLIT_RIGHT : Glyph.SPLIT_BELOW ) ) ;
        content.revalidate() ;
        content.repaint() ;
    }

    @Override
    public void updateUI() {
        super.updateUI() ;
        // Switched off, the physical view is out of the window and would miss a theme change
        if( physical != null && physical.getParent() == null ) SwingUtilities.updateComponentTreeUI( physical ) ;
    }

    /** One tab per open palette, the active one selected. Tabs hold nothing: the list below shows the active palette. */
    private void rebuildTabs() {
        syncing = true ;
        try {
            List<StudioModel.OpenPaletteInfo> open = model.getOpenPalettes() ;
            while( tabs.getTabCount() > open.size() ) tabs.removeTabAt( tabs.getTabCount() - 1 ) ;
            while( tabs.getTabCount() < open.size() ) tabs.addTab( "", emptyTab() ) ;
            for( int i = 0; i < open.size(); i++ ) {
                StudioModel.OpenPaletteInfo p = open.get( i ) ;
                tabs.setTitleAt( i, p.name() + ( p.dirty() ? " •" : "" ) ) ;
                tabs.setToolTipTextAt( i, "<html><b>" + p.name() + "</b>" + ( p.dirty() ? " (unsaved)" : "" ) + "<br>"
                        + ( p.file() == null ? "Not saved yet" : p.file().getPath() ) + "<br>"
                        + p.palette().members().size() + " colours</html>" ) ;
            }
            tabs.setSelectedIndex( model.getActivePaletteIndex() ) ;
        }
        finally {
            syncing = false ;
        }
    }

    private static JComponent emptyTab() {
        JPanel p = new JPanel() ;
        p.setPreferredSize( new java.awt.Dimension( 0, 0 ) ) ;
        p.setMaximumSize( new java.awt.Dimension( 0, 0 ) ) ;
        return p ;
    }

    private static JToolBar toolBar( StudioActions actions ) {
        JToolBar bar = new JToolBar() ;
        bar.setFloatable( false ) ;
        bar.setRollover( true ) ;
        bar.setBorder( BorderFactory.createEmptyBorder( 4, 6, 0, 6 ) ) ;
        Id[][] groups = {
            { Id.NEW_PALETTE, Id.OPEN_PALETTE, Id.SAVE_PALETTE, Id.SAVE_PALETTE_AS, Id.CLOSE_PALETTE },
            { Id.ADD_TO_PALETTE, Id.REMOVE_FROM_PALETTE },
            { Id.CLEAR_PALETTE }
        } ;
        for( int i = 0; i < groups.length; i++ ) {
            if( i > 0 ) bar.addSeparator() ;
            for( Id id : groups[i] ) {
                Action a = actions.get( id ) ;
                bar.add( Icons.iconOnly( new JButton( a ), glyphOf( id ) ) ) ;
            }
        }
        return bar ;
    }

    private static Glyph glyphOf( Id id ) {
        switch( id ) {
            case NEW_PALETTE:         return Glyph.NEW_FILE ;
            case OPEN_PALETTE:        return Glyph.OPEN_FOLDER ;
            case SAVE_PALETTE:        return Glyph.SAVE ;
            case SAVE_PALETTE_AS:     return Glyph.SAVE_AS ;
            case CLOSE_PALETTE:       return Glyph.CLOSE ;
            case ADD_TO_PALETTE:      return Glyph.ADD_TO_PALETTE ;
            case REMOVE_FROM_PALETTE: return Glyph.REMOVE_FROM_PALETTE ;
            default:                  return Glyph.TRASH ;
        }
    }

    // ---------------- List setup ----------------

    private void configureList() {
        list.setCellRenderer( new PaletteCellRenderer( model, ref -> placedNow.contains( ref ) ) ) ;
        list.setSelectionMode( ListSelectionModel.SINGLE_SELECTION ) ;

        list.addListSelectionListener( e -> {
            if( syncing || e.getValueIsAdjusting() ) return ;
            ColorRef ref = list.getSelectedValue() ;
            if( ref != null ) model.setSelection( ref.id() ) ;
        } ) ;

        // The × at the end of a row removes it; right-click opens the colour's menu
        ColorMenu menu = new ColorMenu( model, false ) ;
        list.addMouseListener( new MouseAdapter() {
            @Override
            public void mouseClicked( MouseEvent e ) {
                int i = rowAt( e.getPoint() ) ;
                // Double-click a mix to edit it in the mixing pane
                if( i >= 0 && e.getButton() == MouseEvent.BUTTON1 && e.getClickCount() == 2
                    && rows.get( i ) instanceof ColorRef.MixRef ) {
                    model.loadMixIntoPane( rows.get( i ).id() ) ;
                    return ;
                }
                if( i >= 0 && e.getButton() == MouseEvent.BUTTON1 && !e.isPopupTrigger()
                    && e.getX() >= list.getWidth() - PaletteCellRenderer.REMOVE_ZONE ) {
                    model.removeFromPalette( rows.get( i ) ) ;
                }
            }

            // The popup trigger comes on press on macOS and Linux, on release on Windows
            @Override public void mousePressed( MouseEvent e )  { popup( e ) ; }
            @Override public void mouseReleased( MouseEvent e ) { popup( e ) ; }

            private void popup( MouseEvent e ) {
                if( !e.isPopupTrigger() ) return ;
                int i = rowAt( e.getPoint() ) ;
                if( i >= 0 ) menu.show( rows.get( i ).id(), list, e.getX(), e.getY() ) ;
            }
        } ) ;

        // Delete / Backspace removes the selected row
        for( int key : new int[]{ KeyEvent.VK_DELETE, KeyEvent.VK_BACK_SPACE } ) {
            list.getInputMap( JComponent.WHEN_FOCUSED ).put( KeyStroke.getKeyStroke( key, 0 ), "removeSelected" ) ;
        }
        list.getActionMap().put( "removeSelected", new javax.swing.AbstractAction() {
            @Override
            public void actionPerformed( ActionEvent e ) {
                ColorRef ref = list.getSelectedValue() ;
                if( ref != null ) model.removeFromPalette( ref ) ;
            }
        } ) ;

        // Drag to reorder, only in the custom order (the one that is stored)
        list.setDragEnabled( true ) ;
        list.setDropMode( DropMode.INSERT ) ;
        list.setTransferHandler( new ReorderHandler() ) ;
    }

    /** Row under the point, or -1 if the point is below the last row. */
    private int rowAt( Point p ) {
        int i = list.locationToIndex( p ) ;
        if( i < 0 ) return -1 ;
        Rectangle r = list.getCellBounds( i, i ) ;
        return r != null && r.contains( p ) ? i : -1 ;
    }

    // ---------------- Model -> view ----------------

    private void rebuild() {
        syncing = true ;
        try {
            PaletteSort order = model.getView().paletteSort() ;
            sort.setSelectedItem( order ) ;

            rows.clear() ;
            placedNow = placed() ;
            boolean hide = hidePlaced.isSelected() ;
            for( ColorRef ref : sorted( model.getPalette(), order ) ) if( !hide || !placedNow.contains( ref ) ) rows.addElement( ref ) ;

            CustomPalette p = model.getPalette() ;
            setSubtitle( rows.size() < p.size() ? rows.size() + " of " + p.size() + " colours"     // short: the pane can be narrow
                         : p.size() + ( p.size() == 1 ? " colour" : " colours" ) + " (" + p.mixCount() + " mixes)" ) ;
            cards.show( cardPanel, p.size() == 0 ? EMPTY : rows.isEmpty() ? ALL_PLACED : LIST ) ;
        }
        finally {
            syncing = false ;
        }
        syncSelection() ;
    }

    private void syncSelection() {
        syncing = true ;
        try {
            String id = model.getSelection() ;
            int index = -1 ;
            for( int i = 0; i < rows.size(); i++ ) {
                if( rows.get( i ).id().equals( id ) ) index = i ;
            }
            if( index >= 0 ) {
                list.setSelectedIndex( index ) ;
                list.ensureIndexIsVisible( index ) ;
            }
            else {
                list.clearSelection() ;
            }
        }
        finally {
            syncing = false ;
        }
    }

    /** The palette's file name (or "not saved yet"), plus "unsaved" when it has changes. */
    private void showDocument( String name, java.io.File f, boolean dirty ) {
        String text = f != null ? f.getName() : name + " · not saved yet" ;
        file.setText( dirty && f != null ? text + " · unsaved" : text ) ;
        file.setToolTipText( f != null ? f.getAbsolutePath() : null ) ;
    }

    private List<ColorRef> sorted( CustomPalette palette, PaletteSort order ) {
        List<ColorRef> refs = new ArrayList<>( palette.members() ) ;
        if( order == PaletteSort.THETA ) {
            refs.sort( Comparator.comparingDouble( r -> model.resolve( r ).map( ResolvedColor::theta ).orElse( 999.0 ) ) ) ;
        }
        else if( order == PaletteSort.R ) {
            refs.sort( Comparator.comparingDouble( r -> -model.resolve( r ).map( ResolvedColor::r ).orElse( -1.0 ) ) ) ;
        }
        return refs ;
    }

    /** Where in the palette a drop between two listed rows belongs: rows may be hidden. Just before the row below, or after the last one. */
    static int memberIndex( List<ColorRef> members, List<ColorRef> listed, int row ) {
        if( row < listed.size() ) return members.indexOf( listed.get( row ) ) ;
        return listed.isEmpty() ? members.size() : members.indexOf( listed.get( listed.size() - 1 ) ) + 1 ;
    }

    // ---------------- Drag and drop ----------------

    /**
     * Rows drag out as colours (to the mixing pane, or within the list).
     * Dropping a row back on the list reorders it, only in the custom order;
     * dropping a colour from elsewhere (the wheel) adds it to the palette.
     */
    private class ReorderHandler extends TransferHandler {

        @Override
        public int getSourceActions( JComponent c ) {
            return COPY_OR_MOVE ;
        }

        @Override
        protected Transferable createTransferable( JComponent c ) {
            ColorRef ref = list.getSelectedValue() ;
            return ref == null ? null : new ColorTransfer( ref.id(), list ) ;
        }

        @Override
        public boolean canImport( TransferSupport support ) {
            if( !support.isDrop() || !ColorTransfer.canImport( support ) ) return false ;
            boolean fromHere = ColorTransfer.dragSource() == list ;
            return !fromHere || model.getView().paletteSort() == PaletteSort.ADDED ;
        }

        @Override
        public boolean importData( TransferSupport support ) {
            if( !canImport( support ) ) return false ;
            String id = ColorTransfer.idFrom( support ) ;
            if( id == null ) return false ;
            ColorRef ref = ColorRef.of( id ) ;

            if( ColorTransfer.dragSource() != list ) {
                if( model.describe( id ).isEmpty() ) return false ;
                model.addToPalette( ref ) ;
                return true ;
            }
            int from = model.getPalette().members().indexOf( ref ) ;
            int to   = memberIndex( model.getPalette().members(), java.util.Collections.list( rows.elements() ),
                                    ( (JList.DropLocation) support.getDropLocation() ).getIndex() ) ;
            if( from < 0 ) return false ;
            if( to > from ) to-- ;              // Removing the row first shifts the later ones up
            if( to != from ) model.movePaletteMember( from, to ) ;
            return true ;
        }
    }
}
