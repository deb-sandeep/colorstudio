package com.sandy.colorstudio.ui.image;

import com.formdev.flatlaf.FlatClientProperties ;
import com.sandy.colorstudio.colorwheel.HueFamily ;
import com.sandy.colorstudio.colorwheel.WheelMapper ;
import com.sandy.colorstudio.core.mixing.OkLab ;
import com.sandy.colorstudio.model.ImageSample ;
import com.sandy.colorstudio.model.StudioModel ;
import com.sandy.colorstudio.model.event.ModelEvent ;
import com.sandy.colorstudio.ui.common.SwatchIcon ;

import javax.swing.BorderFactory ;
import javax.swing.Box ;
import javax.swing.BoxLayout ;
import javax.swing.JLabel ;
import javax.swing.JPanel ;
import javax.swing.UIManager ;
import java.awt.BorderLayout ;
import java.awt.Color ;
import java.util.Locale ;

/**
 * Under the image: the sampled colour (swatch, hex, r, θ, L, family), the
 * nearest supply paint and the nearest palette colour with how far off each
 * is. There is no Match button: an eyedropper click makes the sample the
 * target and starts the search by itself.
 */
public class SampleReadout extends JPanel {

    private final StudioModel model ;
    private final JLabel swatch  = new JLabel() ;
    private final JLabel values  = new JLabel() ;
    private final JLabel nearest = new JLabel() ;
    private Color fill = null ;

    public SampleReadout( StudioModel model ) {
        super( new BorderLayout( 10, 0 ) ) ;
        this.model = model ;
        setBorder( BorderFactory.createEmptyBorder( 6, 10, 6, 10 ) ) ;

        swatch.setIcon( new SwatchIcon( 34, () -> fill != null ? fill : new Color( 0, 0, 0, 0 ), SwatchIcon.Shape.ROUNDED_SQUARE ) ) ;
        nearest.putClientProperty( FlatClientProperties.STYLE_CLASS, "small" ) ;

        JPanel text = new JPanel() ;
        text.setOpaque( false ) ;
        text.setLayout( new BoxLayout( text, BoxLayout.Y_AXIS ) ) ;
        text.add( values ) ;
        text.add( Box.createVerticalStrut( 2 ) ) ;
        text.add( nearest ) ;

        add( swatch, BorderLayout.WEST ) ;
        add( text,   BorderLayout.CENTER ) ;

        show( model.getImageSample().orElse( null ) ) ;
        model.addListener( e -> {
            if( e instanceof ModelEvent.ImageSampleChanged s ) show( s.sample() ) ;
            else if( e instanceof ModelEvent.PaletteChanged ) show( model.getImageSample().orElse( null ) ) ;
        } ) ;
    }

    private void show( ImageSample s ) {
        if( s == null ) {
            fill = null ;
            values.setText( "No sample yet" ) ;
            nearest.setText( "Choose Pick (the eyedropper) and click the image" ) ;
            nearest.setForeground( UIManager.getColor( "Label.disabledForeground" ) ) ;
            repaint() ;
            return ;
        }
        fill = s.rgb().toAwtColor() ;
        WheelMapper.Placement p = WheelMapper.fromRgb( s.rgb() ) ;
        String where = s.valueGroup() == null ? "" : "median of " + s.valueGroup() + " " ;
        values.setText( String.format( Locale.ROOT, "<html><b>%s</b> &nbsp;r %.2f · θ %d° · L %.2f · %s &nbsp;<font color='gray'>%sat %d, %d</font></html>",
                                       s.rgb().toHex(), p.r(), Math.round( p.theta() ), p.lightness(),
                                       HueFamily.of( p.theta() ).getDisplayName(), where, s.x(), s.y() ) ) ;

        StringBuilder sb = new StringBuilder( "<html>" ) ;
        model.nearestSupplyPaint( s.rgb() ).ifPresent( n -> sb.append( "Nearest paint: <b>" ).append( n.name() )
                .append( "</b> " ).append( delta( n.deltaE() ) ) ) ;
        model.nearestPaletteColour( s.rgb() ).ifPresent( n -> sb.append( " &nbsp;·&nbsp; In palette: <b>" ).append( n.name() )
                .append( "</b> " ).append( delta( n.deltaE() ) ) ) ;
        nearest.setText( sb.append( "</html>" ).toString() ) ;
        nearest.setForeground( UIManager.getColor( "Label.foreground" ) ) ;
        repaint() ;
    }

    private static String delta( double d ) {
        return String.format( Locale.ROOT, "ΔE %.1f (%s)", d, OkLab.closeness( d ) ) ;
    }
}
