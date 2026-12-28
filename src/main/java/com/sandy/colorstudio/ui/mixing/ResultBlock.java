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
import javax.swing.JPopupMenu ;
import javax.swing.JTextArea ;
import javax.swing.JTextField ;
import javax.swing.UIManager ;
import javax.swing.event.DocumentEvent ;
import javax.swing.event.DocumentListener ;
import java.awt.BorderLayout ;
import java.awt.Color ;
import java.awt.Component ;
import java.awt.Dimension ;
import java.awt.event.ComponentAdapter ;
import java.awt.event.ComponentEvent ;
import java.util.Locale ;
import java.util.Optional ;

/**
 * The live mix's result, a footer under the board:
 * <pre>
 *  ■■  [ name of the mix    ]   Muted violet, darker than Ultramarine. The hues    ✓ + ◎
 *  ■■  #6B5A63 · r 0.21 · θ -54°   partly cancel, so it is duller than its paints.  Why? ▾
 * </pre>
 * In a narrow pane the explanation moves to its own line underneath.
 * "Why?" opens the full explanation: hue, saturation, lightness, supply recipe.
 */
class ResultBlock extends JPanel {

    /** From this width the explanation fits beside the name. */
    private static final int WIDE       = 640 ;
    private static final int NAME_WIDTH = 230 ;

    private final StudioModel model ;

    private final JLabel     swatch   = new JLabel() ;
    private final JTextField name     = new JTextField() ;
    private final JLabel     values   = new JLabel() ;
    private final JTextArea  summary  = new JTextArea() ;
    private final JButton    why      = new JButton() ;
    private final JLabel     status   = new JLabel() ;
    private final JButton    add      = new JButton() ;
    private final JButton    update   = new JButton() ;
    private final JButton    locate   = new JButton( "Locate on wheel" ) ;

    private final JPanel     head     = new JPanel( new BorderLayout( 12, 6 ) ) ;
    private final JPanel     nameCol  = new JPanel() ;

    private Boolean wide ;      // null until first laid out
    private String  explanation = "" ;
    private boolean syncing ;
    private Color   liveColour = Color.GRAY ;

    ResultBlock( StudioModel model ) {
        this.model = model ;
        setLayout( new BorderLayout() ) ;

        swatch.setIcon( new SwatchIcon( 44, () -> liveColour, SwatchIcon.Shape.ROUNDED_SQUARE ) ) ;
        swatch.setVerticalAlignment( JLabel.TOP ) ;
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
        summary.putClientProperty( FlatClientProperties.STYLE_CLASS, "small" ) ;
        status .putClientProperty( FlatClientProperties.STYLE_CLASS, "small" ) ;

        why.putClientProperty( FlatClientProperties.BUTTON_TYPE, FlatClientProperties.BUTTON_TYPE_BORDERLESS ) ;
        why.setMargin( new java.awt.Insets( 0, 0, 0, 0 ) ) ;
        why.addActionListener( e -> {
            JPopupMenu popup = new JPopupMenu() ;
            JLabel text = new JLabel( "<html><div style='width:300px'>" + explanation + "</div></html>" ) ;
            text.setBorder( BorderFactory.createEmptyBorder( 8, 12, 8, 12 ) ) ;
            popup.add( text ) ;
            popup.show( why, why.getWidth() - popup.getPreferredSize().width, -popup.getPreferredSize().height ) ;   // above: this is the pane's foot
        } ) ;

        add   .addActionListener( e -> model.addLiveMixToPalette() ) ;
        update.addActionListener( e -> model.updateEditedMix() ) ;
        locate.addActionListener( e -> model.getLiveMix().ifPresent( c -> model.requestLocate( c.wheelPoint() ) ) ) ;
        locate.setToolTipText( "Point out the live mix on the colour wheel" ) ;
        Icons.iconOnly( update, Glyph.CHECK ) ;
        Icons.iconOnly( add,    Glyph.ADD_TO_PALETTE ) ;
        Icons.iconOnly( locate, Glyph.LOCATE ) ;

        summary.setEditable( false ) ;
        summary.setFocusable( false ) ;
        summary.setOpaque( false ) ;
        summary.setLineWrap( true ) ;
        summary.setWrapStyleWord( true ) ;
        summary.setBorder( null ) ;
        why.setText( "Why?" ) ;
        why.setFocusable( false ) ;

        nameCol.setLayout( new BoxLayout( nameCol, BoxLayout.Y_AXIS ) ) ;
        nameCol.setOpaque( false ) ;
        nameCol.add( left( name ) ) ;
        nameCol.add( Box.createVerticalStrut( 3 ) ) ;
        nameCol.add( left( values ) ) ;
        nameCol.add( left( status ) ) ;

        JPanel buttons = new JPanel( new java.awt.FlowLayout( java.awt.FlowLayout.RIGHT, 2, 0 ) ) ;
        buttons.setOpaque( false ) ;
        buttons.add( why ) ;
        buttons.add( update ) ;
        buttons.add( add ) ;
        buttons.add( locate ) ;

        head.setOpaque( false ) ;
        head.add( swatch,  BorderLayout.WEST ) ;
        head.add( buttons, BorderLayout.EAST ) ;
        add( head, BorderLayout.CENTER ) ;
        arrange( false ) ;
        addComponentListener( new ComponentAdapter() {
            @Override public void componentResized( ComponentEvent e ) { arrange( getWidth() >= WIDE ) ; }
        } ) ;

        refresh() ;
        model.addListener( e -> {
            if( e instanceof ModelEvent.MixingChanged || e instanceof ModelEvent.PaletteChanged ) refresh() ;
        } ) ;
    }

    /** The explanation beside the name when there is room, else on its own line. */
    private void arrange( boolean nowWide ) {
        if( wide != null && wide == nowWide ) return ;
        wide = nowWide ;
        remove( summary ) ;
        nameCol.setPreferredSize( null ) ;
        summary.setPreferredSize( null ) ;
        int line = summary.getFontMetrics( summary.getFont() ).getHeight() ;
        if( nowWide ) {
            JPanel both = new JPanel( new BorderLayout( 14, 0 ) ) ;
            both.setOpaque( false ) ;
            nameCol.setPreferredSize( new Dimension( NAME_WIDTH, nameCol.getPreferredSize().height ) ) ;
            both.add( nameCol, BorderLayout.WEST ) ;
            both.add( summary, BorderLayout.CENTER ) ;
            summary.setPreferredSize( new Dimension( 100, 3 * line ) ) ;
            replaceMiddle( both ) ;
        }
        else {
            replaceMiddle( nameCol ) ;
            summary.setPreferredSize( new Dimension( 100, 2 * line ) ) ;
            add( summary, BorderLayout.SOUTH ) ;
        }
        revalidate() ;
        repaint() ;
    }

    private void replaceMiddle( JComponent c ) {
        Component old = ( (BorderLayout) head.getLayout() ).getLayoutComponent( BorderLayout.CENTER ) ;
        if( old != null ) head.remove( old ) ;
        head.add( c, BorderLayout.CENTER ) ;
    }

    @Override
    public void updateUI() {
        super.updateUI() ;
        setBorder( BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder( 1, 0, 0, 0, UIManager.getColor( "Component.borderColor" ) ),
                BorderFactory.createEmptyBorder( 7, 12, 7, 10 ) ) ) ;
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
            summary.setText( "Put colours in the wells and their mix appears in the mixing zone and on the wheel." ) ;
            why    .setVisible( false ) ;
            status .setVisible( false ) ;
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
        summary.setText( ex == null ? "" : ex.summary() ) ;
        why.setVisible( ex != null ) ;
        explanation = ex == null ? "" : ex.summary() + "<br><br>• " + String.join( "<br>• ", ex.details() ) ;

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
            status.setText( "Editing " + editedName + " · " + ( changed ? "changed, not saved" : "no changes" ) ) ;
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
            status.setText( "" ) ;
        }
        status.setVisible( !status.getText().isEmpty() ) ;
        status.setToolTipText( status.getText() ) ;
        locate.setEnabled( true ) ;
    }

    private static String ellipsize( String s, int max ) {
        return s.length() <= max ? s : s.substring( 0, max - 1 ) + "…" ;
    }
}
