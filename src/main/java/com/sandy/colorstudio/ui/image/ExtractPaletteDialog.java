package com.sandy.colorstudio.ui.image;

import com.formdev.flatlaf.FlatClientProperties ;
import com.sandy.colorstudio.core.mixing.OkLab ;
import com.sandy.colorstudio.core.mixing.OptimalMixSearch ;
import com.sandy.colorstudio.core.mixing.PaletteOptimiser ;
import com.sandy.colorstudio.core.palette.ColorRef ;
import com.sandy.colorstudio.core.palette.Ingredient ;
import com.sandy.colorstudio.image.ImageDocument ;
import com.sandy.colorstudio.image.analysis.ColourClusters ;
import com.sandy.colorstudio.model.StudioModel ;
import com.sandy.colorstudio.ui.common.SwatchIcon ;

import javax.swing.BorderFactory ;
import javax.swing.Box ;
import javax.swing.BoxLayout ;
import javax.swing.JButton ;
import javax.swing.JCheckBox ;
import javax.swing.JComponent ;
import javax.swing.JDialog ;
import javax.swing.JLabel ;
import javax.swing.JPanel ;
import javax.swing.JProgressBar ;
import javax.swing.JScrollPane ;
import javax.swing.JSpinner ;
import javax.swing.SpinnerNumberModel ;
import javax.swing.SwingUtilities ;
import javax.swing.SwingWorker ;
import javax.swing.Timer ;
import javax.swing.UIManager ;
import java.awt.BorderLayout ;
import java.awt.Color ;
import java.awt.Component ;
import java.awt.Dimension ;
import java.awt.FlowLayout ;
import java.awt.GridLayout ;
import java.awt.Window ;
import java.awt.event.WindowAdapter ;
import java.awt.event.WindowEvent ;
import java.util.ArrayList ;
import java.util.List ;
import java.util.Locale ;
import java.util.concurrent.CancellationException ;
import java.util.function.Consumer ;
import java.util.prefs.Preferences ;

/**
 * Extract palette: finds the supply paints that best cover the image's main
 * colours (see {@link PaletteOptimiser}), then adds them to the active
 * palette (the selected palette tab), to another open palette, or opens a
 * new palette with them.
 *
 * Settings: how many paints to suggest, how many image colours to cover,
 * and whether to build on the current palette's paints (suggesting the
 * paints that complement them) or start from nothing. The work runs in the
 * background and starts again shortly after a setting changes.
 */
public class ExtractPaletteDialog extends JDialog {

    private static final String PREF_PAINTS  = "extractPaints" ;
    private static final String PREF_COLOURS = "extractColours" ;
    private static final String PREF_BUILD   = "extractBuildOn" ;

    private final StudioModel     model ;
    private final ImageDocument   doc ;
    private final Consumer<String> status ;
    private final Preferences     prefs ;

    private final JSpinner     paints ;
    private final JSpinner     colours ;
    private final JCheckBox    buildOn = new JCheckBox() ;
    private final JProgressBar progress = new JProgressBar( 0, 1000 ) ;
    private final JLabel       summary  = new JLabel( " " ) ;
    private final JPanel       paintList  = column() ;
    private final JPanel       colourList = column() ;
    private final JButton      addButton   = new JButton() ;
    private final JButton      addToButton = new JButton( "Add to…" ) ;
    private final JButton      newButton   = new JButton( "New palette" ) ;
    private final Timer        debounce ;

    private SwingWorker<Found, Double> worker ;
    private Found found ;

    /** What a run found: the result and the paints it started from. */
    private record Found( PaletteOptimiser.Outcome outcome, List<OptimalMixSearch.Candidate> start ) {}

    /** @param status receives a line for the status bar after a palette change */
    public ExtractPaletteDialog( Window owner, StudioModel model, ImageDocument doc, Preferences prefs,
                                 Consumer<String> status ) {
        super( owner, "Extract palette from " + doc.source().getName(), ModalityType.APPLICATION_MODAL ) ;
        this.model  = model ;
        this.doc    = doc ;
        this.prefs  = prefs ;
        this.status = status ;

        paints  = new JSpinner( new SpinnerNumberModel( clamp( prefs.getInt( PREF_PAINTS, 6 ), 1, 12 ), 1, 12, 1 ) ) ;
        colours = new JSpinner( new SpinnerNumberModel( clamp( prefs.getInt( PREF_COLOURS, 10 ), 3, 16 ), 3, 16, 1 ) ) ;
        paints .setToolTipText( "The most paints to suggest; fewer come back if more wouldn't help" ) ;
        colours.setToolTipText( "How many main colours to find in the image (each weighted by its share of the image)" ) ;

        int inPalette = model.palettePaintCandidates().size() ;
        buildOn.setText( "Build on “" + model.getPaletteName() + "” (" + inPalette + ( inPalette == 1 ? " paint)" : " paints)" ) ) ;
        buildOn.setToolTipText( "Keep the active palette's paints and suggest the ones that best complement them" ) ;
        buildOn.setSelected( inPalette > 0 && prefs.getBoolean( PREF_BUILD, true ) ) ;
        buildOn.setVisible( inPalette > 0 ) ;

        debounce = new Timer( 400, e -> run() ) ;
        debounce.setRepeats( false ) ;
        paints .addChangeListener( e -> settingsChanged() ) ;
        colours.addChangeListener( e -> settingsChanged() ) ;
        buildOn.addActionListener( e -> settingsChanged() ) ;

        addButton.setText( "Add to “" + model.getPaletteName() + "”" ) ;
        addButton.setToolTipText( "Add the suggested paints to the active palette (one undo step)" ) ;
        addToButton.setToolTipText( "Add the suggested paints to another open palette, which becomes active" ) ;
        addToButton.setVisible( model.getOpenPalettes().size() > 1 ) ;
        newButton.setToolTipText( "Open a new, unsaved palette with these paints, in its own tab" ) ;
        addButton.addActionListener( e -> addToPalette( model.getActivePaletteIndex() ) ) ;
        addToButton.addActionListener( e -> chooseOtherPalette() ) ;
        newButton.addActionListener( e -> createPalette() ) ;
        JButton close = new JButton( "Close" ) ;
        close.addActionListener( e -> dispose() ) ;

        // Layout
        JPanel settings = new JPanel( new FlowLayout( FlowLayout.LEFT, 8, 0 ) ) ;
        settings.add( new JLabel( "Paints" ) ) ;
        settings.add( paints ) ;
        settings.add( Box.createHorizontalStrut( 6 ) ) ;
        settings.add( new JLabel( "Image colours" ) ) ;
        settings.add( colours ) ;
        settings.add( Box.createHorizontalStrut( 6 ) ) ;
        settings.add( buildOn ) ;

        JPanel lists = new JPanel( new GridLayout( 1, 2, 12, 0 ) ) ;
        lists.add( titled( "Suggested paints", paintList ) ) ;
        lists.add( titled( "Image colours and their best mixes", colourList ) ) ;

        JPanel progressRow = new JPanel( new BorderLayout( 8, 0 ) ) ;
        progress.setPreferredSize( new Dimension( 160, progress.getPreferredSize().height ) ) ;
        progressRow.add( summary, BorderLayout.CENTER ) ;
        progressRow.add( progress, BorderLayout.EAST ) ;

        JPanel buttons = new JPanel( new FlowLayout( FlowLayout.RIGHT, 8, 0 ) ) ;
        buttons.add( addButton ) ;
        buttons.add( addToButton ) ;
        buttons.add( newButton ) ;
        buttons.add( close ) ;

        JPanel south = new JPanel() ;
        south.setLayout( new BoxLayout( south, BoxLayout.Y_AXIS ) ) ;
        progressRow.setAlignmentX( Component.LEFT_ALIGNMENT ) ;
        buttons.setAlignmentX( Component.LEFT_ALIGNMENT ) ;
        south.add( progressRow ) ;
        south.add( Box.createVerticalStrut( 10 ) ) ;
        south.add( buttons ) ;

        JPanel root = new JPanel( new BorderLayout( 0, 10 ) ) ;
        root.setBorder( BorderFactory.createEmptyBorder( 12, 12, 12, 12 ) ) ;
        root.add( settings, BorderLayout.NORTH ) ;
        root.add( lists, BorderLayout.CENTER ) ;
        root.add( south, BorderLayout.SOUTH ) ;
        setContentPane( root ) ;
        getRootPane().setDefaultButton( isPaletteInUse() ? addButton : newButton ) ;

        addWindowListener( new WindowAdapter() {
            @Override
            public void windowClosed( WindowEvent e ) {
                debounce.stop() ;
                if( worker != null ) worker.cancel( true ) ;
            }
        } ) ;

        setSize( 820, 520 ) ;
        setLocationRelativeTo( owner ) ;
        showFound( null ) ;
        run() ;
    }

    /** True if the active palette has colours or a file (an untouched untitled one is better replaced by a new palette). */
    private boolean isPaletteInUse() {
        return model.getPalette().size() > 0 || model.getPaletteFile() != null ;
    }

    // ---------------- Running ----------------

    private void settingsChanged() {
        prefs.putInt( PREF_PAINTS, (Integer) paints.getValue() ) ;
        prefs.putInt( PREF_COLOURS, (Integer) colours.getValue() ) ;
        if( buildOn.isVisible() ) prefs.putBoolean( PREF_BUILD, buildOn.isSelected() ) ;
        if( worker != null ) worker.cancel( true ) ;
        debounce.restart() ;
    }

    private void run() {
        if( worker != null ) worker.cancel( true ) ;
        int k   = (Integer) colours.getValue() ;
        int add = (Integer) paints.getValue() ;
        List<OptimalMixSearch.Candidate> start = buildOn.isSelected() ? model.palettePaintCandidates() : List.of() ;
        List<OptimalMixSearch.Candidate> pool  = model.supplyCandidates() ;
        PaletteOptimiser optimiser = model.newPaletteOptimiser() ;

        found = null ;
        showFound( null ) ;
        progress.setValue( 0 ) ;
        progress.setVisible( true ) ;
        summary.setText( "Finding the image's main colours…" ) ;
        SwingWorker<Found, Double> w = new SwingWorker<>() {
            @Override
            protected Found doInBackground() {
                List<ColourClusters.Cluster> cl = doc.clusters( k, this::isCancelled ).orElseThrow( CancellationException::new ) ;
                publish( -1.0 ) ;
                List<PaletteOptimiser.Target> targets = new ArrayList<>() ;
                for( ColourClusters.Cluster c : cl ) targets.add( new PaletteOptimiser.Target( c.rgb(), c.share() ) ) ;
                PaletteOptimiser.Outcome o = optimiser.optimise( targets, pool, start, add, this::isCancelled, p -> publish( p ) ) ;
                return new Found( o, start ) ;
            }

            @Override
            protected void process( List<Double> chunks ) {
                if( worker != this ) return ;
                double last = chunks.get( chunks.size() - 1 ) ;
                if( last < 0 ) summary.setText( "Choosing paints…" ) ;
                else progress.setValue( (int) Math.round( last * 1000 ) ) ;
            }

            @Override
            protected void done() {
                if( worker != this ) return ;
                worker = null ;
                progress.setVisible( false ) ;
                if( isCancelled() ) return ;
                try {
                    found = get() ;
                    showFound( found ) ;
                }
                catch( Exception e ) {
                    Throwable cause = e.getCause() != null ? e.getCause() : e ;
                    if( cause instanceof CancellationException ) return ;
                    summary.setText( "Could not extract a palette: " + cause.getMessage() ) ;
                }
            }
        } ;
        worker = w ;
        w.execute() ;
    }

    // ---------------- Showing ----------------

    private void showFound( Found f ) {
        paintList.removeAll() ;
        colourList.removeAll() ;
        boolean any = f != null && !f.outcome().added().isEmpty() ;
        addButton.setEnabled( any ) ;
        addToButton.setEnabled( any ) ;
        newButton.setEnabled( f != null && ( any || !f.start().isEmpty() ) ) ;
        if( f == null ) {
            refresh() ;
            return ;
        }
        PaletteOptimiser.Outcome o = f.outcome() ;

        for( OptimalMixSearch.Candidate c : f.start() ) {
            paintList.add( row( swatch( c.color().rgb().toAwtColor(), false ), c.ref().id(), "in palette" ) ) ;
        }
        int i = 1 ;
        for( OptimalMixSearch.Candidate c : o.added() ) {
            paintList.add( row( swatch( c.color().rgb().toAwtColor(), false ), "<html><b>" + c.ref().id() + "</b></html>",
                                ( f.start().isEmpty() ? "" : "new · " ) + "#" + i++ ) ) ;
        }
        if( o.added().isEmpty() ) paintList.add( grey( "Nothing to add: more paints wouldn't bring the mixes closer" ) ) ;

        for( PaletteOptimiser.Coverage c : o.coverage() ) colourList.add( coverageRow( c ) ) ;

        String startText = f.start().isEmpty() ? ""
                : String.format( Locale.ROOT, "from %.1f with the palette alone ", o.startDeltaE() ) ;
        summary.setText( String.format( Locale.ROOT, "<html>Weighted mean ΔE <b>%.1f</b> (%s) %s· %d paint%s suggested%s</html>",
                o.meanDeltaE(), OkLab.closeness( o.meanDeltaE() ), startText, o.added().size(), o.added().size() == 1 ? "" : "s",
                o.stoppedEarly() ? ", stopped early as more wouldn't help" : "" ) ) ;
        refresh() ;
    }

    private JComponent coverageRow( PaletteOptimiser.Coverage c ) {
        JPanel p = new JPanel() ;
        p.setLayout( new BoxLayout( p, BoxLayout.X_AXIS ) ) ;
        p.setOpaque( false ) ;
        p.setAlignmentX( Component.LEFT_ALIGNMENT ) ;
        JLabel target = small( String.format( Locale.ROOT, "%2.0f%%", c.target().weight() * 100 ) ) ;
        target.setIcon( swatch( c.target().rgb().toAwtColor(), false ) ) ;
        target.setToolTipText( c.target().rgb().toHex() + " · " + Math.round( c.target().weight() * 100 ) + "% of the image" ) ;
        target.setPreferredSize( new Dimension( 64, 20 ) ) ;
        target.setMaximumSize( new Dimension( 64, 20 ) ) ;
        p.add( target ) ;
        p.add( small( "→ " ) ) ;
        OptimalMixSearch.Result r = c.best() ;
        if( r == null ) {
            p.add( grey( "no paints" ) ) ;
            return p ;
        }
        JLabel mix = small( String.format( Locale.ROOT, "ΔE %.1f", r.deltaE() ) ) ;
        mix.setIcon( swatch( r.color().rgb().toAwtColor(), true ) ) ;
        mix.setPreferredSize( new Dimension( 74, 20 ) ) ;
        mix.setMaximumSize( new Dimension( 74, 20 ) ) ;
        mix.setToolTipText( r.color().rgb().toHex() + " · " + OkLab.closeness( r.deltaE() ) ) ;
        if( r.deltaE() > 5 ) mix.setForeground( UIManager.getColor( "Component.error.focusedBorderColor" ) ) ;
        p.add( mix ) ;
        JLabel recipe = grey( recipe( r ) ) ;
        recipe.setToolTipText( recipe.getText() ) ;
        p.add( recipe ) ;
        p.add( Box.createHorizontalGlue() ) ;
        return p ;
    }

    /** "5 Grass Green + 2 Deep Green · 60%". */
    private String recipe( OptimalMixSearch.Result r ) {
        StringBuilder sb = new StringBuilder() ;
        for( Ingredient i : r.recipe() ) {
            if( sb.length() > 0 ) sb.append( " + " ) ;
            if( r.recipe().size() > 1 ) sb.append( i.parts() ).append( ' ' ) ;
            sb.append( model.displayName( i.ref() ) ) ;
        }
        if( r.strength() < 1 ) sb.append( " · " ).append( Math.round( r.strength() * 100 ) ).append( "% strength" ) ;
        return sb.toString() ;
    }

    private void refresh() {
        paintList.revalidate() ;
        paintList.repaint() ;
        colourList.revalidate() ;
        colourList.repaint() ;
    }

    // ---------------- Using the result ----------------

    /** Adds the suggestions to open palette {@code index}, which becomes the active one. */
    private void addToPalette( int index ) {
        if( found == null || found.outcome().added().isEmpty() ) return ;
        List<ColorRef> refs = refs( found.outcome().added() ) ;
        model.addAllToPalette( index, refs, "Add " + refs.size() + " paints from " + doc.source().getName() ) ;
        status.accept( "Added " + refs.size() + ( refs.size() == 1 ? " paint" : " paints" ) + " to “" + model.getPaletteName() + "”" ) ;
        dispose() ;
    }

    /** A menu of the other open palettes, under the Add to… button. */
    private void chooseOtherPalette() {
        javax.swing.JPopupMenu menu = new javax.swing.JPopupMenu() ;
        List<StudioModel.OpenPaletteInfo> open = model.getOpenPalettes() ;
        for( int i = 0; i < open.size(); i++ ) {
            if( i == model.getActivePaletteIndex() ) continue ;
            final int index = i ;
            StudioModel.OpenPaletteInfo p = open.get( i ) ;
            javax.swing.JMenuItem item = new javax.swing.JMenuItem( p.name() + ( p.dirty() ? " •" : "" )
                    + "  (" + p.palette().members().size() + " colours)" ) ;
            item.addActionListener( e -> addToPalette( index ) ) ;
            menu.add( item ) ;
        }
        menu.show( addToButton, 0, addToButton.getHeight() ) ;
    }

    private void createPalette() {
        if( found == null ) return ;
        List<ColorRef> refs = new ArrayList<>( refs( found.start() ) ) ;
        refs.addAll( refs( found.outcome().added() ) ) ;
        if( refs.isEmpty() ) return ;
        String name = doc.source().getName().replaceFirst( "\\.[^.]*$", "" ) + " palette" ;
        model.startNewPalette( name, refs, "Paints from " + doc.source().getName() ) ;
        status.accept( "Opened a new palette “" + name + "” with " + refs.size() + " paints (not saved yet)" ) ;
        dispose() ;
    }

    private static List<ColorRef> refs( List<OptimalMixSearch.Candidate> cs ) {
        List<ColorRef> out = new ArrayList<>() ;
        for( OptimalMixSearch.Candidate c : cs ) out.add( c.ref() ) ;
        return out ;
    }

    // ---------------- Building ----------------

    private static JPanel column() {
        JPanel p = new JPanel() ;
        p.setLayout( new BoxLayout( p, BoxLayout.Y_AXIS ) ) ;
        p.setBorder( BorderFactory.createEmptyBorder( 4, 6, 4, 6 ) ) ;
        return p ;
    }

    private static JComponent titled( String title, JPanel list ) {
        JPanel holder = new JPanel( new BorderLayout() ) ;
        holder.add( list, BorderLayout.NORTH ) ;
        JScrollPane sp = new JScrollPane( holder ) ;
        sp.getVerticalScrollBar().setUnitIncrement( 16 ) ;
        JLabel t = new JLabel( title ) ;
        t.putClientProperty( FlatClientProperties.STYLE_CLASS, "h4" ) ;
        t.setBorder( BorderFactory.createEmptyBorder( 0, 0, 4, 0 ) ) ;
        JPanel p = new JPanel( new BorderLayout() ) ;
        p.add( t, BorderLayout.NORTH ) ;
        p.add( sp, BorderLayout.CENTER ) ;
        return p ;
    }

    private static JComponent row( SwatchIcon icon, String name, String note ) {
        JPanel p = new JPanel() ;
        p.setLayout( new BoxLayout( p, BoxLayout.X_AXIS ) ) ;
        p.setOpaque( false ) ;
        p.setAlignmentX( Component.LEFT_ALIGNMENT ) ;
        JLabel l = new JLabel( name ) ;
        l.setIcon( icon ) ;
        l.setIconTextGap( 6 ) ;
        p.add( l ) ;
        p.add( Box.createHorizontalStrut( 8 ) ) ;
        p.add( grey( note ) ) ;
        p.add( Box.createHorizontalGlue() ) ;
        p.setBorder( BorderFactory.createEmptyBorder( 2, 0, 2, 0 ) ) ;
        return p ;
    }

    private static SwatchIcon swatch( Color c, boolean mix ) {
        return SwatchIcon.of( 16, c, mix ) ;
    }

    private static JLabel small( String text ) {
        JLabel l = new JLabel( text ) ;
        l.putClientProperty( FlatClientProperties.STYLE_CLASS, "small" ) ;
        return l ;
    }

    private static JLabel grey( String text ) {
        JLabel l = small( text ) ;
        l.setForeground( UIManager.getColor( "Label.disabledForeground" ) ) ;
        return l ;
    }

    private static int clamp( int v, int lo, int hi ) {
        return Math.max( lo, Math.min( hi, v ) ) ;
    }

    /** Opens the dialog over a component's window. */
    public static void show( Component over, StudioModel model, ImageDocument doc, Preferences prefs,
                             Consumer<String> status ) {
        new ExtractPaletteDialog( SwingUtilities.getWindowAncestor( over ), model, doc, prefs, status ).setVisible( true ) ;
    }
}
