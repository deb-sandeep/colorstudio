package com.sandy.colorstudio.ui.common;

import javax.swing.SwingWorker ;
import java.util.Objects ;
import java.util.concurrent.ExecutionException ;
import java.util.function.BooleanSupplier ;
import java.util.function.Consumer ;

/**
 * One background job at a time, the latest wanted: starting another cancels
 * the one under way. Each job carries a key saying what it makes (compared
 * with {@code equals}), so asking again for what is already being made can
 * be skipped ({@link #isRunning(Object)}). The job's callbacks run on the
 * event thread, and only for the job still current: a cancelled or
 * superseded job's result is dropped. The task is idle again before they
 * run, so they may start the next job.
 *
 * @param <T> what a job makes
 */
public final class LatestTask<T> {

    /** A job's work: given a test for whether it has been cancelled, so it can stop early. */
    @FunctionalInterface
    public interface Work<T> {
        T run( BooleanSupplier cancelled ) throws Exception ;
    }

    private final boolean interrupt ;   // cancel with an interrupt (e.g. file reads), or only by the cancelled flag
    private SwingWorker<T, Void> worker ;
    private Object               key ;

    /** @param interrupt true to interrupt a job's thread when it is cancelled */
    public LatestTask( boolean interrupt ) {
        this.interrupt = interrupt ;
    }

    /** True while a job is under way. */
    public boolean isRunning() {
        return worker != null ;
    }

    /** True while a job for this key is under way. */
    public boolean isRunning( Object key ) {
        return worker != null && Objects.equals( key, this.key ) ;
    }

    /** As {@link #start(Object, Work, Consumer, Consumer)}, dropping failures. */
    public void start( Object key, Work<T> work, Consumer<T> onResult ) {
        start( key, work, onResult, null ) ;
    }

    /**
     * Cancels any job under way and starts this one.
     *
     * @param work     makes the result off the event thread
     * @param onResult takes the result (which may be null)
     * @param onError  takes the cause if the work threw; null to drop it
     */
    public void start( Object key, Work<T> work, Consumer<T> onResult, Consumer<Throwable> onError ) {
        cancel() ;
        this.key = key ;
        SwingWorker<T, Void> w = new SwingWorker<>() {
            @Override
            protected T doInBackground() throws Exception {
                return work.run( this::isCancelled ) ;
            }

            @Override
            protected void done() {
                if( worker != this ) return ;   // superseded
                worker = null ;
                LatestTask.this.key = null ;
                if( isCancelled() ) return ;
                T result ;
                try {
                    result = get() ;
                }
                catch( Exception e ) {
                    if( onError != null ) onError.accept( cause( e ) ) ;
                    return ;
                }
                onResult.accept( result ) ;
            }
        } ;
        worker = w ;
        w.execute() ;
    }

    /** Cancels the job under way, if any: its result is dropped. */
    public void cancel() {
        if( worker != null ) worker.cancel( interrupt ) ;
        worker = null ;
        key    = null ;
    }

    /** What went wrong in a background job: the exception it threw, without the wrapping. */
    public static Throwable cause( Throwable e ) {
        return e instanceof ExecutionException && e.getCause() != null ? e.getCause() : e ;
    }
}
