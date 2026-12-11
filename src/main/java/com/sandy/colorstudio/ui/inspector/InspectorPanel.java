package com.sandy.colorstudio.ui.inspector;

import com.sandy.colorstudio.ui.common.Icons ;
import com.sandy.colorstudio.ui.common.Icons.Glyph ;
import com.formdev.flatlaf.FlatClientProperties ;
import com.sandy.colorstudio.colorwheel.HueFamily ;
import com.sandy.colorstudio.colorwheel.palette.PaletteColor ;
import com.sandy.colorstudio.model.StudioModel ;
import com.sandy.colorstudio.model.event.ModelEvent ;
import com.sandy.colorstudio.model.ColorInfo ;
import com.sandy.colorstudio.core.mixing.MixingModels ;
import com.sandy.colorstudio.core.mixing.ResolvedColor ;
import com.sandy.colorstudio.core.palette.ColorRef ;
import com.sandy.colorstudio.core.palette.Ingredient ;
import com.sandy.colorstudio.core.palette.Mix ;
import com.sandy.colorstudio.core.palette.RecipeResolver ;
import java.util.ArrayList ;
import java.util.List ;
import com.sandy.colorstudio.ui.StudioActions ;
import com.sandy.colorstudio.ui.common.PlaceholderBody ;
import com.sandy.colorstudio.ui.common.SectionPanel ;
import com.sandy.colorstudio.ui.common.SwatchIcon ;

import javax.swing.BorderFactory ;
import javax.swing.Box ;
import javax.swing.BoxLayout ;
import javax.swing.JButton ;
import javax.swing.JLabel ;
import javax.swing.JPanel ;
import java.awt.BorderLayout ;
import java.awt.CardLayout ;
import java.awt.GridLayout ;

/**
 * Column 1, below the colour space: details of the selected colour, laid
 * out in one wide row to suit that strip:
 * <pre>
 *  ( swatch ) Name           Hex      Family   L          [Add to palette]
 *             Supply paint   r        θ                   [Add to mix    ]
 *             (mix recipe)
 * </pre>
 * The swatch shows the colour's true appearance: a circle for a paint, a
 * rounded square for a mix.
 */
public class InspectorPanel extends SectionPanel {

    private static final String EMPTY  = "empty" ;
    private static final String DETAIL = "detail" ;
    private static final int    SWATCH = 64 ;

    private final StudioModel model ;
    private final JButton     addToPalette ;
    private final JButton     addToMix ;
    private final CardLayout  cards = new CardLayout() ;
    private final JPanel      body  = new JPanel( cards ) ;

    private final JLabel swatch = new JLabel() ;
    private final JLabel name   = new JLabel() ;
    private final JLabel source = new JLabel() ;
    private final JLabel hex    = value() ;
    private final JLabel family = value() ;
    private final JLabel r      = value() ;
    private final JLabel theta  = value() ;
    private final JLabel light  = value() ;
    private final JLabel recipe = new JLabel() ;
    private final JPanel recipeBox = new JPanel( new BorderLayout( 0, 4 ) ) ;

    public InspectorPanel( StudioModel model, StudioActions actions ) {
        super( "Inspector" ) ;
        this.model = model ;

        // Shares the menu's action (enabled only for a colour not yet in the palette);
        // the button keeps its own short text and says "In palette" once added.
        addToPalette = new JButton( actions.get( StudioActions.Id.ADD_TO_PALETTE ) ) ;
        addToPalette.setHideActionText( true ) ;
        addToMix = new JButton( actions.get( StudioActions.Id.ADD_TO_MIX ) ) ;
        addToMix.setText( "Add to mix" ) ;
        Icons.iconOnly( addToPalette, Glyph.ADD_TO_PALETTE ) ;
        Icons.iconOnly( addToMix,     Glyph.ADD_TO_MIX ) ;

        body.add( new PlaceholderBody( "Select a colour on the wheel" ), EMPTY ) ;
        body.add( buildDetail(), DETAIL ) ;
        setBody( body ) ;

        show( model.getSelectedInfo().orElse( null ) ) ;
        model.addListener( e -> {
            if( e instanceof ModelEvent.SelectionChanged || e instanceof ModelEvent.SupplyLoaded
                || e instanceof ModelEvent.PaletteChanged ) {
                show( model.getSelectedInfo().orElse( null ) ) ;
            }
        } ) ;
    }

    private JPanel buildDetail() {
        name  .putClientProperty( FlatClientProperties.STYLE_CLASS, "h3" ) ;
        source.putClientProperty( FlatClientProperties.STYLE_CLASS, "small" ) ;

        JPanel titles = new JPanel() ;
        titles.setLayout( new BoxLayout( titles, BoxLayout.Y_AXIS ) ) ;
        titles.add( Box.createVerticalGlue() ) ;
        titles.add( name ) ;
        titles.add( source ) ;
        titles.add( recipeBox ) ;
        titles.add( Box.createVerticalGlue() ) ;
        name     .setAlignmentX( LEFT_ALIGNMENT ) ;
        source   .setAlignmentX( LEFT_ALIGNMENT ) ;
        recipeBox.setAlignmentX( LEFT_ALIGNMENT ) ;

        JPanel identity = new JPanel( new BorderLayout( 12, 0 ) ) ;
        identity.add( swatch, BorderLayout.WEST ) ;
        identity.add( titles, BorderLayout.CENTER ) ;

        JPanel grid = new JPanel( new GridLayout( 2, 3, 16, 8 ) ) ;
        grid.add( field( "Hex",            hex    ) ) ;
        grid.add( field( "Family",         family ) ) ;
        grid.add( field( "L (lightness)",  light  ) ) ;
        grid.add( field( "r (saturation)", r      ) ) ;
        grid.add( field( "θ (hue)",        theta  ) ) ;
        grid.add( new JPanel() ) ;

        // A mix's recipe sits under its name, so the values keep their width
        recipe.setVerticalAlignment( JLabel.TOP ) ;
        recipe.putClientProperty( FlatClientProperties.STYLE_CLASS, "small" ) ;
        recipeBox.setBorder( BorderFactory.createEmptyBorder( 4, 0, 0, 0 ) ) ;
        recipeBox.add( recipe, BorderLayout.CENTER ) ;

        JPanel values = grid ;

        JPanel buttons = new JPanel( new java.awt.FlowLayout( java.awt.FlowLayout.RIGHT, 4, 0 ) ) ;
        buttons.add( addToPalette ) ;
        buttons.add( addToMix ) ;

        // Each block keeps its preferred height, centred vertically in the strip
        JPanel row = new JPanel( new BorderLayout( 18, 0 ) ) ;
        row.add( top( identity ), BorderLayout.WEST ) ;
        row.add( top( values ),   BorderLayout.CENTER ) ;
        row.add( top( buttons ),  BorderLayout.EAST ) ;

        JPanel detail = new JPanel( new BorderLayout() ) ;
        detail.setBorder( BorderFactory.createEmptyBorder( 12, 12, 12, 12 ) ) ;
        detail.add( row, BorderLayout.NORTH ) ;
        return detail ;
    }

    /** Wraps a block so it keeps its preferred height at the top of its cell. */
    private static JPanel top( JPanel block ) {
        JPanel p = new JPanel( new BorderLayout() ) ;
        p.add( block, BorderLayout.NORTH ) ;
        return p ;
    }

    private void show( ColorInfo info ) {
        if( info == null ) {
            cards.show( body, EMPTY ) ;
            return ;
        }
        ResolvedColor c = info.color() ;
        swatch.setIcon( SwatchIcon.of( SWATCH, c.rgb().toAwtColor(), info.isMix() ) ) ;
        name  .setText( info.name() ) ;
        source.setText( info.isMix() ? "Custom mix · " + MixingModels.byId( info.mix().modelId() ).displayName().toLowerCase()
                                     : "Supply paint" ) ;
        hex   .setText( c.rgb().toHex() ) ;
        family.setText( HueFamily.of( c.theta() ).getDisplayName() ) ;
        r     .setText( String.format( "%.2f", c.r() ) ) ;
        theta .setText( String.format( "%d°", Math.round( c.theta() ) ) ) ;
        light .setText( String.format( "%.2f", c.lightness() ) ) ;

        recipeBox.setVisible( info.isMix() ) ;
        if( info.isMix() ) recipe.setText( recipeHtml( info.mix() ) ) ;

        showMembership() ;
        cards.show( body, DETAIL ) ;
    }

    /** "2 pt Ultramarine", one line each; with nested mixes, the shares in supply paints too. */
    private String recipeHtml( Mix mix ) {
        StringBuilder b = new StringBuilder( "<html><div style='width:200px'>" ) ;
        List<String> lines = new ArrayList<>() ;
        for( Ingredient i : mix.recipe() ) {
            lines.add( i.parts() + " pt " + model.displayName( i.ref() )
                       + ( i.ref() instanceof ColorRef.MixRef ? " <i>(mix)</i>" : "" ) ) ;
        }
        if( lines.size() > 3 ) {                // the strip is short: keep it to a few lines
            int more = lines.size() - 2 ;
            lines = new ArrayList<>( lines.subList( 0, 2 ) ) ;
            lines.add( "… and " + more + " more" ) ;
        }
        if( mix.strength() < 1 ) lines.add( "thinned to " + Math.round( mix.strength() * 100 ) + "% strength" ) ;
        b.append( String.join( "<br>", lines ) ).append( "<br>" ) ;
        boolean nested = mix.recipe().stream().anyMatch( i -> i.ref() instanceof ColorRef.MixRef ) ;
        if( nested ) {
            try {
                List<String> bits = new ArrayList<>() ;
                RecipeResolver.supplyShares( mix.recipe(), model.getPalette().mixes() )
                              .forEach( ( n, share ) -> bits.add( Math.round( share * 100 ) + "% " + n ) ) ;
                b.append( "= " ).append( String.join( ", ", bits ) ) ;
            }
            catch( IllegalArgumentException e ) {
                // unresolvable: the lines above say enough
            }
        }
        return b.append( "</div></html>" ).toString() ;
    }

    private void showMembership() {
        boolean in = model.isInPalette( model.getSelection() ) ;
        addToPalette.setText( in ? "In palette" : "Add to palette" ) ;
        addToPalette.setToolTipText( in ? "Already in the custom palette" : "Add to the custom palette" ) ;
    }

    private static JPanel field( String caption, JLabel value ) {
        JLabel cap = new JLabel( caption ) ;
        cap.putClientProperty( FlatClientProperties.STYLE_CLASS, "small" ) ;
        JPanel p = new JPanel( new GridLayout( 2, 1 ) ) ;
        p.add( cap ) ;
        p.add( value ) ;
        return p ;
    }

    private static JLabel value() {
        JLabel l = new JLabel() ;
        l.putClientProperty( FlatClientProperties.STYLE_CLASS, "monospaced" ) ;
        return l ;
    }
}
