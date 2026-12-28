package com.sandy.colorstudio.core.physical;

import com.sandy.colorstudio.core.physical.PaletteDesign.Element ;
import com.sandy.colorstudio.core.physical.PaletteDesign.Form ;
import com.sandy.colorstudio.core.physical.PaletteDesign.Kind ;
import com.sandy.colorstudio.core.physical.PaletteDesign.Material ;

import java.util.ArrayList ;
import java.util.List ;

/** Ready-made designs to start from, and the rows and rings of wells the designer adds. */
public final class DesignTemplates {

    private DesignTemplates() {}

    /** Fresh copies (new ids) of every ready-made design. */
    public static List<PaletteDesign> all() {
        return List.of( slab(), tin(), round() ) ;
    }

    /** Just a body, to draw on. */
    public static PaletteDesign blank() {
        return PaletteDesign.create( "New palette", Material.PORCELAIN,
                List.of( Element.of( Kind.BODY, Form.RECTANGLE, 100, 70, 200, 140, 10 ) ) ) ;
    }

    private static PaletteDesign slab() {
        List<Element> l = new ArrayList<>() ;
        l.add( Element.of( Kind.BODY, Form.RECTANGLE, 120, 80, 240, 160, 12 ) ) ;
        l.addAll( grid( Form.RECTANGLE, 2, 7, 27, 24, 5, 5, 4, 120, 36 ) ) ;
        l.add( Element.of( Kind.MIXING, Form.RECTANGLE, 64,  112, 106, 74, 6 ) ) ;
        l.add( Element.of( Kind.MIXING, Form.RECTANGLE, 176, 112, 106, 74, 6 ) ) ;
        return PaletteDesign.create( "Porcelain slab, 14 wells", Material.PORCELAIN, l ) ;
    }

    private static PaletteDesign tin() {
        List<Element> l = new ArrayList<>() ;
        l.add( Element.of( Kind.BODY, Form.RECTANGLE, 110, 40,  220, 78, 6 ) ) ;     // lid
        l.add( Element.of( Kind.BODY, Form.RECTANGLE, 110, 120, 220, 82, 6 ) ) ;     // tray
        for( int i = 0; i < 3; i++ ) l.add( Element.of( Kind.MIXING, Form.RECTANGLE, 39 + 71 * i, 39, 66, 66, 4 ) ) ;
        l.addAll( grid( Form.RECTANGLE, 2, 12, 15, 30, 2, 6, 1.5, 110, 120 ) ) ;     // half pans
        return PaletteDesign.create( "Travel tin, 24 half pans", Material.METAL, l ) ;
    }

    private static PaletteDesign round() {
        List<Element> l = new ArrayList<>() ;
        l.add( Element.of( Kind.BODY, Form.CIRCLE, 100, 100, 200, 200, 0 ) ) ;
        l.addAll( ring( Form.CIRCLE, 12, 78, 32, 32, 0, 100, 100 ) ) ;
        l.add( Element.of( Kind.MIXING, Form.CIRCLE, 100, 100, 108, 108, 0 ) ) ;
        return PaletteDesign.create( "Round porcelain, 12 wells", Material.PORCELAIN, l ) ;
    }

    /** Rows and columns of equal wells, centred on a point. */
    public static List<Element> grid( Form form, int rows, int cols, double w, double h, double gapX, double gapY,
                                      double corner, double cx, double cy ) {
        List<Element> l = new ArrayList<>() ;
        double x0 = cx - ( cols - 1 ) * ( w + gapX ) / 2, y0 = cy - ( rows - 1 ) * ( h + gapY ) / 2 ;
        for( int r = 0; r < rows; r++ ) {
            for( int c = 0; c < cols; c++ ) {
                l.add( Element.of( Kind.WELL, form, x0 + c * ( w + gapX ), y0 + r * ( h + gapY ), w, h, corner ) ) ;
            }
        }
        return l ;
    }

    /** Equal wells around a circle, the first at the top, each turned to face the centre. */
    public static List<Element> ring( Form form, int count, double radius, double w, double h,
                                      double corner, double cx, double cy ) {
        List<Element> l = new ArrayList<>() ;
        for( int i = 0; i < count; i++ ) {
            double a = 2 * Math.PI * i / count ;
            l.add( Element.of( Kind.WELL, form, cx + radius * Math.sin( a ), cy - radius * Math.cos( a ), w, h, corner )
                          .withRotation( Math.toDegrees( a ) ) ) ;
        }
        return l ;
    }
}
