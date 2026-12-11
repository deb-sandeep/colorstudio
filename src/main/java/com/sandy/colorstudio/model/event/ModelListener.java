package com.sandy.colorstudio.model.event;

/** Receives every change to the studio model, on the Swing event thread. */
@FunctionalInterface
public interface ModelListener {
    void modelChanged( ModelEvent event ) ;
}
