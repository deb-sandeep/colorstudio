package com.sandy.colorstudio.ui.mixing;

import com.sandy.colorstudio.ui.common.Icons ;
import com.sandy.colorstudio.ui.common.Icons.Glyph ;
import com.formdev.flatlaf.FlatClientProperties ;
import com.sandy.colorstudio.colorwheel.HueFamily ;
import com.sandy.colorstudio.core.mixing.OkLab ;
import com.sandy.colorstudio.core.mixing.OptimalMixSearch.Result ;
import com.sandy.colorstudio.model.SearchSettings ;
import com.sandy.colorstudio.model.StudioModel ;
import com.sandy.colorstudio.model.Target ;
import com.sandy.colorstudio.model.event.ModelEvent ;
import com.sandy.colorstudio.ui.common.SwatchIcon ;
import com.sandy.colorstudio.ui.theme.UiKeys ;

import javax.swing.BorderFactory ;
import javax.swing.Box ;
import javax.swing.BoxLayout ;
import javax.swing.Icon ;
import javax.swing.JButton ;
import javax.swing.JCheckBox ;
import javax.swing.JComboBox ;
import javax.swing.JComponent ;
import javax.swing.JLabel ;
import javax.swing.JMenuItem ;
import javax.swing.JPanel ;
import javax.swing.JPopupMenu ;
import javax.swing.JProgressBar ;
import javax.swing.JSlider ;
import javax.swing.JTextField ;
import javax.swing.UIManager ;
import java.awt.BasicStroke ;
import java.awt.Color ;
import java.awt.Component ;
import java.awt.Dimension ;
import java.awt.FlowLayout ;
import java.awt.Graphics ;
import java.awt.Graphics2D ;
import java.awt.RenderingHints ;
import java.awt.Toolkit ;
import java.util.List ;
import java.util.Locale ;

/**
 * The target and the optimal-mix search, at the top of the mixing pane:
 * <pre>
 *  ◎ [■] Burnt Sienna  #8A5A3C · r 0.60 · θ -155° · L 0.45   L ━━●━━   Live mix ΔE 2.3 · very close   [#______] ×
 *  Up to [3 colours ▾]  ☑ Prefer palette colours  ☑ Allow water   [Find optimal mix]  [Other recipes ▾]  [↶ Mix before search]
 * </pre>
 * While a search runs, Find turns into a progress bar and a Cancel button.
 */
class TargetStrip extends JPanel {

    private static final int SWATCH = 30 ;

    private final StudioModel     model ;
    private final MixSearchRunner runner ;

    private final JLabel        swatch   = new JLabel() ;
    private final JLabel        title    = new JLabel() ;
    private final JLabel        values   = new JLabel() ;
    private final JLabel        lLabel   = new JLabel( "L" ) ;
    private final JSlider       lSlider  = new JSlider( 0, 100, 65 ) ;
    private final JLabel        delta    = new JLabel() ;
    private final JTextField    hex      = new JTextField( 7 ) ;
    private final JButton       clear    = new JButton( "×" ) ;

    private final JComboBox<String> maxColours = new JComboBox<>( new String[]{ "1 colour", "2 colours", "3 colours" } ) ;
    private final JCheckBox     preferPalette = new JCheckBox( "Prefer palette colours" ) ;
    private final JCheckBox     allowWater    = new JCheckBox( "Allow water" ) ;
    private final JButton       find     = new JButton( "Find optimal mix" ) ;
    private final JProgressBar  progress = new JProgressBar( 0, 1000 ) ;
    private final JButton       cancel   = new JButton( "Cancel" ) ;
    private final JButton       others   = new JButton( "Other recipes ▾" ) ;
    private final JButton       restore  = new JButton( "↶ Mix before search" ) ;

    private boolean syncing ;

    TargetStrip( StudioModel model, MixSearchRunner runner ) {
        this.model  = model ;
        this.runner = runner ;

        setLayout( new BoxLayout( this, BoxLayout.Y_AXIS ) ) ;
        setBorder( BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder( 0, 0, 1, 0, UIManager.getColor( "Separator.foreground" ) ),
                BorderFactory.createEmptyBorder( 4, 8, 4, 8 ) ) ) ;

        // ---- Row 1: the target
        title .setFont( title.getFont().deriveFont( java.awt.Font.BOLD ) ) ;
        values.putClientProperty( FlatClientProperties.STYLE_CLASS, "small" ) ;
        delta .putClientProperty( FlatClientProperties.STYLE_CLASS, "small" ) ;
        lLabel.putClientProperty( FlatClientProperties.STYLE_CLASS, "small" ) ;
        lSlider.setPreferredSize( new Dimension( 110, lSlider.getPreferredSize().height ) ) ;
        lSlider.setToolTipText( "Lightness of the target, keeping its place on the wheel" ) ;
        lSlider.addChangeListener( e -> {
            if( !syncing ) model.setTargetLightness( lSlider.getValue() / 100.0 ) ;
        } ) ;

        hex.putClientProperty( FlatClientProperties.PLACEHOLDER_TEXT, "#RRGGBB" ) ;
        hex.setToolTipText( "Type a colour and press Enter to make it the target" ) ;
        hex.addActionListener( e -> {
            try {
                model.setTarget( Target.ofHex( hex.getText() ) ) ;
                hex.setText( "" ) ;
            }
            catch( IllegalArgumentException ex ) {
                Toolkit.getDefaultToolkit().beep() ;
            }
        } ) ;
        clear.setText( "Clear target" ) ;
        Icons.iconOnly( clear, Glyph.CLOSE ) ;
        clear.addActionListener( e -> model.setTarget( null ) ) ;

        JPanel text = new JPanel() ;
        text.setLayout( new BoxLayout( text, BoxLayout.Y_AXIS ) ) ;
        text.setOpaque( false ) ;
        text.add( title ) ;
        text.add( values ) ;

        JPanel row1 = row() ;
        row1.add( swatch ) ;
        row1.add( Box.createHorizontalStrut( 6 ) ) ;
        row1.add( text ) ;
        row1.add( Box.createHorizontalStrut( 6 ) ) ;
        row1.add( lLabel ) ;
        row1.add( lSlider ) ;
        row1.add( Box.createHorizontalStrut( 6 ) ) ;
        row1.add( delta ) ;
        row1.add( Box.createHorizontalGlue() ) ;
        row1.add( hex ) ;
        row1.add( clear ) ;

        // ---- Row 2: the search
        JLabel upTo = new JLabel( "Up to" ) ;
        upTo.putClientProperty( FlatClientProperties.STYLE_CLASS, "small" ) ;
        maxColours.setToolTipText( "Most colours a recipe may use" ) ;
        maxColours.setMaximumSize( maxColours.getPreferredSize() ) ;
        preferPalette.setToolTipText( "Favour colours already in the custom palette, unless others are clearly closer" ) ;
        allowWater.setToolTipText( "Let the search thin a recipe with water to reach a paler target" ) ;
        maxColours.addActionListener( e -> settings( model.getSearchSettings().withMaxColours( maxColours.getSelectedIndex() + 1 ) ) ) ;
        preferPalette.addActionListener( e -> settings( model.getSearchSettings().withPreferPalette( preferPalette.isSelected() ) ) ) ;
        allowWater.addActionListener( e -> settings( model.getSearchSettings().withAllowWater( allowWater.isSelected() ) ) ) ;

        find.setToolTipText( "Try every paint and palette mix, alone and in pairs and threes, and fill the wells with the closest" ) ;
        Icons.iconOnly( find, Glyph.SEARCH ) ;
        Icons.iconOnly( cancel, Glyph.STOP ) ;
        cancel.setToolTipText( "Stop the search" ) ;
        find.addActionListener( e -> runner.start() ) ;
        progress.setPreferredSize( new Dimension( 160, 8 ) ) ;
        progress.setMaximumSize( new Dimension( 160, 8 ) ) ;
        progress.setStringPainted( false ) ;
        progress.setVisible( false ) ;
        cancel.setVisible( false ) ;
        cancel.addActionListener( e -> runner.cancel() ) ;
        others.setText( "Other recipes" ) ;
        others.setToolTipText( "The next best recipes the search found" ) ;
        Icons.iconOnly( others, Glyph.LIST ) ;
        others.addActionListener( e -> showOthers() ) ;
        restore.setText( "Mix before search" ) ;
        restore.setToolTipText( "Put back the wells as they were before the search filled them" ) ;
        Icons.iconOnly( restore, Glyph.RESTORE ) ;
        restore.addActionListener( e -> model.restoreMixBeforeSearch() ) ;

        JPanel row2 = row() ;
        row2.add( Box.createHorizontalStrut( 4 ) ) ;
        row2.add( upTo ) ;
        row2.add( Box.createHorizontalStrut( 6 ) ) ;
        row2.add( maxColours ) ;
        row2.add( preferPalette ) ;
        row2.add( allowWater ) ;
        row2.add( Box.createHorizontalStrut( 8 ) ) ;
        row2.add( find ) ;
        row2.add( progress ) ;
        row2.add( Box.createHorizontalStrut( 8 ) ) ;
        row2.add( cancel ) ;
        row2.add( Box.createHorizontalGlue() ) ;
        row2.add( others ) ;
        row2.add( restore ) ;

        add( row1 ) ;
        add( Box.createVerticalStrut( 3 ) ) ;
        add( row2 ) ;

        model.addListener( e -> {
            if( e instanceof ModelEvent.TargetChanged || e instanceof ModelEvent.MixingChanged
                || e instanceof ModelEvent.SearchChanged ) sync() ;
        } ) ;
        runner.addListener( s -> { showProgress( s.progress() ) ; sync() ; } ) ;
        sync() ;
    }

    private void settings( SearchSettings s ) {
        if( !syncing ) model.setSearchSettings( s ) ;
    }

    private static JPanel row() {
        JPanel p = new JPanel() ;
        p.setLayout( new BoxLayout( p, BoxLayout.X_AXIS ) ) ;
        p.setOpaque( false ) ;
        p.setAlignmentX( Component.LEFT_ALIGNMENT ) ;
        return p ;
    }

    private void sync() {
        syncing = true ;
        try {
            Target t = model.getTarget().orElse( null ) ;
            swatch.setIcon( new TargetSwatch( t == null ? null : t.rgb().toAwtColor() ) ) ;
            if( t == null ) {
                title .setText( "No target" ) ;
                values.setText( "⌥⇧-click the wheel, type a hex, or right-click a colour → Set as target" ) ;
            }
            else {
                title .setText( t.describe() ) ;
                values.setText( String.format( Locale.ROOT, "%s · r %.2f · θ %d° · L %.2f · %s", t.rgb().toHex(),
                                               t.placement().r(), Math.round( t.placement().theta() ),
                                               t.placement().lightness(),
                                               HueFamily.of( t.placement().theta() ).getDisplayName() ) ) ;
                lSlider.setValue( (int) Math.round( t.placement().lightness() * 100 ) ) ;
            }
            lLabel .setVisible( t != null ) ;
            lSlider.setVisible( t != null ) ;
            clear  .setVisible( t != null ) ;

            Double d = model.liveMixDelta().orElse( null ) ;
            delta.setVisible( d != null ) ;
            if( d != null ) {
                delta.setText( String.format( Locale.ROOT, "<html>Live mix <b>ΔE %.1f</b> · %s</html>", d, OkLab.closeness( d ) ) ) ;
                delta.setToolTipText( "How far the live mix is from the target (OKLab ΔE × 100; about 2 is just noticeable side by side)" ) ;
            }

            SearchSettings s = model.getSearchSettings() ;
            maxColours   .setSelectedIndex( s.maxColours() - 1 ) ;
            preferPalette.setSelected( s.preferPalette() ) ;
            allowWater   .setSelected( s.allowWater() ) ;

            boolean running = runner.isRunning() ;
            find    .setVisible( !running ) ;
            find    .setEnabled( t != null ) ;
            progress.setVisible( running ) ;
            cancel  .setVisible( running ) ;
            others  .setVisible( model.getSearchResults().size() > 1 && !running ) ;
            restore .setVisible( model.canRestoreMixBeforeSearch() && !running ) ;
        }
        finally {
            syncing = false ;
        }
        revalidate() ;
        repaint() ;
    }

    private void showProgress( double p ) {
        progress.setValue( (int) Math.round( p * 1000 ) ) ;
    }

    private void showOthers() {
        List<Result> results = model.getSearchResults() ;
        JPopupMenu menu = new JPopupMenu() ;
        for( Result r : results ) {
            String water = r.strength() < 1 ? String.format( " + water, %d%% strength", Math.round( r.strength() * 100 ) ) : ", no water" ;
            JMenuItem item = new JMenuItem( String.format( Locale.ROOT, "<html><b>ΔE %.1f</b> · %s%s</html>",
                                                           r.deltaE(), model.autoMixName( r.recipe() ), water ),
                                            SwatchIcon.of( 16, r.color().rgb().toAwtColor(), true ) ) ;
            item.addActionListener( e -> model.applySearchResult( r ) ) ;
            menu.add( item ) ;
        }
        menu.show( others, 0, others.getHeight() ) ;
    }

    /** The target swatch: the colour inside a magenta ring, or a dashed ring when there is none. */
    private static final class TargetSwatch implements Icon {
        private final Color fill ;

        TargetSwatch( Color fill ) {
            this.fill = fill ;
        }

        @Override
        public void paintIcon( Component c, Graphics g0, int x, int y ) {
            Graphics2D g = (Graphics2D) g0.create() ;
            g.setRenderingHint( RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON ) ;
            Color ring = UiKeys.color( UiKeys.TARGET_COLOR ) ;
            if( fill != null ) {
                g.setColor( fill ) ;
                g.fillOval( x + 4, y + 4, SWATCH - 8, SWATCH - 8 ) ;
                g.setColor( ring ) ;
                g.setStroke( new BasicStroke( 2f ) ) ;
            }
            else {
                g.setColor( ring ) ;
                g.setStroke( new BasicStroke( 1.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 10f, new float[]{ 3f, 3f }, 0f ) ) ;
            }
            g.drawOval( x + 1, y + 1, SWATCH - 3, SWATCH - 3 ) ;
            g.dispose() ;
        }

        @Override public int getIconWidth()  { return SWATCH ; }
        @Override public int getIconHeight() { return SWATCH ; }
    }
}
