package com.sandy.colorstudio.image.region;

import java.awt.Rectangle ;
import java.awt.Shape ;
import java.awt.geom.Path2D ;
import java.util.ArrayList ;
import java.util.List ;
import java.util.Objects ;

/**
 * A part of the image an operation applies to: a rectangle or a lasso
 * (a closed polygon), in the original image file's pixel coordinates, so it
 * stays on the same pixels whatever the crop. Immutable.
 */
public sealed interface Region permits Region.Rect, Region.Lasso {

    /** A pixel corner position, in the file's pixels. */
    record Point( int x, int y ) {}

    /** The smallest rectangle holding the region (file pixels). */
    Rectangle bounds() ;

    /** The outline as a shape in file pixels (a pixel (x, y) covers x…x+1, y…y+1). */
    Shape shape() ;

    /** The same region moved by (dx, dy). */
    Region translated( int dx, int dy ) ;

    /** A few words for menus and tooltips, e.g. "rectangle 40 × 30" or "lasso, 25 points". */
    String describe() ;

    /** A rectangle of pixels. */
    record Rect( int x, int y, int width, int height ) implements Region {
        public Rect {
            if( width < 1 || height < 1 ) throw new IllegalArgumentException( "rectangle " + width + "×" + height ) ;
        }

        @Override public Rectangle bounds()                 { return new Rectangle( x, y, width, height ) ; }
        @Override public Shape shape()                      { return bounds() ; }
        @Override public Region translated( int dx, int dy ) { return new Rect( x + dx, y + dy, width, height ) ; }
        @Override public String describe()                 { return "rectangle " + width + " × " + height ; }
    }

    /** A closed polygon through these points (the last joins back to the first); at least three points. */
    record Lasso( List<Point> points ) implements Region {
        public Lasso {
            Objects.requireNonNull( points ) ;
            if( points.size() < 3 ) throw new IllegalArgumentException( "a lasso needs at least 3 points" ) ;
            points = List.copyOf( points ) ;
        }

        @Override
        public Rectangle bounds() {
            return shape().getBounds() ;
        }

        @Override
        public Shape shape() {
            Path2D.Double p = new Path2D.Double( Path2D.WIND_NON_ZERO ) ;
            Point first = points.get( 0 ) ;
            p.moveTo( first.x(), first.y() ) ;
            for( int i = 1; i < points.size(); i++ ) p.lineTo( points.get( i ).x(), points.get( i ).y() ) ;
            p.closePath() ;
            return p ;
        }

        @Override
        public Region translated( int dx, int dy ) {
            List<Point> moved = new ArrayList<>( points.size() ) ;
            for( Point q : points ) moved.add( new Point( q.x() + dx, q.y() + dy ) ) ;
            return new Lasso( moved ) ;
        }

        @Override
        public String describe() {
            Rectangle b = bounds() ;
            return "lasso " + b.width + " × " + b.height ;
        }

        /**
         * A lasso through these points with near-duplicates dropped (each
         * point at least {@code minStep} pixels from the one kept before it);
         * null if fewer than three points or no area remain.
         */
        public static Lasso simplified( List<Point> raw, double minStep ) {
            List<Point> kept = new ArrayList<>() ;
            for( Point q : raw ) {
                if( kept.isEmpty() ) { kept.add( q ) ; continue ; }
                Point last = kept.get( kept.size() - 1 ) ;
                if( Math.hypot( q.x() - last.x(), q.y() - last.y() ) >= minStep ) kept.add( q ) ;
            }
            if( kept.size() < 3 ) return null ;
            double area = 0 ;
            for( int i = 0; i < kept.size(); i++ ) {
                Point a = kept.get( i ), b = kept.get( ( i + 1 ) % kept.size() ) ;
                area += (double) a.x() * b.y() - (double) b.x() * a.y() ;
            }
            return Math.abs( area ) < 2 ? null : new Lasso( kept ) ;
        }
    }
}
