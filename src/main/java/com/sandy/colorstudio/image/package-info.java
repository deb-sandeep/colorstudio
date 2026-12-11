/**
 * The image subsystem: reference image loading, the non-destructive
 * operations pipeline, regions, filters, sampling and cluster analysis.
 *
 * Rules: depends only on {@code colorwheel} and {@code core.color} plus
 * {@code java.awt.image}. Never imports {@code model} or {@code ui}, never
 * uses Swing, and does no threading of its own (long operations check a
 * cancel flag; the UI runs them in the background). Other packages use it
 * only through {@code ImageDocument} and its value types.
 */
package com.sandy.colorstudio.image;
