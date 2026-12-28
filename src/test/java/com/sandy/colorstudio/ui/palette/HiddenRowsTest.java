package com.sandy.colorstudio.ui.palette;

import com.sandy.colorstudio.core.palette.ColorRef ;
import org.junit.Test ;

import java.util.List ;

import static org.junit.Assert.assertEquals ;

/** Reordering the list while some of the palette's colours are hidden from it. */
public class HiddenRowsTest {

    private static final ColorRef A = ColorRef.of( "A" ), B = ColorRef.of( "B" ), C = ColorRef.of( "C" ), D = ColorRef.of( "D" ) ;

    @Test
    public void dropGoesBeforeTheRowBelowIt() {
        List<ColorRef> all = List.of( A, B, C, D ), listed = List.of( B, D ) ;
        assertEquals( 1, PaletteListPanel.memberIndex( all, listed, 0 ) ) ;
        assertEquals( 3, PaletteListPanel.memberIndex( all, listed, 1 ) ) ;
        assertEquals( 4, PaletteListPanel.memberIndex( all, listed, 2 ) ) ;
        assertEquals( 2, PaletteListPanel.memberIndex( all, List.of( A, B ), 2 ) ) ;
    }

    @Test
    public void nothingHiddenChangesNothing() {
        List<ColorRef> all = List.of( A, B, C ) ;
        for( int i = 0; i <= 3; i++ ) assertEquals( i, PaletteListPanel.memberIndex( all, all, i ) ) ;
    }
}
