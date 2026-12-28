package com.sandy.colorstudio.ui.palette;

import com.formdev.flatlaf.FlatClientProperties ;
import com.sandy.colorstudio.colorwheel.HueFamily ;
import com.sandy.colorstudio.core.mixing.ResolvedColor ;
import com.sandy.colorstudio.core.palette.ColorRef ;
import com.sandy.colorstudio.core.palette.Ingredient ;
import com.sandy.colorstudio.core.palette.Mix ;
import com.sandy.colorstudio.model.StudioModel ;
import com.sandy.colorstudio.ui.common.SwatchIcon ;

import javax.swing.BorderFactory ;
import javax.swing.BoxLayout ;
import javax.swing.JComponent ;
import javax.swing.JLabel ;
import javax.swing.JList ;
import javax.swing.JPanel ;
import javax.swing.ListCellRenderer ;
import javax.swing.UIManager ;
import java.awt.BorderLayout ;
import java.awt.Color ;
import java.awt.Component ;
import java.util.function.Predicate ;

/**
 * One palette row:
 * <pre>
 *  ( ● )  Burnt Sienna                       ×
 *         r 0.60 · θ -155° · Orange
 *
 *  [ ■ ]  Custom mix                         ×
 *         r 0.41 · θ -36° · Violet · 23% strength
 *           ● 2 pt Ultramarine
 *           ● 1 pt Burnt Sienna
 * </pre>
 * A mix gets a rounded-square swatch and one line per ingredient, so its
 * row grows with its recipe. Its title is the name the user typed; a name
 * made automatically from the recipe would only repeat the lines below,
 * so such mixes are titled "Custom mix".
 * A ✓ before the × marks a colour that is on the physical palette being shown.
 * The × removes the colour (see {@link PaletteListPanel}, which owns the
 * click handling; a renderer can't receive clicks).
 */
class PaletteCellRenderer implements ListCellRenderer<ColorRef> {

    /** Width of the × zone at the right of each row, in px. */
    static final int REMOVE_ZONE = 32 ;

    private static final int SWATCH            = 28 ;
    private static final int INGREDIENT_SWATCH = 11 ;

    private final StudioModel model ;
    private final Predicate<ColorRef> placed ;

    private final JPanel row     = new JPanel( new BorderLayout( 10, 0 ) ) ;
    private final JLabel swatch  = new JLabel() ;
    private final JLabel name    = new JLabel() ;
    private final JLabel subline = new JLabel() ;
    private final JLabel remove  = new JLabel( "×", JLabel.CENTER ) ;
    private final JLabel check   = new JLabel( "✓" ) ;
    private final JPanel recipe  = new JPanel() ;

    /** @param placed true for a colour to mark as being on the physical palette */
    PaletteCellRenderer( StudioModel model, Predicate<ColorRef> placed ) {
        this.model  = model ;
        this.placed = placed ;
        check.putClientProperty( FlatClientProperties.STYLE_CLASS, "h3" ) ;

        subline.putClientProperty( FlatClientProperties.STYLE_CLASS, "small" ) ;
        remove .putClientProperty( FlatClientProperties.STYLE_CLASS, "large" ) ;
        remove .setPreferredSize( new java.awt.Dimension( REMOVE_ZONE - 10, SWATCH ) ) ;

        recipe.setLayout( new BoxLayout( recipe, BoxLayout.Y_AXIS ) ) ;
        recipe.setOpaque( false ) ;
        recipe.setBorder( BorderFactory.createEmptyBorder( 3, 6, 0, 0 ) ) ;

        JPanel text = new JPanel() ;
        text.setLayout( new BoxLayout( text, BoxLayout.Y_AXIS ) ) ;
        text.setOpaque( false ) ;
        for( JComponent c : new JComponent[]{ name, subline, recipe } ) {
            c.setAlignmentX( Component.LEFT_ALIGNMENT ) ;
            text.add( c ) ;
        }

        // Swatch and × stay at the top as the row grows
        row.setBorder( BorderFactory.createEmptyBorder( 5, 10, 5, 10 ) ) ;
        row.add( top( swatch ), BorderLayout.WEST ) ;
        row.add( text,          BorderLayout.CENTER ) ;
        JPanel marks = new JPanel( new BorderLayout( 4, 0 ) ) ;
        marks.setOpaque( false ) ;
        marks.add( check,  BorderLayout.WEST ) ;
        marks.add( remove, BorderLayout.EAST ) ;
        row.add( top( marks ),  BorderLayout.EAST ) ;
    }

    @Override
    public Component getListCellRendererComponent( JList<? extends ColorRef> list, ColorRef ref,
                                                   int index, boolean selected, boolean focused ) {
        boolean       mix = ref instanceof ColorRef.MixRef ;
        ResolvedColor c   = model.resolve( ref ).orElse( null ) ;

        Mix def = mix ? model.getPalette().mix( ref.id() ).orElse( null ) : null ;
        name.setText( def != null && model.hasAutoName( def ) ? "Custom mix" : model.displayName( ref ) ) ;
        if( c != null ) {
            swatch .setIcon( SwatchIcon.of( SWATCH, c.rgb().toAwtColor(), mix ) ) ;
            String strength = def != null && def.strength() < 1 ? " · " + Math.round( def.strength() * 100 ) + "% strength" : "" ;
            subline.setText( String.format( "r %.2f · θ %d° · %s%s", c.r(), Math.round( c.theta() ),
                                            HueFamily.of( c.theta() ).getDisplayName(), strength ) ) ;
        }
        else {
            swatch .setIcon( SwatchIcon.of( SWATCH, Color.GRAY, mix ) ) ;
            subline.setText( mix ? "mix: can't be worked out" : "not in supply" ) ;
        }

        Color bg = selected ? UIManager.getColor( "List.selectionBackground" ) : list.getBackground() ;
        Color fg = selected ? UIManager.getColor( "List.selectionForeground" ) : list.getForeground() ;
        Color dim = selected ? fg : UIManager.getColor( "Label.disabledForeground" ) ;
        row.setBackground( bg ) ;
        name.setForeground( fg ) ;
        subline.setForeground( dim ) ;
        remove.setForeground( dim ) ;
        check.setVisible( placed.test( ref ) ) ;
        check.setForeground( selected ? fg : UIManager.getColor( "Component.accentColor" ) ) ;

        recipe.removeAll() ;
        recipe.setVisible( def != null ) ;
        if( def != null ) {
            for( Ingredient i : def.recipe() ) {
                boolean nested = i.ref() instanceof ColorRef.MixRef ;
                Color   colour = model.resolve( i.ref() ).map( r -> r.rgb().toAwtColor() ).orElse( Color.GRAY ) ;
                JLabel  line   = new JLabel( i.parts() + " pt " + model.displayName( i.ref() ),
                                             SwatchIcon.of( INGREDIENT_SWATCH, colour, nested ), JLabel.LEADING ) ;
                line.setIconTextGap( 6 ) ;
                line.putClientProperty( FlatClientProperties.STYLE_CLASS, "small" ) ;
                line.setForeground( fg ) ;
                line.setBorder( BorderFactory.createEmptyBorder( 1, 0, 1, 0 ) ) ;
                recipe.add( line ) ;
            }
        }
        return row ;
    }

    private static JPanel top( JComponent c ) {
        JPanel p = new JPanel( new BorderLayout() ) ;
        p.setOpaque( false ) ;
        p.add( c, BorderLayout.NORTH ) ;
        return p ;
    }
}
