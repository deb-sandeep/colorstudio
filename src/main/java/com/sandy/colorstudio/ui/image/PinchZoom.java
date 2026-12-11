package com.sandy.colorstudio.ui.image;

import javax.swing.JComponent ;
import java.lang.reflect.Method ;
import java.lang.reflect.Proxy ;
import java.util.function.DoubleConsumer ;

/**
 * Trackpad pinch on macOS. Swing has no event for it: the JDK delivers it
 * only through its own {@code com.apple.eawt.event} gesture API, which is
 * not exported. That API is reached by reflection, so this compiles and runs
 * on any JDK; pinch works only when the JVM is started with
 * <pre>--add-exports java.desktop/com.apple.eawt.event=ALL-UNNAMED</pre>
 * and is otherwise left out (⌘ + scroll still zooms).
 */
final class PinchZoom {

    static final String JVM_FLAG = "--add-exports java.desktop/com.apple.eawt.event=ALL-UNNAMED" ;

    private static boolean warned ;

    private PinchZoom() {}

    /**
     * Calls {@code onMagnify} on the EDT with each step of a pinch over the
     * component: the change in scale, e.g. +0.04 spreading the fingers,
     * −0.04 closing them.
     *
     * @return true if pinch is available
     */
    static boolean install( JComponent c, DoubleConsumer onMagnify ) {
        if( !System.getProperty( "os.name", "" ).toLowerCase().startsWith( "mac" ) ) return false ;
        try {
            String pkg = "com.apple.eawt.event." ;
            Class<?> utilities = Class.forName( pkg + "GestureUtilities" ) ;
            Class<?> gesture   = Class.forName( pkg + "GestureListener" ) ;
            Class<?> magnify   = Class.forName( pkg + "MagnificationListener" ) ;
            Class<?> event     = Class.forName( pkg + "MagnificationEvent" ) ;
            Method amount = event.getMethod( "getMagnification" ) ;
            Object listener = Proxy.newProxyInstance( PinchZoom.class.getClassLoader(), new Class<?>[]{ magnify },
                ( proxy, m, args ) -> {
                    switch( m.getName() ) {
                        case "magnify"  -> onMagnify.accept( (Double) amount.invoke( args[0] ) ) ;
                        case "hashCode" -> { return System.identityHashCode( proxy ) ; }
                        case "equals"   -> { return proxy == args[0] ; }
                        case "toString" -> { return "PinchZoom listener" ; }
                        default -> {}
                    }
                    return null ;
                } ) ;
            utilities.getMethod( "addGestureListenerTo", JComponent.class, gesture ).invoke( null, c, listener ) ;
            return true ;
        }
        catch( ReflectiveOperationException | RuntimeException e ) {
            if( !warned ) System.err.println( "Color Studio: trackpad pinch-zoom is off; start the JVM with " + JVM_FLAG + " to turn it on" ) ;
            warned = true ;
            return false ;
        }
    }
}
