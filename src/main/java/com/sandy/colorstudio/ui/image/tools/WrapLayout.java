package com.sandy.colorstudio.ui.image.tools;

import java.awt.Component ;
import java.awt.Container ;
import java.awt.Dimension ;
import java.awt.FlowLayout ;
import java.awt.Insets ;

/**
 * A {@link FlowLayout} that reports the height of all its rows, so a toolbar
 * in a {@code BorderLayout.NORTH} slot grows onto a second row instead of
 * being cut off when its container is narrow.
 */
public class WrapLayout extends FlowLayout {

    public WrapLayout( int align, int hgap, int vgap ) {
        super( align, hgap, vgap ) ;
    }

    @Override
    public Dimension preferredLayoutSize( Container target ) {
        return size( target, true ) ;
    }

    @Override
    public Dimension minimumLayoutSize( Container target ) {
        Dimension d = size( target, false ) ;
        d.width -= getHgap() + 1 ;
        return d ;
    }

    private Dimension size( Container target, boolean preferred ) {
        synchronized( target.getTreeLock() ) {
            // The width available: the target's, or its parent's while the target hasn't been sized yet
            Container sizer = target ;
            while( sizer.getSize().width == 0 && sizer.getParent() != null ) sizer = sizer.getParent() ;
            int width = sizer.getSize().width ;
            if( width == 0 ) width = Integer.MAX_VALUE ;

            Insets in = target.getInsets() ;
            int max = width - ( in.left + in.right + getHgap() * 2 ) ;
            int rowW = 0, rowH = 0, w = 0, h = 0 ;
            for( Component c : target.getComponents() ) {
                if( !c.isVisible() ) continue ;
                Dimension d = preferred ? c.getPreferredSize() : c.getMinimumSize() ;
                if( rowW > 0 && rowW + getHgap() + d.width > max ) {
                    w = Math.max( w, rowW ) ;
                    h += rowH + getVgap() ;
                    rowW = 0 ;
                    rowH = 0 ;
                }
                rowW += ( rowW > 0 ? getHgap() : 0 ) + d.width ;
                rowH = Math.max( rowH, d.height ) ;
            }
            w = Math.max( w, rowW ) ;
            h += rowH ;
            return new Dimension( w + in.left + in.right + getHgap() * 2,
                                  h + in.top + in.bottom + getVgap() * 2 ) ;
        }
    }
}
