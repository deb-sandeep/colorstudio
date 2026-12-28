package com.sandy.colorstudio.core.physical;

import java.awt.Shape ;
import java.awt.geom.AffineTransform ;
import java.awt.geom.Area ;
import java.awt.geom.Ellipse2D ;
import java.awt.geom.Rectangle2D ;
import java.awt.geom.RoundRectangle2D ;
import java.util.ArrayList ;
import java.util.Comparator ;
import java.util.HashSet ;
import java.util.List ;
import java.util.Locale ;
import java.util.Optional ;
import java.util.Set ;
import java.util.UUID ;

/**
 * A physical palette as designed by the user: flat parts, in millimetres.
 * The body parts together make the outline; wells hold colours, mixing
 * areas hold puddles of mixes, holes are cut out of the body.
 *
 * Immutable. Its id stays the same through edits and renames, and so do its
 * parts' ids, so an {@link Arrangement} keeps its colours when the design changes.
 *
 * @param id       stable id, also the library file's name
 * @param elements the parts, in drawing order within a kind
 * @param photo    a photo to trace over in the designer; null for none. Never part of the palette's look
 */
public record PaletteDesign( String id, String name, Material material, List<Element> elements, Photo photo ) {

    public enum Material {
        PORCELAIN( "Porcelain" ), METAL( "Enamelled metal" ), WOOD( "Wood" ) ;

        private final String label ;
        Material( String label ) { this.label = label ; }
        @Override public String toString() { return label ; }
    }

    public enum Kind {
        BODY( "Body" ), WELL( "Well" ), MIXING( "Mixing area" ), HOLE( "Thumb hole" ) ;

        private final String label ;
        Kind( String label ) { this.label = label ; }
        @Override public String toString() { return label ; }
    }

    /** A circle is always as wide as it is high. */
    public enum Form {
        RECTANGLE( "Rectangle" ), OVAL( "Oval" ), CIRCLE( "Circle" ) ;

        private final String label ;
        Form( String label ) { this.label = label ; }
        @Override public String toString() { return label ; }
    }

    public static final double MIN_SIZE = 2 ;

    /**
     * One part.
     *
     * @param x        centre, mm
     * @param y        centre, mm (down)
     * @param corner   corner radius of a rectangle, mm
     * @param rotation degrees clockwise about the centre
     */
    public record Element( String id, Kind kind, Form form, double x, double y, double w, double h,
                           double corner, double rotation ) {

        public Element {
            if( id == null || id.isBlank() ) throw new IllegalArgumentException( "A part has no id" ) ;
            if( kind == null ) throw new IllegalArgumentException( "Part " + id + " has no kind" ) ;
            if( !Double.isFinite( x + y + w + h + corner + rotation ) ) {
                throw new IllegalArgumentException( "Part " + id + " has an invalid position or size" ) ;
            }
            if( form == null ) form = Form.RECTANGLE ;
            w = Math.max( MIN_SIZE, w ) ;
            h = Math.max( MIN_SIZE, h ) ;
            if( form == Form.CIRCLE ) w = h = Math.min( w, h ) ;
            corner   = Math.max( 0, Math.min( corner, Math.min( w, h ) / 2 ) ) ;
            rotation = Math.IEEEremainder( rotation, 360 ) ;
        }

        public static Element of( Kind kind, Form form, double x, double y, double w, double h, double corner ) {
            return new Element( newId(), kind, form, x, y, w, h, corner, 0 ) ;
        }

        /** The outline, in mm. */
        public Shape shape() {
            Shape s = form != Form.RECTANGLE ? new Ellipse2D.Double( x - w / 2, y - h / 2, w, h )
                                        : new RoundRectangle2D.Double( x - w / 2, y - h / 2, w, h, 2 * corner, 2 * corner ) ;
            return rotation == 0 ? s : AffineTransform.getRotateInstance( Math.toRadians( rotation ), x, y ).createTransformedShape( s ) ;
        }

        /** The upright box around the part, exact also when it is turned. */
        public Rectangle2D bounds() {
            double cos = Math.abs( Math.cos( Math.toRadians( rotation ) ) ), sin = Math.abs( Math.sin( Math.toRadians( rotation ) ) ) ;
            double a = w / 2, b = h / 2, hw, hh ;
            if( form != Form.RECTANGLE ) {
                hw = Math.hypot( a * cos, b * sin ) ;
                hh = Math.hypot( a * sin, b * cos ) ;
            }
            else {   // a smaller sharp rectangle, grown by the corner radius
                hw = ( a - corner ) * cos + ( b - corner ) * sin + corner ;
                hh = ( a - corner ) * sin + ( b - corner ) * cos + corner ;
            }
            return new Rectangle2D.Double( x - hw, y - hh, 2 * hw, 2 * hh ) ;
        }

        public boolean contains( double px, double py ) {
            return shape().contains( px, py ) ;
        }

        public Element movedBy( double dx, double dy )            { return new Element( id, kind, form, x + dx, y + dy, w, h, corner, rotation ) ; }
        public Element at( double nx, double ny )                 { return new Element( id, kind, form, nx, ny, w, h, corner, rotation ) ; }
        /** Another size. A circle takes the width, or the height if only that differs. */
        public Element sized( double nw, double nh ) {
            if( form == Form.CIRCLE ) nw = nh = nw != w ? nw : nh ;
            return new Element( id, kind, form, x, y, nw, nh, corner, rotation ) ;
        }
        public Element withForm( Form f )                         { return new Element( id, kind, f, x, y, w, h, corner, rotation ) ; }
        public Element withCorner( double c )                     { return new Element( id, kind, form, x, y, w, h, c, rotation ) ; }
        public Element withRotation( double r )                   { return new Element( id, kind, form, x, y, w, h, corner, r ) ; }
        /** The same part as a separate one. */
        public Element copy()                                     { return new Element( newId(), kind, form, x, y, w, h, corner, rotation ) ; }
    }

    /**
     * The photo under the design while tracing.
     *
     * @param x     left edge, mm
     * @param y     top edge, mm
     * @param width mm, as shown; the height follows the photo's shape
     * @param turns quarter turns clockwise (phone photos often come in sideways)
     */
    public record Photo( String path, double x, double y, double width, int turns ) {
        public Photo {
            if( path == null || path.isBlank() ) throw new IllegalArgumentException( "The photo has no path" ) ;
            if( !( width > 0 ) || !Double.isFinite( x + y + width ) ) throw new IllegalArgumentException( "The photo has an invalid size" ) ;
            turns = Math.floorMod( turns, 4 ) ;
        }
    }

    public PaletteDesign {
        if( id == null || !id.matches( "[A-Za-z0-9_-]+" ) ) throw new IllegalArgumentException( "Not a design id: " + id ) ;
        if( name == null || name.isBlank() ) name = "Untitled" ;
        if( material == null ) material = Material.PORCELAIN ;
        elements = List.copyOf( elements ) ;
        Set<String> ids = new HashSet<>() ;
        for( Element e : elements ) {
            if( !ids.add( e.id() ) ) throw new IllegalArgumentException( "Two parts share the id " + e.id() ) ;
        }
    }

    /** A new design, with an id made from its name. */
    public static PaletteDesign create( String name, Material material, List<Element> elements ) {
        String slug = name.toLowerCase( Locale.ROOT ).replaceAll( "[^a-z0-9]+", "-" ).replaceAll( "^-|-$", "" ) ;
        return new PaletteDesign( ( slug.isEmpty() ? "palette" : slug ) + "-" + newId(), name, material, elements, null ) ;
    }

    static String newId() {
        return UUID.randomUUID().toString().substring( 0, 8 ) ;
    }

    public PaletteDesign withName( String n )            { return new PaletteDesign( id, n, material, elements, photo ) ; }
    public PaletteDesign withMaterial( Material m )      { return new PaletteDesign( id, name, m, elements, photo ) ; }
    public PaletteDesign withElements( List<Element> l ) { return new PaletteDesign( id, name, material, l, photo ) ; }
    public PaletteDesign withPhoto( Photo p )            { return new PaletteDesign( id, name, material, elements, p ) ; }

    /** The same design under a new id and name. */
    public PaletteDesign copyAs( String newName ) {
        return create( newName, material, elements ).withPhoto( photo ) ;
    }

    public List<Element> ofKind( Kind kind ) {
        return elements.stream().filter( e -> e.kind() == kind ).toList() ;
    }

    public Optional<Element> element( String elementId ) {
        return elements.stream().filter( e -> e.id().equals( elementId ) ).findFirst() ;
    }

    /** The topmost part of this kind at a point, if any. */
    public Optional<Element> at( Kind kind, double x, double y ) {
        List<Element> l = ofKind( kind ) ;
        for( int i = l.size() - 1; i >= 0; i-- ) if( l.get( i ).contains( x, y ) ) return Optional.of( l.get( i ) ) ;
        return Optional.empty() ;
    }

    /** The slab: every body part joined, less the holes. */
    public Area outline() {
        Area a = new Area() ;
        for( Element e : ofKind( Kind.BODY ) ) a.add( new Area( e.shape() ) ) ;
        for( Element e : ofKind( Kind.HOLE ) ) a.subtract( new Area( e.shape() ) ) ;
        return a ;
    }

    /** What the parts cover, mm; an empty rectangle for no parts. */
    public Rectangle2D bounds() {
        Rectangle2D r = null ;
        for( Element e : elements ) {
            Rectangle2D b = e.bounds() ;
            r = r == null ? b : r.createUnion( b ) ;
        }
        return r == null ? new Rectangle2D.Double() : r ;
    }

    /** Wells row by row from the top left: the order colours are filled in. */
    public List<Element> wellsInReadingOrder() {
        List<Element> left = new ArrayList<>( ofKind( Kind.WELL ) ) ;
        left.sort( Comparator.comparingDouble( Element::y ).thenComparingDouble( Element::x ) ) ;
        List<Element> out = new ArrayList<>() ;
        while( !left.isEmpty() ) {
            // A row is every well whose centre lies within the top one's upper or lower half
            Element first = left.get( 0 ) ;
            double  limit = first.y() + Math.min( first.w(), first.h() ) / 2 ;
            List<Element> row = new ArrayList<>( left.stream().filter( e -> e.y() <= limit ).toList() ) ;
            left.removeAll( row ) ;
            row.sort( Comparator.comparingDouble( Element::x ) ) ;
            out.addAll( row ) ;
        }
        return out ;
    }
}
