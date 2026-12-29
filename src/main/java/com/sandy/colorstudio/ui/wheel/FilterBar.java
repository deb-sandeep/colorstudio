package com.sandy.colorstudio.ui.wheel;

import com.sandy.colorstudio.ui.common.Icons ;
import com.sandy.colorstudio.ui.common.Icons.Glyph ;
import com.formdev.flatlaf.FlatClientProperties ;
import com.sandy.colorstudio.colorwheel.HueFamily ;
import com.sandy.colorstudio.model.StudioModel ;
import com.sandy.colorstudio.model.ViewSettings ;
import com.sandy.colorstudio.model.ViewSettings.FillMode ;
import com.sandy.colorstudio.model.ViewSettings.LabelMode ;
import com.sandy.colorstudio.model.WheelFilter ;
import com.sandy.colorstudio.model.event.ModelEvent ;
import com.sandy.colorstudio.ui.common.SwatchIcon ;
import com.sandy.colorstudio.ui.theme.UiKeys ;

import javax.swing.BorderFactory ;
import javax.swing.Box ;
import javax.swing.BoxLayout ;
import javax.swing.JButton ;
import javax.swing.JCheckBox ;
import javax.swing.JComboBox ;
import javax.swing.JComponent ;
import javax.swing.JLabel ;
import javax.swing.JPanel ;
import javax.swing.JSlider ;
import javax.swing.JSpinner ;
import javax.swing.JTextField ;
import javax.swing.JToggleButton ;
import javax.swing.SpinnerNumberModel ;
import javax.swing.event.DocumentEvent ;
import javax.swing.event.DocumentListener ;
import java.awt.Dimension ;
import java.awt.FlowLayout ;
import java.util.EnumMap ;
import java.util.Map ;

/**
 * Filter and view controls above the wheel:
 * <pre>
 *  [ Filter by name…                                   ]
 *  (All) (Blue) (Green) (Yellow) (Orange) (Red) (Violet)
 *  r ≥ ━━○━━ 0.00    θ from [-180] to [180]   Labels [Off ▾]
 *  Wheel fill [Off ▾]  Strength ━━○━━   ☑ Achievable gamut  [Reset]
 * </pre>
 * Filter controls write {@link WheelFilter}; fill and labels write
 * {@link ViewSettings}. Both also follow the model, so Reset (or a loaded
 * session, later) updates the controls.
 */
public class FilterBar extends JPanel {

    private final StudioModel model ;

    private final JTextField                    name      = new JTextField() ;
    private final JToggleButton                 allChip   = chip( "All", null ) ;
    private final Map<HueFamily, JToggleButton> chips     = new EnumMap<>( HueFamily.class ) ;
    private final JSlider                       minR      = new JSlider( 0, 20, 0 ) ;   // steps of 0.05
    private final JLabel                        minRValue = new JLabel() ;
    private final JSpinner                      thetaFrom = thetaSpinner( -180 ) ;
    private final JSpinner                      thetaTo   = thetaSpinner(  180 ) ;
    private final JComboBox<FillMode>           fillMode  = new JComboBox<>( FillMode.values() ) ;
    private final JLabel                        strengthLabel = new JLabel( "Strength" ) ;
    private final JSlider                       strength  = new JSlider( 10, 100, 100 ) ;
    private final JLabel                        sliceLabel = new JLabel( "L" ) ;
    private final JSlider                       slice     = new JSlider( 5, 98, 65 ) ;
    private final JLabel                        sliceValue = new JLabel( "0.65" ) ;
    private final JComboBox<LabelMode>          labels    = new JComboBox<>( LabelMode.values() ) ;
    private final JCheckBox                     gamut     = new JCheckBox( "Achievable gamut" ) ;
    private final JButton                       reset     = new JButton( "Reset" ) ;

    /** True while controls are being set from the model, so their listeners don't write back. */
    private boolean syncing ;

    public FilterBar( StudioModel model ) {
        this.model = model ;
        setLayout( new BoxLayout( this, BoxLayout.Y_AXIS ) ) ;
        setBorder( BorderFactory.createEmptyBorder( 6, 8, 6, 8 ) ) ;

        // Row 1: name search
        name.putClientProperty( FlatClientProperties.PLACEHOLDER_TEXT, "Filter by name…" ) ;
        name.putClientProperty( FlatClientProperties.TEXT_FIELD_SHOW_CLEAR_BUTTON, true ) ;
        JPanel nameRow = new JPanel( new java.awt.BorderLayout() ) ;
        nameRow.setBorder( BorderFactory.createEmptyBorder( 0, 0, 4, 0 ) ) ;
        nameRow.setAlignmentX( LEFT_ALIGNMENT ) ;   // BoxLayout needs every row on the same alignment
        nameRow.add( name ) ;
        add( nameRow ) ;

        // Row 2: family chips, any number at once (a paint in any chosen family passes)
        JPanel chipRow = row() ;
        chipRow.add( allChip ) ;
        allChip.setToolTipText( "Every family" ) ;
        for( HueFamily f : HueFamily.values() ) {
            JToggleButton b = chip( f.getDisplayName(), f ) ;
            b.setToolTipText( "Show " + f.getDisplayName() + " paints too, or not; with none chosen, every family shows" ) ;
            chips.put( f, b ) ;
            chipRow.add( b ) ;
        }
        add( chipRow ) ;

        // Row 3: r and theta ranges, and labels (here because row 4 has no width to spare)
        minR.setPreferredSize( new Dimension( 110, minR.getPreferredSize().height ) ) ;
        minRValue.putClientProperty( FlatClientProperties.STYLE_CLASS, "monospaced" ) ;
        JPanel rangeRow = row() ;
        rangeRow.add( new JLabel( "r ≥" ) ) ;
        rangeRow.add( minR ) ;
        rangeRow.add( minRValue ) ;
        rangeRow.add( Box.createHorizontalStrut( 12 ) ) ;
        rangeRow.add( new JLabel( "θ from" ) ) ;
        rangeRow.add( thetaFrom ) ;
        rangeRow.add( new JLabel( "to" ) ) ;
        rangeRow.add( thetaTo ) ;
        rangeRow.add( Box.createHorizontalStrut( 12 ) ) ;
        rangeRow.add( new JLabel( "Labels" ) ) ;
        rangeRow.add( labels ) ;
        add( rangeRow ) ;

        // Row 4: fill, gamut, reset
        strength.setPreferredSize( new Dimension( 90, strength.getPreferredSize().height ) ) ;
        slice.setPreferredSize( new Dimension( 120, slice.getPreferredSize().height ) ) ;
        slice.setToolTipText( "Lightness of the slice. It is the target's lightness: moving one moves the other" ) ;
        sliceValue.setFont( new java.awt.Font( java.awt.Font.MONOSPACED, java.awt.Font.PLAIN, sliceValue.getFont().getSize() ) ) ;
        JPanel viewRow = row() ;
        viewRow.add( new JLabel( "Wheel fill" ) ) ;
        viewRow.add( fillMode ) ;
        viewRow.add( sliceLabel ) ;
        viewRow.add( slice ) ;
        viewRow.add( sliceValue ) ;
        viewRow.add( Box.createHorizontalStrut( 6 ) ) ;
        viewRow.add( strengthLabel ) ;
        viewRow.add( strength ) ;
        viewRow.add( Box.createHorizontalStrut( 8 ) ) ;
        viewRow.add( gamut ) ;
        viewRow.add( Box.createHorizontalStrut( 8 ) ) ;
        viewRow.add( reset ) ;
        add( viewRow ) ;

        wireControls() ;
        syncFilter( model.getFilter() ) ;
        syncView( model.getView() ) ;

        model.addListener( e -> {
            if( e instanceof ModelEvent.FilterChanged f ) syncFilter( f.filter() ) ;
            else if( e instanceof ModelEvent.ViewChanged v ) syncView( v.view() ) ;
        } ) ;
    }

    // ---------------- Controls -> model ----------------

    private void wireControls() {
        name.getDocument().addDocumentListener( new DocumentListener() {
            @Override public void insertUpdate( DocumentEvent e )  { nameChanged() ; }
            @Override public void removeUpdate( DocumentEvent e )  { nameChanged() ; }
            @Override public void changedUpdate( DocumentEvent e ) { nameChanged() ; }
        } ) ;

        allChip.addActionListener( e -> {
            filter( model.getFilter().withFamily( null ) ) ;
            syncFilter( model.getFilter() ) ;   // a click on "All" when already all would otherwise untick it
        } ) ;
        chips.forEach( ( f, b ) -> b.addActionListener( e -> filter( model.getFilter().withFamilyToggled( f ) ) ) ) ;

        minR.addChangeListener( e -> {
            minRValue.setText( String.format( "%.2f", minR.getValue() * 0.05 ) ) ;
            filter( model.getFilter().withMinR( minR.getValue() * 0.05 ) ) ;
        } ) ;
        thetaFrom.addChangeListener( e -> thetaChanged() ) ;
        thetaTo  .addChangeListener( e -> thetaChanged() ) ;

        fillMode.addActionListener( e -> view( model.getView().withFillMode( (FillMode) fillMode.getSelectedItem() ) ) ) ;
        strength.addChangeListener( e -> view( model.getView().withFillStrength( strength.getValue() / 100.0 ) ) ) ;
        slice   .addChangeListener( e -> {
            sliceValue.setText( String.format( "%.2f", slice.getValue() / 100.0 ) ) ;
            view( model.getView().withSliceLightness( slice.getValue() / 100.0 ) ) ;
        } ) ;
        labels  .addActionListener( e -> view( model.getView().withLabels( (LabelMode) labels.getSelectedItem() ) ) ) ;
        labels  .setToolTipText( "Name no colours, only the custom palette's, or all of them; the selected colour is always named" ) ;
        gamut   .addActionListener( e -> view( model.getView().withShowGamut( gamut.isSelected() ) ) ) ;
        gamut   .setToolTipText( "Outline of the colours the custom palette can mix" ) ;

        reset.setToolTipText( "Clear the name, family, r and θ filters" ) ;
        Icons.iconOnly( reset, Glyph.RESET ) ;
        reset.addActionListener( e -> model.setFilter( WheelFilter.NONE ) ) ;
    }

    private void nameChanged() {
        filter( model.getFilter().withName( name.getText().trim() ) ) ;
    }

    private void thetaChanged() {
        filter( model.getFilter().withTheta( (Integer) thetaFrom.getValue(), (Integer) thetaTo.getValue() ) ) ;
    }

    private void filter( WheelFilter f ) {
        if( !syncing ) model.setFilter( f ) ;
    }

    private void view( ViewSettings v ) {
        if( !syncing ) model.setView( v ) ;
    }

    // ---------------- Model -> controls ----------------

    private void syncFilter( WheelFilter f ) {
        syncing = true ;
        try {
            if( !name.getText().trim().equals( f.name() ) ) name.setText( f.name() ) ;
            allChip.setSelected( f.families().isEmpty() ) ;
            chips.forEach( ( fam, b ) -> b.setSelected( f.families().contains( fam ) ) ) ;
            minR.setValue( (int)Math.round( f.minR() / 0.05 ) ) ;
            minRValue.setText( String.format( "%.2f", f.minR() ) ) ;
            thetaFrom.setValue( f.thetaFrom() ) ;
            thetaTo  .setValue( f.thetaTo() ) ;
        }
        finally {
            syncing = false ;
        }
    }

    private void syncView( ViewSettings v ) {
        syncing = true ;
        try {
            fillMode.setSelectedItem( v.fillMode() ) ;
            strength.setValue( (int)Math.round( v.fillStrength() * 100 ) ) ;
            slice   .setValue( (int)Math.round( v.sliceLightness() * 100 ) ) ;
            sliceValue.setText( String.format( "%.2f", v.sliceLightness() ) ) ;
            boolean sliceOn = v.fillMode() == FillMode.LIGHTNESS_SLICE ;
            sliceLabel.setVisible( sliceOn ) ;
            slice     .setVisible( sliceOn ) ;
            sliceValue.setVisible( sliceOn ) ;
            labels  .setSelectedItem( v.labels() ) ;
            gamut   .setSelected( v.showGamut() ) ;
            boolean fillOn = v.fillMode() != FillMode.OFF ;
            strengthLabel.setVisible( fillOn ) ;
            strength     .setVisible( fillOn ) ;
        }
        finally {
            syncing = false ;
        }
    }

    // ---------------- Builders ----------------

    private static JPanel row() {
        JPanel p = new JPanel( new FlowLayout( FlowLayout.LEFT, 5, 2 ) ) ;
        p.setAlignmentX( LEFT_ALIGNMENT ) ;
        return p ;
    }

    /** A pill-shaped toggle; family chips carry a dot in the family's theme colour. */
    private static JToggleButton chip( String text, HueFamily family ) {
        JToggleButton b = new JToggleButton( text ) ;
        if( family != null ) {
            b.setIcon( new SwatchIcon( 9, () -> UiKeys.axisColor( family.key() ), SwatchIcon.Shape.CIRCLE ) ) ;
        }
        b.putClientProperty( FlatClientProperties.STYLE, "arc: 999; margin: 2,8,2,8" ) ;
        b.setFocusable( false ) ;
        return b ;
    }

    private static JSpinner thetaSpinner( int value ) {
        JSpinner s = new JSpinner( new SpinnerNumberModel( value, -180, 180, 5 ) ) ;
        JComponent editor = s.getEditor() ;
        if( editor instanceof JSpinner.DefaultEditor d ) d.getTextField().setColumns( 4 ) ;
        return s ;
    }
}
