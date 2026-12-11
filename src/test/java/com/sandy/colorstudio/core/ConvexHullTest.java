package com.sandy.colorstudio.core;

import com.sandy.colorstudio.core.gamut.ConvexHull ;
import org.junit.Test ;

import java.awt.geom.Point2D ;
import java.util.List ;

import static org.junit.Assert.* ;

public class ConvexHullTest {

    private static Point2D.Double p( double x, double y ) { return new Point2D.Double( x, y ) ; }

    @Test
    public void squareWithInteriorAndEdgePoints() {
        List<Point2D.Double> hull = ConvexHull.of( List.of(
                p( 0, 0 ), p( 1, 0 ), p( 1, 1 ), p( 0, 1 ),
                p( 0.5, 0.5 ),            // interior
                p( 0.5, 0 ),              // on an edge: dropped as collinear
                p( 1, 1 ) ) ) ;           // duplicate
        assertEquals( List.of( p( 0, 0 ), p( 1, 0 ), p( 1, 1 ), p( 0, 1 ) ), hull ) ;   // counter-clockwise
    }

    @Test
    public void degenerateInputs() {
        assertTrue( ConvexHull.of( List.of() ).isEmpty() ) ;
        assertEquals( List.of( p( 2, 3 ) ), ConvexHull.of( List.of( p( 2, 3 ), p( 2, 3 ) ) ) ) ;
        assertEquals( List.of( p( 0, 0 ), p( 3, 3 ) ),
                      ConvexHull.of( List.of( p( 1, 1 ), p( 3, 3 ), p( 0, 0 ), p( 2, 2 ) ) ) ) ;   // collinear: the two ends
    }
}
