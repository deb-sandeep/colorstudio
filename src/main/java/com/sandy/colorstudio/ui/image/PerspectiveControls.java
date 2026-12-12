package com.sandy.colorstudio.ui.image;

import com.formdev.flatlaf.FlatClientProperties ;
import com.sandy.colorstudio.image.analysis.VanishingPoints ;
import com.sandy.colorstudio.ui.common.SwatchIcon ;

import javax.swing.JCheckBox ;
import javax.swing.JComponent ;
import javax.swing.JLabel ;
import javax.swing.JPanel ;
import javax.swing.JSlider ;
import javax.swing.JSpinner ;
import javax.swing.SpinnerNumberModel ;
import java.awt.Dimension ;
import java.util.HashSet ;
import java.util.List ;
import java.util.Locale ;
import java.util.Set ;
import java.util.function.Consumer ;

/**
 * The Perspective section of the tool control panel, shown while the
 * perspective guides are on: what was found (one row per vanishing point,
 * in its colour, with a tick to show or hide it and where it lies), how
 * many points to look for and the shortest line to use (changing either
 * looks again), and how the guides are drawn: how many guide lines per
 * point, the lines found and their traces, the horizon, and the opacity.
 * The options are app preferences (see {@link PerspectiveOptions}); which
 * points are hidden lasts until the points are found again.
 */
public class PerspectiveControls {

    private final Consumer<PerspectiveOptions> onChange ;
    private final Runnable                     onHiddenChange ;
    private PerspectiveOptions options ;
    private final Set<Integer> hidden = new HashSet<>() ;

    private JPanel    body ;
    private JLabel    status ;
    private JPanel    pointRows ;
    private JSpinner  points ;
    private JSlider   minLength, rays, opacity ;
    private JLabel    minLengthValue, raysValue, opacityValue ;
    private JCheckBox lines, horizon ;
    private boolean   updating ;

    /**
     * @param onChange       called with the new options after each change
     * @param onHiddenChange called when a point is shown or hidden
     */
    public PerspectiveControls( PerspectiveOptions current, Consumer<PerspectiveOptions> onChange, Runnable onHiddenChange ) {
        this.options        = current ;
        this.onChange       = onChange ;
        this.onHiddenChange = onHiddenChange ;
    }

    public PerspectiveOptions options() {
        return options ;
    }

    /** The points (by index) the user has hidden. */
    public Set<Integer> hidden() {
        return Set.copyOf( hidden ) ;
    }

    public JComponent component() {
        if( body == null ) build() ;
        return body ;
    }

    /** Shows that the points are being looked for. */
    public void showWorking() {
        component() ;
        status.setText( "Looking for lines…" ) ;
        pointRows.removeAll() ;
        pointRows.revalidate() ;
        pointRows.repaint() ;
    }

    /** Shows what was found (null: nothing yet); the hidden points are forgotten. */
    public void showResult( VanishingPoints.Result r ) {
        component() ;
        hidden.clear() ;
        pointRows.removeAll() ;
        if( r == null ) status.setText( " " ) ;
        else if( r.points().isEmpty() ) {
            status.setText( r.segments().isEmpty() ? "No straight lines found" : "No vanishing points in " + r.segments().size() + " lines" ) ;
        }
        else {
            int n = r.points().size() ;
            status.setText( n + ( n == 1 ? " vanishing point" : " vanishing points" ) + " from " + r.segments().size() + " lines" ) ;
            List<VanishingPoints.Point> pts = r.points() ;
            for( int i = 0; i < pts.size(); i++ ) addPointRow( i, pts.get( i ), r.width(), r.height() ) ;
        }
        pointRows.revalidate() ;
        pointRows.repaint() ;
    }

    private void addPointRow( int index, VanishingPoints.Point p, int w, int h ) {
        JCheckBox show = new JCheckBox( "Point " + ( index + 1 ) + " · " + p.segments().size() + " lines", true ) ;
        show.putClientProperty( FlatClientProperties.STYLE_CLASS, "small" ) ;
        show.setFocusable( false ) ;
        show.setToolTipText( "Show or hide this point's guides" ) ;
        show.addActionListener( e -> {
            if( show.isSelected() ) hidden.remove( index ) ;
            else hidden.add( index ) ;
            onHiddenChange.run() ;
        } ) ;
        JLabel swatch = new JLabel( SwatchIcon.circle( 12, PerspectiveGuides.colour( index ) ) ) ;
        ToolControlPanel.add( pointRows, ToolControlPanel.line( swatch, show ) ) ;
        JLabel where = ToolControlPanel.caption( "      " + describe( p, w, h ) ) ;
        ToolControlPanel.add( pointRows, ToolControlPanel.fill( where ) ) ;
    }

    /** E.g. "in the image at 512, 300", "off to the left, at −1840, 410", "at infinity, upright". */
    static String describe( VanishingPoints.Point p, int w, int h ) {
        if( p.atInfinity() ) {
            double deg = Math.toDegrees( Math.atan2( -p.y(), p.x() ) ) ;   // up is positive, as on paper
            deg = ( ( deg % 180 ) + 180 ) % 180 ;
            if( Math.abs( deg - 90 ) < 3 ) return "at infinity: lines stay upright" ;
            if( deg < 3 || deg > 177 )     return "at infinity: lines stay level" ;
            return String.format( Locale.ROOT, "at infinity: lines stay parallel, at %.0f°", deg ) ;
        }
        String at = String.format( Locale.ROOT, "%.0f, %.0f", p.x(), p.y() ) ;
        if( p.inside( w, h ) ) return "in the image at " + at ;
        String side ;
        if( p.y() < 0 && p.x() >= 0 && p.x() <= w ) side = "above" ;
        else if( p.y() > h && p.x() >= 0 && p.x() <= w ) side = "below" ;
        else side = p.x() < 0 ? "off to the left" : "off to the right" ;
        return side + ", at " + at ;
    }

    private void build() {
        status = ToolControlPanel.small( " " ) ;
        pointRows = ToolControlPanel.rows() ;

        points = new JSpinner( new SpinnerNumberModel( options.maxPoints(), VanishingPoints.MIN_POINTS, VanishingPoints.MAX_POINTS, 1 ) ) ;
        points.setToolTipText( "How many vanishing points to look for: 1 for one-point perspective, 2 for two-point, "
                               + "3 with the verticals' point. Fewer are shown if the image doesn't have them" ) ;
        points.setPreferredSize( new Dimension( 56, points.getPreferredSize().height ) ) ;
        points.addChangeListener( e -> {
            if( !updating ) change( options.withMaxPoints( (Integer) points.getValue() ) ) ;
        } ) ;

        minLength = slider( VanishingPoints.MIN_LENGTH_PCT, VanishingPoints.MAX_LENGTH_PCT, options.minLengthPct(),
                            "<html>The shortest straight line used, as a share of the image's longer side.<br>"
                            + "Raise it if textures (leaves, brickwork) give stray points; lower it for a small or soft image.</html>" ) ;
        minLengthValue = ToolControlPanel.small( options.minLengthPct() + "%" ) ;
        minLength.addChangeListener( e -> {
            minLengthValue.setText( minLength.getValue() + "%" ) ;
            if( !updating && !minLength.getValueIsAdjusting() ) change( options.withMinLengthPct( minLength.getValue() ) ) ;
        } ) ;

        rays = slider( PerspectiveOptions.MIN_RAYS, PerspectiveOptions.MAX_RAYS, options.rays(),
                       "Guide lines drawn from each point across the image (0: none)" ) ;
        raysValue = ToolControlPanel.small( String.valueOf( options.rays() ) ) ;
        rays.addChangeListener( e -> {
            raysValue.setText( String.valueOf( rays.getValue() ) ) ;
            if( !updating ) change( options.withRays( rays.getValue() ) ) ;
        } ) ;

        opacity = slider( PerspectiveOptions.MIN_OPACITY, PerspectiveOptions.MAX_OPACITY, options.opacity(),
                          "How strongly the guides show over the image" ) ;
        opacityValue = ToolControlPanel.small( options.opacity() + "%" ) ;
        opacity.addChangeListener( e -> {
            opacityValue.setText( opacity.getValue() + "%" ) ;
            if( !updating ) change( options.withOpacity( opacity.getValue() ) ) ;
        } ) ;

        lines = checkBox( "Lines found, traced to their point", options.showLines(),
                          "Each straight line that runs to a point, in its colour, with a dashed trace carrying it on to the point" ) ;
        lines.addActionListener( e -> change( options.withShowLines( lines.isSelected() ) ) ) ;
        horizon = checkBox( "Horizon", options.showHorizon(),
                            "The eye level: the line through the points of level lines (estimated; shown when the points give one)" ) ;
        horizon.addActionListener( e -> change( options.withShowHorizon( horizon.isSelected() ) ) ) ;

        body = ToolControlPanel.rows(
                ToolControlPanel.fill( status ),
                ToolControlPanel.gap( 4 ),
                pointRows,
                ToolControlPanel.gap( 8 ),
                ToolControlPanel.spread( ToolControlPanel.small( "Find up to" ), points ),
                ToolControlPanel.gap( 6 ),
                ToolControlPanel.spread( ToolControlPanel.small( "Shortest line" ), minLengthValue ),
                ToolControlPanel.fill( minLength ),
                ToolControlPanel.gap( 8 ),
                ToolControlPanel.spread( ToolControlPanel.small( "Guide lines per point" ), raysValue ),
                ToolControlPanel.fill( rays ),
                ToolControlPanel.gap( 4 ),
                ToolControlPanel.fill( lines ),
                ToolControlPanel.fill( horizon ),
                ToolControlPanel.gap( 6 ),
                ToolControlPanel.spread( ToolControlPanel.small( "Opacity" ), opacityValue ),
                ToolControlPanel.fill( opacity ) ) ;
    }

    private static JSlider slider( int min, int max, int value, String tip ) {
        JSlider s = new JSlider( min, max, value ) ;
        s.setFocusable( false ) ;
        s.setToolTipText( tip ) ;
        s.setPreferredSize( new Dimension( 60, s.getPreferredSize().height ) ) ;   // the panel stretches it
        return s ;
    }

    private static JCheckBox checkBox( String text, boolean on, String tip ) {
        JCheckBox b = new JCheckBox( text, on ) ;
        b.setName( text ) ;
        b.putClientProperty( FlatClientProperties.STYLE_CLASS, "small" ) ;
        b.setFocusable( false ) ;
        b.setToolTipText( tip ) ;
        return b ;
    }

    /** Takes new options (from the controls, or a test) and passes them on. */
    void change( PerspectiveOptions o ) {
        if( o.equals( options ) ) return ;
        options = o ;
        if( body != null ) showOptions() ;
        onChange.accept( o ) ;
    }

    private void showOptions() {
        updating = true ;
        try {
            points.setValue( options.maxPoints() ) ;
            minLength.setValue( options.minLengthPct() ) ;
            rays.setValue( options.rays() ) ;
            opacity.setValue( options.opacity() ) ;
            lines.setSelected( options.showLines() ) ;
            horizon.setSelected( options.showHorizon() ) ;
        }
        finally {
            updating = false ;
        }
    }
}
