package com.sandy.colorstudio.ui.physical;

import com.sandy.colorstudio.core.physical.PaletteDesign ;
import com.sandy.colorstudio.core.physical.PaletteDesign.Element ;

import java.awt.geom.Rectangle2D ;
import java.util.ArrayDeque ;
import java.util.ArrayList ;
import java.util.Collection ;
import java.util.Comparator ;
import java.util.Deque ;
import java.util.HashMap ;
import java.util.LinkedHashSet ;
import java.util.List ;
import java.util.Map ;
import java.util.OptionalDouble ;
import java.util.Set ;
import java.util.function.UnaryOperator ;

/**
 * The design being edited in the designer: its current value, the selected
 * parts, and undo. No Swing. A drag shows its steps with {@link #preview}
 * and ends with {@link #commit}, so it is one undo step.
 */
final class DesignEditor {

    private final Deque<PaletteDesign> undo = new ArrayDeque<>() ;
    private final Deque<PaletteDesign> redo = new ArrayDeque<>() ;
    private final List<Runnable>       listeners = new ArrayList<>() ;
    private final Set<String>          selected  = new LinkedHashSet<>() ;

    private PaletteDesign design ;
    private PaletteDesign committed ;   // before any preview
    private PaletteDesign saved ;

    DesignEditor( PaletteDesign design ) {
        this.design = this.committed = this.saved = design ;
    }

    void addListener( Runnable r ) { listeners.add( r ) ; }
    private void changed()         { listeners.forEach( Runnable::run ) ; }

    PaletteDesign design()         { return design ; }
    boolean isDirty()              { return !design.equals( saved ) ; }
    boolean canUndo()              { return !undo.isEmpty() ; }
    boolean canRedo()              { return !redo.isEmpty() ; }

    void markSaved() {
        saved = design ;
        changed() ;
    }

    // ---------------- Edits ----------------

    void apply( PaletteDesign d ) {
        preview( d ) ;
        commit() ;
    }

    /** Shows a value that isn't an undo step yet. */
    void preview( PaletteDesign d ) {
        design = d ;
        changed() ;
    }

    /** Makes what is shown one undo step after the last. */
    void commit() {
        if( design.equals( committed ) ) return ;
        undo.push( committed ) ;
        redo.clear() ;
        committed = design ;
        changed() ;
    }

    void undo() { step( undo, redo ) ; }
    void redo() { step( redo, undo ) ; }

    private void step( Deque<PaletteDesign> from, Deque<PaletteDesign> to ) {
        if( from.isEmpty() ) return ;
        to.push( committed ) ;
        design = committed = from.pop() ;
        selected.removeIf( id -> design.element( id ).isEmpty() ) ;
        changed() ;
    }

    // ---------------- Selection ----------------

    boolean isSelected( String id )  { return selected.contains( id ) ; }

    List<Element> selection() {
        return design.elements().stream().filter( e -> selected.contains( e.id() ) ).toList() ;
    }

    void select( Collection<String> ids ) {
        selected.clear() ;
        selected.addAll( ids ) ;
        changed() ;
    }

    void toggle( String id ) {
        if( !selected.remove( id ) ) selected.add( id ) ;
        changed() ;
    }

    // ---------------- Working on the selection ----------------

    /** The design with each selected part changed. */
    PaletteDesign withSelected( UnaryOperator<Element> edit ) {
        return design.withElements( design.elements().stream().map( e -> selected.contains( e.id() ) ? edit.apply( e ) : e ).toList() ) ;
    }

    void add( List<Element> parts ) {
        List<Element> all = new ArrayList<>( design.elements() ) ;
        all.addAll( parts ) ;
        selected.clear() ;
        parts.forEach( p -> selected.add( p.id() ) ) ;
        apply( design.withElements( all ) ) ;
    }

    void deleteSelected() {
        PaletteDesign d = design.withElements( design.elements().stream().filter( e -> !selected.contains( e.id() ) ).toList() ) ;
        selected.clear() ;
        apply( d ) ;
    }

    void duplicateSelected() {
        if( !selected.isEmpty() ) add( selection().stream().map( e -> e.copy().movedBy( 5, 5 ) ).toList() ) ;
    }

    /** The part the others are made the size of: the one selected first. Null if none is. */
    Element reference() {
        for( String id : selected ) {
            Element e = design.element( id ).orElse( null ) ;
            if( e != null ) return e ;
        }
        return null ;
    }

    enum Align { LEFT, CENTRE, RIGHT, TOP, MIDDLE, BOTTOM }

    /** Lines the selected parts up on a side, or the centre, of the box around them all. */
    void align( Align to ) {
        List<Element> s = selection() ;
        if( s.size() < 2 ) return ;
        Rectangle2D all = boundsOf( s ) ;
        apply( withSelected( e -> {
            Rectangle2D b = e.bounds() ;
            switch( to ) {
                case LEFT:   return e.movedBy( all.getMinX()    - b.getMinX(),    0 ) ;
                case CENTRE: return e.movedBy( all.getCenterX() - b.getCenterX(), 0 ) ;
                case RIGHT:  return e.movedBy( all.getMaxX()    - b.getMaxX(),    0 ) ;
                case TOP:    return e.movedBy( 0, all.getMinY()    - b.getMinY() ) ;
                case MIDDLE: return e.movedBy( 0, all.getCenterY() - b.getCenterY() ) ;
                default:     return e.movedBy( 0, all.getMaxY()    - b.getMaxY() ) ;
            }
        } ) ) ;
    }

    /** Gives every selected part the reference part's width, height or both. */
    void sameSize( boolean width, boolean height ) {
        if( selected.size() < 2 ) return ;
        Element r = reference() ;
        apply( withSelected( e -> e.sized( width ? r.w() : e.w(), height ? r.h() : e.h() ) ) ) ;
    }

    /** Makes the gaps between the selected parts equal, across or down; the outermost two stay. */
    void distribute( boolean across ) {
        List<Element> s = new ArrayList<>( selection() ) ;
        if( s.size() < 3 ) return ;
        s.sort( Comparator.comparingDouble( across ? Element::x : Element::y ) ) ;
        Rectangle2D first = s.get( 0 ).bounds(), last = s.get( s.size() - 1 ).bounds() ;
        double sizes = 0 ;
        for( Element e : s ) sizes += length( e, across ) ;
        double span = across ? last.getMaxX() - first.getMinX() : last.getMaxY() - first.getMinY() ;
        double gap  = ( span - sizes ) / ( s.size() - 1 ) ;
        double at   = across ? first.getMinX() : first.getMinY() ;
        Map<String, Double> centre = new HashMap<>() ;
        for( Element e : s ) {
            centre.put( e.id(), at + length( e, across ) / 2 ) ;
            at += length( e, across ) + gap ;
        }
        apply( withSelected( e -> across ? e.at( centre.get( e.id() ), e.y() ) : e.at( e.x(), centre.get( e.id() ) ) ) ) ;
    }

    private static double length( Element e, boolean across ) {
        return across ? e.bounds().getWidth() : e.bounds().getHeight() ;
    }

    /** The box around these parts (at least one). */
    static Rectangle2D boundsOf( List<Element> parts ) {
        Rectangle2D r = parts.get( 0 ).bounds() ;
        for( Element e : parts ) r = r.createUnion( e.bounds() ) ;
        return r ;
    }

    /**
     * The nearest line of these parts (a side or the centre of each) to a
     * position, if one is close enough to snap to.
     *
     * @param across true for x positions, false for y
     */
    static OptionalDouble nearestLine( List<Element> parts, boolean across, double at, double reach ) {
        double best = Double.NaN ;
        for( Element e : parts ) {
            Rectangle2D b = e.bounds() ;
            double[] lines = across ? new double[]{ b.getMinX(), b.getCenterX(), b.getMaxX() }
                                    : new double[]{ b.getMinY(), b.getCenterY(), b.getMaxY() } ;
            for( double l : lines ) {
                double d = Math.abs( l - at ) ;
                if( d <= reach && !( d >= Math.abs( best - at ) ) ) best = l ;
            }
        }
        return Double.isNaN( best ) ? OptionalDouble.empty() : OptionalDouble.of( best ) ;
    }

    /**
     * A part resized by dragging one of its handles, the opposite side
     * staying where it is, also when it is rotated.
     *
     * @param hx −1 left, 0 neither, 1 right
     * @param hy −1 top, 0 neither, 1 bottom
     * @param px the pointer, mm
     * @param roundW round the width to whole millimetres
     * @param roundH round the height
     */
    static Element resized( Element e, int hx, int hy, double px, double py, boolean roundW, boolean roundH ) {
        double a = Math.toRadians( e.rotation() ), cos = Math.cos( a ), sin = Math.sin( a ) ;
        double dx = px - e.x(), dy = py - e.y() ;
        double lx = dx * cos + dy * sin, ly = -dx * sin + dy * cos ;        // the pointer in the part's own frame
        double w = hx == 0 ? e.w() : Math.max( PaletteDesign.MIN_SIZE, lx * hx + e.w() / 2 ) ;
        double h = hy == 0 ? e.h() : Math.max( PaletteDesign.MIN_SIZE, ly * hy + e.h() / 2 ) ;
        if( roundW && hx != 0 ) w = Math.max( PaletteDesign.MIN_SIZE, Math.round( w ) ) ;
        if( roundH && hy != 0 ) h = Math.max( PaletteDesign.MIN_SIZE, Math.round( h ) ) ;
        if( e.form() == PaletteDesign.Form.CIRCLE ) w = h = hx == 0 ? h : hy == 0 ? w : Math.max( w, h ) ;
        double mx = hx * ( w - e.w() ) / 2, my = hy * ( h - e.h() ) / 2 ;   // how far the centre moves, own frame
        return e.sized( w, h ).at( e.x() + mx * cos - my * sin, e.y() + mx * sin + my * cos ) ;
    }
}
