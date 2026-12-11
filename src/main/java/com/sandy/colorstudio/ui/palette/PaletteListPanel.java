package com.sandy.colorstudio.ui.palette;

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

import javax.swing.Action ;
import javax.swing.BorderFactory ;
import javax.swing.DefaultListModel ;
import javax.swing.DropMode ;
import javax.swing.JButton ;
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

/**
 * Column 2, bottom right (beside the mixing pane): the custom palette. Rows can be sorted by θ, r or the order they
 * were added; in "added" order they can be dragged to reorder. Rows also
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
 */
public class PaletteListPanel extends SectionPanel {

    private static final String EMPTY = "empty" ;
    private static final String LIST  = "list" ;

    private final StudioModel             model ;
    private final DefaultListModel<ColorRef> rows = new DefaultListModel<>() ;
    private final JList<ColorRef>          list = new JList<>( rows ) ;
    private final JComboBox<PaletteSort>   sort = new JComboBox<>( PaletteSort.values() ) ;
    private final JLabel                   file = new JLabel() ;
    private final CardLayout               cards = new CardLayout() ;
    private final JPanel                   cardPanel = new JPanel( cards ) ;
    private final JTabbedPane              tabs = new JTabbedPane() ;

    /** True while the list is being set from the model, so its listeners don't write back. */
    private boolean syncing ;

    /** @param closeTab closes the open palette at an index (asking about unsaved changes) */
    public PaletteListPanel( StudioModel model, StudioActions actions, IntConsumer closeTab ) {
        super( "Custom palette" ) ;
        this.model = model ;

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

        JPanel top = new JPanel( new BorderLayout() ) ;
        top.add( toolBar( actions ), BorderLayout.NORTH ) ;
        top.add( tabs,               BorderLayout.CENTER ) ;
        top.add( file,               BorderLayout.SOUTH ) ;
        JPanel body = new JPanel( new BorderLayout() ) ;
        body.add( top,       BorderLayout.NORTH ) ;
        body.add( cardPanel, BorderLayout.CENTER ) ;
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
        list.setCellRenderer( new PaletteCellRenderer( model ) ) ;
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

        // Drag to reorder, only in "added" order (the order that is stored)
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
            for( ColorRef ref : sorted( model.getPalette(), order ) ) rows.addElement( ref ) ;

            CustomPalette p = model.getPalette() ;
            setSubtitle( p.size() + ( p.size() == 1 ? " colour" : " colours" ) + " (" + p.mixCount() + " mixes)" ) ;
            cards.show( cardPanel, rows.isEmpty() ? EMPTY : LIST ) ;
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

    // ---------------- Drag and drop ----------------

    /**
     * Rows drag out as colours (to the mixing pane, or within the list).
     * Dropping a row back on the list reorders it, only in "added" order;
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
            int to   = ( (JList.DropLocation) support.getDropLocation() ).getIndex() ;
            if( from < 0 ) return false ;
            if( to > from ) to-- ;              // Removing the row first shifts the later ones up
            if( to != from ) model.movePaletteMember( from, to ) ;
            return true ;
        }
    }
}
