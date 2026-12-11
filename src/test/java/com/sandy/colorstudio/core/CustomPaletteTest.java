package com.sandy.colorstudio.core;

import com.sandy.colorstudio.core.palette.ColorRef ;
import com.sandy.colorstudio.core.palette.CustomPalette ;
import org.junit.Test ;

import java.util.List ;

import static org.junit.Assert.* ;

public class CustomPaletteTest {

    private static final ColorRef A = new ColorRef.PaintRef( "Ultramarine" ) ;
    private static final ColorRef B = new ColorRef.PaintRef( "Burnt Sienna" ) ;
    private static final ColorRef C = new ColorRef.PaintRef( "Cadmium Yellow" ) ;

    @Test
    public void addRemoveAreIdempotentValues() {
        CustomPalette p = CustomPalette.EMPTY.withAdded( A ).withAdded( B ) ;
        assertEquals( List.of( A, B ), p.members() ) ;
        assertSame( p, p.withAdded( A ) ) ;
        assertSame( p, p.withRemoved( C ) ) ;
        assertEquals( List.of( B ), p.withRemoved( A ).members() ) ;
        assertEquals( new CustomPalette( List.of( A, B ) ), p ) ;   // value equality: what undo/dirty rely on
        assertEquals( List.of(), CustomPalette.EMPTY.members() ) ;  // edits never change the original
    }

    @Test
    public void move() {
        CustomPalette p = new CustomPalette( List.of( A, B, C ) ) ;
        assertEquals( List.of( B, C, A ), p.withMoved( 0, 2 ).members() ) ;
        assertEquals( List.of( C, A, B ), p.withMoved( 2, 0 ).members() ) ;
        assertEquals( List.of( B, C, A ), p.withMoved( 0, 99 ).members() ) ;   // clamped
        assertSame( p, p.withMoved( 5, 0 ) ) ;
    }

    @Test( expected = IllegalArgumentException.class )
    public void duplicatesRejected() {
        new CustomPalette( List.of( A, A ) ) ;
    }

    @Test
    public void refIds() {
        assertEquals( A, ColorRef.of( "Ultramarine" ) ) ;
        assertTrue( ColorRef.of( "mix:7" ) instanceof ColorRef.MixRef ) ;
        assertEquals( "mix:7", ColorRef.of( "mix:7" ).id() ) ;
    }
}
