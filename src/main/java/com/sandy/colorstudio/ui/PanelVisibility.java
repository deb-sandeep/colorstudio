package com.sandy.colorstudio.ui;

import java.util.Collection ;
import java.util.Collections ;
import java.util.EnumSet ;
import java.util.Set ;

/**
 * Which panels the window shows: the panels the user has chosen, and whether
 * the image is maximized (shown alone in the whole window). Maximizing
 * leaves the choice alone, so restoring brings back exactly the panels that
 * were showing. At least one panel always stays visible.
 *
 * @param chosen    the panels shown when not maximized; never empty
 * @param maximized true while the image fills the window
 */
public record PanelVisibility( Set<StudioPanel> chosen, boolean maximized ) {

    public static final PanelVisibility ALL = new PanelVisibility( EnumSet.allOf( StudioPanel.class ), false ) ;

    public PanelVisibility {
        EnumSet<StudioPanel> copy = EnumSet.noneOf( StudioPanel.class ) ;
        if( chosen != null ) copy.addAll( chosen ) ;
        if( copy.isEmpty() ) copy = EnumSet.allOf( StudioPanel.class ) ;
        chosen = Collections.unmodifiableSet( copy ) ;
    }

    /** All panels except these, not maximized. Unknown names are ignored; null hides nothing. */
    public static PanelVisibility hiding( Collection<String> hidden, boolean maximized ) {
        EnumSet<StudioPanel> shown = EnumSet.allOf( StudioPanel.class ) ;
        if( hidden != null ) {
            for( String name : hidden ) {
                for( StudioPanel p : StudioPanel.values() ) {
                    if( p.name().equals( name ) ) shown.remove( p ) ;
                }
            }
        }
        return new PanelVisibility( shown, maximized ) ;
    }

    /** The panels on screen now. */
    public Set<StudioPanel> visible() {
        return maximized ? EnumSet.of( StudioPanel.IMAGE ) : chosen ;
    }

    public boolean isVisible( StudioPanel p ) {
        return visible().contains( p ) ;
    }

    /** The chosen panels that are hidden, for saving. */
    public Set<StudioPanel> hidden() {
        EnumSet<StudioPanel> h = EnumSet.allOf( StudioPanel.class ) ;
        h.removeAll( chosen ) ;
        return h ;
    }

    /** False for the only visible panel: hiding it would leave an empty window. */
    public boolean canToggle( StudioPanel p ) {
        return !( isVisible( p ) && visible().size() == 1 ) ;
    }

    /**
     * Shows a hidden panel or hides a visible one. While maximized, any
     * panel but the image comes back with the others (restore, then show it).
     */
    public PanelVisibility toggled( StudioPanel p ) {
        if( !canToggle( p ) ) return this ;
        EnumSet<StudioPanel> next = EnumSet.copyOf( restored().chosen() ) ;
        if( isVisible( p ) ) next.remove( p ) ;
        else                 next.add( p ) ;
        return new PanelVisibility( next, false ) ;
    }

    /** The image alone; it is shown even if it was hidden. */
    public PanelVisibility maximizedImage() {
        return new PanelVisibility( chosen, true ) ;
    }

    /** Back to the chosen panels, with the image among them. */
    public PanelVisibility restored() {
        EnumSet<StudioPanel> next = EnumSet.copyOf( chosen ) ;
        if( maximized ) next.add( StudioPanel.IMAGE ) ;
        return new PanelVisibility( next, false ) ;
    }

    public PanelVisibility allShown() {
        return ALL ;
    }
}
