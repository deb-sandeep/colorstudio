package com.sandy.colorstudio.ui.image;

import com.formdev.flatlaf.FlatClientProperties ;
import com.sandy.colorstudio.image.filter.GaussianBlur ;
import com.sandy.colorstudio.image.filter.Pixelate ;
import com.sandy.colorstudio.ui.common.Icons ;
import com.sandy.colorstudio.ui.common.Icons.Glyph ;

import javax.swing.Action ;
import javax.swing.ButtonGroup ;
import javax.swing.JButton ;
import javax.swing.JComponent ;
import javax.swing.JLabel ;
import javax.swing.JPanel ;
import javax.swing.JSlider ;
import javax.swing.JToggleButton ;
import javax.swing.Timer ;
import java.awt.Dimension ;
import java.util.function.IntConsumer ;
import java.util.prefs.Preferences ;

/**
 * The Blur / pixelate section of the tool control panel, shown while Blur /
 * pixelate region or Select region is the tool:
 *
 * <pre>
 *   [ Blur ][ Pixelate ]
 *   Blur σ                 4
 *   ———————o———————————————
 *   Pixelate block      8 px
 *   ——o————————————————————
 *   Applies to the selection…
 *   Undo  Redo  Undo all
 * </pre>
 *
 * Blur and Pixelate are a switch: which of the two a drag with the region
 * tool applies. Moving a slider applies it straight away (while dragging,
 * once it pauses for a moment; and on letting go) to the selected region if
 * there is one, else to the whole image, changing that area's blur or
 * pixelation rather than adding another; 0 (or 1 px) takes it off. The line
 * under the sliders says which. Undo, Redo and Undo all work on the image's
 * own history. The mode, σ and block size are app preferences.
 */
public class OperationsControls {

    /** What a drag with the region tool does. */
    public enum Mode { BLUR, PIXELATE }

    public static final int DEFAULT_SIGMA = 4, DEFAULT_BLOCK = 8 ;
    private static final String PREF_SIGMA = "opsBlurSigma", PREF_BLOCK = "opsPixelBlock", PREF_MODE = "opsMode" ;
    /** While a slider is dragged, its value is applied once it pauses this long. */
    private static final int SETTLE_MS = 150 ;

    private final Preferences prefs ;
    private final Action      undo, redo, undoAll ;
    private final IntConsumer onSigma, onBlock ;
    private final Timer       sigmaSettle, blockSettle ;

    private JPanel  bar ;
    private JSlider sigmaSlider, blockSlider ;
    private JLabel  scopeLabel ;
    private boolean selected ;
    private Mode    mode ;
    private boolean imageReady = true ;
    private int     firedSigma = -1, firedBlock = -1 ;   // the values last applied, so a pause then a release applies once

    /**
     * @param undo, redo, undoAll  the image's own history
     * @param onSigma, onBlock     called when a slider moves (settled), to apply the new value
     */
    public OperationsControls( Preferences prefs, Action undo, Action redo, Action undoAll,
                          IntConsumer onSigma, IntConsumer onBlock ) {
        this.prefs   = prefs ;
        this.undo    = undo ;
        this.redo    = redo ;
        this.undoAll = undoAll ;
        this.onSigma = onSigma ;
        this.onBlock = onBlock ;
        this.mode    = "PIXELATE".equals( prefs.get( PREF_MODE, "BLUR" ) ) ? Mode.PIXELATE : Mode.BLUR ;
        sigmaSettle  = new Timer( SETTLE_MS, e -> fireSigma() ) ;
        blockSettle  = new Timer( SETTLE_MS, e -> fireBlock() ) ;
        sigmaSettle.setRepeats( false ) ;
        blockSettle.setRepeats( false ) ;
    }

    /** What a drag with the region tool applies. */
    public Mode mode() {
        return mode ;
    }

    /** The blur's σ (0 = none). */
    public int sigma() {
        return sigmaSlider != null ? sigmaSlider.getValue()
                                   : clamp( prefs.getInt( PREF_SIGMA, DEFAULT_SIGMA ), 0, (int) GaussianBlur.MAX_SIGMA ) ;
    }

    /** The pixelation's block size (1 = none). */
    public int block() {
        return blockSlider != null ? blockSlider.getValue()
                                   : clamp( prefs.getInt( PREF_BLOCK, DEFAULT_BLOCK ), Pixelate.MIN_BLOCK, Pixelate.MAX_BLOCK ) ;
    }

    public JComponent component() {
        if( bar == null ) buildBar() ;
        return bar ;
    }

    /** The sliders work only while there is an image to apply them to. */
    public void setImageReady( boolean ready ) {
        imageReady = ready ;
        if( bar == null ) return ;
        sigmaSlider.setEnabled( ready ) ;
        blockSlider.setEnabled( ready ) ;
    }

    /**
     * Forgets which values were applied last, so the next slider move
     * applies even if it returns to one of them (e.g. after the selection
     * changed).
     */
    public void resetApplied() {
        firedSigma = -1 ;
        firedBlock = -1 ;
    }

    // ---------------- Building ----------------

    private void buildBar() {
        ButtonGroup modes = new ButtonGroup() ;
        JToggleButton blurMode     = modeButton( "Blur", Glyph.BLUR,
                "Dragging a region with the tool blurs it", Mode.BLUR, modes ) ;
        JToggleButton pixelateMode = modeButton( "Pixelate", Glyph.PIXELATE,
                "Dragging a region with the tool pixelates it", Mode.PIXELATE, modes ) ;
        JPanel modeRow = new JPanel( new java.awt.GridLayout( 1, 2, 4, 0 ) ) ;
        modeRow.setOpaque( false ) ;
        modeRow.add( blurMode ) ;
        modeRow.add( pixelateMode ) ;

        sigmaSlider = slider( 0, (int) GaussianBlur.MAX_SIGMA, sigma(), "Blur σ in pixels (0 = none); applies at once" ) ;
        JLabel sigmaLabel = ToolControlPanel.small( String.valueOf( sigmaSlider.getValue() ) ) ;
        sigmaSlider.addChangeListener( e -> {
            sigmaLabel.setText( String.valueOf( sigmaSlider.getValue() ) ) ;
            if( sigmaSlider.getValueIsAdjusting() ) sigmaSettle.restart() ;
            else fireSigma() ;
        } ) ;

        blockSlider = slider( Pixelate.MIN_BLOCK, Pixelate.MAX_BLOCK, block(), "Pixelate block size in pixels (1 = none); applies at once" ) ;
        JLabel blockLabel = ToolControlPanel.small( blockSlider.getValue() + " px" ) ;
        blockSlider.addChangeListener( e -> {
            blockLabel.setText( blockSlider.getValue() + " px" ) ;
            if( blockSlider.getValueIsAdjusting() ) blockSettle.restart() ;
            else fireBlock() ;
        } ) ;

        scopeLabel = ToolControlPanel.caption( "" ) ;
        showScope() ;

        bar = ToolControlPanel.rows(
                ToolControlPanel.fill( modeRow ),
                ToolControlPanel.gap( 10 ),
                ToolControlPanel.spread( ToolControlPanel.small( "Blur σ" ), sigmaLabel ),
                ToolControlPanel.fill( sigmaSlider ),
                ToolControlPanel.gap( 6 ),
                ToolControlPanel.spread( ToolControlPanel.small( "Pixelate block" ), blockLabel ),
                ToolControlPanel.fill( blockSlider ),
                ToolControlPanel.gap( 6 ),
                ToolControlPanel.fill( scopeLabel ),
                ToolControlPanel.gap( 8 ),
                ToolControlPanel.line( button( undo, Glyph.UNDO ), button( redo, Glyph.REDO ), button( undoAll, Glyph.UNDO_ALL ) ) ) ;
        setImageReady( imageReady ) ;
    }

    /** Says what the sliders act on: the selected region, or (none) the whole image. */
    public void setSelection( boolean selected ) {
        this.selected = selected ;
        if( scopeLabel != null ) showScope() ;
    }

    private void showScope() {
        scopeLabel.setText( "<html><body style='width:" + ( ToolControlPanel.COLUMN_WIDTH - 90 ) + "px'>"
                            + ( selected ? "The sliders act on the selected region. Click the image to clear it."
                                         : "The sliders act on the whole image. Drag on the image to work on a region." )
                            + "</body></html>" ) ;
    }

    private void fireSigma() {
        sigmaSettle.stop() ;
        int v = sigmaSlider.getValue() ;
        if( !sigmaSlider.getValueIsAdjusting() ) prefs.putInt( PREF_SIGMA, v ) ;
        if( v == firedSigma || !imageReady ) return ;
        firedSigma = v ;
        onSigma.accept( v ) ;
    }

    private void fireBlock() {
        blockSettle.stop() ;
        int v = blockSlider.getValue() ;
        if( !blockSlider.getValueIsAdjusting() ) prefs.putInt( PREF_BLOCK, v ) ;
        if( v == firedBlock || !imageReady ) return ;
        firedBlock = v ;
        onBlock.accept( v ) ;
    }

    private JToggleButton modeButton( String name, Glyph g, String tip, Mode m, ButtonGroup group ) {
        JToggleButton b = new JToggleButton( name, Icons.of( g ) ) ;
        b.putClientProperty( FlatClientProperties.STYLE_CLASS, "small" ) ;
        b.setFocusable( false ) ;
        b.setIconTextGap( 4 ) ;
        b.setToolTipText( tip ) ;
        b.setSelected( mode == m ) ;
        b.addActionListener( e -> {
            mode = m ;
            prefs.put( PREF_MODE, m.name() ) ;
        } ) ;
        group.add( b ) ;
        return b ;
    }

    private static JSlider slider( int min, int max, int value, String tip ) {
        JSlider s = new JSlider( min, max, clamp( value, min, max ) ) ;
        s.setFocusable( false ) ;
        s.setToolTipText( tip ) ;
        s.setPreferredSize( new Dimension( 60, s.getPreferredSize().height ) ) ;   // the panel stretches it
        return s ;
    }

    private static JButton button( Action a, Glyph g ) {
        return Icons.iconOnly( new JButton( a ), g ) ;
    }

    private static int clamp( int v, int lo, int hi ) {
        return Math.max( lo, Math.min( hi, v ) ) ;
    }
}
