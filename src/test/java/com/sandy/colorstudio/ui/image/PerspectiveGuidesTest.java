package com.sandy.colorstudio.ui.image;

import com.sandy.colorstudio.image.analysis.VanishingPoints ;
import org.junit.Test ;

import java.awt.Graphics2D ;
import java.awt.image.BufferedImage ;
import java.util.List ;
import java.util.Set ;

import static org.junit.Assert.* ;

public class PerspectiveGuidesTest {

    @Test
    public void clipsRaysAndLinesToTheImage() {
        // A ray from a point far off to the left, heading right: enters at x = 0, leaves at x = 100
        double[] s = PerspectiveGuides.clip( -1000, 50, 1, 0, 0, Double.POSITIVE_INFINITY, 100, 80 ) ;
        assertArrayEquals( new double[]{ 0, 50, 100, 50 }, s, 1e-9 ) ;
        // Heading away from the image: nothing
        assertNull( PerspectiveGuides.clip( -1000, 50, -1, 0, 0, Double.POSITIVE_INFINITY, 100, 80 ) ) ;
        // An unbounded line missing the image
        assertNull( PerspectiveGuides.clip( 0, 200, 1, 0, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY, 100, 80 ) ) ;
        // A diagonal through the corner-to-corner
        s = PerspectiveGuides.clip( 50, 40, 100, 80, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY, 100, 80 ) ;
        assertArrayEquals( new double[]{ 0, 0, 100, 80 }, s, 1e-9 ) ;
    }

    @Test
    public void describesWhereEachPointLies() {
        List<VanishingPoints.Segment> none = List.of() ;
        assertEquals( "in the image at 50, 40",
                      PerspectiveControls.describe( new VanishingPoints.Point( 50, 40, 1, 0, none ), 100, 80 ) ) ;
        assertEquals( "off to the left, at -900, 40",
                      PerspectiveControls.describe( new VanishingPoints.Point( -900, 40, 1, 0, none ), 100, 80 ) ) ;
        assertEquals( "above, at 50, -3000",
                      PerspectiveControls.describe( new VanishingPoints.Point( 50, -3000, 1, 0, none ), 100, 80 ) ) ;
        assertEquals( "at infinity: lines stay upright",
                      PerspectiveControls.describe( new VanishingPoints.Point( 0, 1, 0, 0, none ), 100, 80 ) ) ;
    }

    @Test
    public void paintsPointsInAndOutOfTheImageWithoutFailing() {
        List<VanishingPoints.Segment> segs = List.of( new VanishingPoints.Segment( 10, 10, 40, 30 ) ) ;
        VanishingPoints.Result r = new VanishingPoints.Result( 100, 80, segs, List.of(
                new VanishingPoints.Point( 50, 40, 1, 10, segs ),
                new VanishingPoints.Point( -5000, 30, 1, 10, segs ),
                new VanishingPoints.Point( 0, 1, 0, 10, segs ) ), new double[]{ 0, 1, -35 } ) ;
        BufferedImage img = new BufferedImage( 200, 160, BufferedImage.TYPE_INT_RGB ) ;
        Graphics2D g = img.createGraphics() ;
        PerspectiveGuides.paint( g, new PerspectiveGuides.View( r, PerspectiveOptions.DEFAULT, Set.of( 1 ) ), 2, 200, 160 ) ;
        g.dispose() ;
        assertNotEquals( 0, img.getRGB( 100, 80 ) & 0xFFFFFF ) ;   // the marker of the point in the image, drawn at 2×
    }

    // ---------------- Dragging points ----------------

    private static VanishingPoints.Result threePoints() {
        List<VanishingPoints.Segment> segs = List.of( new VanishingPoints.Segment( 10, 10, 40, 30 ) ) ;
        return new VanishingPoints.Result( 100, 80, segs, List.of(
                new VanishingPoints.Point( 50, 40, 1, 10, segs ),          // in the image
                new VanishingPoints.Point( -5000, 30, 1, 10, segs ),       // off to the left
                new VanishingPoints.Point( 0, 1, 0, 10, segs ) ), null ) ; // the verticals, at infinity
    }

    @Test
    public void findsTheMarkerUnderThePointer() {
        PerspectiveGuides.View v = new PerspectiveGuides.View( threePoints(), PerspectiveOptions.DEFAULT, Set.of() ) ;
        // At 2×: the ring at (100, 80)
        assertEquals( 0, PerspectiveGuides.markerAt( v, 2, 200, 160, 104, 77 ) ) ;
        // The arrow at the left edge at the point's height (y 30 → 60), pointing left: its tip at x = 14
        assertEquals( 1, PerspectiveGuides.markerAt( v, 2, 200, 160, 20, 60 ) ) ;
        // The verticals' arrow, at the top edge above the centre
        assertEquals( 2, PerspectiveGuides.markerAt( v, 2, 200, 160, 100, 20 ) ) ;
        assertEquals( -1, PerspectiveGuides.markerAt( v, 2, 200, 160, 150, 130 ) ) ;
        // A hidden point can't be grabbed
        PerspectiveGuides.View hidden = new PerspectiveGuides.View( threePoints(), PerspectiveOptions.DEFAULT, Set.of( 0 ) ) ;
        assertEquals( -1, PerspectiveGuides.markerAt( hidden, 2, 200, 160, 104, 77 ) ) ;
    }

    @Test
    public void aDraggedPointFollowsThePointer() {
        VanishingPoints.Result r = threePoints() ;
        // At 2×, 20 canvas pixels right and 10 down is 10 and 5 image pixels
        assertArrayEquals( new double[]{ 60, 45, 1 }, PerspectiveGuides.dragTo( r.points().get( 0 ), 100, 80, 120, 90, 2, 200, 160 ), 1e-9 ) ;
        assertArrayEquals( new double[]{ -5000, 50, 1 }, PerspectiveGuides.dragTo( r.points().get( 1 ), 14, 60, 14, 100, 2, 200, 160 ), 1e-9 ) ;
        // A point at infinity turns to the direction from the centre to the pointer
        double[] d = PerspectiveGuides.dragTo( r.points().get( 2 ), 100, 14, 180, 0, 2, 200, 160 ) ;
        assertEquals( 0, d[2], 0 ) ;
        assertEquals( 1, Math.hypot( d[0], d[1] ), 1e-9 ) ;
        assertEquals( 80 / Math.hypot( 80, 80 ), d[0], 1e-9 ) ;
        assertEquals( -80 / Math.hypot( 80, 80 ), d[1], 1e-9 ) ;
    }

    @Test
    public void paintsLockedPointsWithoutFailing() {
        VanishingPoints.Result r = threePoints() ;
        for( int i = 0; i < 3; i++ ) r = VanishingPoints.lock( r, i, true ) ;
        BufferedImage img = new BufferedImage( 200, 160, BufferedImage.TYPE_INT_RGB ) ;
        Graphics2D g = img.createGraphics() ;
        PerspectiveGuides.paint( g, new PerspectiveGuides.View( r, PerspectiveOptions.DEFAULT, Set.of() ), 2, 200, 160 ) ;
        g.dispose() ;
        assertNotEquals( 0, img.getRGB( 93, 80 ) & 0xFFFFFF ) ;   // the square's left side, 7 px from the point
    }

    // ---------------- Options and controls ----------------

    @Test
    public void optionsAreSavedAndLoaded() throws Exception {
        java.util.prefs.Preferences prefs = java.util.prefs.Preferences.userRoot().node( "colorstudio-perspective-test-" + System.nanoTime() ) ;
        try {
            assertEquals( PerspectiveOptions.DEFAULT, PerspectiveOptions.load( prefs ) ) ;
            VanishingPoints.Settings d = VanishingPoints.Settings.DEFAULT.withType( VanishingPoints.Type.THREE ).withMaxPoints( 2 )
                    .withMinLengthPct( 5 ).withToleranceDeg( 3.5 ).withEdgeSensitivity( 60 ).withMinSupport( 8 )
                    .withSeparationDeg( 20 ).withLens( VanishingPoints.Lens.TELE ) ;
            PerspectiveOptions o = PerspectiveOptions.DEFAULT.withDetection( d ).withRays( 7 ).withShowHorizon( false ).withOpacity( 50 ) ;
            o.save( prefs ) ;
            assertEquals( o, PerspectiveOptions.load( prefs ) ) ;
            assertTrue( o.sameDetection( o.withRays( 20 ).withOpacity( 30 ) ) ) ;
            assertFalse( o.sameDetection( o.withDetection( d.withToleranceDeg( 1 ) ) ) ) ;
        }
        finally {
            prefs.removeNode() ;
        }
    }

    @Test
    public void theControlsPassOnChangesAndLocks() {
        List<Object> heard = new java.util.ArrayList<>() ;
        PerspectiveControls c = new PerspectiveControls( PerspectiveOptions.DEFAULT, new PerspectiveControls.Listener() {
            @Override public void optionsChanged( PerspectiveOptions o )   { heard.add( o ) ; }
            @Override public void hiddenChanged()                          { heard.add( "hidden" ) ; }
            @Override public void lockChanged( int index, boolean locked ) { heard.add( "lock " + index + " " + locked ) ; }
            @Override public void searchAgain()                            { heard.add( "again" ) ; }
            @Override public void unlockAll()                              { heard.add( "unlock" ) ; }
        } ) ;
        javax.swing.JComponent body = c.component() ;
        assertFalse( c.tuningShown() ) ;

        VanishingPoints.Result r = VanishingPoints.lock( threePoints(), 1, true ) ;
        c.showResult( r ) ;
        javax.swing.JCheckBox lock = find( body, javax.swing.JCheckBox.class, b -> "Lock".equals( b.getText() ) && !b.isSelected() ) ;
        lock.doClick() ;
        assertEquals( "lock 0 true", heard.get( heard.size() - 1 ) ) ;
        find( body, javax.swing.JButton.class, b -> "Search again".equals( b.getText() ) && b.isEnabled() ).doClick() ;
        assertEquals( "again", heard.get( heard.size() - 1 ) ) ;
        find( body, javax.swing.JButton.class, b -> b.getText().endsWith( "Fine tuning" ) ).doClick() ;
        assertTrue( c.tuningShown() ) ;

        c.change( c.options().withDetection( c.options().detection().withType( VanishingPoints.Type.TWO ) ) ) ;
        assertEquals( VanishingPoints.Type.TWO, ( (PerspectiveOptions) heard.get( heard.size() - 1 ) ).detection().type() ) ;
        assertFalse( "Find up to is only for Auto", find( body, javax.swing.JSpinner.class, s -> true ).isEnabled() ) ;
    }

    private static <T extends java.awt.Component> T find( java.awt.Container root, Class<T> type, java.util.function.Predicate<T> test ) {
        for( java.awt.Component k : root.getComponents() ) {
            if( type.isInstance( k ) && test.test( type.cast( k ) ) ) return type.cast( k ) ;
            if( k instanceof java.awt.Container sub ) {
                T t = find( sub, type, test ) ;
                if( t != null ) return t ;
            }
        }
        return null ;
    }
}
