package com.sandy.colorstudio.ui;

import com.sandy.colorstudio.io.DesignLibrary ;
import com.sandy.colorstudio.io.SessionFile ;
import com.sandy.colorstudio.model.StudioModel ;
import com.sandy.colorstudio.model.event.ModelEvent ;
import com.sandy.colorstudio.ui.image.ImagePanel ;
import com.sandy.colorstudio.ui.inspector.InspectorPanel ;
import com.sandy.colorstudio.ui.mixing.MixSearchRunner ;
import com.sandy.colorstudio.ui.mixing.MixingPanel ;
import com.sandy.colorstudio.ui.palette.PaletteListPanel ;
import com.sandy.colorstudio.ui.theme.ThemeManager ;
import com.sandy.colorstudio.ui.wheel.ColourSpacePanel ;

import javax.swing.BorderFactory ;
import javax.swing.JComponent ;
import javax.swing.JFrame ;
import javax.swing.JOptionPane ;
import javax.swing.JPanel ;
import javax.swing.JSplitPane ;
import javax.swing.SwingUtilities ;
import javax.swing.Timer ;
import java.awt.BorderLayout ;
import java.awt.Dimension ;
import java.awt.GraphicsEnvironment ;
import java.awt.Rectangle ;
import java.awt.event.ComponentAdapter ;
import java.awt.event.ComponentEvent ;
import java.awt.event.WindowAdapter ;
import java.awt.event.WindowEvent ;
import java.util.ArrayList ;
import java.util.EnumMap ;
import java.util.EnumSet ;
import java.io.File ;
import java.util.List ;
import java.util.Map ;
import java.util.Set ;

/**
 * The main window: menu bar, two resizable columns, status bar.
 * The image has the right column's full width; mixing and the custom
 * palette share one row under it.
 *
 * <pre>
 *  ┌──────────────┬────────────────────────┐
 *  │              │ Image                  │
 *  │ Colour space │                        │
 *  │              ├─────────────┬──────────┤
 *  ├──────────────┤ Mixing      │ Custom   │
 *  │ Inspector    │             │ palette  │
 *  └──────────────┴─────────────┴──────────┘
 *     ~40%                         320 px
 * </pre>
 *
 * Any panel can be hidden from the View menu, and the image can be
 * maximized to fill the window. The split panes are rebuilt from the panels
 * that are showing, so a hidden panel leaves no gap or stray divider; the
 * sizes the user gave the columns are remembered and put back when the
 * panels return.
 *
 * The frame only assembles panels; it holds no application state.
 */
public class StudioFrame extends JFrame implements StudioActions.Host, SessionDocument.Shell {

    public static final String APP_NAME = "Color Studio" ;

    private static final int    DEFAULT_WIDTH   = 1440 ;
    private static final int    DEFAULT_HEIGHT  = 1040 ;
    private static final double COL1_FRACTION   = 0.40 ;
    private static final int    COL3_WIDTH      = 320 ;
    private static final int    INSPECTOR_HEIGHT = 150 ;
    private static final int    MIXING_KEEPS     = 400 ;   // px

    // Rebuilt whenever panels are shown or hidden; null while one side of the split is hidden
    private JSplitPane outerSplit ;   // column 1 | column 2
    private JSplitPane innerSplit ;   // the row under the image: mixing | custom palette
    private JSplitPane col1Split ;    // colour space / inspector
    private JSplitPane col2Split ;    // image / (mixing | custom palette)

    private final Map<StudioPanel, JComponent> panels = new EnumMap<>( StudioPanel.class ) ;
    private final Set<StudioPanel> staleTheme = EnumSet.noneOf( StudioPanel.class ) ;   // hidden while the theme changed
    private final JPanel           body       = new JPanel( new BorderLayout() ) ;
    private final StudioActions    actions ;
    private PanelVisibility visibility = PanelVisibility.ALL ;
    private Sizes           sizes      = Sizes.DEFAULT ;

    /**
     * The panel sizes, in the units a session saves them: column 1's and the
     * image's shares are fractions (the image's of column 2's height); the
     * palette's width (in the row under the image) and the inspector's height are pixels.
     */
    private record Sizes( double column1Fraction, int column3Width, int inspectorHeight, double imageFraction ) {

        static final Sizes DEFAULT = new Sizes( COL1_FRACTION, COL3_WIDTH, INSPECTOR_HEIGHT, 0.55 ) ;

        /** Out-of-range values fall back to the defaults. */
        Sizes {
            if( !( column1Fraction > 0.1 && column1Fraction < 0.9 ) )  column1Fraction = COL1_FRACTION ;
            if( column3Width < 120 )                                   column3Width    = COL3_WIDTH ;
            if( inspectorHeight < 60 )                                 inspectorHeight = INSPECTOR_HEIGHT ;
            if( !( imageFraction > 0.05 && imageFraction < 0.95 ) )    imageFraction   = 0.55 ;
        }
    }

    private final PaletteDocument paletteDoc ;
    private final SessionDocument sessionDoc ;

    private static final String PREF_LAYOUT         = "windowLayout" ;
    private static final String PREF_LAYOUT_SESSION = "windowLayoutSession" ;
    private final java.util.prefs.Preferences prefs = java.util.prefs.Preferences.userNodeForPackage( StudioFrame.class ) ;
    private final StudioModel     model ;
    private       Autosave        autosave ;
    private final ThemeManager    themes ;
    private       ImagePanel      imagePanel ;

    public StudioFrame( StudioModel model, ThemeManager themes ) {
        super( APP_NAME ) ;

        this.model  = model ;
        this.themes = themes ;
        paletteDoc = new PaletteDocument( model, this ) ;
        sessionDoc = new SessionDocument( model, paletteDoc, this ) ;
        sessionDoc.setShell( this ) ;
        MixSearchRunner search  = new MixSearchRunner( model ) ;
        actions = new StudioActions( model, themes, this, search ) ;

        imagePanel = new ImagePanel( model ) ;
        imagePanel.addMaximizeButton( actions.get( StudioActions.Id.MAXIMIZE_IMAGE ) ) ;
        ColourSpacePanel colourSpace = new ColourSpacePanel( model, actions ) ;
        panels.put( StudioPanel.COLOUR_SPACE, colourSpace ) ;
        panels.put( StudioPanel.INSPECTOR,    new InspectorPanel( model, actions ) ) ;
        panels.put( StudioPanel.IMAGE,        imagePanel ) ;
        panels.put( StudioPanel.MIXING,       new MixingPanel( model, search ) ) ;
        PaletteListPanel palettePanel = new PaletteListPanel( model, actions, paletteDoc::close, DesignLibrary.inHome() ) ;
        palettePanel.setWiden( this::widenPalette ) ;
        panels.put( StudioPanel.PALETTE,      palettePanel ) ;

        // A panel out of the window misses the theme switch: refresh it when it comes back
        themes.addListener( t -> {
            for( StudioPanel p : StudioPanel.values() ) if( !visibility.isVisible( p ) ) staleTheme.add( p ) ;
        } ) ;

        body.setBorder( BorderFactory.createEmptyBorder( 8, 8, 8, 8 ) ) ;
        arrangePanels() ;

        JPanel content = new JPanel( new BorderLayout() ) ;
        content.add( body, BorderLayout.CENTER ) ;
        StatusBar status = new StatusBar( model ) ;
        content.add( status, BorderLayout.SOUTH ) ;

        autosave = new Autosave( sessionDoc ) ;
        autosave.addStatusListener( status::showMessage ) ;
        imagePanel.addStatusListener( status::showMessage ) ;
        colourSpace.setOnStatus( status::showMessage ) ;
        palettePanel.setOnStatus( status::showMessage ) ;
        setJMenuBar( new StudioMenuBar( actions, imagePanel.buildMenu(), autosave.buildMenu( this ), palettePanel.buildPhysicalMenu(),
                                       colourSpace.exportAction(), palettePanel.exportPhysicalAction() ) ) ;
        setContentPane( content ) ;

        showDocument() ;
        model.addListener( e -> {
            if( e instanceof ModelEvent.PaletteDocumentChanged ) showDocument() ;
        } ) ;
        sessionDoc.addListener( this::showDocument ) ;

        // Edit → Undo follows the part of the window being worked on: a press in the image
        // panel points it at the image's operations, a press in any other panel at the palette
        java.awt.Toolkit.getDefaultToolkit().addAWTEventListener( ev -> {
            if( ev.getID() != java.awt.event.MouseEvent.MOUSE_PRESSED ) return ;
            if( !( ev.getSource() instanceof java.awt.Component c ) || javax.swing.SwingUtilities.getWindowAncestor( c ) != this ) return ;
            for( StudioPanel p : StudioPanel.values() ) {
                if( javax.swing.SwingUtilities.isDescendingFrom( c, panels.get( p ) ) ) {
                    model.setUndoTarget( p == StudioPanel.IMAGE ? StudioModel.UndoTarget.IMAGE : StudioModel.UndoTarget.PALETTE ) ;
                    return ;
                }
            }
        }, java.awt.AWTEvent.MOUSE_EVENT_MASK ) ;

        setDefaultCloseOperation( DO_NOTHING_ON_CLOSE ) ;
        addWindowListener( new WindowAdapter() {
            @Override
            public void windowClosing( WindowEvent e ) {
                requestExit() ;
            }
        } ) ;
    }

    /**
     * Opens the window maximized, then sets the default column widths.
     * Un-maximizing restores a centred 1440 × 1040 window (or smaller, to fit).
     */
    public void showWindow() {
        Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds() ;
        setSize( Math.min( DEFAULT_WIDTH, screen.width ), Math.min( DEFAULT_HEIGHT, screen.height ) ) ;
        setMinimumSize( new Dimension( 900, 600 ) ) ;
        setLocationRelativeTo( null ) ;
        setExtendedState( getExtendedState() | MAXIMIZED_BOTH ) ;

        // Divider positions need real sizes, which exist only after layout.
        // The maximize can land after the first layout (it does on macOS),
        // so re-apply the defaults on any resize during the first second.
        ComponentAdapter initialSizer = new ComponentAdapter() {
            @Override
            public void componentResized( ComponentEvent e ) {
                SwingUtilities.invokeLater( StudioFrame.this::sizeColumns ) ;
            }
        } ;
        addComponentListener( initialSizer ) ;
        Timer stop = new Timer( 1000, e -> removeComponentListener( initialSizer ) ) ;
        stop.setRepeats( false ) ;
        stop.start() ;

        setVisible( true ) ;
        SwingUtilities.invokeLater( this::sizeColumns ) ;
    }

    // ---------------- StudioActions.Host ----------------

    @Override public void newPalette()    { paletteDoc.newPalette() ; }
    @Override public void openPalette()   { paletteDoc.open() ;       }
    @Override public void savePalette()   { paletteDoc.save() ;       }
    @Override public void savePaletteAs() { paletteDoc.saveAs() ;     }
    @Override public void closePalette()  { paletteDoc.close() ;      }
    @Override public void newSession()    { sessionDoc.newSession() ; }
    @Override public void openSession()   { sessionDoc.open() ;       }
    @Override public void saveSession()   { sessionDoc.save() ;       }
    @Override public void saveSessionAs() { sessionDoc.saveAs() ;     }

    @Override
    public void togglePanel( StudioPanel p ) {
        setVisibility( visibility.toggled( p ) ) ;
    }

    @Override
    public void showAllPanels() {
        setVisibility( visibility.allShown() ) ;
    }

    @Override
    public void toggleImageMaximized() {
        setVisibility( visibility.maximized() ? visibility.restored() : visibility.maximizedImage() ) ;
    }

    /** Which panels are showing, and whether the image is maximized. */
    public PanelVisibility getPanelVisibility() {
        return visibility ;
    }

    private void setVisibility( PanelVisibility v ) {
        if( v.equals( visibility ) ) return ;
        rememberSizes() ;   // from the splits about to be taken apart
        visibility = v ;
        arrangePanels() ;
    }

    /**
     * At launch: reopens the session that was open last, if there was one,
     * then puts back the window layout as it was at the last quit (panel
     * sizes, hidden panels, maximize, theme). A session's own layout only
     * holds what was there when it was last saved, and layout changes don't
     * make it unsaved, so the layout is also kept in the app's preferences.
     * The image's zoom and position come back only if the same session is
     * open again (they belong to its image).
     */
    public void reopenLastSession() {
        sessionDoc.reopenLast() ;
        SessionFile.Layout last = SessionFile.layoutFromJson( prefs.get( PREF_LAYOUT, null ) ) ;
        if( last == null ) return ;
        File was = new File( prefs.get( PREF_LAYOUT_SESSION, "" ) ) ;
        File now = sessionDoc.getFile() ;
        boolean sameSession = now != null && now.getAbsoluteFile().equals( was.getAbsoluteFile() ) ;
        applyLayout( sameSession ? last : last.withoutImageView() ) ;
    }

    /** Keeps the window layout in the app's preferences, for the next launch. */
    void rememberLayout() {
        prefs.put( PREF_LAYOUT, SessionFile.layoutToJson( captureLayout() ) ) ;
        File f = sessionDoc.getFile() ;
        if( f != null ) prefs.put( PREF_LAYOUT_SESSION, f.getAbsolutePath() ) ;
        else prefs.remove( PREF_LAYOUT_SESSION ) ;
    }

    // ---------------- SessionDocument.Shell ----------------

    @Override
    public SessionFile.Layout captureLayout() {
        rememberSizes() ;   // sizes of hidden splits stay as they were last seen
        double[] view = imagePanel.captureView() ;
        List<String> hidden = new ArrayList<>() ;
        for( StudioPanel p : visibility.hidden() ) hidden.add( p.name() ) ;
        return new SessionFile.Layout( themes.getTheme().name(), sizes.column1Fraction(), sizes.column3Width(),
                                       sizes.inspectorHeight(), sizes.imageFraction(),
                                       view == null ? null : view[0], view == null ? 0.5 : view[1], view == null ? 0.5 : view[2],
                                       hidden.isEmpty() ? null : hidden, visibility.maximized() ) ;
    }

    @Override
    public void applyLayout( SessionFile.Layout l ) {
        try {
            themes.setTheme( ThemeManager.Theme.valueOf( l.theme() ) ) ;
        }
        catch( IllegalArgumentException | NullPointerException ignored ) {
            // unknown theme: keep the current one
        }
        sizes      = new Sizes( l.column1Fraction(), l.column3Width(), l.inspectorHeight(), l.imageFraction() ) ;
        visibility = PanelVisibility.hiding( l.hiddenPanels(), l.imageMaximized() ) ;
        arrangePanels() ;
        if( l.imageZoom() != null ) imagePanel.applyView( l.imageZoom(), l.imageCentreX(), l.imageCentreY() ) ;
    }

    /** For tests and tools: the session's open/save handling. */
    public SessionDocument getSessionDocument() {
        return sessionDoc ;
    }

    /** Closes the app, first offering to save unsaved session and palette changes. */
    @Override
    public void requestExit() {
        // Save on exit saves the session and its named palettes without asking; whatever it
        // couldn't save (no file yet, or an error) still gets the usual question
        boolean saved = autosave != null && autosave.saveOnExit() ;
        if( !saved && !sessionDoc.confirmDiscard() ) return ;   // saving the session may save the palette too
        if( !paletteDoc.confirmDiscardAll() ) return ;
        rememberLayout() ;
        dispose() ;
        System.exit( 0 ) ;
    }

    @Override
    public void showAbout() {
        JOptionPane.showMessageDialog( this,
                APP_NAME + "\nAnalyse and optimise a painter's palette.",
                "About " + APP_NAME, JOptionPane.INFORMATION_MESSAGE ) ;
    }

    // ---------------- Layout ----------------

    /**
     * The title shows the session and the palette, each marked when unsaved;
     * macOS marks the close button if either is unsaved.
     */
    private void showDocument() {
        boolean paletteDirty = model.isPaletteDirty() ;
        boolean sessionDirty = sessionDoc.isDirty() ;
        setTitle( APP_NAME + " — " + sessionDoc.getName() + ( sessionDirty ? " (unsaved)" : "" )
                  + " · palette " + model.getPaletteName() + ( paletteDirty ? " (unsaved)" : "" ) ) ;
        boolean anyPaletteDirty = model.getOpenPalettes().stream().anyMatch( StudioModel.OpenPaletteInfo::dirty ) ;
        getRootPane().putClientProperty( "Window.documentModified", anyPaletteDirty || sessionDirty ) ;
    }

    /**
     * Builds the split panes from the panels that are showing: a column with
     * one panel holds it directly, a column with none is left out, and the
     * splits between them exist only where both sides have something.
     */
    private void arrangePanels() {
        JComponent col1 = pair( StudioPanel.COLOUR_SPACE, StudioPanel.INSPECTOR ) ;
        col1Split = col1 instanceof JSplitPane sp ? sp : null ;
        // Column 2: the image across its full width, over a row of mixing | custom palette
        JComponent mixing = shown( StudioPanel.MIXING ), palette = shown( StudioPanel.PALETTE ) ;
        innerSplit = mixing != null && palette != null ? horizontal( mixing, palette, 1.0 ) : null ;   // the palette keeps its width on resize
        JComponent row   = innerSplit != null ? innerSplit : mixing != null ? mixing : palette ;
        JComponent image = shown( StudioPanel.IMAGE ) ;
        col2Split = image != null && row != null ? vertical( image, row, 0.55 ) : null ;
        JComponent right = col2Split != null ? col2Split : image != null ? image : row ;
        outerSplit = col1 != null && right != null
                     ? horizontal( col1, right, right == palette ? 1.0 : 0.5 ) : null ;   // a lone palette keeps its width
        JComponent root = outerSplit != null ? outerSplit : col1 != null ? col1 : right ;

        for( StudioPanel p : visibility.visible() ) {
            if( staleTheme.remove( p ) ) SwingUtilities.updateComponentTreeUI( panels.get( p ) ) ;
        }
        body.removeAll() ;
        body.add( root, BorderLayout.CENTER ) ;
        body.revalidate() ;
        body.repaint() ;
        actions.showPanels( visibility ) ;
        SwingUtilities.invokeLater( this::sizeColumns ) ;   // divider positions need the new layout
    }

    /** Both panels in a top / bottom split, the one that is showing, or null for neither. */
    private JComponent pair( StudioPanel top, StudioPanel bottom ) {
        JComponent a = shown( top ), b = shown( bottom ) ;
        if( a != null && b != null ) {
            return vertical( a, b, top == StudioPanel.COLOUR_SPACE ? 1.0 : 0.55 ) ;   // the inspector keeps its height
        }
        return a != null ? a : b ;
    }

    private JComponent shown( StudioPanel p ) {
        return visibility.isVisible( p ) ? panels.get( p ) : null ;
    }

    /** True if the outer split's right side is the palette alone (image and mixing hidden). */
    private boolean outerHoldsPaletteOnly() {
        return outerSplit != null && outerSplit.getRightComponent() == panels.get( StudioPanel.PALETTE ) ;
    }

    /** Reads the sizes off the splits that are on screen; the others keep their last values. */
    private void rememberSizes() {
        double col1 = sizes.column1Fraction(), image = sizes.imageFraction() ;
        int    col3 = sizes.column3Width(),    insp  = sizes.inspectorHeight() ;
        if( outerSplit != null && outerSplit.getWidth() > 0 ) {
            if( outerHoldsPaletteOnly() ) col3 = outerSplit.getWidth() - outerSplit.getDividerLocation() - outerSplit.getDividerSize() ;
            else                          col1 = (double) outerSplit.getDividerLocation() / outerSplit.getWidth() ;
        }
        if( innerSplit != null && innerSplit.getWidth() > 0 ) {
            col3 = innerSplit.getWidth() - innerSplit.getDividerLocation() - innerSplit.getDividerSize() ;
        }
        if( col1Split != null && col1Split.getHeight() > 0 ) {
            insp = col1Split.getHeight() - col1Split.getDividerLocation() - col1Split.getDividerSize() ;
        }
        if( col2Split != null && col2Split.getHeight() > 0 ) {
            image = (double) col2Split.getDividerLocation() / col2Split.getHeight() ;
        }
        sizes = new Sizes( col1, col3, insp, image ) ;
    }

    /** Gives the palette more (or less) of its row, for its physical view; the mixing pane keeps a usable width. */
    private void widenPalette( int by ) {
        rememberSizes() ;
        int row  = innerSplit != null ? innerSplit.getWidth() : outerHoldsPaletteOnly() ? outerSplit.getWidth() : 0 ;
        int most = row > 0 ? Math.max( COL3_WIDTH, row - MIXING_KEEPS ) : Integer.MAX_VALUE ;
        sizes = new Sizes( sizes.column1Fraction(), Math.max( COL3_WIDTH, Math.min( most, sizes.column3Width() + by ) ),
                           sizes.inspectorHeight(), sizes.imageFraction() ) ;
        sizeColumns() ;
    }

    /** Puts the remembered sizes (from the session, or the defaults) on the splits that are showing. */
    private void sizeColumns() {
        // Lay out after each step, so the next split sees its final size
        if( outerSplit != null ) {
            int w = outerSplit.getWidth() ;
            outerSplit.setDividerLocation( outerHoldsPaletteOnly()
                                           ? Math.max( 200, w - sizes.column3Width() - outerSplit.getDividerSize() )
                                           : (int)( w * sizes.column1Fraction() ) ) ;
            outerSplit.validate() ;
        }
        if( col2Split != null ) {
            col2Split.setDividerLocation( sizes.imageFraction() ) ;
            col2Split.validate() ;
        }
        if( innerSplit != null ) {
            innerSplit.setDividerLocation( Math.max( 200, innerSplit.getWidth() - sizes.column3Width() - innerSplit.getDividerSize() ) ) ;
            innerSplit.validate() ;
        }
        if( col1Split != null ) {
            col1Split.setDividerLocation( Math.max( 200, col1Split.getHeight() - sizes.inspectorHeight() - col1Split.getDividerSize() ) ) ;
        }
    }

    private static JSplitPane horizontal( JComponent left, JComponent right, double resizeWeight ) {
        return split( JSplitPane.HORIZONTAL_SPLIT, left, right, resizeWeight ) ;
    }

    private static JSplitPane vertical( JComponent top, JComponent bottom, double resizeWeight ) {
        return split( JSplitPane.VERTICAL_SPLIT, top, bottom, resizeWeight ) ;
    }

    private static JSplitPane split( int orientation, JComponent a, JComponent b, double resizeWeight ) {
        JSplitPane sp = new JSplitPane( orientation, true, a, b ) ;
        sp.setResizeWeight( resizeWeight ) ;
        sp.setBorder( null ) ;
        sp.setDividerSize( 8 ) ;
        return sp ;
    }
}
