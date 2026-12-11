package com.sandy.colorstudio.ui.mixing;

import com.sandy.colorstudio.core.mixing.OptimalMixSearch ;
import com.sandy.colorstudio.model.StudioModel ;
import com.sandy.colorstudio.model.Target ;
import com.sandy.colorstudio.model.event.ModelEvent ;

import javax.swing.SwingUtilities ;
import javax.swing.SwingWorker ;
import javax.swing.Timer ;
import java.awt.Toolkit ;
import java.util.List ;
import java.util.concurrent.CancellationException ;
import java.util.concurrent.CopyOnWriteArrayList ;
import java.util.concurrent.ExecutionException ;
import java.util.concurrent.atomic.AtomicBoolean ;
import java.util.function.Consumer ;
import java.util.logging.Level ;
import java.util.logging.Logger ;

/**
 * Runs the optimal-mix search off the Swing thread, one at a time. Starting
 * a new search, or changing the target, cancels the one running. Results go
 * to {@link StudioModel#searchFinished} on the Swing thread.
 */
public final class MixSearchRunner {

    /** How many recipes a search keeps: the best, and the alternatives offered. */
    public static final int RESULTS = 6 ;

    private static final Logger LOG = Logger.getLogger( MixSearchRunner.class.getName() ) ;

    /** What listeners see: running or not, and progress 0..1. */
    public record State( boolean running, double progress ) {
        public static final State IDLE = new State( false, 0 ) ;
    }

    private final StudioModel model ;
    private final List<Consumer<State>> listeners = new CopyOnWriteArrayList<>() ;

    private SwingWorker<List<OptimalMixSearch.Result>, Double> worker ;
    private AtomicBoolean cancelFlag ;
    private State state = State.IDLE ;

    /** Quiet time after the last target change before a search starts on its own. */
    private static final int AUTO_DELAY_MS = 350 ;

    /**
     * Starts a search on its own: at once for a new colour (an image sample,
     * a wheel pick, a typed hex), after a quiet time when only the target's
     * lightness moved (an L slider drag fires many changes).
     */
    private final Timer auto ;
    private Object lastSettings ;
    private Target lastTarget ;

    public MixSearchRunner( StudioModel model ) {
        this.model = model ;
        this.auto  = new Timer( AUTO_DELAY_MS, e -> { if( canStart() ) start() ; } ) ;
        auto.setRepeats( false ) ;
        lastSettings = model.getSearchSettings() ;

        model.addListener( e -> {
            if( e instanceof ModelEvent.TargetChanged t ) {
                if( isRunning() ) cancel() ;
                if( t.target() != null && !model.isRestoring() ) {   // every new target gets searched
                    auto.setInitialDelay( lightnessOnly( lastTarget, t.target() ) ? AUTO_DELAY_MS : 0 ) ;
                    auto.restart() ;
                }
                else auto.stop() ;
                lastTarget = t.target() ;
            }
            else if( e instanceof ModelEvent.SearchChanged s && !s.settings().equals( lastSettings ) ) {
                // Up to / prefer palette / allow water changed: search again for the same target
                lastSettings = s.settings() ;
                auto.setInitialDelay( AUTO_DELAY_MS ) ;
                if( canStart() && !model.isRestoring() ) auto.restart() ;
            }
        } ) ;
    }

    /** True if b is a with only its lightness changed (same origin, same r and θ), as an L slider drag does. */
    static boolean lightnessOnly( Target a, Target b ) {
        return a != null && b != null && a.source() == b.source() && java.util.Objects.equals( a.label(), b.label() )
               && Math.abs( a.placement().r() - b.placement().r() ) < 1e-9
               && Math.abs( a.placement().theta() - b.placement().theta() ) < 1e-9 ;
    }

    public void addListener( Consumer<State> l ) {
        listeners.add( l ) ;
        l.accept( state ) ;
    }

    public boolean isRunning() {
        return state.running() ;
    }

    public boolean canStart() {
        return model.getTarget().isPresent() ;
    }

    /** Starts a search for the current target; beeps if there is none. */
    public void start() {
        auto.stop() ;
        OptimalMixSearch search = model.newSearch().orElse( null ) ;
        if( search == null ) {
            Toolkit.getDefaultToolkit().beep() ;
            return ;
        }
        cancel() ;
        var goal = model.getTarget().get().rgb() ;
        AtomicBoolean cancelled = new AtomicBoolean() ;
        cancelFlag = cancelled ;

        worker = new SwingWorker<>() {
            @Override
            protected List<OptimalMixSearch.Result> doInBackground() {
                return search.search( goal, RESULTS, cancelled::get, p -> publish( p ) ) ;
            }

            @Override
            protected void process( List<Double> chunks ) {
                if( !cancelled.get() ) setState( new State( true, chunks.get( chunks.size() - 1 ) ) ) ;
            }

            @Override
            protected void done() {
                if( cancelled.get() ) return ;   // cancel() already reset the state
                setState( State.IDLE ) ;
                try {
                    model.searchFinished( get() ) ;
                }
                catch( CancellationException | InterruptedException ignored ) {
                    // cancelled: nothing to show
                }
                catch( ExecutionException e ) {
                    if( !( e.getCause() instanceof CancellationException ) ) {
                        LOG.log( Level.WARNING, "Optimal-mix search failed", e.getCause() ) ;
                        Toolkit.getDefaultToolkit().beep() ;
                    }
                }
            }
        } ;
        setState( new State( true, 0 ) ) ;
        worker.execute() ;
    }

    /** Stops the running search, if any; its results are dropped. */
    public void cancel() {
        auto.stop() ;
        if( cancelFlag != null ) cancelFlag.set( true ) ;
        worker     = null ;
        cancelFlag = null ;
        if( state.running() ) setState( State.IDLE ) ;
    }

    private void setState( State s ) {
        if( !SwingUtilities.isEventDispatchThread() ) {
            SwingUtilities.invokeLater( () -> setState( s ) ) ;
            return ;
        }
        state = s ;
        for( Consumer<State> l : listeners ) l.accept( s ) ;
    }
}
