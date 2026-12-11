package com.sandy.colorstudio.ui.image;

import com.formdev.flatlaf.FlatClientProperties ;
import com.sandy.colorstudio.image.filter.LineSketch ;
import com.sandy.colorstudio.ui.common.Icons ;
import com.sandy.colorstudio.ui.common.Icons.Glyph ;

import javax.swing.JComponent ;
import javax.swing.JLabel ;
import javax.swing.JPanel ;
import javax.swing.JSlider ;
import java.awt.Dimension ;
import java.util.prefs.Preferences ;

/**
 * The line sketch's settings, a section of the tool control panel while
 * the sketch is on: its detail, from 1 (a rough sketch) to 10 (detailed line
 * art), on a slider (the image is redrawn when the slider is let go); its
 * smoothness, from 0 (lines as found) to 10 (steps and wiggles smoothed
 * into flowing curves; an app preference; only a redraw); and
 * whether the image shows faintly behind the lines, with a fade slider
 * under it that sets how faint (the image follows as it moves). The background is whatever the image
 * would show without the sketch: the original, the value view or the value
 * study.
 *
 * Whether the sketch is on and its detail are part of the session; the last
 * detail used is also remembered as an app preference, for turning the
 * sketch on in a new session. The background and its fade are app
 * preferences.
 */
public class LineSketchControls {

    private static final String PREF_DETAIL     = "lineSketchDetail" ;
    private static final String PREF_BACKGROUND = "lineSketchBackground" ;
    private static final String PREF_FADE       = "lineSketchFade" ;
    private static final String PREF_SMOOTHNESS = "lineSketchSmoothness" ;
    public  static final int    DEFAULT_FADE    = 65 ;   // percent

    private final Preferences prefs ;
    private final Runnable    onChange ;
    private final Runnable    onLook ;
    private int               detail ;
    private boolean           background ;
    private int               fade ;      // percent: 0 the image as it is, 100 white
    private int               smoothness ;   // 0 lines as found – 10 smoothest
    private JSlider           smoothSlider ;
    private JLabel            smoothValue ;

    private javax.swing.JToggleButton backgroundButton ;
    private JLabel                    fadeIcon ;
    private JSlider                   fadeSlider ;
    private JLabel                    fadeValue ;

    private JPanel  bar ;
    private JSlider slider ;
    private JLabel  value ;
    private JLabel  working ;
    private boolean updating ;   // showing a value from the model: don't call back

    /**
     * @param prefs    where the detail is remembered
     * @param onChange called on the EDT when the detail chosen changes
     * @param onLook   called on the EDT when the background is turned on or off, or its fade changes
     */
    public LineSketchControls( Preferences prefs, Runnable onChange, Runnable onLook ) {
        this.prefs      = prefs ;
        this.onChange   = onChange ;
        this.onLook     = onLook ;
        this.detail     = clamp( prefs.getInt( PREF_DETAIL, LineSketch.DEFAULT_DETAIL ) ) ;
        this.background = prefs.getBoolean( PREF_BACKGROUND, false ) ;
        this.fade       = Math.max( 0, Math.min( 100, prefs.getInt( PREF_FADE, DEFAULT_FADE ) ) ) ;
        this.smoothness = Math.max( LineSketch.MIN_SMOOTHNESS, Math.min( LineSketch.MAX_SMOOTHNESS,
                                    prefs.getInt( PREF_SMOOTHNESS, LineSketch.DEFAULT_SMOOTHNESS ) ) ) ;
    }

    /** True if the image shows behind the lines. */
    public boolean background() {
        return background ;
    }

    /** How faint the background is: 0 as it is, 1 white. */
    public double fade() {
        return fade / 100.0 ;
    }

    /** The detail chosen. */
    public int detail() {
        return detail ;
    }

    public JComponent component() {
        if( bar == null ) bar = buildBar() ;
        return bar ;
    }

    /** Shows this detail as chosen (e.g. from a session), without calling back; also remembered for next time. */
    public void setDetail( int d ) {
        d = clamp( d ) ;
        detail = d ;
        prefs.putInt( PREF_DETAIL, d ) ;
        if( slider == null ) return ;
        updating = true ;
        try {
            slider.setValue( d ) ;
            value.setText( String.valueOf( d ) ) ;
        }
        finally {
            updating = false ;
        }
    }

    /** Shows that the sketch is being drawn (it takes a moment on a big image). */
    public void setWorking( boolean on ) {
        component() ;
        working.setVisible( on ) ;
    }

    /**
     * The Line sketch section of the tool control panel: Detail (Less –
     * More), Show the image behind the lines, and its Fade.
     */
    private JPanel buildBar() {
        slider = new JSlider( LineSketch.MIN_DETAIL, LineSketch.MAX_DETAIL, detail ) ;
        slider.setSnapToTicks( true ) ;
        slider.setMajorTickSpacing( 1 ) ;
        slider.setPaintTicks( true ) ;
        slider.setFocusable( false ) ;
        slider.setPreferredSize( new Dimension( 60, slider.getPreferredSize().height ) ) ;   // the panel stretches it
        slider.setToolTipText( "<html>How much of the image becomes lines.<br>"
                               + "Low: a rough sketch of the big shapes; small details are left out.<br>"
                               + "High: detailed line art.</html>" ) ;
        slider.addChangeListener( e -> {
            value.setText( String.valueOf( slider.getValue() ) ) ;
            if( updating || slider.getValueIsAdjusting() || slider.getValue() == detail ) return ;
            detail = slider.getValue() ;
            prefs.putInt( PREF_DETAIL, detail ) ;
            onChange.run() ;
        } ) ;
        value = ToolControlPanel.small( String.valueOf( detail ) ) ;

        smoothSlider = new JSlider( LineSketch.MIN_SMOOTHNESS, LineSketch.MAX_SMOOTHNESS, smoothness ) ;
        smoothSlider.setSnapToTicks( true ) ;
        smoothSlider.setMajorTickSpacing( 1 ) ;
        smoothSlider.setPaintTicks( true ) ;
        smoothSlider.setFocusable( false ) ;
        smoothSlider.setPreferredSize( new Dimension( 60, smoothSlider.getPreferredSize().height ) ) ;
        smoothSlider.setToolTipText( "<html>How smooth the lines are.<br>"
                                     + "0: each edge pixel as found (crisp, a little stepped).<br>"
                                     + "Higher: steps and small wiggles straighten into flowing curves.</html>" ) ;
        smoothValue = ToolControlPanel.small( String.valueOf( smoothness ) ) ;
        smoothSlider.addChangeListener( e -> {
            smoothValue.setText( String.valueOf( smoothSlider.getValue() ) ) ;
            if( smoothSlider.getValueIsAdjusting() ) return ;   // redrawn when let go
            setSmoothness( smoothSlider.getValue() ) ;
        } ) ;

        backgroundButton = new javax.swing.JCheckBox( "Show the image behind the lines", background ) ;
        backgroundButton.setName( "Show the image behind the lines" ) ;
        backgroundButton.putClientProperty( FlatClientProperties.STYLE_CLASS, "small" ) ;
        backgroundButton.setFocusable( false ) ;
        backgroundButton.setToolTipText( "The image as shown without the sketch (original, value view or value study), "
                                         + "faded behind the lines" ) ;
        backgroundButton.addActionListener( e -> {
            background = backgroundButton.isSelected() ;
            prefs.putBoolean( PREF_BACKGROUND, background ) ;
            showFadeEnabled() ;
            onLook.run() ;
        } ) ;

        String fadeTip = "<html><b>Fade</b><br>How faint the image behind the lines is: 0% as it is, 100% white</html>" ;
        fadeIcon = ToolControlPanel.small( "Fade" ) ;
        fadeIcon.setIcon( Icons.of( Glyph.FADE ) ) ;
        fadeIcon.setIconTextGap( 4 ) ;
        fadeIcon.setToolTipText( fadeTip ) ;
        fadeSlider = new JSlider( 0, 100, fade ) ;
        fadeSlider.setFocusable( false ) ;
        fadeSlider.setToolTipText( fadeTip ) ;
        fadeSlider.setPreferredSize( new Dimension( 60, fadeSlider.getPreferredSize().height ) ) ;
        fadeSlider.addChangeListener( e -> setFade( fadeSlider.getValue() ) ) ;
        fadeValue = ToolControlPanel.small( fade + "%" ) ;
        showFadeEnabled() ;

        working = ToolControlPanel.caption( "Drawing…" ) ;
        working.setVisible( false ) ;

        return ToolControlPanel.rows(
                ToolControlPanel.spread( ToolControlPanel.small( "Detail" ), value ),
                ToolControlPanel.fill( slider ),
                ToolControlPanel.spread( ToolControlPanel.caption( "Less" ), ToolControlPanel.caption( "More" ) ),
                ToolControlPanel.gap( 8 ),
                ToolControlPanel.spread( ToolControlPanel.small( "Smoothness" ), smoothValue ),
                ToolControlPanel.fill( smoothSlider ),
                ToolControlPanel.spread( ToolControlPanel.caption( "As found" ), ToolControlPanel.caption( "Smoothest" ) ),
                ToolControlPanel.gap( 8 ),
                ToolControlPanel.fill( backgroundButton ),
                ToolControlPanel.gap( 4 ),
                ToolControlPanel.spread( fadeIcon, fadeValue ),
                ToolControlPanel.fill( fadeSlider ),
                ToolControlPanel.gap( 4 ),
                ToolControlPanel.fill( working ) ) ;
    }

    /** The fade only means something while the image shows behind the lines. */
    private void showFadeEnabled() {
        fadeIcon  .setEnabled( background ) ;
        fadeSlider.setEnabled( background ) ;
        fadeValue .setEnabled( background ) ;
    }

    /** How smooth the lines are drawn (0 as found – 10 smoothest); an app preference. */
    public int smoothness() {
        return smoothness ;
    }

    /** Sets the smoothness (from the slider or a test); the sketch is redrawn. */
    void setSmoothness( int k ) {
        k = Math.max( LineSketch.MIN_SMOOTHNESS, Math.min( LineSketch.MAX_SMOOTHNESS, k ) ) ;
        if( k == smoothness ) return ;
        smoothness = k ;
        prefs.putInt( PREF_SMOOTHNESS, k ) ;
        if( smoothValue != null ) smoothValue.setText( String.valueOf( k ) ) ;
        if( smoothSlider != null && smoothSlider.getValue() != k ) smoothSlider.setValue( k ) ;
        onLook.run() ;
    }

    /** Sets the fade, in percent (from the slider or a test). */
    void setFade( int percent ) {
        percent = Math.max( 0, Math.min( 100, percent ) ) ;
        if( percent == fade ) return ;
        fade = percent ;
        prefs.putInt( PREF_FADE, fade ) ;
        if( fadeValue != null ) fadeValue.setText( fade + "%" ) ;
        if( fadeSlider != null && fadeSlider.getValue() != fade ) fadeSlider.setValue( fade ) ;
        onLook.run() ;
    }

    private static int clamp( int d ) {
        return Math.max( LineSketch.MIN_DETAIL, Math.min( LineSketch.MAX_DETAIL, d ) ) ;
    }
}
