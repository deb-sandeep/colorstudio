package com.sandy.colorstudio.ui.physical;

import com.formdev.flatlaf.FlatClientProperties ;
import com.sandy.colorstudio.core.physical.DesignTemplates ;
import com.sandy.colorstudio.core.physical.PaletteDesign ;
import com.sandy.colorstudio.core.physical.PaletteDesign.Element ;
import com.sandy.colorstudio.core.physical.PaletteDesign.Form ;
import com.sandy.colorstudio.core.physical.PaletteDesign.Kind ;
import com.sandy.colorstudio.core.physical.PaletteDesign.Material ;
import com.sandy.colorstudio.core.physical.PaletteDesign.Photo ;
import com.sandy.colorstudio.io.DesignLibrary ;
import com.sandy.colorstudio.ui.common.Prefs ;
import com.sandy.colorstudio.ui.physical.DesignEditor.Align ;
import com.sandy.colorstudio.ui.physical.DesignerCanvas.Tool ;

import javax.imageio.ImageIO ;
import javax.swing.AbstractAction ;
import javax.swing.BorderFactory ;
import javax.swing.Box ;
import javax.swing.BoxLayout ;
import javax.swing.ButtonGroup ;
import javax.swing.JButton ;
import javax.swing.JCheckBox ;
import javax.swing.JComboBox ;
import javax.swing.JComponent ;
import javax.swing.JDialog ;
import javax.swing.JFileChooser ;
import javax.swing.JLabel ;
import javax.swing.JOptionPane ;
import javax.swing.JPanel ;
import javax.swing.JScrollPane ;
import javax.swing.Scrollable ;
import javax.swing.JSlider ;
import javax.swing.JSpinner ;
import javax.swing.JTextField ;
import javax.swing.JToggleButton ;
import javax.swing.KeyStroke ;
import javax.swing.SpinnerNumberModel ;
import javax.swing.filechooser.FileNameExtensionFilter ;
import java.awt.BorderLayout ;
import java.awt.Component ;
import java.awt.Dimension ;
import java.awt.FlowLayout ;
import java.awt.Graphics2D ;
import java.awt.GridBagConstraints ;
import java.awt.GridBagLayout ;
import java.awt.GridLayout ;
import java.awt.Insets ;
import java.awt.Rectangle ;
import java.awt.RenderingHints ;
import java.awt.Toolkit ;
import java.awt.Window ;
import java.awt.event.ActionEvent ;
import java.awt.event.InputEvent ;
import java.awt.event.KeyEvent ;
import java.awt.event.WindowAdapter ;
import java.awt.event.WindowEvent ;
import java.awt.image.BufferedImage ;
import java.io.File ;
import java.io.IOException ;
import java.util.ArrayList ;
import java.util.EnumMap ;
import java.util.List ;
import java.util.Map ;
import java.util.function.Consumer ;
import java.util.function.DoubleFunction ;
import java.util.function.ToDoubleFunction ;
import java.util.function.UnaryOperator ;
import java.util.prefs.Preferences ;

/**
 * The palette designer: a window to draw a physical palette in, to scale,
 * freehand or over a photo of the real one. Tools across the top, the
 * drawing in the middle, and on the right the palette's name and material,
 * the selected parts' numbers and the tracing photo.
 *
 * Save writes to the {@link DesignLibrary} and tells the caller, which
 * updates any arrangement using the design.
 */
public class PaletteDesigner extends JDialog {

    private static final int    MENU_KEY       = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx() ;
    private static final String PREF_PHOTO_DIR = "photoDir" ;
    private static final int    MAX_PHOTO_PX   = 2400 ;

    private final Preferences   prefs = Preferences.userNodeForPackage( PaletteDesigner.class ) ;
    private final DesignLibrary library ;
    private final DesignEditor   editor ;
    private final DesignerCanvas canvas ;
    private final Consumer<PaletteDesign> onSave ;

    private final Map<Tool, JToggleButton> tools = new EnumMap<>( Tool.class ) ;
    private final JTextField          name      = new JTextField() ;
    private final JComboBox<Material> material  = new JComboBox<>( Material.values() ) ;
    private final JLabel              selection = new JLabel() ;
    private final JLabel              hint      = new JLabel() ;
    private final JComboBox<Form>     form      = new JComboBox<>( Form.values() ) ;
    private final JComboBox<Form>     nextForm  = new JComboBox<>( Form.values() ) ;   // of the parts drawn next
    private final JSpinner x = number( -2000, 2000 ), y = number( -2000, 2000 ), w = number( PaletteDesign.MIN_SIZE, 2000 ),
                           h = number( PaletteDesign.MIN_SIZE, 2000 ), corner = number( 0, 1000 ), rotation = number( -180, 180 ) ;
    private final JButton undo = new JButton( "Undo" ), redo = new JButton( "Redo" ) ;
    private final JButton duplicate = new JButton( "Duplicate" ), delete = new JButton( "Delete" ) ;
    private final List<JButton> forTwo = new ArrayList<>(), forThree = new ArrayList<>() ;   // need that many parts selected
    private final JButton loadPhoto = new JButton( "Choose photo…" ), turnPhoto = new JButton( "Turn" ), removePhoto = new JButton( "Remove" ) ;
    private final JSlider photoMix = new JSlider( 0, 100, 50 ) ;

    private String  photoShown ;   // path of the photo the canvas has
    private boolean syncing ;

    /**
     * @param design   to edit; saved under its own id
     * @param useLabel text of a second save button that also closes the window, e.g. "Save and use"; null for none
     * @param onSave   told each saved design
     * @param onUse    told the design when the second button is used, after onSave
     */
    public PaletteDesigner( Window owner, DesignLibrary library, PaletteDesign design, String useLabel,
                            Consumer<PaletteDesign> onSave, Consumer<PaletteDesign> onUse ) {
        super( owner, "Palette designer", ModalityType.DOCUMENT_MODAL ) ;
        this.library = library ;
        this.onSave  = onSave ;
        editor = new DesignEditor( design ) ;
        canvas = new DesignerCanvas( editor ) ;

        JPanel content = new JPanel( new BorderLayout() ) ;
        content.add( toolBar(),                     BorderLayout.NORTH ) ;
        content.add( canvas,                        BorderLayout.CENTER ) ;
        content.add( side(),                        BorderLayout.EAST ) ;
        content.add( foot( useLabel, onUse ),       BorderLayout.SOUTH ) ;
        setContentPane( content ) ;
        wire() ;
        shortcuts() ;

        selectOnlyPart() ;
        editor.addListener( this::sync ) ;
        sync() ;
        canvas.setTool( Tool.SELECT ) ;

        setDefaultCloseOperation( DO_NOTHING_ON_CLOSE ) ;
        addWindowListener( new WindowAdapter() {
            @Override public void windowClosing( WindowEvent e ) { close() ; }
        } ) ;
        pack() ;
        setMinimumSize( new Dimension( getWidth(), 620 ) ) ;   // any narrower cuts off the toolbar
        setLocationRelativeTo( owner ) ;
    }

    // ---------------- Building ----------------

    private JComponent toolBar() {
        JPanel bar = new JPanel( new FlowLayout( FlowLayout.LEFT, 6, 6 ) ) ;
        ButtonGroup group = new ButtonGroup() ;
        tool( bar, group, Tool.SELECT, "Select",      "Click a part to select it, drag to move it. For several: Shift- or ⌘-click them, or drag a box over them" ) ;
        tool( bar, group, Tool.BODY,   "Body",        "Drag to draw the slab. Several body parts join into one outline" ) ;
        tool( bar, group, Tool.WELL,   "Well",        "Drag to draw a well, or click to add one like the last" ) ;
        tool( bar, group, Tool.MIXING, "Mixing area", "Drag to draw a mixing area" ) ;
        tool( bar, group, Tool.HOLE,   "Thumb hole",  "Drag to cut a hole in the body" ) ;
        nextForm.setToolTipText( "The shape the chosen tool draws. To change a part already drawn, select it and use Shape on the right" ) ;
        bar.add( new JLabel( "Draw as" ) ) ;
        bar.add( nextForm ) ;
        JButton many = new JButton( "Add many wells…" ) ;
        many.setToolTipText( "Add rows and columns of equal wells, or a ring of them" ) ;
        many.addActionListener( e -> addMany() ) ;
        bar.add( many ) ;
        bar.add( Box.createHorizontalStrut( 10 ) ) ;
        bar.add( undo ) ;
        bar.add( redo ) ;
        JButton fit = new JButton( "Fit" ) ;
        fit.setToolTipText( "Show the whole palette (scroll over the drawing to zoom)" ) ;
        fit.addActionListener( e -> canvas.fit() ) ;
        bar.add( fit ) ;
        JCheckBox snap = new JCheckBox( "Snap to 1 mm", true ) ;
        snap.addActionListener( e -> canvas.setSnap( snap.isSelected() ) ) ;
        bar.add( snap ) ;
        JCheckBox parts = new JCheckBox( "Snap to parts", true ) ;
        parts.setToolTipText( "The crosshairs, and parts you move or resize, catch on the sides and centres of other parts" ) ;
        parts.addActionListener( e -> canvas.setSnapToParts( parts.isSelected() ) ) ;
        bar.add( parts ) ;
        return bar ;
    }

    private JToggleButton tool( JPanel to, ButtonGroup group, Tool t, String label, String tip ) {
        JToggleButton b = new JToggleButton( label ) ;
        b.setToolTipText( tip ) ;
        b.addActionListener( e -> canvas.setTool( t ) ) ;
        group.add( b ) ;
        tools.put( t, b ) ;
        to.add( b ) ;
        return b ;
    }

    private JComponent side() {
        JPanel p = new SidePanel() ;
        p.setLayout( new BoxLayout( p, BoxLayout.Y_AXIS ) ) ;
        p.setBorder( BorderFactory.createEmptyBorder( 8, 12, 8, 12 ) ) ;

        section( p, "Palette" ) ;
        p.add( fields( "Name", name, "Material", material ) ) ;

        section( p, "Selected part" ) ;
        selection.putClientProperty( FlatClientProperties.STYLE_CLASS, "small" ) ;
        p.add( left( selection ) ) ;
        p.add( Box.createVerticalStrut( 4 ) ) ;
        p.add( fields( "Shape", form, "Width, mm", w, "Height, mm", h, "Corner radius, mm", corner,
                       "Rotation, °", rotation, "Centre x, mm", x, "Centre y, mm", y ) ) ;
        p.add( Box.createVerticalStrut( 6 ) ) ;
        p.add( buttons( duplicate, delete ) ) ;
        p.add( Box.createVerticalStrut( 4 ) ) ;

        section( p, "Several parts" ) ;
        p.add( arrange() ) ;

        section( p, "Photo to trace" ) ;
        p.add( buttons( loadPhoto, removePhoto ) ) ;
        p.add( Box.createVerticalStrut( 4 ) ) ;
        ButtonGroup group = new ButtonGroup() ;
        tools.values().forEach( group::add ) ;
        JPanel photoTools = buttons() ;
        tool( photoTools, group, Tool.MOVE_PHOTO,    "Move photo", "Drag the photo under the drawing" ) ;
        tool( photoTools, group, Tool.MEASURE_PHOTO, "Set scale",  "Drag along something whose length you know, then type its length" ) ;
        photoTools.add( turnPhoto ) ;
        photoTools.setMaximumSize( new Dimension( Integer.MAX_VALUE, photoTools.getPreferredSize().height ) ) ;
        p.add( photoTools ) ;
        p.add( Box.createVerticalStrut( 4 ) ) ;
        p.add( fields( "Drawing ↔ photo", photoMix ) ) ;
        p.add( Box.createVerticalGlue() ) ;
        JScrollPane scroll = new JScrollPane( p, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER ) ;
        scroll.setBorder( null ) ;
        scroll.setPreferredSize( new Dimension( 310, p.getPreferredSize().height + 4 ) ) ;
        return scroll ;
    }

    /** As wide as its scroll pane, so it only ever scrolls up and down. */
    private static final class SidePanel extends JPanel implements Scrollable {
        @Override public Dimension getPreferredScrollableViewportSize()                     { return getPreferredSize() ; }
        @Override public int getScrollableUnitIncrement( Rectangle r, int o, int d )        { return 16 ; }
        @Override public int getScrollableBlockIncrement( Rectangle r, int o, int d )       { return r.height - 16 ; }
        @Override public boolean getScrollableTracksViewportWidth()                         { return true ; }
        @Override public boolean getScrollableTracksViewportHeight()                        { return false ; }
    }

    /** Align, same size and distribute, a row each. */
    private JComponent arrange() {
        JPanel p = new JPanel( new GridBagLayout() ) ;
        String of = "of the box around the selected parts" ;
        arrangeRow( p, 0, "Align",
                arranger( forTwo, "Left",   "Line up on the left side " + of,         () -> editor.align( Align.LEFT ) ),
                arranger( forTwo, "Centre", "Line up on the vertical centre line " + of, () -> editor.align( Align.CENTRE ) ),
                arranger( forTwo, "Right",  "Line up on the right side " + of,        () -> editor.align( Align.RIGHT ) ) ) ;
        arrangeRow( p, 1, "",
                arranger( forTwo, "Top",    "Line up on the top " + of,               () -> editor.align( Align.TOP ) ),
                arranger( forTwo, "Middle", "Line up on the horizontal centre line " + of, () -> editor.align( Align.MIDDLE ) ),
                arranger( forTwo, "Bottom", "Line up on the bottom " + of,            () -> editor.align( Align.BOTTOM ) ) ) ;
        String like = "as the part you selected first (the one with a dot)" ;
        arrangeRow( p, 2, "Same",
                arranger( forTwo, "Width",  "As wide " + like,                        () -> editor.sameSize( true, false ) ),
                arranger( forTwo, "Height", "As high " + like,                        () -> editor.sameSize( false, true ) ),
                arranger( forTwo, "Both",   "As wide and high " + like,               () -> editor.sameSize( true, true ) ) ) ;
        arrangeRow( p, 3, "Distribute",
                arranger( forThree, "Across", "Equal gaps from left to right (three parts or more)", () -> editor.distribute( true ) ),
                arranger( forThree, "Down",   "Equal gaps from top to bottom (three parts or more)", () -> editor.distribute( false ) ) ) ;
        p.setMaximumSize( new Dimension( Integer.MAX_VALUE, p.getPreferredSize().height ) ) ;
        return left( p ) ;
    }

    private static JButton arranger( List<JButton> group, String label, String tip, Runnable run ) {
        JButton b = new JButton( label ) ;
        b.setMargin( new Insets( 2, 2, 2, 2 ) ) ;
        b.setToolTipText( tip ) ;
        b.addActionListener( e -> run.run() ) ;
        group.add( b ) ;
        return b ;
    }

    private static void arrangeRow( JPanel p, int row, String label, JButton... all ) {
        GridBagConstraints c = new GridBagConstraints() ;
        c.gridy  = row ;
        c.fill   = GridBagConstraints.HORIZONTAL ;
        c.insets = new Insets( 2, 0, 2, 6 ) ;
        p.add( new JLabel( label ), c ) ;
        c.weightx = 1 ;
        c.insets  = new Insets( 2, 0, 2, 4 ) ;
        for( JButton b : all ) {
            b.setPreferredSize( new Dimension( 62, b.getPreferredSize().height ) ) ;   // equal columns
            p.add( b, c ) ;
        }
    }

    private JComponent foot( String useLabel, Consumer<PaletteDesign> onUse ) {
        JPanel bar = new JPanel( new FlowLayout( FlowLayout.RIGHT, 8, 8 ) ) ;
        JButton close = new JButton( "Close" ) ;
        close.addActionListener( e -> close() ) ;
        JButton save = new JButton( "Save" ) ;
        save.setToolTipText( "Save the design to your physical palettes" ) ;
        save.addActionListener( e -> save() ) ;
        bar.add( close ) ;
        bar.add( save ) ;
        JButton main = save ;
        if( useLabel != null ) {
            main = new JButton( useLabel ) ;
            main.addActionListener( e -> {
                if( !save() ) return ;
                dispose() ;
                onUse.accept( editor.design() ) ;
            } ) ;
            bar.add( main ) ;
        }
        main.putClientProperty( FlatClientProperties.STYLE, "font: bold" ) ;
        hint.setBorder( BorderFactory.createEmptyBorder( 0, 12, 0, 12 ) ) ;
        JPanel foot = new JPanel( new BorderLayout() ) ;
        foot.add( hint, BorderLayout.CENTER ) ;
        foot.add( bar,  BorderLayout.EAST ) ;
        return foot ;
    }

    private static void section( JPanel p, String title ) {
        if( p.getComponentCount() > 0 ) p.add( Box.createVerticalStrut( 14 ) ) ;
        JLabel l = new JLabel( title ) ;
        l.putClientProperty( FlatClientProperties.STYLE_CLASS, "h4" ) ;
        p.add( left( l ) ) ;
        p.add( Box.createVerticalStrut( 4 ) ) ;
    }

    /** Label, control, label, control … in two columns. */
    private static JPanel fields( Object... labelled ) {
        JPanel p = new JPanel( new GridLayout( 0, 2, 6, 4 ) ) ;
        for( Object o : labelled ) p.add( o instanceof String s ? new JLabel( s ) : (Component) o ) ;
        p.setMaximumSize( new Dimension( Integer.MAX_VALUE, p.getPreferredSize().height ) ) ;
        return left( p ) ;
    }

    private static JPanel buttons( JButton... all ) {
        JPanel p = new JPanel( new GridLayout( 0, 2, 4, 4 ) ) ;
        for( JButton b : all ) p.add( b ) ;
        p.setMaximumSize( new Dimension( Integer.MAX_VALUE, p.getPreferredSize().height ) ) ;
        return left( p ) ;
    }

    private static <T extends JComponent> T left( T c ) {
        c.setAlignmentX( LEFT_ALIGNMENT ) ;
        return c ;
    }

    private static JSpinner number( double min, double max ) {
        JSpinner s = new JSpinner( new SpinnerNumberModel( Math.max( min, 0 ), min, max, 1.0 ) ) ;
        s.setEditor( new JSpinner.NumberEditor( s, "0.#" ) ) ;
        return s ;
    }

    // ---------------- Behaviour ----------------

    private void wire() {
        undo.addActionListener( e -> editor.undo() ) ;
        redo.addActionListener( e -> editor.redo() ) ;
        duplicate.addActionListener( e -> editor.duplicateSelected() ) ;
        delete   .addActionListener( e -> editor.deleteSelected() ) ;

        Runnable rename = () -> {
            if( !syncing && !name.getText().isBlank() ) editor.apply( editor.design().withName( name.getText().trim() ) ) ;
        } ;
        name.addActionListener( e -> rename.run() ) ;
        name.addFocusListener( new java.awt.event.FocusAdapter() {
            @Override public void focusLost( java.awt.event.FocusEvent e ) { rename.run() ; }
        } ) ;
        material.addActionListener( e -> {
            if( !syncing ) editor.apply( editor.design().withMaterial( (Material) material.getSelectedItem() ) ) ;
        } ) ;
        form.addActionListener( e -> edit( p -> p.withForm( (Form) form.getSelectedItem() ) ) ) ;
        nextForm.addActionListener( e -> {
            if( syncing || canvas.drawing() == null ) return ;
            canvas.setNextForm( canvas.drawing(), (Form) nextForm.getSelectedItem() ) ;
            showHint() ;
        } ) ;
        follow( w,        v -> p -> p.sized( v, p.h() ) ) ;
        follow( h,        v -> p -> p.sized( p.w(), v ) ) ;
        follow( corner,   v -> p -> p.withCorner( v ) ) ;
        follow( rotation, v -> p -> p.withRotation( v ) ) ;
        follow( x,        v -> p -> p.at( v, p.y() ) ) ;
        follow( y,        v -> p -> p.at( p.x(), v ) ) ;

        loadPhoto  .addActionListener( e -> choosePhoto() ) ;
        removePhoto.addActionListener( e -> {
            canvas.setTool( Tool.SELECT ) ;
            editor.apply( editor.design().withPhoto( null ) ) ;
        } ) ;
        turnPhoto.setToolTipText( "Turn the photo a quarter turn" ) ;
        turnPhoto.addActionListener( e -> {
            Photo p = editor.design().photo() ;
            editor.apply( editor.design().withPhoto( new Photo( p.path(), p.x(), p.y(), p.width(), p.turns() + 1 ) ) ) ;
        } ) ;
        photoMix.setToolTipText( "Left: only the drawing · right: only the photo and the outlines" ) ;
        photoMix.addChangeListener( e -> canvas.setPhotoMix( photoMix.getValue() / 100.0 ) ) ;
        canvas.setMeasured( this::scalePhoto ) ;
        canvas.setBeforePress( this::takeTyped ) ;
        canvas.setToolListener( t -> {
            tools.get( t ).setSelected( true ) ;
            showNextForm() ;
            showHint() ;
        } ) ;
    }

    /** A design that is only a slab opens with it selected, so its handles show. */
    private void selectOnlyPart() {
        List<Element> all = editor.design().elements() ;
        if( all.size() == 1 ) editor.select( List.of( all.get( 0 ).id() ) ) ;
    }

    private void showNextForm() {
        boolean was = syncing ;
        syncing = true ;
        Kind k = canvas.drawing() ;
        nextForm.setEnabled( k != null ) ;
        if( k != null ) nextForm.setSelectedItem( canvas.next( k ).form() ) ;
        syncing = was ;
    }

    /** What the mouse does now, at the foot of the window. */
    private void showHint() {
        String t ;
        switch( canvas.getTool() ) {
            case BODY:          t = "Drag to draw part of the slab. Overlapping body parts join into one outline." ; break ;
            case WELL:          t = "Drag to draw a well, or click to add one like the last." ; break ;
            case MIXING:        t = "Drag to draw a mixing area." ; break ;
            case HOLE:          t = "Drag to draw a hole through the slab." ; break ;
            case MOVE_PHOTO:    t = "Drag to slide the photo under the drawing. Choose Select when done." ; break ;
            case MEASURE_PHOTO: t = "Drag along something you know the length of, then type its length." ; break ;
            default:
                int n = editor.selection().size() ;
                t = n == 0 ? "Click a part to select it. For several: Shift- or ⌘-click them, or drag a box over them."
                  : n == 1 && editor.reference().kind() == Kind.BODY ? "Drag the squares to resize the slab, the middle knob to move it. Drag a box over wells to select them."
                  : n == 1 ? "Drag the squares to resize, the circle to turn, the part to move. Shift- or ⌘-click selects more."
                           : "Drag one to move all. Same width / height follow the part with the dot." ;
        }
        hint.setText( t ) ;
    }

    /** Takes in a name or number typed in a field that still has the focus. */
    private void takeTyped() {
        if( !name.getText().isBlank() && !name.getText().trim().equals( editor.design().name() ) ) {
            editor.apply( editor.design().withName( name.getText().trim() ) ) ;
        }
        for( JSpinner s : new JSpinner[]{ w, h, corner, rotation, x, y } ) {
            try { if( s.isEnabled() ) s.commitEdit() ; }
            catch( java.text.ParseException ignored ) { /* not a number: the field goes back to its value */ }
        }
    }

    private void follow( JSpinner s, DoubleFunction<UnaryOperator<Element>> change ) {
        s.addChangeListener( e -> edit( change.apply( ( (Number) s.getValue() ).doubleValue() ) ) ) ;
    }

    private void edit( UnaryOperator<Element> change ) {
        if( !syncing ) editor.apply( editor.withSelected( change ) ) ;
    }

    private void shortcuts() {
        JComponent root = (JComponent) getContentPane() ;
        // On the drawing only, so they still edit text in the fields
        bind( canvas, JComponent.WHEN_FOCUSED, KeyEvent.VK_DELETE,     0, editor::deleteSelected ) ;
        bind( canvas, JComponent.WHEN_FOCUSED, KeyEvent.VK_BACK_SPACE, 0, editor::deleteSelected ) ;
        bind( canvas, JComponent.WHEN_FOCUSED, KeyEvent.VK_ESCAPE,     0, () -> { canvas.setTool( Tool.SELECT ) ; editor.select( List.of() ) ; } ) ;
        bind( canvas, JComponent.WHEN_FOCUSED, KeyEvent.VK_A, MENU_KEY, () -> editor.select( editor.design().elements().stream().map( Element::id ).toList() ) ) ;
        int[][] arrows = { { KeyEvent.VK_LEFT, -1, 0 }, { KeyEvent.VK_RIGHT, 1, 0 }, { KeyEvent.VK_UP, 0, -1 }, { KeyEvent.VK_DOWN, 0, 1 } } ;
        for( int[] a : arrows ) {
            bind( canvas, JComponent.WHEN_FOCUSED, a[0], 0,                         () -> editor.apply( editor.withSelected( p -> p.movedBy( a[1], a[2] ) ) ) ) ;
            bind( canvas, JComponent.WHEN_FOCUSED, a[0], InputEvent.SHIFT_DOWN_MASK, () -> editor.apply( editor.withSelected( p -> p.movedBy( 10 * a[1], 10 * a[2] ) ) ) ) ;
        }
        int any = JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT ;
        bind( root, any, KeyEvent.VK_Z, MENU_KEY, editor::undo ) ;
        bind( root, any, KeyEvent.VK_Z, MENU_KEY | InputEvent.SHIFT_DOWN_MASK, editor::redo ) ;
        bind( root, any, KeyEvent.VK_D, MENU_KEY, editor::duplicateSelected ) ;
        bind( root, any, KeyEvent.VK_S, MENU_KEY, this::save ) ;
        bind( root, any, KeyEvent.VK_W, MENU_KEY, this::close ) ;
    }

    private static void bind( JComponent c, int when, int key, int modifiers, Runnable run ) {
        KeyStroke k = KeyStroke.getKeyStroke( key, modifiers ) ;
        c.getInputMap( when ).put( k, k.toString() ) ;
        c.getActionMap().put( k.toString(), new AbstractAction() {
            @Override public void actionPerformed( ActionEvent e ) { run.run() ; }
        } ) ;
    }

    /** Brings every control in step with the editor. */
    private void sync() {
        syncing = true ;
        try {
            PaletteDesign d = editor.design() ;
            List<Element> s = editor.selection() ;
            setTitle( "Palette designer — " + d.name() + ( editor.isDirty() ? " (unsaved)" : "" ) ) ;
            if( !name.getText().trim().equals( d.name() ) ) name.setText( d.name() ) ;
            material.setSelectedItem( d.material() ) ;

            boolean any = !s.isEmpty(), one = s.size() == 1 ;
            selection.setText( !any ? d.ofKind( Kind.WELL ).size() + " wells · nothing selected"
                               : one ? s.get( 0 ).kind().toString() : s.size() + " parts: changes apply to all" ) ;
            for( JComponent c : new JComponent[]{ form, w, h, corner, rotation, duplicate, delete } ) c.setEnabled( any ) ;
            x.setEnabled( one ) ;
            y.setEnabled( one ) ;
            forTwo  .forEach( b -> b.setEnabled( s.size() > 1 ) ) ;
            forThree.forEach( b -> b.setEnabled( s.size() > 2 ) ) ;
            if( any ) {
                Element e = editor.reference() ;
                form.setSelectedItem( e.form() ) ;
                corner.setEnabled( s.stream().anyMatch( p -> p.form() == Form.RECTANGLE ) ) ;
                set( w, e, Element::w ) ;
                set( h, e, Element::h ) ;
                set( corner, e, Element::corner ) ;
                set( rotation, e, Element::rotation ) ;
                set( x, e, Element::x ) ;
                set( y, e, Element::y ) ;
            }
            showNextForm() ;
            showHint() ;
            undo.setEnabled( editor.canUndo() ) ;
            redo.setEnabled( editor.canRedo() ) ;

            showPhoto( d.photo() ) ;
            boolean has = d.photo() != null ;
            for( JComponent c : new JComponent[]{ turnPhoto, removePhoto, photoMix, tools.get( Tool.MOVE_PHOTO ), tools.get( Tool.MEASURE_PHOTO ) } ) {
                c.setEnabled( has ) ;
            }
        }
        finally {
            syncing = false ;
        }
    }

    private static void set( JSpinner s, Element e, ToDoubleFunction<Element> of ) {
        double v = Math.round( of.applyAsDouble( e ) * 10 ) / 10.0 ;
        if( ( (Number) s.getValue() ).doubleValue() != v ) s.setValue( v ) ;
    }

    // ---------------- Many wells ----------------

    private void addMany() {
        JComboBox<String> layout = new JComboBox<>( new String[]{ "Rows and columns", "Ring" } ) ;
        JComboBox<Form>   shape  = new JComboBox<>( Form.values() ) ;
        JSpinner rows = whole( 2, 20 ), cols = whole( 6, 40 ), count = whole( 12, 60 ), radius = number( 5, 1000 ),
                 ww = number( 2, 500 ), hh = number( 2, 500 ), gx = number( 0, 200 ), gy = number( 0, 200 ), cc = number( 0, 200 ) ;
        ww.setValue( 24.0 ) ; hh.setValue( 24.0 ) ; gx.setValue( 5.0 ) ; gy.setValue( 5.0 ) ; cc.setValue( 3.0 ) ; radius.setValue( 75.0 ) ;
        Runnable enable = () -> {
            boolean ring = layout.getSelectedIndex() == 1 ;
            for( JSpinner s : new JSpinner[]{ rows, cols, gx, gy } ) s.setEnabled( !ring ) ;
            count .setEnabled( ring ) ;
            radius.setEnabled( ring ) ;
            hh.setEnabled( shape.getSelectedItem() != Form.CIRCLE ) ;       // a circle's height is its width
            cc.setEnabled( shape.getSelectedItem() == Form.RECTANGLE ) ;
        } ;
        layout.addActionListener( e -> enable.run() ) ;
        shape .addActionListener( e -> enable.run() ) ;
        enable.run() ;
        JPanel p = fields( "Layout", layout, "Well shape", shape, "Well width, mm", ww, "Well height, mm", hh, "Corner radius, mm", cc,
                           "Rows", rows, "Columns", cols, "Gap across, mm", gx, "Gap down, mm", gy,
                           "Wells in the ring", count, "Ring radius, mm", radius ) ;
        if( JOptionPane.showConfirmDialog( this, p, "Add many wells", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE )
            != JOptionPane.OK_OPTION ) return ;

        java.awt.geom.Rectangle2D b = editor.design().bounds() ;
        Form f = (Form) shape.getSelectedItem() ;
        if( f == Form.CIRCLE ) hh.setValue( ww.getValue() ) ;
        List<Element> wells = layout.getSelectedIndex() == 1
                ? DesignTemplates.ring( f, (int) val( count ), val( radius ), val( ww ), val( hh ), val( cc ), b.getCenterX(), b.getCenterY() )
                : DesignTemplates.grid( f, (int) val( rows ), (int) val( cols ), val( ww ), val( hh ), val( gx ), val( gy ), val( cc ), b.getCenterX(), b.getCenterY() ) ;
        canvas.setTool( Tool.SELECT ) ;
        editor.add( wells ) ;   // selected, so they can be dragged into place together
    }

    private static JSpinner whole( int value, int max ) {
        return new JSpinner( new SpinnerNumberModel( value, 1, max, 1 ) ) ;
    }

    private static double val( JSpinner s ) {
        return ( (Number) s.getValue() ).doubleValue() ;
    }

    // ---------------- Photo ----------------

    private void choosePhoto() {
        JFileChooser chooser = new JFileChooser( Prefs.lastDir( prefs, PREF_PHOTO_DIR ) ) ;
        chooser.setDialogTitle( "Photo of the palette" ) ;
        chooser.setFileFilter( new FileNameExtensionFilter( "Images", "png", "jpg", "jpeg", "gif", "bmp" ) ) ;
        if( chooser.showOpenDialog( this ) != JFileChooser.APPROVE_OPTION ) return ;
        File f = chooser.getSelectedFile() ;
        Prefs.rememberDir( prefs, PREF_PHOTO_DIR, f ) ;
        try {
            canvas.setPhotoImage( readPhoto( f ) ) ;
        }
        catch( IOException e ) {
            JOptionPane.showMessageDialog( this, "Could not read the photo:\n" + e.getMessage(), getTitle(), JOptionPane.ERROR_MESSAGE ) ;
            return ;
        }
        photoShown = f.getAbsolutePath() ;
        java.awt.geom.Rectangle2D b = editor.design().bounds() ;
        editor.apply( editor.design().withPhoto( new Photo( photoShown, b.getX(), b.getY(), b.isEmpty() ? 200 : b.getWidth(), 0 ) ) ) ;
        selectOnlyPart() ;
        canvas.fit() ;
    }

    /** Gives the canvas the design's photo; one whose file is gone is simply not shown. */
    private void showPhoto( Photo p ) {
        String path = p == null ? null : p.path() ;
        if( java.util.Objects.equals( path, photoShown ) ) return ;
        photoShown = path ;
        BufferedImage img = null ;
        if( path != null ) {
            try { img = readPhoto( new File( path ) ) ; }
            catch( IOException e ) { loadPhoto.setToolTipText( "The photo is missing: " + path ) ; }
        }
        canvas.setPhotoImage( img ) ;
    }

    /** Reads the photo, made smaller if it is very large. */
    private static BufferedImage readPhoto( File f ) throws IOException {
        BufferedImage img = ImageIO.read( f ) ;
        if( img == null ) throw new IOException( f.getName() + " is not an image this app can read" ) ;
        double s = Math.min( 1, (double) MAX_PHOTO_PX / Math.max( img.getWidth(), img.getHeight() ) ) ;
        BufferedImage out = new BufferedImage( Math.max( 1, (int)( img.getWidth() * s ) ), Math.max( 1, (int)( img.getHeight() * s ) ), BufferedImage.TYPE_INT_RGB ) ;
        Graphics2D g = out.createGraphics() ;
        g.setRenderingHint( RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR ) ;
        g.drawImage( img, 0, 0, out.getWidth(), out.getHeight(), java.awt.Color.WHITE, null ) ;
        g.dispose() ;
        return out ;
    }

    /** After measuring a length on the photo: asks what it really is and scales the photo to match. */
    private void scalePhoto( double shownMm ) {
        if( shownMm < 1 ) return ;
        Object answer = JOptionPane.showInputDialog( this, "How long is that really, in millimetres?", "Set the photo's scale",
                                                     JOptionPane.PLAIN_MESSAGE, null, null, String.format( "%.0f", shownMm ) ) ;
        if( answer == null ) return ;
        try {
            double real = Double.parseDouble( answer.toString().trim() ) ;
            if( !( real > 0 ) ) throw new NumberFormatException() ;
            Photo p = editor.design().photo() ;
            editor.apply( editor.design().withPhoto( new Photo( p.path(), p.x(), p.y(), p.width() * real / shownMm, p.turns() ) ) ) ;
            canvas.setTool( Tool.SELECT ) ;
            canvas.fit() ;
        }
        catch( NumberFormatException e ) {
            JOptionPane.showMessageDialog( this, "\"" + answer + "\" is not a length in millimetres.", "Set the photo's scale", JOptionPane.WARNING_MESSAGE ) ;
        }
    }

    // ---------------- Saving ----------------

    /** @return true if saved */
    private boolean save() {
        takeTyped() ;
        if( editor.design().ofKind( Kind.BODY ).isEmpty() ) {
            JOptionPane.showMessageDialog( this, "Draw at least one body part first: it is the palette itself.", getTitle(), JOptionPane.WARNING_MESSAGE ) ;
            return false ;
        }
        try {
            library.save( editor.design() ) ;
        }
        catch( IOException e ) {
            JOptionPane.showMessageDialog( this, "Could not save the design:\n" + e.getMessage(), getTitle(), JOptionPane.ERROR_MESSAGE ) ;
            return false ;
        }
        editor.markSaved() ;
        onSave.accept( editor.design() ) ;
        return true ;
    }

    private void close() {
        takeTyped() ;
        if( editor.isDirty() ) {
            Object[] options = { "Save", "Discard", "Cancel" } ;
            int answer = JOptionPane.showOptionDialog( this, "The design \"" + editor.design().name() + "\" has unsaved changes.", "Unsaved changes",
                    JOptionPane.YES_NO_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE, null, options, options[0] ) ;
            if( answer != 1 && !( answer == 0 && save() ) ) return ;
        }
        dispose() ;
    }
}
