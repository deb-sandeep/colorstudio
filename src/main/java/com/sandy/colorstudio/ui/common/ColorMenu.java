package com.sandy.colorstudio.ui.common;

import com.sandy.colorstudio.colorwheel.HueFamily ;
import com.sandy.colorstudio.core.palette.ColorRef ;
import com.sandy.colorstudio.model.ColorInfo ;
import com.sandy.colorstudio.model.StudioModel ;
import com.sandy.colorstudio.model.Target ;

import javax.swing.JComponent ;
import javax.swing.JMenuItem ;
import javax.swing.JOptionPane ;
import javax.swing.JPopupMenu ;
import java.awt.Toolkit ;
import java.awt.datatransfer.StringSelection ;
import java.util.List ;

/**
 * What can be done to one colour (paint or mix): the right-click menu used
 * by the wheel and the palette list, and the wheel's Ctrl-click /
 * Ctrl-Shift-click shortcuts. Every gesture first selects the colour, so
 * the inspector shows what was acted on.
 */
public class ColorMenu {

    private final StudioModel model ;
    private final boolean     wheelHints ;

    /** @param wheelHints show the wheel's click shortcuts next to the items they match */
    public ColorMenu( StudioModel model, boolean wheelHints ) {
        this.model      = model ;
        this.wheelHints = wheelHints ;
    }

    /** Ctrl-click: add to the custom palette (nothing happens if it is already there). */
    public void addToPalette( String id ) {
        model.setSelection( id ) ;
        model.addToPalette( ColorRef.of( id ) ) ;
    }

    /**
     * Double-click: puts the colour in the mixing pane, or takes it out if it
     * is already there (beeps if every well is taken).
     */
    public void toggleInMix( String id ) {
        if( model.isInMix( id ) ) {
            model.setSelection( id ) ;
            model.removeFromMix( ColorRef.of( id ) ) ;
        }
        else addToMix( id ) ;
    }

    /** Ctrl-Shift-click: one more part in the mixing pane (beeps if every well is taken). */
    public void addToMix( String id ) {
        model.setSelection( id ) ;
        if( !model.addToMix( ColorRef.of( id ) ) ) Toolkit.getDefaultToolkit().beep() ;
    }

    public void show( String id, JComponent invoker, int x, int y ) {
        show( id, invoker, x, y, List.of() ) ;
    }

    /** @param first items for the place the colour is in (e.g. its well), above the colour's own */
    public void show( String id, JComponent invoker, int x, int y, List<JMenuItem> first ) {
        ColorInfo info = model.describe( id ).orElse( null ) ;
        if( info == null ) return ;
        model.setSelection( id ) ;
        ColorRef  ref    = info.ref() ;
        String    hex    = info.color().rgb().toHex() ;
        HueFamily family = HueFamily.of( info.color().theta() ) ;

        JPopupMenu menu = new JPopupMenu() ;
        menu.add( heading( info.name() + "  ·  " + hex + ( info.isMix() ? "  ·  mix" : "" ) ) ) ;
        menu.addSeparator() ;
        first.forEach( menu::add ) ;
        if( !first.isEmpty() ) menu.addSeparator() ;

        if( model.isInPalette( id ) ) {
            menu.add( item( "Remove from palette", () -> model.removeFromPalette( ref ) ) ) ;
        }
        else {
            menu.add( item( "Add to palette" + hint( "Ctrl-click" ), () -> model.addToPalette( ref ) ) ) ;
        }
        if( model.isInMix( id ) ) {
            menu.add( item( "Add one more part to mix" + hint( "Ctrl-Shift-click" ), () -> addToMix( id ) ) ) ;
            menu.add( item( "Remove from mix" + hint( "double-click" ), () -> toggleInMix( id ) ) ) ;
        }
        else {
            JMenuItem mix = item( "Add to mix" + hint( "double-click" ), () -> addToMix( id ) ) ;
            mix.setEnabled( model.canAddToMix( id ) ) ;
            if( !mix.isEnabled() ) mix.setToolTipText( "Every well is taken; remove a colour first" ) ;
            menu.add( mix ) ;
        }
        if( info.isMix() ) {
            menu.add( item( "Edit in the mixing pane", () -> model.loadMixIntoPane( id ) ) ) ;
            menu.add( item( "Rename…", () -> rename( info, invoker ) ) ) ;
        }
        menu.add( item( "Set as target", () -> model.setTarget( Target.ofColour( info.name(), info.color() ) ) ) ) ;
        menu.addSeparator() ;

        menu.add( item( "Show only " + family.getDisplayName() + " paints",
                         () -> model.setFilter( model.getFilter().withFamily( family ) ) ) ) ;
        menu.addSeparator() ;

        menu.add( item( "Copy hex (" + hex + ")", () -> copy( hex ) ) ) ;
        menu.add( item( "Copy name", () -> copy( info.name() ) ) ) ;

        menu.show( invoker, x, y ) ;
    }

    private void rename( ColorInfo info, JComponent parent ) {
        Object answer = JOptionPane.showInputDialog( parent, "New name for the mix:", "Rename mix",
                                                     JOptionPane.PLAIN_MESSAGE, null, null, info.name() ) ;
        if( answer != null ) model.renameMix( info.ref().id(), answer.toString() ) ;
    }

    private String hint( String gesture ) {
        return wheelHints ? "    (" + gesture + ")" : "" ;
    }

    private static JMenuItem heading( String text ) {
        JMenuItem h = new JMenuItem( text ) ;
        h.setEnabled( false ) ;
        return h ;
    }

    public static JMenuItem item( String text, Runnable run ) {
        JMenuItem i = new JMenuItem( text ) ;
        i.addActionListener( e -> run.run() ) ;
        return i ;
    }

    private static void copy( String text ) {
        StringSelection s = new StringSelection( text ) ;
        Toolkit.getDefaultToolkit().getSystemClipboard().setContents( s, s ) ;
    }
}
