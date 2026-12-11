package com.sandy.colorstudio.ui.mixing;

import com.sandy.colorstudio.ui.common.Icons ;
import com.sandy.colorstudio.ui.common.Icons.Glyph ;
import com.formdev.flatlaf.FlatClientProperties ;
import com.sandy.colorstudio.colorwheel.HueFamily ;
import com.sandy.colorstudio.core.mixing.MixExplainer ;
import com.sandy.colorstudio.core.mixing.ResolvedColor ;
import com.sandy.colorstudio.core.palette.Mix ;
import com.sandy.colorstudio.model.StudioModel ;
import com.sandy.colorstudio.model.event.ModelEvent ;
import com.sandy.colorstudio.ui.common.SwatchIcon ;

import javax.swing.BorderFactory ;
import javax.swing.Box ;
import javax.swing.BoxLayout ;
import javax.swing.JButton ;
import javax.swing.JComponent ;
import javax.swing.JLabel ;
import javax.swing.JPanel ;
import javax.swing.JTextField ;
import javax.swing.event.DocumentEvent ;
import javax.swing.event.DocumentListener ;
import java.awt.BorderLayout ;
import java.awt.Color ;
import java.awt.Component ;
import java.awt.Dimension ;
import java.util.Locale ;
import java.util.Optional ;

/**
 * The live mix's result, beside the board:
 * <pre>
 *  ■■  [ name of the mix          ]
 *  ■■  #6B5A63 · r 0.21 · θ -54° · Violet
 *
 *  Muted violet, darker than Ultramarine. The hues
 *  partly cancel, so it is duller than its paints.
 *  Why? ▸   (hue, saturation, lightness, supply recipe)
 *
 *  [ Add to palette (+1 source) ]  [ Locate on wheel ]
 * </pre>
 */
class ResultBlock extends JPanel {

    static final int WIDTH = 310 ;

    private final StudioModel model ;

    private final JLabel     swatch   = new JLabel() ;
    private final JTextField name     = new JTextField() ;
    private final JLabel     values   = new JLabel() ;
    private final JLabel     summary  = new JLabel() ;
    private final JButton    why      = new JButton() ;
    private final JLabel     details  = new JLabel() ;
    private final JLabel     status   = new JLabel() ;
    private final JButton    add      = new JButton() ;
    private final JButton    update   = new JButton() ;
    private final JButton    locate   = new JButton( "Locate on wheel" ) ;

    private boolean showDetails ;
    private boolean syncing ;
    private Color   liveColour = Color.GRAY ;

    ResultBlock( StudioModel model ) {
        this.model = model ;
        setLayout( new BoxLayout( this, BoxLayout.Y_AXIS ) ) ;
        setBorder( BorderFactory.createEmptyBorder( 10, 12, 10, 12 ) ) ;
        setPreferredSize( new Dimension( WIDTH, 300 ) ) ;
        setMinimumSize( new Dimension( WIDTH, 200 ) ) ;

        swatch.setIcon( new SwatchIcon( 56, () -> liveColour, SwatchIcon.Shape.ROUNDED_SQUARE ) ) ;
        name.putClientProperty( FlatClientProperties.TEXT_FIELD_SHOW_CLEAR_BUTTON, true ) ;
        name.setToolTipText( "Name for the mix; leave empty for one made from the recipe. "
                             + "Press Enter to rename the saved mix being edited." ) ;
        name.addActionListener( e -> model.renameEditedMix() ) ;   // Enter
        name.getDocument().addDocumentListener( new DocumentListener() {
            @Override public void insertUpdate( DocumentEvent e )  { nameTyped() ; }
            @Override public void removeUpdate( DocumentEvent e )  { nameTyped() ; }
            @Override public void changedUpdate( DocumentEvent e ) { nameTyped() ; }
        } ) ;

        values .putClientProperty( FlatClientProperties.STYLE_CLASS, "small" ) ;
        details.putClientProperty( FlatClientProperties.STYLE_CLASS, "small" ) ;
        status .putClientProperty( FlatClientProperties.STYLE_CLASS, "small" ) ;

        why.putClientProperty( FlatClientProperties.BUTTON_TYPE, FlatClientProperties.BUTTON_TYPE_BORDERLESS ) ;
        why.setMargin( new java.awt.Insets( 0, 0, 0, 0 ) ) ;
        why.addActionListener( e -> {
            showDetails = !showDetails ;
            refresh() ;
        } ) ;

        add   .addActionListener( e -> model.addLiveMixToPalette() ) ;
        update.addActionListener( e -> model.updateEditedMix() ) ;
        locate.addActionListener( e -> model.getLiveMix().ifPresent( c -> model.requestLocate( c.wheelPoint() ) ) ) ;
        locate.setToolTipText( "Point out the live mix on the colour wheel" ) ;
        Icons.iconOnly( update, Glyph.CHECK ) ;
        Icons.iconOnly( add,    Glyph.ADD_TO_PALETTE ) ;
        Icons.iconOnly( locate, Glyph.LOCATE ) ;

        JPanel nameCol = new JPanel() ;
        nameCol.setLayout( new BoxLayout( nameCol, BoxLayout.Y_AXIS ) ) ;
        nameCol.setOpaque( false ) ;
        nameCol.add( left( name ) ) ;
        nameCol.add( Box.createVerticalStrut( 6 ) ) ;
        nameCol.add( left( values ) ) ;

        JPanel head = new JPanel( new BorderLayout( 10, 0 ) ) ;
        head.setOpaque( false ) ;
        head.add( swatch,  BorderLayout.WEST ) ;
        head.add( nameCol, BorderLayout.CENTER ) ;
        head.setMaximumSize( new Dimension( Integer.MAX_VALUE, 64 ) ) ;

        JPanel buttons = new JPanel( new java.awt.FlowLayout( java.awt.FlowLayout.RIGHT, 4, 0 ) ) ;
        buttons.setOpaque( false ) ;
        buttons.add( update ) ;
        buttons.add( add ) ;
        buttons.add( locate ) ;
        buttons.setMaximumSize( new Dimension( WIDTH - 24, 110 ) ) ;


        add( left( head ) ) ;
        add( Box.createVerticalStrut( 12 ) ) ;
        add( left( summary ) ) ;
        add( Box.createVerticalStrut( 4 ) ) ;
        add( left( why ) ) ;
        add( left( details ) ) ;
        add( Box.createVerticalGlue() ) ;
        add( left( status ) ) ;
        add( Box.createVerticalStrut( 6 ) ) ;
        add( left( buttons ) ) ;

        refresh() ;
        model.addListener( e -> {
            if( e instanceof ModelEvent.MixingChanged || e instanceof ModelEvent.PaletteChanged ) refresh() ;
        } ) ;
    }

    private static <T extends JComponent> T left( T c ) {
        c.setAlignmentX( Component.LEFT_ALIGNMENT ) ;
        return c ;
    }

    private void nameTyped() {
        if( syncing ) return ;
        model.setMixing( model.getMixing().withName( name.getText() ) ) ;
    }

    private void refresh() {
        Optional<ResolvedColor> live = model.getLiveMix() ;
        boolean has = live.isPresent() ;

        syncing = true ;
        try {
            String typed = model.getMixing().name() ;
            if( !name.getText().equals( typed ) ) name.setText( typed ) ;
            name.putClientProperty( FlatClientProperties.PLACEHOLDER_TEXT, has ? model.liveMixName() : "Name of the mix" ) ;
            name.setEnabled( has ) ;
        }
        finally {
            syncing = false ;
        }

        liveColour = has ? live.get().rgb().toAwtColor() : new Color( 0, 0, 0, 0 ) ;
        swatch.repaint() ;

        if( !has ) {
            values .setText( "No mix yet" ) ;
            summary.setText( html( "Put colours in the wells and their mix appears in the mixing zone and on the wheel." ) ) ;
            why    .setVisible( false ) ;
            details.setVisible( false ) ;
            status .setText( " " ) ;
            add    .setText( "Add to palette" ) ;
            add    .setEnabled( false ) ;
            update .setVisible( false ) ;
            locate .setEnabled( false ) ;
            return ;
        }

        ResolvedColor c = live.get() ;
        values.setText( String.format( Locale.ROOT, "%s · r %.2f · θ %d° · %s", c.rgb().toHex(), c.r(),
                                       Math.round( c.theta() ), HueFamily.of( c.theta() ).getDisplayName() ) ) ;

        MixExplainer.Explanation ex = model.explainLiveMix().orElse( null ) ;
        summary.setText( html( ex == null ? "" : ex.summary() ) ) ;
        why.setText( showDetails ? "Why? ▾" : "Why? ▸" ) ;
        why.setVisible( ex != null ) ;
        details.setVisible( showDetails && ex != null ) ;
        if( ex != null ) details.setText( html( "• " + String.join( "<br>• ", ex.details() ) ) ) ;

        Optional<Mix> existing = model.liveMixInPalette() ;
        Optional<Mix> edited   = model.getEditedMix() ;
        int sources = model.liveMixMissingSources().size() ;
        String plus = sources == 0 ? "" : " (+" + sources + ( sources == 1 ? " source)" : " sources)" ) ;
        update.setVisible( edited.isPresent() ) ;

        if( edited.isPresent() ) {
            // Editing a saved mix: update it in place, or keep it and save the pane as a new mix
            String  editedName = edited.get().name() ;
            boolean changed    = model.editedMixChanged() ;
            String  blocked    = model.whyCannotUpdate() ;
            update.setText( "Update \"" + ellipsize( editedName, 24 ) + "\"" + ( changed ? plus : "" ) ) ;
            update.setEnabled( changed && blocked == null ) ;
            update.setToolTipText( blocked != null ? blocked
                                   : changed ? "Save these changes into \"" + editedName + "\"; mixes built on it change too"
                                             : "No changes to save" ) ;
            add.setText( "Save as new mix" + plus ) ;
            add.setIcon( Icons.of( Glyph.SAVE_AS_NEW ) ) ;
            add.setEnabled( existing.isEmpty() ) ;
            add.setToolTipText( existing.isPresent()
                                ? "\"" + existing.get().name() + "\" already has this recipe. Change the parts, strength or model to save a new mix."
                                : "Keep \"" + editedName + "\" as it is and add this as another mix" ) ;
            status.setText( html( "Editing <b>" + editedName + "</b> · " + ( changed ? "changed, not saved" : "no changes" ) ) ) ;
        }
        else if( existing.isPresent() ) {
            add.setText( "In palette" ) ;
            add.setIcon( Icons.of( Glyph.ADD_TO_PALETTE ) ) ;
            add.setEnabled( false ) ;
            status.setText( "Same recipe as \"" + existing.get().name() + "\" in the palette" ) ;
        }
        else {
            add.setIcon( Icons.of( Glyph.ADD_TO_PALETTE ) ) ;
            add.setText( sources == 0 ? "Add to palette"
                         : "Add to palette (+" + sources + ( sources == 1 ? " source)" : " sources)" ) ) ;
            add.setEnabled( true ) ;
            add.setToolTipText( sources == 0 ? "Save this mix in the custom palette"
                                : "Save this mix, and the " + sources + " colour" + ( sources == 1 ? "" : "s" )
                                  + " it uses that are not in the palette yet, in one undoable step" ) ;
            status.setText( model.getMixingModel().displayName() + " model" ) ;
        }
        locate.setEnabled( true ) ;
    }

    private static String ellipsize( String s, int max ) {
        return s.length() <= max ? s : s.substring( 0, max - 1 ) + "…" ;
    }

    private static String html( String text ) {
        return "<html><div style='width:" + ( WIDTH - 90 ) + "px'>" + text + "</div></html>" ;
    }
}
