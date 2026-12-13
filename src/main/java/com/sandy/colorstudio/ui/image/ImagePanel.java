package com.sandy.colorstudio.ui.image;

import com.sandy.colorstudio.ui.common.Prefs ;
import com.sandy.colorstudio.ui.common.Icons ;
import com.sandy.colorstudio.ui.common.LatestTask ;
import com.sandy.colorstudio.ui.common.Icons.Glyph ;
import com.formdev.flatlaf.FlatClientProperties ;
import com.sandy.colorstudio.image.ImageDocument ;
import com.sandy.colorstudio.model.ImageState ;
import com.sandy.colorstudio.model.StudioModel ;
import com.sandy.colorstudio.model.event.ModelEvent ;
import com.sandy.colorstudio.ui.StudioFrame ;
import com.sandy.colorstudio.ui.common.SectionPanel ;
import com.sandy.colorstudio.ui.image.tools.CanvasTool ;
import com.sandy.colorstudio.ui.image.tools.CropTool ;
import com.sandy.colorstudio.ui.image.tools.EyedropperTool ;
import com.sandy.colorstudio.ui.image.tools.PanTool ;
import com.sandy.colorstudio.ui.image.tools.RegionTool ;
import com.sandy.colorstudio.image.pipeline.ImageOp ;
import com.sandy.colorstudio.image.pipeline.Pipeline ;
import com.sandy.colorstudio.image.region.Region ;
import com.sandy.colorstudio.image.filter.LineSketch ;
import com.sandy.colorstudio.image.filter.ValueStudy ;
import com.sandy.colorstudio.ui.image.tools.ZoomTool ;

import javax.imageio.ImageIO ;
import javax.swing.AbstractAction ;
import javax.swing.Action ;
import javax.swing.BorderFactory ;
import javax.swing.Box ;
import javax.swing.BoxLayout ;
import javax.swing.ButtonGroup ;
import javax.swing.JButton ;
import javax.swing.JCheckBox ;
import javax.swing.JCheckBoxMenuItem ;
import javax.swing.JComponent ;
import javax.swing.JFileChooser ;
import javax.swing.JLabel ;
import javax.swing.JMenu ;
import javax.swing.JOptionPane ;
import javax.swing.JPanel ;
import javax.swing.JRadioButtonMenuItem ;
import javax.swing.JScrollPane ;
import javax.swing.JToggleButton ;
import javax.swing.KeyStroke ;
import javax.swing.SwingConstants ;
import javax.swing.TransferHandler ;
import javax.swing.UIManager ;
import javax.swing.filechooser.FileNameExtensionFilter ;
import java.awt.BorderLayout ;
import java.awt.CardLayout ;
import java.awt.Component ;
import java.awt.Dimension ;
import java.awt.GridBagLayout ;
import java.awt.Toolkit ;
import java.awt.datatransfer.DataFlavor ;
import java.awt.event.ActionEvent ;
import java.awt.event.ComponentAdapter ;
import java.awt.event.ComponentEvent ;
import java.awt.event.InputEvent ;
import java.awt.event.KeyEvent ;
import java.awt.image.BufferedImage ;
import java.io.File ;
import java.util.ArrayList ;
import java.util.List ;
import java.util.Locale ;
import java.util.function.Consumer ;
import java.util.prefs.Preferences ;

/**
 * Column 2, top, at its full width: the reference image. A tool rail (Pick, Pan, Zoom, Crop,
 * Blur / pixelate region, Select region, then the Value study, Value view
 * and Grid toggles), the image in a scroll pane (centred when it is smaller
 * than the view), the tool control panel between the rail and the image (titled, collapsible sections
 * for the active tool's settings, if it has any, and for the value study and
 * line sketch and grid while they are on; hidden when there are none), and the
 * sample readout.
 * The image shown is the result of its operations (crop, blurs,
 * pixelation), rendered in the background when they change; each operation
 * is an undo step of the image's own history.
 * The grid's columns, rows and colour are app preferences, set in its section of the tool panel;
 * so are the crop tool's preset aspect ratios, set with Crop options….
 * While the crop tool is active the canvas shows the whole file, with the
 * crop rectangle over it; otherwise it shows the (logically) cropped image.
 * Loads images in the background, from Open image…, a dropped file or a
 * session. Save image, Save image as… and Export image… write the raster
 * being shown (the image, its value view or a value study). The grid and
 * perspective guides are an overlay, never saved; Export image… can draw
 * them into its copy ("Include guides", offered while they show).
 *
 * Its commands also make up the Image menu ({@link #buildMenu()}).
 */
public class ImagePanel extends SectionPanel {

    private static final String PREF_LAST_DIR       = "imageDir" ;
    private static final String PREF_EXPORT_GUIDES  = "exportGuides" ;

    private static final String CARD_EMPTY   = "empty" ;
    private static final String CARD_LOADING = "loading" ;
    private static final String CARD_IMAGE   = "image" ;

    private final StudioModel model ;
    private final Preferences prefs = Preferences.userNodeForPackage( ImagePanel.class ) ;

    private final ImageCanvas canvas = new ImageCanvas() ;
    private final JScrollPane scroll = new JScrollPane( canvas ) ;
    private final CardLayout  cards  = new CardLayout() ;
    private final JPanel      body   = new JPanel( cards ) ;
    private final JLabel      loadingLabel = new JLabel( "", SwingConstants.CENTER ) ;
    private final JLabel      zoomLabel    = new JLabel( "—" ) ;

    private final CanvasTool     pan, zoom, pick ;
    private final CropTool       crop ;
    private final RegionTool     regionTool, selectTool ;
    private final OperationsControls  opsBar ;
    private final ToolControlPanel    controlPanel ;   // the settings of the active tool and the views that are on
    private       List<CropRatios.Ratio> cropRatios ;   // app preferences
    private       CanvasTool     activeTool ;
    private final ValueStudyControls  study ;     // on/off and the number of values are in the model's ImageState
    private final LineSketchControls  sketchBar ; // on/off and the detail are in the model's ImageState
    private       GridOptions    gridOptions ;   // app preferences; whether the grid shows is in the model's ImageState
    private final GridControls   gridControls ;  // the Grid section of the tool control panel, while the grid is on
    private final PerspectiveController perspective ;   // the guides, their options and the points found


    private final Action openAction, closeAction, valueAction ;
    private final Action saveAction, saveAsAction, exportAction, extractAction ;
    private final Action zoomInAction, zoomOutAction, fitAction ;
    private final Action panAction, zoomToolAction, pickAction, studyAction, gridAction, gridOptionsAction ;
    private final Action cropAction, cropOptionsAction, sketchAction, perspectiveAction ;
    private final Action regionToolAction, selectToolAction ;
    private final Action applyBlurAction, applyPixelateAction, clearSelectionAction, resetOpsAction ;
    private final Action imageUndoAction, imageRedoAction, imageUndoAllAction ;

    private final List<Consumer<String>> statusListeners = new ArrayList<>() ;

    // Background jobs, each keyed by what it makes
    private final LatestTask<ImageDocument> loadTask   = new LatestTask<>( true ) ;    // by file
    private final LatestTask<ImageDocument> renderTask = new LatestTask<>( false ) ;   // applying the operations, by pipeline
    private final LatestTask<BufferedImage> valueTask  = new LatestTask<>( false ) ;
    private final LatestTask<ValueStudy>    studyTask  = new LatestTask<>( false ) ;
    private final LatestTask<BufferedImage> sketchTask = new LatestTask<>( false ) ;
    private final LatestTask<byte[]>        outlineTask = new LatestTask<>( true ) ;
    private final LatestTask<Void>          saveTask   = new LatestTask<>( false ) ;
    private BufferedImage                   sketchComposite ;   // the last sketch drawn over a background, and from what
    private String                          sketchCompositeKey ;
    private String                          outlineKey ;        // what the value-study overlay shows, or is being made for

    /** Zoom and centre to show once the image has loaded (from a session); zoom 0 = fit. */
    private double[] pendingView ;

    public ImagePanel( StudioModel model ) {
        super( "Image" ) ;
        this.model = model ;

        pan  = new PanTool() ;
        zoom = new ZoomTool() ;
        pick = new EyedropperTool( model ) ;
        controlPanel = new ToolControlPanel( prefs ) ;
        study = new ValueStudyControls( prefs, this::studyLevelsChosen ) ;
        gridOptions = GridOptions.load( prefs ) ;
        gridControls = new GridControls( gridOptions, this::gridOptionsChanged ) ;
        perspective = new PerspectiveController( new PerspectiveController.Host() {
            @Override public ImageDocument document()   { return model.getImageDocument().orElse( null ) ; }
            @Override public boolean cropping()         { return ImagePanel.this.cropping() ; }
            @Override public void status( String msg )  { ImagePanel.this.status( msg ) ; }
        }, canvas, prefs ) ;
        sketchBar   = new LineSketchControls( prefs, this::sketchDetailChosen, this::refreshShown ) ;
        cropRatios  = CropRatios.load( prefs ) ;
        crop = new CropTool( new CropTool.Host() {
            @Override public void applyCrop( java.awt.Rectangle r, boolean toFile ) { ImagePanel.this.applyCrop( r, toFile ) ; }
            @Override public void editCropRatios()                                  { ImagePanel.this.editCropRatios() ; }
            @Override public void cancelCrop()                                      { selectTool( pick ) ; }
        }, cropRatios ) ;
        crop.setGrid( gridOptions ) ;

        applyBlurAction     = action( "Blur", Glyph.BLUR, null, "Blur the selected region, or the whole image with none, by the σ set here",
                                      this::applyBlur ) ;
        applyPixelateAction = action( "Pixelate", Glyph.PIXELATE, null, "Pixelate the selected region, or the whole image with none, "
                                      + "in blocks of the size set here", this::applyPixelate ) ;
        clearSelectionAction = action( "Clear selection", Glyph.CLEAR_SELECTION, null, "Select nothing: Blur and Pixelate then apply to the whole image",
                                       () -> model.setImageSelection( null ) ) ;
        resetOpsAction  = action( "Reset operations", Glyph.RESET, null, "Take off every blur and pixelation (the crop stays; undoable)",
                                  model::resetImageOps ) ;
        imageUndoAction = action( "Undo image operation", Glyph.UNDO, null, null, () -> {
            model.setUndoTarget( StudioModel.UndoTarget.IMAGE ) ;
            model.getImageCommands().undo() ;
        } ) ;
        imageRedoAction = action( "Redo image operation", Glyph.REDO, null, null, () -> {
            model.setUndoTarget( StudioModel.UndoTarget.IMAGE ) ;
            model.getImageCommands().redo() ;
        } ) ;
        imageUndoAllAction = action( "Undo all image operations", Glyph.UNDO_ALL, null,
                                     "Undo every step on the image, back to how it was opened (Redo steps forward again)", () -> {
            model.setUndoTarget( StudioModel.UndoTarget.IMAGE ) ;
            while( model.getImageCommands().canUndo() ) model.getImageCommands().undo() ;
        } ) ;
        opsBar = new OperationsControls( prefs, imageUndoAction, imageRedoAction, imageUndoAllAction,
                                    model::adjustBlur, model::adjustPixelate ) ;
        RegionTool.Host regions = this::regionDrawn ;
        regionTool   = new RegionTool( RegionTool.Kind.OPERATE, regions, opsBar::component ) ;
        selectTool   = new RegionTool( RegionTool.Kind.SELECT,  regions, opsBar::component ) ;

        int menu = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx() ;
        openAction    = action( "Open image…", Glyph.OPEN_IMAGE, KeyStroke.getKeyStroke( KeyEvent.VK_I, menu | InputEvent.SHIFT_DOWN_MASK ),
                                "Open a reference photo (or drop an image file on this panel)", this::chooseImage ) ;
        closeAction   = action( "Close image", Glyph.CLOSE, null, "Take the image out of the session", model::clearImage ) ;
        saveAction    = action( "Save image", Glyph.SAVE, null, "Write the image as shown (e.g. the value study) over its file", this::saveImage ) ;
        saveAsAction  = action( "Save image as…", Glyph.SAVE_AS, null, "Write the image as shown to a new file and use that file from now on", this::saveImageAs ) ;
        exportAction  = action( "Export image…", Glyph.EXPORT, null, "Write a copy of the image as shown; the image in use doesn't change", this::exportImage ) ;
        extractAction = action( "Extract palette…", Glyph.EXTRACT_PALETTE, null,
                                "Find the supply paints that best mix the image's main colours, then add them to "
                                + "the active palette or another open one, or open a new palette with them", this::extractPalette ) ;
        valueAction   = action( "Value view", Glyph.VALUE, null, "Show the image in greys of the same lightness; samples keep their colour",
                                () -> model.setValueView( !model.getImageState().map( ImageState::valueView ).orElse( false ) ) ) ;
        zoomInAction  = action( "Zoom in", Glyph.ZOOM_IN, KeyStroke.getKeyStroke( KeyEvent.VK_EQUALS, menu ), null, () -> canvas.zoomStep( +1 ) ) ;
        zoomOutAction = action( "Zoom out", Glyph.ZOOM_OUT, KeyStroke.getKeyStroke( KeyEvent.VK_MINUS, menu ),  null, () -> canvas.zoomStep( -1 ) ) ;
        fitAction     = action( "Fit", Glyph.FIT, KeyStroke.getKeyStroke( KeyEvent.VK_0, menu ),      "Fit the whole image in the view", canvas::fitToView ) ;
        panAction      = toolAction( pan, Glyph.PAN ) ;
        zoomToolAction = toolAction( zoom, Glyph.SEARCH ) ;
        pickAction     = toolAction( pick, Glyph.EYEDROPPER ) ;
        cropAction     = toolAction( crop, Glyph.CROP ) ;
        regionToolAction   = toolAction( regionTool, Glyph.BLUR_REGION ) ;
        selectToolAction   = toolAction( selectTool, Glyph.LASSO ) ;
        cropOptionsAction = action( "Crop options…", null, null, "Add, remove or reorder the crop tool's preset aspect ratios",
                                    this::editCropRatios ) ;
        studyAction    = action( "Value study", Glyph.VALUE_STUDY, null,
                                 "Show the image in a few values (dark, midtone, light…), each the median colour of its group; "
                                 + "works with any tool", () -> model.setValueStudy( studyOn() ? 0 : study.levels() ) ) ;
        gridAction     = action( "Grid", Glyph.GRID, KeyStroke.getKeyStroke( KeyEvent.VK_G, menu | InputEvent.SHIFT_DOWN_MASK ),
                                 "Draw evenly spaced lines over the image, for transferring a drawing; "
                                 + "set its columns, rows and colour in the tool panel. Not saved into the image", this::toggleGrid ) ;
        gridOptionsAction = action( "Grid options…", null, null, "Show the grid and its settings (columns, rows, colour) in the tool panel", this::editGridOptions ) ;
        perspectiveAction = action( "Perspective guides", Glyph.PERSPECTIVE, KeyStroke.getKeyStroke( KeyEvent.VK_P, menu | InputEvent.SHIFT_DOWN_MASK ),
                                    "Find the image's vanishing points and draw guide lines running to them, with the horizon; "
                                    + "set how many points and guides in the tool panel. Not saved into the image",
                                    this::togglePerspective ) ;
        perspectiveAction.putValue( Action.SELECTED_KEY, false ) ;
        studyAction.putValue( Action.SELECTED_KEY, false ) ;
        gridAction .putValue( Action.SELECTED_KEY, false ) ;
        valueAction.putValue( Action.SELECTED_KEY, false ) ;
        sketchAction = action( "Line sketch", Glyph.SKETCH, null,
                               "Show the image as line art; set how much detail in the tool panel (low: only the big shapes). "
                               + "Works with any tool; Save and Export write it",
                               () -> model.setLineSketch( sketchOn() ? 0 : sketchBar.detail() ) ) ;
        sketchAction.putValue( Action.SELECTED_KEY, false ) ;

        // Header: zoom controls, then open / close
        zoomLabel.putClientProperty( FlatClientProperties.STYLE_CLASS, "small" ) ;
        zoomLabel.setPreferredSize( new Dimension( 44, zoomLabel.getPreferredSize().height ) ) ;
        zoomLabel.setHorizontalAlignment( SwingConstants.CENTER ) ;

        addHeaderControl( small( zoomOutAction ) ) ;
        addHeaderControl( zoomLabel ) ;
        addHeaderControl( small( zoomInAction ) ) ;
        addHeaderControl( small( fitAction ) ) ;
        addHeaderControl( new JLabel( " " ) ) ;
        addHeaderControl( small( openAction ) ) ;
        addHeaderControl( small( saveAction ) ) ;
        addHeaderControl( small( saveAsAction ) ) ;
        addHeaderControl( small( exportAction ) ) ;
        addHeaderControl( small( extractAction ) ) ;
        addHeaderControl( small( closeAction ) ) ;

        body.add( emptyCard(), CARD_EMPTY ) ;
        loadingLabel.setForeground( UIManager.getColor( "Label.disabledForeground" ) ) ;
        body.add( loadingLabel, CARD_LOADING ) ;
        body.add( imageCard(), CARD_IMAGE ) ;
        setBody( body ) ;

        setTransferHandler( new FileDrop() ) ;
        canvas.setTransferHandler( getTransferHandler() ) ;
        canvas.addZoomListener( z -> zoomLabel.setText( Math.round( z * 100 ) + "%" ) ) ;
        study.setSelectionListener( this::refreshOutline ) ;
        canvas.setOverlayStyle( study.highlightStyle() ) ;
        study.setStyleListener( () -> canvas.setOverlayStyle( study.highlightStyle() ) ) ;
        scroll.getViewport().addComponentListener( new ComponentAdapter() {
            @Override
            public void componentResized( ComponentEvent e ) {
                canvas.viewResized() ;
            }
        } ) ;

        selectTool( pick ) ;
        showState( model.getImageState().orElse( null ), model.getImageDocument().orElse( null ) ) ;
        model.addListener( e -> {
            if( e instanceof ModelEvent.ImageChanged c ) showState( c.state(), c.document() ) ;
            else if( e instanceof ModelEvent.ImageSampleChanged s && !cropping() ) canvas.setSample( s.sample() ) ;
            else if( e instanceof ModelEvent.ImageSelectionChanged ) {
                opsBar.resetApplied() ;   // the sliders now act on another area
                showOperations() ;
            }
            else if( e instanceof ModelEvent.UndoStateChanged ) showOperations() ;
        } ) ;
    }

    /**
     * Puts the window's Maximize / Restore button at the end of the header.
     * Its icon and tooltip follow the action, which the window keeps up to date.
     */
    public void addMaximizeButton( Action maximize ) {
        JButton b = Icons.iconOnly( new JButton( maximize ), Glyph.MAXIMIZE ) ;
        b.setIcon( (javax.swing.Icon) maximize.getValue( Action.SMALL_ICON ) ) ;
        addHeaderControl( b ) ;
    }

    /** The Image menu: the same commands as the panel. */
    public JMenu buildMenu() {
        JMenu m = new JMenu( "Image" ) ;
        m.add( openAction ) ;
        m.add( saveAction ) ;
        m.add( saveAsAction ) ;
        m.add( exportAction ) ;
        m.add( closeAction ) ;
        m.addSeparator() ;
        m.add( extractAction ) ;
        m.addSeparator() ;
        ButtonGroup tools = new ButtonGroup() ;
        for( Action a : List.of( pickAction, panAction, zoomToolAction, cropAction,
                                 regionToolAction, selectToolAction ) ) {
            JRadioButtonMenuItem item = new JRadioButtonMenuItem( a ) ;
            tools.add( item ) ;
            m.add( item ) ;
        }
        m.add( new JCheckBoxMenuItem( studyAction ) ) ;
        m.add( new JCheckBoxMenuItem( valueAction ) ) ;
        m.add( new JCheckBoxMenuItem( sketchAction ) ) ;
        m.add( new JCheckBoxMenuItem( gridAction ) ) ;
        m.add( gridOptionsAction ) ;
        m.add( new JCheckBoxMenuItem( perspectiveAction ) ) ;
        m.add( cropOptionsAction ) ;
        m.addSeparator() ;
        m.add( applyBlurAction ) ;
        m.add( applyPixelateAction ) ;
        m.add( clearSelectionAction ) ;
        m.add( resetOpsAction ) ;
        m.add( imageUndoAllAction ) ;
        m.addSeparator() ;
        m.add( zoomInAction ) ;
        m.add( zoomOutAction ) ;
        m.add( fitAction ) ;
        return m ;
    }

    /** Called with a short message for the status bar (e.g. after an export). */
    public void addStatusListener( Consumer<String> l ) {
        statusListeners.add( l ) ;
    }

    private void status( String message ) {
        statusListeners.forEach( l -> l.accept( message ) ) ;
    }

    // ---------------- Session view (zoom and position) ----------------

    /** {zoom (0 = fitting), centre x, centre y} with the centre as fractions of the image; null with no image. */
    public double[] captureView() {
        if( model.getImageDocument().isEmpty() ) return pendingView ;
        double[] c = canvas.viewCentre() ;
        return new double[]{ canvas.isFitting() ? 0 : canvas.getZoom(), c[0], c[1] } ;
    }

    /** Shows the image at this zoom and centre, now or once it has loaded. */
    public void applyView( double zoomLevel, double cx, double cy ) {
        pendingView = new double[]{ zoomLevel, cx, cy } ;
        if( model.getImageDocument().isPresent() ) applyPendingView() ;
    }

    private void applyPendingView() {
        if( pendingView == null ) return ;
        double[] v = pendingView ;
        pendingView = null ;
        javax.swing.SwingUtilities.invokeLater( () -> canvas.showAt( v[0], v[1], v[2] ) ) ;
    }

    // ---------------- Model -> panel ----------------

    private void showState( ImageState state, ImageDocument doc ) {
        boolean has = state != null ;
        closeAction  .setEnabled( has ) ;
        studyAction  .setEnabled( has ) ;
        studyAction  .putValue( Action.SELECTED_KEY, has && state.studyOn() ) ;
        if( has && state.studyOn() ) study.setLevels( state.valueStudy() ) ;
        if( !has || !state.studyOn() ) studyTask.cancel() ;
        sketchAction .setEnabled( has ) ;
        sketchAction .putValue( Action.SELECTED_KEY, has && state.sketchOn() ) ;
        if( has && state.sketchOn() ) sketchBar.setDetail( state.lineSketch() ) ;
        if( ( !has || !state.sketchOn() ) && sketchTask.isRunning() ) {
            sketchTask.cancel() ;
            sketchBar.setWorking( false ) ;
        }
        gridAction   .setEnabled( has ) ;
        gridAction   .putValue( Action.SELECTED_KEY, has && state.grid() ) ;
        canvas.setGrid( has && state.grid() ? gridOptions : null ) ;
        perspectiveAction.setEnabled( doc != null ) ;
        perspectiveAction.putValue( Action.SELECTED_KEY, doc != null && perspective.isOn() ) ;
        updateOptionsBars() ;
        updateSaveActions() ;
        valueAction  .setEnabled( has ) ;
        valueAction  .putValue( Action.SELECTED_KEY, has && state.valueView() ) ;
        cropAction   .setEnabled( doc != null ) ;
        regionToolAction  .setEnabled( doc != null ) ;
        selectToolAction  .setEnabled( doc != null ) ;
        if( doc == null && cropping() ) selectTool( pick ) ;   // nothing to crop now
        if( doc == null && activeTool instanceof RegionTool ) selectTool( pick ) ;
        showOperations() ;
        startRender() ;
        zoomInAction .setEnabled( doc != null ) ;
        zoomOutAction.setEnabled( doc != null ) ;
        fitAction    .setEnabled( doc != null ) ;

        if( !has ) {
            cancelLoad() ;
            canvas.setDocument( null, null ) ;
            refreshOutline() ;
            setSubtitle( "" ) ;
            zoomLabel.setText( "—" ) ;
            cards.show( body, CARD_EMPTY ) ;
            perspective.refresh() ;
            return ;
        }
        if( doc == null ) {
            setSubtitle( state.path().getName() ) ;
            perspective.refresh() ;
            load( state.path() ) ;
            return ;
        }
        if( cropping() ) {   // the whole file, with the crop rectangle over it
            ImageDocument full = model.getFullImageDocument().orElse( doc ) ;
            setSubtitle( String.format( Locale.ROOT, "%s · %d × %d px · cropping", full.source().getName(), full.width(), full.height() ) ) ;
            canvas.setGrid( null ) ;
            canvas.setOrigin( 0, 0 ) ;
            canvas.setSelection( null ) ;
            canvas.setDocument( full, full.original() ) ;
            canvas.setSample( null ) ;
            updateSaveActions() ;
            cards.show( body, CARD_IMAGE ) ;
            refreshOutline() ;
            perspective.refresh() ;
            return ;
        }
        setSubtitle( String.format( Locale.ROOT, "%s · %d × %d px%s", doc.source().getName(), doc.width(), doc.height(),
                                    operationsNote( state ) ) ) ;
        ImageOp.Crop c = state.crop() ;
        canvas.setOrigin( c == null ? 0 : c.x(), c == null ? 0 : c.y() ) ;
        canvas.setSelection( model.getImageSelection().orElse( null ) ) ;
        canvas.setDocument( doc, shownImage( state, doc ) ) ;
        canvas.setSample( model.getImageSample().orElse( null ) ) ;
        updateSaveActions() ;
        cards.show( body, CARD_IMAGE ) ;
        applyPendingView() ;
        refreshOutline() ;
        perspective.refresh() ;
    }

    /** Shows what the image should look like now (after a tool, a setting or a background render changed it). */
    private void refreshShown() {
        ImageState    state = model.getImageState().orElse( null ) ;
        ImageDocument doc   = model.getImageDocument().orElse( null ) ;
        if( state == null || doc == null || canvas.getDocument() != doc ) return ;
        canvas.setShown( shownImage( state, doc ) ) ;
        updateSaveActions() ;
        refreshOutline() ;
    }

    // ---------------- Value study outlines ----------------

    /**
     * Marks, over the image, where the chosen value-study swatches are:
     * outlined and dotted, or with the rest of the image muted to light
     * greys, as the study's Highlight toggle says. The mask is made in
     * the background; the canvas draws it at screen resolution. Not part of
     * the image: Save and Export leave it out.
     */
    private void refreshOutline() {
        ImageState    state = model.getImageState().orElse( null ) ;
        ImageDocument doc   = model.getImageDocument().orElse( null ) ;
        java.util.Set<Integer> chosen = study.selectedGroups() ;
        if( state == null || doc == null || !state.studyOn() || chosen.isEmpty() || canvas.getDocument() != doc ) {
            outlineTask.cancel() ;
            outlineKey = null ;
            canvas.setOverlayMask( null ) ;
            return ;
        }
        ValueStudy vs = doc.valueStudyIfReady( state.valueStudy(), state.valueView() ).orElse( null ) ;
        if( vs == null ) return ;   // being made; this runs again when it is ready

        String key = System.identityHashCode( vs ) + "/" + chosen ;
        if( key.equals( outlineKey ) ) return ;
        outlineKey = key ;
        outlineTask.start( key, cancelled -> vs.mask( chosen, cancelled ), m -> {
            if( m != null ) canvas.setOverlayMask( m ) ;
        } ) ;
    }

    /**
     * What to draw: the value study while it is on, else the original
     * or the value view. Renders are made in the background the first time;
     * meanwhile what is on screen stays (or, for a new image, the original).
     */
    private BufferedImage shownImage( ImageState state, ImageDocument doc ) {
        if( state.sketchOn() ) return sketchImage( state, doc ) ;
        if( state.studyOn() ) return studyImage( state, doc ) ;
        return baseImage( state, doc ) ;
    }

    private BufferedImage studyImage( ImageState state, ImageDocument doc ) {
        int     levels = state.valueStudy() ;
        boolean grey   = state.valueView() ;
        ValueStudy ready = doc.valueStudyIfReady( levels, grey ).orElse( null ) ;
        if( ready != null ) {
            study.showGroups( ready.groups() ) ;
            return ready.image() ;
        }
        List<Object> key = List.of( doc, levels, grey ) ;
        if( !studyTask.isRunning( key ) ) {
            study.showGroups( null ) ;
            studyTask.start( key, cancelled -> doc.valueStudy( levels, grey, cancelled ).orElse( null ),
                             vs -> refreshShown(), e -> refreshShown() ) ;
        }
        BufferedImage now = canvas.getDocument() == doc ? canvas.getShown() : null ;
        return now != null ? now : baseImage( state, doc ) ;
    }

    /**
     * The line sketch (made in the background the first time at each
     * detail), over the faded image if its controls ask for it; meanwhile what
     * is on screen stays, with "Drawing…" showing.
     */
    private BufferedImage sketchImage( ImageState state, ImageDocument doc ) {
        int detail = state.lineSketch(), smoothness = sketchBar.smoothness() ;
        BufferedImage ready = doc.lineSketchIfReady( detail, smoothness ).orElse( null ) ;
        if( ready != null ) {
            sketchBar.setWorking( false ) ;
            if( !sketchBar.background() ) return ready ;
            BufferedImage back = underSketch( state, doc ) ;
            String key = System.identityHashCode( ready ) + "/" + System.identityHashCode( back ) + "/" + sketchBar.fade() ;
            if( !key.equals( sketchCompositeKey ) ) {
                sketchComposite    = LineSketch.overBackground( ready, back, sketchBar.fade() ) ;
                sketchCompositeKey = key ;
            }
            return sketchComposite ;
        }
        List<Object> key = List.of( doc, detail, smoothness ) ;
        if( !sketchTask.isRunning( key ) ) {
            sketchBar.setWorking( true ) ;
            Runnable drawn = () -> {
                sketchBar.setWorking( false ) ;
                refreshShown() ;
            } ;
            sketchTask.start( key, cancelled -> doc.lineSketch( detail, smoothness, cancelled ).orElse( null ),
                              img -> drawn.run(), e -> drawn.run() ) ;
        }
        BufferedImage now = canvas.getDocument() == doc ? canvas.getShown() : null ;
        return now != null ? now : doc.original() ;
    }

    /**
     * What the image would show without the sketch, to go behind it: the
     * value study while it is on, else the original or the value view. Any
     * of these still being made is started, and the original stands in
     * until it is ready (its worker redraws the image when done).
     */
    private BufferedImage underSketch( ImageState state, ImageDocument doc ) {
        if( state.studyOn() ) {
            boolean ready = doc.valueStudyIfReady( state.valueStudy(), state.valueView() ).isPresent() ;
            BufferedImage s = studyImage( state, doc ) ;   // shows its groups, or starts making it
            return ready ? s : baseImage( state, doc ) ;
        }
        return baseImage( state, doc ) ;
    }

    /** The original, or the value view (made in the background the first time). */
    private BufferedImage baseImage( ImageState state, ImageDocument doc ) {
        if( !state.valueView() ) return doc.original() ;
        BufferedImage v = doc.valueImageIfReady().orElse( null ) ;
        if( v != null ) return v ;
        if( !valueTask.isRunning( doc ) ) {
            valueTask.start( doc, cancelled -> doc.valueImage( cancelled ).orElse( null ),
                             img -> refreshShown(), e -> refreshShown() ) ;
        }
        return doc.original() ;   // until the value view is ready
    }

    // ---------------- Loading ----------------

    private void load( File file ) {
        if( loadTask.isRunning( file ) ) return ;
        cancelLoad() ;
        if( !file.isFile() ) {
            relink( file ) ;
            return ;
        }
        loadingLabel.setText( "Loading " + file.getName() + "…" ) ;
        cards.show( body, CARD_LOADING ) ;
        loadTask.start( file, cancelled -> ImageDocument.load( file ), model::imageLoaded, e -> {
            JOptionPane.showMessageDialog( this, "Could not open the image:\n" + e.getMessage(),
                                           StudioFrame.APP_NAME, JOptionPane.ERROR_MESSAGE ) ;
            model.clearImage() ;
        } ) ;
    }

    private void cancelLoad() {
        loadTask.cancel() ;
    }

    /** The image file is gone: offer to find it (keeping the sample and value view), or go on without it. */
    private void relink( File missing ) {
        cards.show( body, CARD_EMPTY ) ;
        Object[] options = { "Locate…", "Continue without it" } ;
        int answer = JOptionPane.showOptionDialog( this,
                "The image " + missing.getName() + " can't be found at\n" + missing.getParent()
                + "\nIt may have been moved or renamed.",
                "Image not found", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE, null, options, options[0] ) ;
        if( answer == 0 ) {
            JFileChooser chooser = chooser( "Locate " + missing.getName() ) ;
            if( chooser.showOpenDialog( this ) == JFileChooser.APPROVE_OPTION ) {
                File f = chooser.getSelectedFile() ;
                rememberDir( f ) ;
                ImageState s = model.getImageState().orElse( null ) ;
                model.restoreImage( s != null ? s.withPath( f ) : new ImageState( f, false, null ) ) ;
                return ;
            }
        }
        model.clearImage() ;
    }

    private void chooseImage() {
        JFileChooser chooser = chooser( "Open image" ) ;
        if( chooser.showOpenDialog( this ) != JFileChooser.APPROVE_OPTION ) return ;
        File f = chooser.getSelectedFile() ;
        rememberDir( f ) ;
        model.openImage( f ) ;
    }

    private JFileChooser chooser( String title ) {
        JFileChooser chooser = new JFileChooser( lastDir() ) ;
        chooser.setDialogTitle( title ) ;
        chooser.setFileFilter( new FileNameExtensionFilter( "Images", ImageIO.getReaderFileSuffixes() ) ) ;
        return chooser ;
    }

    private File lastDir() {
        return Prefs.lastDir( prefs, PREF_LAST_DIR ) ;
    }

    private void rememberDir( File f ) {
        Prefs.rememberDir( prefs, PREF_LAST_DIR, f ) ;
    }

    // ---------------- Building ----------------

    private JComponent emptyCard() {
        JPanel p = new JPanel( new GridBagLayout() ) ;
        JPanel inner = new JPanel() ;
        inner.setOpaque( false ) ;
        inner.setLayout( new BoxLayout( inner, BoxLayout.Y_AXIS ) ) ;
        JLabel hint = new JLabel( "Drop a photo here, or open one" ) ;
        hint.setForeground( UIManager.getColor( "Label.disabledForeground" ) ) ;
        hint.setAlignmentX( Component.CENTER_ALIGNMENT ) ;
        JButton open = Icons.iconOnly( new JButton( openAction ), Glyph.OPEN_IMAGE ) ;
        open.setIcon( Icons.of( Glyph.OPEN_IMAGE, 28 ) ) ;
        open.setAlignmentX( Component.CENTER_ALIGNMENT ) ;
        inner.add( hint ) ;
        inner.add( Box.createVerticalStrut( 8 ) ) ;
        inner.add( open ) ;
        p.add( inner ) ;
        return p ;
    }

    private JComponent imageCard() {
        JPanel rail = new JPanel() ;
        rail.setLayout( new BoxLayout( rail, BoxLayout.Y_AXIS ) ) ;
        rail.setBorder( BorderFactory.createEmptyBorder( 6, 6, 6, 4 ) ) ;
        ButtonGroup group = new ButtonGroup() ;
        for( Action a : List.of( pickAction, panAction, zoomToolAction, cropAction,
                                 regionToolAction, selectToolAction ) ) {
            JToggleButton b = railButton( a ) ;
            group.add( b ) ;
            rail.add( b ) ;
            rail.add( Box.createVerticalStrut( 4 ) ) ;
        }
        rail.add( Box.createVerticalStrut( 8 ) ) ;
        rail.add( railButton( studyAction ) ) ;
        rail.add( Box.createVerticalStrut( 4 ) ) ;
        rail.add( railButton( valueAction ) ) ;
        rail.add( Box.createVerticalStrut( 4 ) ) ;
        rail.add( railButton( sketchAction ) ) ;
        rail.add( Box.createVerticalStrut( 4 ) ) ;
        rail.add( railButton( gridAction ) ) ;
        rail.add( Box.createVerticalStrut( 4 ) ) ;
        rail.add( railButton( perspectiveAction ) ) ;
        rail.add( Box.createVerticalGlue() ) ;

        scroll.setBorder( BorderFactory.createEmptyBorder() ) ;
        scroll.getViewport().setScrollMode( javax.swing.JViewport.BLIT_SCROLL_MODE ) ;

        // The rail, the tool control panel beside it (hidden while it has no sections), then the image
        JPanel west = new JPanel( new BorderLayout() ) ;
        west.add( rail, BorderLayout.WEST ) ;
        west.add( controlPanel.component(), BorderLayout.EAST ) ;

        JPanel p = new JPanel( new BorderLayout() ) ;
        p.add( west, BorderLayout.WEST ) ;
        p.add( scroll, BorderLayout.CENTER ) ;
        SampleReadout readout = new SampleReadout( model ) ;
        readout.setBorder( BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder( 1, 0, 0, 0, UIManager.getColor( "Component.borderColor" ) ),
                readout.getBorder() ) ) ;
        p.add( readout, BorderLayout.SOUTH ) ;
        return p ;
    }

    private static JToggleButton railButton( Action a ) {
        JToggleButton b = Icons.iconOnly( new JToggleButton( a ), Icons.glyphOf( a ) ) ;
        b.setAlignmentX( Component.CENTER_ALIGNMENT ) ;
        Dimension d = new Dimension( 30, 30 ) ;
        b.setPreferredSize( d ) ;
        b.setMaximumSize( d ) ;
        return b ;
    }

    private static JButton small( Action a ) {
        return Icons.iconOnly( new JButton( a ), Icons.glyphOf( a ) ) ;
    }

    private Action toolAction( CanvasTool tool, Glyph glyph ) {
        Action a = action( tool.name(), glyph, null, tool.tooltip(), () -> selectTool( tool ) ) ;
        a.putValue( Action.SELECTED_KEY, false ) ;
        return a ;
    }

    private void selectTool( CanvasTool tool ) {
        boolean wasCropping = cropping() ;
        activeTool = tool ;
        canvas.setTool( tool ) ;
        panAction     .putValue( Action.SELECTED_KEY, tool == pan ) ;
        zoomToolAction.putValue( Action.SELECTED_KEY, tool == zoom ) ;
        pickAction    .putValue( Action.SELECTED_KEY, tool == pick ) ;
        cropAction    .putValue( Action.SELECTED_KEY, tool == crop ) ;
        regionToolAction  .putValue( Action.SELECTED_KEY, tool == regionTool ) ;
        selectToolAction  .putValue( Action.SELECTED_KEY, tool == selectTool ) ;
        if( tool == crop ) beginCrop() ;
        if( wasCropping != cropping() ) {   // the canvas changes between the whole file and the cropped image
            showState( model.getImageState().orElse( null ), model.getImageDocument().orElse( null ) ) ;
        }
        updateOptionsBars() ;
    }

    /** A number of values was picked in the study's controls. */
    private void studyLevelsChosen() {
        if( studyOn() ) model.setValueStudy( study.levels() ) ;
    }

    private void toggleGrid() {
        model.getImageState().ifPresent( s -> model.setImageGrid( !s.grid() ) ) ;
    }

    // ---------------- Crop ----------------

    /** True while the crop tool is active: the canvas shows the whole file. */
    private boolean cropping() {
        return crop != null && activeTool == crop ;
    }

    /** Starts the crop tool from the current crop (or the whole image), over the whole file. */
    private void beginCrop() {
        ImageDocument full = model.getFullImageDocument().orElse( null ) ;
        ImageState    s    = model.getImageState().orElse( null ) ;
        if( full == null || s == null ) return ;
        ImageOp.Crop c = s.crop() ;
        crop.begin( full.width(), full.height(),
                    c == null ? null : new java.awt.Rectangle( c.x(), c.y(), c.width(), c.height() ) ) ;
        canvas.repaint() ;
    }

    /**
     * The crop tool's Crop: crops the image logically (the session keeps the
     * rectangle; the file is unchanged) or, with Apply to file, writes the
     * cropped pixels over the file (after asking), which then becomes the
     * image, uncropped. Either way, back to Pick.
     */
    private void applyCrop( java.awt.Rectangle r, boolean toFile ) {
        ImageDocument full = model.getFullImageDocument().orElse( null ) ;
        if( full == null || model.getImageState().isEmpty() ) return ;
        ImageOp.Crop c = new ImageOp.Crop( r.x, r.y, r.width, r.height ) ;
        boolean whole = c.isWhole( full.width(), full.height() ) ;
        if( !toFile || whole ) {
            model.setImageCrop( whole ? null : c ) ;
            selectTool( pick ) ;
            String msg = whole ? "Showing the whole image" : "Cropped to " + r.width + " × " + r.height + " px (the file is unchanged)" ;
            status( msg ) ;
            return ;
        }
        File file = full.source() ;
        if( ImageDocument.formatFor( file ) != null ) {
            Object[] options = { "Crop file", "Cancel" } ;
            int answer = JOptionPane.showOptionDialog( this,
                    "Crop " + file.getName() + " to " + r.width + " × " + r.height + " px?\n"
                    + "The file is overwritten with the cropped original; this can't be undone.\n"
                    + "(Untick Apply to file to crop only in this session.)"
                    + ( model.getImageState().get().pipeline().changesPixels()
                        ? "\nBlurs and pixelation are not written: they stay as operations on the cropped file." : "" ),
                    "Crop image file", JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE, null, options, options[1] ) ;
            if( answer != 0 ) return ;
        }
        else {   // e.g. a .tif: can be read but not written
            file = chooseTarget( "Save cropped image as", full ) ;
            if( file == null ) return ;
        }
        BufferedImage raster = full.cropped( r.x, r.y, r.width, r.height ).original() ;
        Pipeline keep = model.getImageState().get().pipeline().withCrop( c ).afterCropApplied() ;   // the blurs stay on the same pixels
        selectTool( pick ) ;
        write( raster, file, keep ) ;
    }

    /** Crop options…: OK keeps the ratios as app preferences and shows them in the crop tool. */
    private void editCropRatios() {
        List<CropRatios.Ratio> chosen = CropOptionsDialog.show( this, cropRatios ) ;
        if( chosen == null ) return ;
        cropRatios = chosen ;
        CropRatios.save( prefs, chosen ) ;
        crop.setRatios( chosen ) ;
    }

    /** Grid options…: turns the grid on if it is off, and opens its section in the tool panel. */
    private void editGridOptions() {
        model.getImageState().ifPresent( s -> {
            if( !s.grid() ) model.setImageGrid( true ) ;
        } ) ;
        controlPanel.reopen( "grid" ) ;
    }

    /** The grid's section changed its options: shown at once (on the image and the crop rectangle) and kept. */
    private void gridOptionsChanged( GridOptions o ) {
        gridOptions = o ;
        gridOptions.save( prefs ) ;
        crop.setGrid( o ) ;
        if( !cropping() && model.getImageState().map( ImageState::grid ).orElse( false ) ) canvas.setGrid( o ) ;
    }

    // ---------------- Perspective guides ----------------

    private void togglePerspective() {
        if( model.getImageDocument().isEmpty() ) return ;
        boolean on = !perspective.isOn() ;
        perspectiveAction.putValue( Action.SELECTED_KEY, on ) ;
        if( on ) controlPanel.reopen( "perspective" ) ;
        perspective.setOn( on ) ;
        updateOptionsBars() ;
    }

    /** A detail was chosen in the line sketch's controls. */
    private void sketchDetailChosen() {
        if( sketchOn() ) model.setLineSketch( sketchBar.detail() ) ;
    }

    /** True if the grid is showing (a view: it works with any tool). */
    private boolean gridOn() {
        return model.getImageState().map( ImageState::grid ).orElse( false ) ;
    }

    /** True if the line sketch is on (a view, like the value study: it works with any tool). */
    private boolean sketchOn() {
        return model.getImageState().map( ImageState::sketchOn ).orElse( false ) ;
    }

    /** True if the value study is on (it is a view, like the value view, so it works with any tool). */
    private boolean studyOn() {
        return model.getImageState().map( ImageState::studyOn ).orElse( false ) ;
    }

    /**
     * The tool control panel's sections: the active tool's (if it has
     * settings), then the value study's and the line sketch's while they are
     * on (the sketch isn't shown while cropping).
     */
    private void updateOptionsBars() {
        List<ToolControlPanel.Section> sections = new ArrayList<>() ;
        JComponent toolControls = activeTool == null ? null : activeTool.controls() ;
        if( toolControls != null ) {
            boolean ops = activeTool == regionTool || activeTool == selectTool ;
            sections.add( ops ? new ToolControlPanel.Section( "operations", "Blur / pixelate", Glyph.BLUR_REGION, toolControls )
                              : new ToolControlPanel.Section( "tool:" + activeTool.name(), activeTool.name(),
                                                              activeTool == crop ? Glyph.CROP : null, toolControls ) ) ;
        }
        if( studyOn() ) sections.add( new ToolControlPanel.Section( "study", "Value study", Glyph.VALUE_STUDY, study.component() ) ) ;
        if( sketchOn() && !cropping() ) sections.add( new ToolControlPanel.Section( "sketch", "Line sketch", Glyph.SKETCH, sketchBar.component() ) ) ;
        if( gridOn() ) sections.add( new ToolControlPanel.Section( "grid", "Grid", Glyph.GRID, gridControls.component() ) ) ;
        if( perspective.isOn() && model.getImageDocument().isPresent() && !cropping() ) {
            sections.add( new ToolControlPanel.Section( "perspective", "Perspective", Glyph.PERSPECTIVE, perspective.component() ) ) ;
        }
        controlPanel.show( sections ) ;
    }

    // ---------------- Operations ----------------

    private void applyBlur()     { model.blurImage( opsBar.sigma() ) ; }
    private void applyPixelate() { model.pixelateImage( opsBar.block() ) ; }

    /** A region tool finished a region (or, for Select region, a click: null). */
    private void regionDrawn( RegionTool.Kind kind, Region r ) {
        switch( kind ) {
            case OPERATE:   // the region becomes the selection, so the sliders then adjust it; a click clears it
                model.setImageSelection( r ) ;
                if( r == null ) break ;
                if( opsBar.mode() == OperationsControls.Mode.BLUR ) {
                    if( opsBar.sigma() > 0 ) model.adjustBlur( opsBar.sigma() ) ;
                    else status( "Selected; move the Blur slider to blur it" ) ;
                }
                else if( opsBar.block() > 1 ) model.adjustPixelate( opsBar.block() ) ;
                else status( "Selected; move the Pixelate slider to pixelate it" ) ;
                break ;
            default:
                model.setImageSelection( r ) ;
        }
    }

    /** E.g. " (cropped, 2 operations) · rendering…" for the header. */
    private String operationsNote( ImageState state ) {
        Pipeline p = state.pipeline() ;
        int n = p.pixelOps().size() ;
        List<String> parts = new ArrayList<>() ;
        if( p.crop() != null ) parts.add( "cropped" ) ;
        if( n > 0 ) parts.add( n + ( n == 1 ? " operation" : " operations" ) ) ;
        String note = parts.isEmpty() ? "" : " (" + String.join( ", ", parts ) + ")" ;
        return model.getPendingRender().isPresent() ? note + " · rendering…" : note ;
    }

    /** Brings the Blur / pixelate controls, the selection outline and the operation commands in step with the model. */
    private void showOperations() {
        ImageState    state = model.getImageState().orElse( null ) ;
        boolean       ready = state != null && model.getImageDocument().isPresent() ;
        Region        sel   = model.getImageSelection().orElse( null ) ;
        Pipeline      p     = state == null ? Pipeline.EMPTY : state.pipeline() ;
        opsBar.setImageReady( ready ) ;
        opsBar.setSelection( sel != null ) ;
        applyBlurAction    .setEnabled( ready ) ;
        applyPixelateAction.setEnabled( ready ) ;
        clearSelectionAction.setEnabled( sel != null ) ;
        resetOpsAction.setEnabled( p.changesPixels() ) ;
        var undo = model.getImageCommands() ;
        imageUndoAction.setEnabled( undo.canUndo() ) ;
        imageRedoAction.setEnabled( undo.canRedo() ) ;
        imageUndoAllAction.setEnabled( undo.canUndo() ) ;
        var st = undo.currentState() ;
        imageUndoAction.putValue( Action.SHORT_DESCRIPTION, st.canUndo() ? st.undoName() : "Nothing to undo on the image" ) ;
        imageRedoAction.putValue( Action.SHORT_DESCRIPTION, st.canRedo() ? st.redoName() : "Nothing to redo on the image" ) ;
        if( !cropping() ) canvas.setSelection( sel ) ;
    }

    /**
     * Applies the image's operations in the background if the pixels shown
     * aren't their result yet; a newer change cancels a render under way.
     * The model takes the result only if it is still what is wanted.
     */
    private void startRender() {
        Pipeline      want = model.getPendingRender().orElse( null ) ;
        ImageDocument full = model.getFullImageDocument().orElse( null ) ;
        if( want == null || full == null ) {
            renderTask.cancel() ;
            return ;
        }
        if( renderTask.isRunning( want ) ) return ;
        renderTask.start( want, cancelled -> full.render( want, cancelled ).orElse( null ),
                          d -> {
                              if( d != null && model.getFullImageDocument().orElse( null ) == full ) model.imageRendered( want, d ) ;
                          },
                          e -> status( "Could not apply the image operations: " + e.getMessage() ) ) ;
    }

    // ---------------- Save, Save as, Export ----------------

    private void extractPalette() {
        ImageDocument doc = model.getImageDocument().orElse( null ) ;
        if( doc == null ) return ;
        ExtractPaletteDialog.show( this, model, doc, prefs, msg -> status( msg ) ) ;
    }

    private void updateSaveActions() {
        ImageDocument doc = model.getImageDocument().orElse( null ) ;
        extractAction.setEnabled( doc != null ) ;
        boolean ready = doc != null && canvas.getDocument() == doc && canvas.getShown() != null && !saveTask.isRunning()
                        && model.getPendingRender().isEmpty() ;   // not while the operations are still being applied
        // Save needs something to save: the file already holds the original pixels
        boolean edited = model.getImageState().map( s -> !s.pipeline().isEmpty() ).orElse( false ) ;
        saveAction  .setEnabled( ready && ( canvas.getShown() != doc.original() || edited ) ) ;
        saveAsAction.setEnabled( ready ) ;
        exportAction.setEnabled( ready ) ;
    }

    /** What is being shown, in words, for dialogs and file names. */
    private String shownDescription( ImageDocument doc ) {
        BufferedImage shown = canvas.getShown() ;
        Pipeline ops = model.getImageState().map( ImageState::pipeline ).orElse( Pipeline.EMPTY ) ;
        if( shown == doc.original() ) {
            if( ops.changesPixels() ) return "the image with its " + ( ops.crop() != null ? "crop, " : "" ) + "blurs and pixelation" ;
            return ops.crop() != null ? "the cropped image" : "the image" ;
        }
        if( sketchOn() ) return "the line sketch (detail " + sketchBar.detail()
                                + ( sketchBar.smoothness() > 0 ? ", smoothness " + sketchBar.smoothness() : "" ) + ")"
                                + ( sketchBar.background() ? " over the faded image" : "" ) ;
        boolean grey = model.getImageState().map( ImageState::valueView ).orElse( false ) ;
        if( studyOn() ) return "the " + ( grey ? "grey " : "" ) + "value study (" + study.levels() + " values)" ;
        return "the value view" ;
    }

    /** A suffix for a new file's name that says what it holds, e.g. "-values3". */
    private String shownSuffix( ImageDocument doc ) {
        if( canvas.getShown() == doc.original() ) {
            Pipeline ops = model.getImageState().map( ImageState::pipeline ).orElse( Pipeline.EMPTY ) ;
            return ops.changesPixels() ? "-edit" : ops.crop() != null ? "-crop" : "-copy" ;
        }
        if( sketchOn() ) return "-sketch" + sketchBar.detail() + ( sketchBar.smoothness() > 0 ? "s" + sketchBar.smoothness() : "" ) ;
        if( studyOn() ) return "-values" + study.levels() ;
        return "-value" ;
    }

    /** Writes what is shown over the image's own file, which then holds those pixels. */
    private void saveImage() {
        ImageDocument doc = model.getImageDocument().orElse( null ) ;
        if( doc == null || canvas.getShown() == null ) return ;
        File file = doc.source() ;
        if( ImageDocument.formatFor( file ) == null ) {
            saveImageAs() ;   // e.g. a .tif: can be read but not written
            return ;
        }
        Object[] options = { "Save", "Cancel" } ;
        int answer = JOptionPane.showOptionDialog( this,
                "Replace the pixels of " + file.getName() + " with " + shownDescription( doc ) + "?\n"
                + "The file is overwritten; this can't be undone.\n"
                + "(Export image… writes a copy instead.)",
                "Save image", JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE, null, options, options[1] ) ;
        if( answer != 0 ) return ;
        write( canvas.getShown(), file, Pipeline.EMPTY ) ;
    }

    /** Writes what is shown to a new file, which becomes the image in use. */
    private void saveImageAs() {
        ImageDocument doc = model.getImageDocument().orElse( null ) ;
        if( doc == null || canvas.getShown() == null ) return ;
        File f = chooseTarget( "Save image as", doc ) ;
        if( f != null ) write( canvas.getShown(), f, Pipeline.EMPTY ) ;
    }

    /**
     * Writes a copy of what is shown; the image in use stays as it is. While
     * the grid or the perspective guides are showing, the file dialog offers
     * Include guides (remembered), which draws them into the copy.
     */
    private void exportImage() {
        ImageDocument doc = model.getImageDocument().orElse( null ) ;
        BufferedImage shown = canvas.getShown() ;
        if( doc == null || shown == null ) return ;
        GridOptions            grid   = canvas.getGrid() ;
        PerspectiveGuides.View guides = canvas.getShownPerspective() ;
        String what = ExportGuides.describe( grid, guides ) ;
        JCheckBox include = null ;
        if( what != null ) {
            include = new JCheckBox( "Include guides", prefs.getBoolean( PREF_EXPORT_GUIDES, true ) ) ;
            include.setToolTipText( "Draw the " + what + " into the exported copy, as they are shown" ) ;
        }
        File f = chooseTarget( "Export image", doc, include == null ? null : guidesAccessory( include, what ) ) ;
        if( f == null ) return ;
        boolean with = include != null && include.isSelected() ;
        if( include != null ) prefs.putBoolean( PREF_EXPORT_GUIDES, with ) ;
        if( !with ) {
            write( shown, f, null ) ;
            return ;
        }
        write( ExportGuides.compose( shown, grid, guides ), f, null, " with the " + what ) ;
    }

    /** The Include guides tick, with a line saying what it covers, for the side of the file dialog. */
    private static JComponent guidesAccessory( JCheckBox include, String what ) {
        JPanel p = new JPanel() ;
        p.setLayout( new BoxLayout( p, BoxLayout.Y_AXIS ) ) ;
        p.setBorder( BorderFactory.createEmptyBorder( 4, 10, 4, 4 ) ) ;
        include.setAlignmentX( LEFT_ALIGNMENT ) ;
        p.add( include ) ;
        JLabel note = new JLabel( "<html>Draws the " + what + "<br>into the copy, as shown.<br>"
                                  + "The image in use is unchanged.</html>" ) ;
        note.putClientProperty( com.formdev.flatlaf.FlatClientProperties.STYLE_CLASS, "small" ) ;
        note.setAlignmentX( LEFT_ALIGNMENT ) ;
        p.add( note ) ;
        return p ;
    }

    /** Asks for a file to write to (adding .png if no image type is given); null if cancelled. */
    private File chooseTarget( String title, ImageDocument doc ) {
        return chooseTarget( title, doc, null ) ;
    }

    /** As {@link #chooseTarget(String, ImageDocument)}, with something (null for nothing) at the side of the dialog. */
    private File chooseTarget( String title, ImageDocument doc, JComponent accessory ) {
        File src = doc.source() ;
        String base = src.getName().replaceFirst( "\\.[^.]*$", "" ) ;
        JFileChooser chooser = new JFileChooser( lastDir() ) ;
        chooser.setDialogTitle( title ) ;
        if( accessory != null ) chooser.setAccessory( accessory ) ;
        chooser.setFileFilter( new FileNameExtensionFilter( "PNG, JPEG, BMP or GIF image", ImageDocument.WRITABLE.toArray( new String[0] ) ) ) ;
        chooser.setSelectedFile( new File( lastDir(), base + shownSuffix( doc ) + ".png" ) ) ;
        if( chooser.showSaveDialog( this ) != JFileChooser.APPROVE_OPTION ) return null ;
        File f = chooser.getSelectedFile() ;
        if( ImageDocument.formatFor( f ) == null ) f = new File( f.getPath() + ".png" ) ;
        if( f.exists() ) {
            int answer = JOptionPane.showConfirmDialog( this, f.getName() + " already exists. Replace it?",
                                                        title, JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE ) ;
            if( answer != JOptionPane.OK_OPTION ) return null ;
        }
        rememberDir( f ) ;
        return f ;
    }

    /**
     * Writes the raster in the background. With {@code adopt} (not null), the
     * file and those pixels then become the image in use, with these
     * operations on it (keeping the zoom, position, value view and sample
     * position); null just writes a copy.
     */
    private void write( BufferedImage raster, File file, Pipeline adopt ) {
        write( raster, file, adopt, "" ) ;
    }

    /** @param note added to the status message, e.g. " with the grid" */
    private void write( BufferedImage raster, File file, Pipeline adopt, String note ) {
        if( saveTask.isRunning() ) return ;
        saveTask.start( null, cancelled -> {
            ImageDocument.write( raster, file ) ;
            return null ;
        }, done -> {
            if( adopt != null && model.getImageState().isPresent() ) {
                double[] view = captureView() ;
                if( view != null ) pendingView = view ;
                model.replaceImage( ImageDocument.of( file, raster ), adopt ) ;
            }
            updateSaveActions() ;
            status( ( adopt != null ? "Saved " : "Exported " ) + file.getName() + note ) ;
        }, e -> {
            updateSaveActions() ;
            JOptionPane.showMessageDialog( this, "Could not save the image:\n" + e.getMessage(),
                                           StudioFrame.APP_NAME, JOptionPane.ERROR_MESSAGE ) ;
        } ) ;
        updateSaveActions() ;
    }

    /** An action with this name, icon (null for none), shortcut (null for none) and tooltip (null for none). */
    private static Action action( String name, Glyph glyph, KeyStroke key, String tip, Runnable run ) {
        Action a = new AbstractAction( name ) {
            @Override
            public void actionPerformed( ActionEvent e ) {
                run.run() ;
            }
        } ;
        if( key != null ) a.putValue( Action.ACCELERATOR_KEY, key ) ;
        if( tip != null ) a.putValue( Action.SHORT_DESCRIPTION, tip ) ;
        if( glyph != null ) Icons.withIcon( a, glyph ) ;
        return a ;
    }

    /** Accepts an image file dropped anywhere on the panel. */
    private class FileDrop extends TransferHandler {
        @Override
        public boolean canImport( TransferSupport s ) {
            return s.isDataFlavorSupported( DataFlavor.javaFileListFlavor ) ;
        }

        @Override
        public boolean importData( TransferSupport s ) {
            try {
                @SuppressWarnings( "unchecked" )
                List<File> files = (List<File>) s.getTransferable().getTransferData( DataFlavor.javaFileListFlavor ) ;
                if( files.isEmpty() ) return false ;
                File f = files.get( 0 ) ;
                rememberDir( f ) ;
                model.openImage( f ) ;
                return true ;
            }
            catch( Exception e ) {
                return false ;
            }
        }
    }
}
