package com.sandy.colorstudio.io;

import com.fasterxml.jackson.databind.node.ObjectNode ;

import java.io.IOException ;

/**
 * Brings an older session file up to the current format, one version at a
 * time, before it is read. Each step takes the JSON of version n and returns
 * version n + 1. There is only version 1 so far, so there are no steps yet:
 * when the format changes, bump {@link SessionFile#VERSION} and add a case.
 */
final class Migrations {

    private Migrations() {}

    /**
     * @param root    the file's JSON, changed in place
     * @param version the version it was written at
     * @return the JSON at {@link SessionFile#VERSION}
     */
    static ObjectNode toCurrent( ObjectNode root, int version, String fileName ) throws IOException {
        while( version < SessionFile.VERSION ) {
            switch( version ) {
                // case 1: root = from1To2( root ) ; break ;
                default:
                    throw new IOException( fileName + ": no migration from session format version " + version ) ;
            }
            // version++ ; root.put( "version", version ) ;   (once there are steps)
        }
        return root ;
    }
}
