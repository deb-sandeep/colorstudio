package com.sandy.colorstudio.ui.common;

import org.junit.Test ;

import static org.junit.Assert.assertEquals ;

public class ImageExportTest {

    @Test
    public void suggestedNamesAreSafeFileNames() {
        assertEquals( "Landscape on 12 wells", ImageExport.fileName( "Landscape on 12 wells" ) ) ;
        assertEquals( "sky-sea", ImageExport.fileName( "sky/sea" ) ) ;
        assertEquals( "a-b", ImageExport.fileName( "a:/b" ) ) ;
        assertEquals( "image", ImageExport.fileName( " " ) ) ;
    }
}
