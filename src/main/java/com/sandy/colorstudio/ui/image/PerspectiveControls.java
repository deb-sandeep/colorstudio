package com.sandy.colorstudio.ui.image;

import com.formdev.flatlaf.FlatClientProperties ;
import com.sandy.colorstudio.image.analysis.VanishingPoints ;
import com.sandy.colorstudio.image.analysis.VanishingPoints.Lens ;
import com.sandy.colorstudio.image.analysis.VanishingPoints.Settings ;
import com.sandy.colorstudio.image.analysis.VanishingPoints.Type ;
import com.sandy.colorstudio.ui.common.SwatchIcon ;

import javax.swing.JButton ;
import javax.swing.JCheckBox ;
import javax.swing.JComboBox ;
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

/**
 * The Perspective section of the tool control panel, shown while the
 * perspective guides are on:
 * <ul>
 *   <li>what was found: one row per vanishing point, in its colour, with a
 *       tick to show or hide it, a tick to lock it where it is, and where it
 *       lies; then Search again (keeping the locked points) and Unlock all;</li>
 *   <li>how to look: the kind of perspective, how many points (for Auto),
 *       the shortest line, and under Fine tuning the line angle tolerance,
 *       edge sensitivity, lines needed per point, the smallest gap between
 *       points and the lens (changing any looks again, keeping the locked
 *       points);</li>
 *   <li>how the guides are drawn: guide lines per point, the lines found and
 *       their traces, the horizon, and the opacity.</li>
 * </ul>
 * The options are app preferences (see {@link PerspectiveOptions}); which
 * points are hidden lasts until the points are found again.
 */
public class PerspectiveControls {

    /** What the section asks of the image panel. */
    public interface Listener {
        /** New options, after each change. */
        void optionsChanged( PerspectiveOptions o ) ;
        /** A point was shown or hidden. */
        void hiddenChanged() ;
        /** A point was locked where it is, or unlocked. */
        void lockChanged( int index, boolean locked ) ;
        /** Look for the points again, keeping the locked ones. */
        void searchAgain() ;
        /** Unlock every point and look again. */
        void unlockAll() ;
    }

    private static final int TOLERANCE_STEPS = 2 ;   // slider steps per degree

    private final Listener listener ;
    private PerspectiveOptions options ;
    private final Set<Integer> hidden = new HashSet<>() ;

    private JPanel    body ;
    private JLabel    status ;
    private JPanel    pointRows ;
    private JButton   searchAgain, unlockAll ;
    private JComboBox<Type> type ;
    private JSpinner  points ;
    private JLabel    pointsLabel ;
    private JSlider   minLength, tolerance, sensitivity, support, separation, rays, opacity ;
    private JLabel    minLengthValue, toleranceValue, sensitivityValue, supportValue, separationValue, raysValue, opacityValue ;
    private JComboBox<Lens> lens ;
    private JButton   tuningToggle ;
    private JPanel    tuningBody ;
    private JCheckBox lines, horizon ;
    private boolean   updating ;

    public PerspectiveControls( PerspectiveOptions current, Listener listener ) {
        this.options  = current ;
        this.listener = listener ;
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
        showResult( r, false ) ;
    }

    /**
     * Shows what was found (null: nothing yet).
     *
     * @param sameSearch true if these are the points shown already, changed by hand: the hidden ones stay hidden
     */
    public void showResult( VanishingPoints.Result r, boolean sameSearch ) {
        component() ;
        if( !sameSearch ) hidden.clear() ;
        pointRows.removeAll() ;
        boolean anyLocked = false ;
        if( r == null ) status.setText( " " ) ;
        else if( r.points().isEmpty() ) {
            status.setText( r.segments().isEmpty() ? "No straight lines found" : "No vanishing points in " + r.segments().size() + " lines" ) ;
        }
        else {
            int n = r.points().size() ;
            status.setText( n + ( n == 1 ? " vanishing point" : " vanishing points" ) + " from " + r.segments().size() + " lines" ) ;
            List<VanishingPoints.Point> pts = r.points() ;
            for( int i = 0; i < pts.size(); i++ ) {
                addPointRow( i, pts.get( i ), r.width(), r.height() ) ;
                anyLocked |= pts.get( i ).locked() ;
            }
        }
        searchAgain.setEnabled( anyLocked ) ;
        unlockAll.setEnabled( anyLocked ) ;
        pointRows.revalidate() ;
        pointRows.repaint() ;
    }

    private void addPointRow( int index, VanishingPoints.Point p, int w, int h ) {
        JCheckBox show = smallCheckBox( "Point " + ( index + 1 ) + " · " + p.segments().size() + " lines", !hidden.contains( index ),
                                        "Show or hide this point's guides" ) ;
        show.addActionListener( e -> {
            if( show.isSelected() ) hidden.remove( index ) ;
            else hidden.add( index ) ;
            listener.hiddenChanged() ;
        } ) ;
        JCheckBox lock = smallCheckBox( "Lock", p.locked(),
                                        "<html>Keep this point where it is: looking again (Search again, or a change of settings)<br>"
                                        + "finds the other points around it. Dragging a point's marker on the image locks it too.</html>" ) ;
        lock.addActionListener( e -> listener.lockChanged( index, lock.isSelected() ) ) ;
        JLabel swatch = new JLabel( SwatchIcon.circle( 12, PerspectiveGuides.colour( index ) ) ) ;
        ToolControlPanel.add( pointRows, ToolControlPanel.spread( ToolControlPanel.line( swatch, show ), lock ) ) ;
        JLabel where = ToolControlPanel.caption( "      " + describe( p, w, h ) + ( p.locked() ? " · locked" : "" ) ) ;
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

    // ---------------- Building ----------------

    private void build() {
        Settings d = options.detection() ;
        status = ToolControlPanel.small( " " ) ;
        pointRows = ToolControlPanel.rows() ;

        searchAgain = smallButton( "Search again",
                                   "Look for the points again, keeping the locked ones where they are and finding the others around them" ) ;
        searchAgain.addActionListener( e -> listener.searchAgain() ) ;
        unlockAll = smallButton( "Unlock all", "Let every point go and look for them all again" ) ;
        unlockAll.addActionListener( e -> listener.unlockAll() ) ;
        searchAgain.setEnabled( false ) ;
        unlockAll.setEnabled( false ) ;
        JLabel dragHint = ToolControlPanel.caption( "<html>Drag a point's marker on the image to move it; a moved point is locked.</html>" ) ;

        // ---- How to look ----
        type = new JComboBox<>( Type.values() ) ;
        type.putClientProperty( FlatClientProperties.STYLE_CLASS, "small" ) ;
        type.setFocusable( false ) ;
        type.setSelectedItem( d.type() ) ;
        type.setToolTipText( "<html><b>Auto</b>: up to the number of points below, wherever the lines meet.<br>"
                             + "<b>1-point</b>: one point; level and upright lines (the planes facing you) are set aside.<br>"
                             + "<b>2-point</b>: two level points, with the verticals kept upright.<br>"
                             + "<b>3-point</b>: two level points and a verticals' point found among the steep lines.</html>" ) ;
        type.addActionListener( e -> {
            if( !updating ) changeDetection( detection().withType( (Type) type.getSelectedItem() ) ) ;
        } ) ;

        points = new JSpinner( new SpinnerNumberModel( d.maxPoints(), VanishingPoints.MIN_POINTS, VanishingPoints.MAX_POINTS, 1 ) ) ;
        points.setToolTipText( "For Auto: how many vanishing points to look for. Fewer are shown if the image doesn't have them" ) ;
        points.setPreferredSize( new Dimension( 56, points.getPreferredSize().height ) ) ;
        points.addChangeListener( e -> {
            if( !updating ) changeDetection( detection().withMaxPoints( (Integer) points.getValue() ) ) ;
        } ) ;
        pointsLabel = ToolControlPanel.small( "Find up to" ) ;

        minLength = slider( VanishingPoints.MIN_LENGTH_PCT, VanishingPoints.MAX_LENGTH_PCT, d.minLengthPct(),
                            "<html>The shortest straight line used, as a share of the image's longer side.<br>"
                            + "Raise it if textures (leaves, brickwork) give stray points; lower it for a small or soft image.</html>" ) ;
        minLengthValue = ToolControlPanel.small( "" ) ;
        minLength.addChangeListener( e -> {
            showValues() ;
            if( !updating && !minLength.getValueIsAdjusting() ) changeDetection( detection().withMinLengthPct( minLength.getValue() ) ) ;
        } ) ;

        // ---- Fine tuning ----
        tolerance = slider( (int) Math.round( VanishingPoints.MIN_TOLERANCE_DEG * TOLERANCE_STEPS ),
                            (int) Math.round( VanishingPoints.MAX_TOLERANCE_DEG * TOLERANCE_STEPS ),
                            (int) Math.round( d.toleranceDeg() * TOLERANCE_STEPS ),
                            "<html>How far a line may point off a vanishing point and still count as running to it.<br>"
                            + "Loosen it for natural or hand-made subjects, soft edges and wide-angle shots;<br>"
                            + "tighten it for crisp architecture, to place the points exactly.</html>" ) ;
        toleranceValue = ToolControlPanel.small( "" ) ;
        tolerance.addChangeListener( e -> {
            showValues() ;
            if( !updating && !tolerance.getValueIsAdjusting() )
                changeDetection( detection().withToleranceDeg( tolerance.getValue() / (double) TOLERANCE_STEPS ) ) ;
        } ) ;

        sensitivity = slider( VanishingPoints.MIN_SENSITIVITY, VanishingPoints.MAX_SENSITIVITY, d.edgeSensitivity(),
                              "<html>How faint an edge may be and still be taken as a line.<br>"
                              + "Raise it for low-contrast pictures (fog, dim interiors, overcast light);<br>"
                              + "lower it when busy texture (foliage, grass, brick) gives stray lines.</html>" ) ;
        sensitivityValue = ToolControlPanel.small( "" ) ;
        sensitivity.addChangeListener( e -> {
            showValues() ;
            if( !updating && !sensitivity.getValueIsAdjusting() ) changeDetection( detection().withEdgeSensitivity( sensitivity.getValue() ) ) ;
        } ) ;

        support = slider( VanishingPoints.MIN_SUPPORT_LINES, VanishingPoints.MAX_SUPPORT_LINES, d.minSupport(),
                          "<html>How many lines must meet at a point for it to count.<br>"
                          + "Raise it to drop points made by a few chance lines; lower it for a sparse scene.</html>" ) ;
        supportValue = ToolControlPanel.small( "" ) ;
        support.addChangeListener( e -> {
            showValues() ;
            if( !updating && !support.getValueIsAdjusting() ) changeDetection( detection().withMinSupport( support.getValue() ) ) ;
        } ) ;

        separation = slider( VanishingPoints.MIN_SEPARATION_DEG, VanishingPoints.MAX_SEPARATION_DEG, d.separationDeg(),
                             "<html>Points closer than this (as the camera sees them) are taken as one.<br>"
                             + "Lower it to tell apart two points that sit close together; raise it to merge near-duplicates.</html>" ) ;
        separationValue = ToolControlPanel.small( "" ) ;
        separation.addChangeListener( e -> {
            showValues() ;
            if( !updating && !separation.getValueIsAdjusting() ) changeDetection( detection().withSeparationDeg( separation.getValue() ) ) ;
        } ) ;

        lens = new JComboBox<>( Lens.values() ) ;
        lens.putClientProperty( FlatClientProperties.STYLE_CLASS, "small" ) ;
        lens.setFocusable( false ) ;
        lens.setSelectedItem( d.lens() ) ;
        lens.setToolTipText( "<html>The lens the picture was taken with. A wide angle brings vanishing points closer in,<br>"
                             + "so nearby points are more likely separate; a telephoto pushes them far out.</html>" ) ;
        lens.addActionListener( e -> {
            if( !updating ) changeDetection( detection().withLens( (Lens) lens.getSelectedItem() ) ) ;
        } ) ;

        JButton defaults = smallButton( "Defaults", "Put the fine tuning back to its defaults" ) ;
        defaults.addActionListener( e -> changeDetection( detection().withDefaultTuning() ) ) ;

        tuningBody = ToolControlPanel.rows(
                ToolControlPanel.spread( ToolControlPanel.small( "Line angle tolerance" ), toleranceValue ),
                ToolControlPanel.fill( tolerance ),
                ToolControlPanel.gap( 4 ),
                ToolControlPanel.spread( ToolControlPanel.small( "Edge sensitivity" ), sensitivityValue ),
                ToolControlPanel.fill( sensitivity ),
                ToolControlPanel.gap( 4 ),
                ToolControlPanel.spread( ToolControlPanel.small( "Lines needed per point" ), supportValue ),
                ToolControlPanel.fill( support ),
                ToolControlPanel.gap( 4 ),
                ToolControlPanel.spread( ToolControlPanel.small( "Smallest gap between points" ), separationValue ),
                ToolControlPanel.fill( separation ),
                ToolControlPanel.gap( 4 ),
                ToolControlPanel.spread( ToolControlPanel.small( "Lens" ), lens ),
                ToolControlPanel.gap( 4 ),
                ToolControlPanel.line( defaults ) ) ;
        tuningBody.setVisible( false ) ;
        tuningToggle = smallButton( "▸ Fine tuning", "Show or hide the finer settings for finding the points" ) ;
        tuningToggle.putClientProperty( FlatClientProperties.BUTTON_TYPE, FlatClientProperties.BUTTON_TYPE_BORDERLESS ) ;
        tuningToggle.addActionListener( e -> setTuningShown( !tuningBody.isVisible() ) ) ;

        // ---- How to draw ----
        rays = slider( PerspectiveOptions.MIN_RAYS, PerspectiveOptions.MAX_RAYS, options.rays(),
                       "Guide lines drawn from each point across the image (0: none)" ) ;
        raysValue = ToolControlPanel.small( "" ) ;
        rays.addChangeListener( e -> {
            showValues() ;
            if( !updating ) change( options.withRays( rays.getValue() ) ) ;
        } ) ;

        opacity = slider( PerspectiveOptions.MIN_OPACITY, PerspectiveOptions.MAX_OPACITY, options.opacity(),
                          "How strongly the guides show over the image" ) ;
        opacityValue = ToolControlPanel.small( "" ) ;
        opacity.addChangeListener( e -> {
            showValues() ;
            if( !updating ) change( options.withOpacity( opacity.getValue() ) ) ;
        } ) ;

        lines = smallCheckBox( "Lines found, traced to their point", options.showLines(),
                               "Each straight line that runs to a point, in its colour, with a dashed trace carrying it on to the point" ) ;
        lines.addActionListener( e -> change( options.withShowLines( lines.isSelected() ) ) ) ;
        horizon = smallCheckBox( "Horizon", options.showHorizon(),
                                 "The eye level: the line through the points of level lines (estimated; shown when the points give one)" ) ;
        horizon.addActionListener( e -> change( options.withShowHorizon( horizon.isSelected() ) ) ) ;

        body = ToolControlPanel.rows(
                ToolControlPanel.fill( status ),
                ToolControlPanel.gap( 4 ),
                pointRows,
                ToolControlPanel.gap( 2 ),
                ToolControlPanel.line( searchAgain, unlockAll ),
                ToolControlPanel.fill( dragHint ),
                ToolControlPanel.gap( 8 ),
                ToolControlPanel.spread( ToolControlPanel.small( "Perspective" ), type ),
                ToolControlPanel.gap( 4 ),
                ToolControlPanel.spread( pointsLabel, points ),
                ToolControlPanel.gap( 6 ),
                ToolControlPanel.spread( ToolControlPanel.small( "Shortest line" ), minLengthValue ),
                ToolControlPanel.fill( minLength ),
                ToolControlPanel.gap( 2 ),
                ToolControlPanel.line( tuningToggle ),
                tuningBody,
                ToolControlPanel.gap( 8 ),
                ToolControlPanel.spread( ToolControlPanel.small( "Guide lines per point" ), raysValue ),
                ToolControlPanel.fill( rays ),
                ToolControlPanel.gap( 4 ),
                ToolControlPanel.fill( lines ),
                ToolControlPanel.fill( horizon ),
                ToolControlPanel.gap( 6 ),
                ToolControlPanel.spread( ToolControlPanel.small( "Opacity" ), opacityValue ),
                ToolControlPanel.fill( opacity ) ) ;
        showValues() ;
        showTypeState() ;
    }

    private void setTuningShown( boolean on ) {
        tuningBody.setVisible( on ) ;
        tuningToggle.setText( ( on ? "▾" : "▸" ) + " Fine tuning" ) ;
        body.revalidate() ;
        body.repaint() ;
    }

    /** True while the Fine tuning settings are shown (for tests). */
    boolean tuningShown() {
        return tuningBody != null && tuningBody.isVisible() ;
    }

    private static JSlider slider( int min, int max, int value, String tip ) {
        JSlider s = new JSlider( min, max, value ) ;
        s.setFocusable( false ) ;
        s.setToolTipText( tip ) ;
        s.setPreferredSize( new Dimension( 60, s.getPreferredSize().height ) ) ;   // the panel stretches it
        return s ;
    }

    private static JCheckBox smallCheckBox( String text, boolean on, String tip ) {
        JCheckBox b = new JCheckBox( text, on ) ;
        b.setName( text ) ;
        b.putClientProperty( FlatClientProperties.STYLE_CLASS, "small" ) ;
        b.setFocusable( false ) ;
        b.setToolTipText( tip ) ;
        return b ;
    }

    private static JButton smallButton( String text, String tip ) {
        JButton b = new JButton( text ) ;
        b.putClientProperty( FlatClientProperties.STYLE_CLASS, "small" ) ;
        b.setFocusable( false ) ;
        b.setToolTipText( tip ) ;
        return b ;
    }

    // ---------------- Changes ----------------

    private Settings detection() {
        return options.detection() ;
    }

    private void changeDetection( Settings s ) {
        change( options.withDetection( s ) ) ;
    }

    /** Takes new options (from the controls, or a test) and passes them on. */
    void change( PerspectiveOptions o ) {
        if( o.equals( options ) ) return ;
        options = o ;
        if( body != null ) showOptions() ;
        listener.optionsChanged( o ) ;
    }

    private void showOptions() {
        updating = true ;
        try {
            Settings d = options.detection() ;
            type.setSelectedItem( d.type() ) ;
            points.setValue( d.maxPoints() ) ;
            minLength.setValue( d.minLengthPct() ) ;
            tolerance.setValue( (int) Math.round( d.toleranceDeg() * TOLERANCE_STEPS ) ) ;
            sensitivity.setValue( d.edgeSensitivity() ) ;
            support.setValue( d.minSupport() ) ;
            separation.setValue( d.separationDeg() ) ;
            lens.setSelectedItem( d.lens() ) ;
            rays.setValue( options.rays() ) ;
            opacity.setValue( options.opacity() ) ;
            lines.setSelected( options.showLines() ) ;
            horizon.setSelected( options.showHorizon() ) ;
        }
        finally {
            updating = false ;
        }
        showValues() ;
        showTypeState() ;
    }

    /** The number beside each slider, from where the slider is (so it follows a drag). */
    private void showValues() {
        if( opacityValue == null ) return ;   // still building
        minLengthValue.setText( minLength.getValue() + "%" ) ;
        toleranceValue.setText( String.format( Locale.ROOT, "%.1f°", tolerance.getValue() / (double) TOLERANCE_STEPS ) ) ;
        sensitivityValue.setText( sensitivity.getValue() + "%" ) ;
        supportValue.setText( String.valueOf( support.getValue() ) ) ;
        separationValue.setText( separation.getValue() + "°" ) ;
        raysValue.setText( String.valueOf( rays.getValue() ) ) ;
        opacityValue.setText( opacity.getValue() + "%" ) ;
    }

    /** "Find up to" only means something for Auto: the other types say how many points they have. */
    private void showTypeState() {
        boolean auto = options.detection().type() == Type.AUTO ;
        points.setEnabled( auto ) ;
        pointsLabel.setEnabled( auto ) ;
    }
}
