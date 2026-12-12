package com.sandy.colorstudio.ui;

import com.sandy.colorstudio.colorwheel.HueFamily ;
import com.sandy.colorstudio.colorwheel.WheelMapper ;
import com.sandy.colorstudio.core.mixing.MixingModels ;
import com.sandy.colorstudio.core.mixing.OptimalMixSearch ;
import com.sandy.colorstudio.core.palette.ColorRef ;
import com.sandy.colorstudio.core.palette.CustomPalette ;
import com.sandy.colorstudio.core.palette.Ingredient ;
import com.sandy.colorstudio.image.pipeline.ImageOp ;
import com.sandy.colorstudio.image.pipeline.Pipeline ;
import com.sandy.colorstudio.image.region.Region ;
import com.sandy.colorstudio.io.PaletteFile ;
import com.sandy.colorstudio.io.SessionFile ;
import com.sandy.colorstudio.io.SessionFile.Session ;
import com.sandy.colorstudio.model.ImageState ;
import com.sandy.colorstudio.model.MixingState ;
import com.sandy.colorstudio.model.SearchSettings ;
import com.sandy.colorstudio.model.StudioModel ;
import com.sandy.colorstudio.model.Target ;
import com.sandy.colorstudio.model.ViewSettings ;
import com.sandy.colorstudio.model.ViewSettings.FillMode ;
import com.sandy.colorstudio.model.ViewSettings.PaletteSort ;
import com.sandy.colorstudio.model.WheelFilter ;

import javax.swing.JFileChooser ;
import javax.swing.JOptionPane ;
import javax.swing.filechooser.FileFilter ;
import java.awt.Component ;
import java.io.File ;
import java.io.IOException ;
import java.util.ArrayList ;
import java.util.EnumSet ;
import java.util.List ;
import java.util.Objects ;
import java.util.Set ;
import java.util.concurrent.CopyOnWriteArrayList ;
import java.util.prefs.Preferences ;

/**
 * Open and Save for sessions, and whether the session has unsaved changes.
 *
 * A session names its palette file; it never holds mixes. So saving a
 * session first makes sure the palette is saved, and opening one loads its
 * palette before putting back the rest. The selection is saved but doesn't by
 * itself make a session unsaved, since clicking around isn't a change of work.
 */
public class SessionDocument {

    public static final String UNTITLED = "untitled" ;

    private static final String PREF_LAST_DIR     = "sessionDir" ;
    private static final String PREF_LAST_SESSION = "lastSession" ;

    /** The window's side of a session: theme and panel sizes. */
    public interface Shell {
        SessionFile.Layout captureLayout() ;
        void applyLayout( SessionFile.Layout layout ) ;
    }

    private final StudioModel     model ;
    private final PaletteDocument paletteDoc ;
    private final Component       parent ;
    private final Preferences     prefs ;
    private final List<Runnable>  listeners = new CopyOnWriteArrayList<>() ;

    private File    file ;
    private Session saved ;
    private boolean dirty ;
    private Shell   shell ;

    public SessionDocument( StudioModel model, PaletteDocument paletteDoc, Component parent ) {
        this( model, paletteDoc, parent, Preferences.userNodeForPackage( SessionDocument.class ) ) ;
    }

    /** With its own preferences node (tests use a scratch one, so they don't change the app's last session). */
    SessionDocument( StudioModel model, PaletteDocument paletteDoc, Component parent, Preferences prefs ) {
        this.prefs      = prefs ;
        this.model      = model ;
        this.paletteDoc = paletteDoc ;
        this.parent     = parent ;
        this.saved      = comparable( capture( model ) ) ;
        model.addListener( e -> refreshDirty() ) ;
    }

    public void setShell( Shell shell ) {
        this.shell = shell ;
    }

    /**
     * Opens the session that was open (or saved) last, if its file is still
     * there. Meant for launch: nothing is open yet, so nothing is asked.
     *
     * @return true if a session was opened
     */
    /** The session file opened by {@link #reopenLast} or last opened / saved; null if none. */
    public File lastSessionFile() {
        String path = prefs.get( PREF_LAST_SESSION, null ) ;
        return path == null ? null : new File( path ) ;
    }

    public boolean reopenLast() {
        String path = prefs.get( PREF_LAST_SESSION, null ) ;
        if( path == null ) return false ;
        File f = new File( path ) ;
        if( !f.isFile() ) {
            prefs.remove( PREF_LAST_SESSION ) ;
            return false ;
        }
        boolean ok = open( f ) ;
        if( !ok ) prefs.remove( PREF_LAST_SESSION ) ;   // don't fail the same way at every launch
        return ok ;
    }

    /** Called when the session's name or unsaved state changes. */
    public void addListener( Runnable l ) {
        listeners.add( l ) ;
    }

    public String getName() {
        return file == null ? UNTITLED : SessionFile.nameFromFile( file ) ;
    }

    public File getFile() {
        return file ;
    }

    public boolean isDirty() {
        return dirty ;
    }

    // ---------------- Commands ----------------

    /**
     * Starts afresh: an untitled session with one empty Untitled palette and
     * every setting at its default, no target and no image, as at a first
     * launch. Asks about unsaved session and palette changes first. The
     * window layout and theme stay as they are. The old session is no longer
     * the one reopened at the next launch.
     *
     * @return true if the new session was started, false if the user cancelled
     */
    public boolean newSession() {
        if( !confirmDiscard() ) return false ;
        if( !paletteDoc.confirmDiscardAll() ) return false ;

        model.replaceOpenPalettes( List.of(), 0 ) ;
        restore( model, new Session( null, null, null, null, null, null, null, null ) ) ;

        file  = null ;
        saved = comparable( capture( model ) ) ;
        prefs.remove( PREF_LAST_SESSION ) ;
        dirty = false ;
        fireChanged() ;
        return true ;
    }

    public void open() {
        if( !confirmDiscard() ) return ;

        JFileChooser chooser = chooser( "Open session" ) ;
        if( chooser.showOpenDialog( parent ) != JFileChooser.APPROVE_OPTION ) return ;
        File f = chooser.getSelectedFile() ;
        rememberDir( f ) ;
        open( f ) ;
    }

    /** Opens this session file, asking first about unsaved palette changes. @return true if opened */
    public boolean open( File f ) {
        Session s ;
        try {
            s = SessionFile.read( f ) ;
        }
        catch( IOException e ) {
            error( "Could not open the session", e ) ;
            return false ;
        }

        List<String> problems = new ArrayList<>() ;
        if( !loadPalettes( s, problems ) ) return false ;

        restore( model, s ) ;
        if( shell != null && s.layout() != null ) shell.applyLayout( s.layout() ) ;
        int lost = s.mixing() == null ? 0 : s.mixing().ingredients().size() - model.getMixing().ingredients().size() ;
        if( lost > 0 ) problems.add( lost + " colour(s) in the mixing pane are no longer in the palette and were left out" ) ;

        file  = f ;
        saved = comparable( capture( model ) ) ;
        rememberLast( f ) ;
        refreshDirty() ;
        fireChanged() ;

        if( !problems.isEmpty() ) {
            JOptionPane.showMessageDialog( parent, String.join( "\n\n", problems ),
                                           "Open session", JOptionPane.WARNING_MESSAGE ) ;
        }
        return true ;
    }

    /** Saves to the current file, or asks for one. @return true if saved */
    public boolean save() {
        return file == null ? saveAs() : writeTo( file ) ;
    }

    /** @return true if saved */
    public boolean saveAs() {
        JFileChooser chooser = chooser( "Save session as" ) ;
        String base = file != null ? file.getName()
                    : ( model.getPaletteFile() != null ? PaletteFile.nameFromFile( model.getPaletteFile() ) : UNTITLED )
                      + SessionFile.EXTENSION ;
        chooser.setSelectedFile( new File( chooser.getCurrentDirectory(), base ) ) ;
        if( chooser.showSaveDialog( parent ) != JFileChooser.APPROVE_OPTION ) return false ;

        File f = SessionFile.withExtension( chooser.getSelectedFile() ) ;
        rememberDir( f ) ;
        if( f.exists() && !f.equals( file ) ) {
            int answer = JOptionPane.showConfirmDialog( parent,
                    f.getName() + " already exists. Replace it?", "Save session as",
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE ) ;
            if( answer != JOptionPane.OK_OPTION ) return false ;
        }
        return writeTo( f ) ;
    }

    /**
     * If the session has unsaved changes, asks Save / Discard / Cancel.
     *
     * @return true if it is fine to go ahead and replace the session
     */
    public boolean confirmDiscard() {
        if( !dirty ) return true ;

        Object[] options = { "Save", "Discard", "Cancel" } ;
        int answer = JOptionPane.showOptionDialog( parent,
                "The session \"" + getName() + "\" has unsaved changes\n"
                + "(mixing pane, target, filters or view).",
                "Unsaved session", JOptionPane.YES_NO_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE,
                null, options, options[0] ) ;
        if( answer == 0 ) return save() ;
        return answer == 1 ;
    }

    // ---------------- Model <-> session ----------------

    /** The model's working state as a session (palette path absolute, or null for an unsaved palette). */
    public static Session capture( StudioModel model ) {
        MixingState m = model.getMixing() ;

        Target t = model.getTarget().orElse( null ) ;
        SessionFile.TargetData target = t == null ? null
                : new SessionFile.TargetData( t.rgb().toHex(), t.placement().r(), t.placement().theta(),
                                              t.placement().lightness(), t.source().name(), t.label() ) ;

        SearchSettings ss = model.getSearchSettings() ;
        ViewSettings   v  = model.getView() ;
        WheelFilter    f  = model.getFilter() ;
        List<String> families = new ArrayList<>() ;
        for( HueFamily h : f.families() ) families.add( h.name() ) ;

        SessionFile.Results results = null ;
        if( !model.getSearchResults().isEmpty() || model.getMixBeforeSearch().isPresent() ) {
            List<SessionFile.Recipe> recipes = new ArrayList<>() ;
            for( OptimalMixSearch.Result r : model.getSearchResults() ) {
                recipes.add( new SessionFile.Recipe( parts( r.recipe() ), r.strength(), r.deltaE(), r.cost() ) ) ;
            }
            results = new SessionFile.Results( recipes,
                                               model.getMixBeforeSearch().map( SessionDocument::mixing ).orElse( null ),
                                               model.getLastSearchFill().map( SessionDocument::mixing ).orElse( null ) ) ;
        }

        File palette = model.getPaletteFile() ;
        List<String> palettes = new ArrayList<>() ;
        for( StudioModel.OpenPaletteInfo p : model.getOpenPalettes() ) {
            if( p.file() != null ) palettes.add( p.file().getAbsolutePath() ) ;
        }
        return new Session( palette == null ? null : palette.getAbsolutePath(),
                            mixing( m ), target,
                            new SessionFile.Search( ss.maxColours(), ss.preferPalette(), ss.allowWater() ),
                            new SessionFile.View( v.fillMode().name(), v.fillStrength(), v.showLabels(), v.showGamut(),
                                                  v.paletteSort().name(), v.sliceLightness() ),
                            new SessionFile.Filter( f.name(), families, f.minR(), f.thetaFrom(), f.thetaTo() ),
                            model.getSelection(), results, null,
                            model.getImageState().map( SessionDocument::imageData ).orElse( null ),
                            List.copyOf( palettes ) ) ;
    }

    private static SessionFile.ImageData imageData( ImageState s ) {
        return new SessionFile.ImageData( s.path().getAbsolutePath(), s.valueView(),
                                          s.studyOn() ? s.valueStudy() : null,
                                          s.grid() ? Boolean.TRUE : null,
                                          s.crop() == null ? null : new SessionFile.CropData( s.crop().x(), s.crop().y(),
                                                                                             s.crop().width(), s.crop().height() ),
                                          s.sketchOn() ? s.lineSketch() : null,
                                          s.sample() == null ? null : s.sample().x(),
                                          s.sample() == null ? null : s.sample().y(),
                                          opsData( s.pipeline() ) ) ;
    }

    /** The operations after the crop, for the session file; null for none. */
    static List<SessionFile.OpData> opsData( Pipeline p ) {
        if( !p.changesPixels() ) return null ;
        List<SessionFile.OpData> out = new ArrayList<>() ;
        for( ImageOp op : p.pixelOps() ) {
            if( op instanceof ImageOp.GlobalBlur b )          out.add( new SessionFile.OpData( "blur", b.sigma(), null, null ) ) ;
            else if( op instanceof ImageOp.GlobalPixelate x ) out.add( new SessionFile.OpData( "pixelate", null, x.block(), null ) ) ;
            else if( op instanceof ImageOp.RegionBlur b )     out.add( new SessionFile.OpData( "blur", b.sigma(), null, regionData( b.region() ) ) ) ;
            else if( op instanceof ImageOp.RegionPixelate x ) out.add( new SessionFile.OpData( "pixelate", null, x.block(), regionData( x.region() ) ) ) ;
        }
        return out ;
    }

    private static SessionFile.RegionData regionData( Region r ) {
        if( r instanceof Region.Rect q ) return new SessionFile.RegionData( List.of( q.x(), q.y(), q.width(), q.height() ), null ) ;
        List<Integer> xy = new ArrayList<>() ;
        for( Region.Point pt : ( (Region.Lasso) r ).points() ) {
            xy.add( pt.x() ) ;
            xy.add( pt.y() ) ;
        }
        return new SessionFile.RegionData( null, xy ) ;
    }

    /**
     * The operations from a session file: the crop, then the others in order.
     * Anything unreadable (an unknown kind, a value out of range, a broken
     * region) is left out rather than failing the whole session.
     */
    static Pipeline pipeline( SessionFile.CropData cd, List<SessionFile.OpData> ops ) {
        Pipeline p = Pipeline.EMPTY ;
        if( cd != null && cd.x() >= 0 && cd.y() >= 0 && cd.width() > 0 && cd.height() > 0 ) {   // checked against the image once it loads
            p = p.withCrop( new ImageOp.Crop( cd.x(), cd.y(), cd.width(), cd.height() ) ) ;
        }
        for( SessionFile.OpData d : ops == null ? List.<SessionFile.OpData>of() : ops ) {
            try {
                ImageOp op = op( d ) ;
                if( op != null ) p = p.with( op ) ;
            }
            catch( IllegalArgumentException | NullPointerException e ) {
                // left out
            }
        }
        return p ;
    }

    private static ImageOp op( SessionFile.OpData d ) {
        if( d == null || d.op() == null ) return null ;
        Region r = d.region() == null ? null : region( d.region() ) ;
        if( d.region() != null && r == null ) return null ;
        switch( d.op() ) {
            case "blur":
                return r == null ? new ImageOp.GlobalBlur( d.sigma() ) : new ImageOp.RegionBlur( r, d.sigma() ) ;
            case "pixelate":
                return r == null ? new ImageOp.GlobalPixelate( d.block() ) : new ImageOp.RegionPixelate( r, d.block() ) ;
            default:
                return null ;
        }
    }

    private static Region region( SessionFile.RegionData d ) {
        if( d.rect() != null && d.rect().size() == 4 ) {
            return new Region.Rect( d.rect().get( 0 ), d.rect().get( 1 ), d.rect().get( 2 ), d.rect().get( 3 ) ) ;
        }
        if( d.lasso() != null && d.lasso().size() >= 6 && d.lasso().size() % 2 == 0 ) {
            List<Region.Point> pts = new ArrayList<>() ;
            for( int i = 0; i < d.lasso().size(); i += 2 ) pts.add( new Region.Point( d.lasso().get( i ), d.lasso().get( i + 1 ) ) ) ;
            return new Region.Lasso( pts ) ;
        }
        return null ;
    }

    private static List<SessionFile.Part> parts( List<Ingredient> recipe ) {
        List<SessionFile.Part> parts = new ArrayList<>() ;
        for( Ingredient i : recipe ) parts.add( new SessionFile.Part( i.ref().id(), i.parts() ) ) ;
        return parts ;
    }

    private static SessionFile.Mixing mixing( MixingState m ) {
        return new SessionFile.Mixing( parts( m.ingredients() ), m.name(), m.modelId(), m.strength(), m.editingMixId() ) ;
    }

    private static List<Ingredient> ingredients( List<SessionFile.Part> parts ) {
        List<Ingredient> out = new ArrayList<>() ;
        for( SessionFile.Part p : parts == null ? List.<SessionFile.Part>of() : parts ) {
            if( p != null && p.id() != null && p.parts() > 0 ) out.add( new Ingredient( ColorRef.of( p.id() ), p.parts() ) ) ;
        }
        if( out.size() > MixingState.MAX_INGREDIENTS ) out = out.subList( 0, MixingState.MAX_INGREDIENTS ) ;
        return List.copyOf( out ) ;
    }

    private static MixingState mixingState( SessionFile.Mixing m ) {
        if( m == null ) return null ;
        return new MixingState( ingredients( m.ingredients() ), m.name() == null ? "" : m.name(),
                                MixingModels.byId( m.model() ).id(),
                                m.strength() > 0 ? m.strength() : 1.0, m.editingMixId() ) ;
    }

    /**
     * Puts a session's working state into the model (its palette must already
     * be loaded). Missing parts fall back to the defaults, and names this
     * version doesn't know (a fill mode, a family) are skipped.
     */
    public static void restore( StudioModel model, Session s ) {
        MixingState mix = s.mixing() == null ? MixingState.EMPTY : mixingState( s.mixing() ) ;

        Target target = null ;
        if( s.target() != null ) {
            SessionFile.TargetData d = s.target() ;
            Target.Source source = parse( Target.Source.class, d.source(), Target.Source.WHEEL ) ;
            if( source == Target.Source.WHEEL || d.hex() == null ) {
                target = Target.atWheel( d.r(), d.theta(), d.lightness() ) ;
            }
            else {
                try {
                    target = new Target( WheelMapper.parseHex( d.hex() ),
                                         new WheelMapper.Placement( d.r(), d.theta(), d.lightness() ),
                                         source, d.label() ) ;
                }
                catch( IllegalArgumentException e ) {
                    target = Target.atWheel( d.r(), d.theta(), d.lightness() ) ;
                }
            }
        }

        SearchSettings search = SearchSettings.DEFAULT ;
        if( s.search() != null ) {
            search = new SearchSettings( Math.max( 1, Math.min( 3, s.search().maxColours() ) ),
                                         s.search().preferPalette(), s.search().allowWater() ) ;
        }

        ViewSettings view = ViewSettings.DEFAULT ;
        if( s.view() != null ) {
            SessionFile.View d = s.view() ;
            view = new ViewSettings( parse( FillMode.class, d.fillMode(), view.fillMode() ),
                                     d.fillStrength() > 0 ? d.fillStrength() : view.fillStrength(),
                                     d.labels(), d.gamut(),
                                     parse( PaletteSort.class, d.paletteSort(), view.paletteSort() ),
                                     d.sliceLightness() > 0 ? d.sliceLightness() : view.sliceLightness() ) ;
        }

        WheelFilter filter = WheelFilter.NONE ;
        if( s.filter() != null ) {
            SessionFile.Filter d = s.filter() ;
            Set<HueFamily> families = EnumSet.noneOf( HueFamily.class ) ;
            for( String n : d.families() == null ? List.<String>of() : d.families() ) {
                HueFamily h = parse( HueFamily.class, n, null ) ;
                if( h != null ) families.add( h ) ;
            }
            filter = new WheelFilter( d.name(), families, d.minR(), d.thetaFrom(), d.thetaTo() ) ;
        }

        List<StudioModel.SavedResult> results = new ArrayList<>() ;
        MixingState before = null, filled = null ;
        if( s.results() != null ) {
            for( SessionFile.Recipe r : s.results().recipes() == null ? List.<SessionFile.Recipe>of() : s.results().recipes() ) {
                List<Ingredient> recipe = ingredients( r.parts() ) ;
                if( !recipe.isEmpty() ) results.add( new StudioModel.SavedResult( recipe, r.strength() > 0 ? r.strength() : 1.0,
                                                                                  r.deltaE(), r.cost() ) ) ;
            }
            before = mixingState( s.results().beforeSearch() ) ;
            filled = mixingState( s.results().lastFilled() ) ;
        }

        model.restoreSession( mix, target, search, view, filter, s.selection(), results, before, filled ) ;

        // The image's pixels load afterwards (the image panel does it, and offers to relink a missing file)
        SessionFile.ImageData img = s.image() ;
        if( img == null ) model.clearImage() ;
        else {
            ImageState.Pixel sample = img.sampleX() != null && img.sampleY() != null
                                      ? new ImageState.Pixel( img.sampleX(), img.sampleY() ) : null ;
            int study = img.valueStudy() == null ? 0 : Math.max( 2, Math.min( 9, img.valueStudy() ) ) ;
            boolean grid = Boolean.TRUE.equals( img.grid() ) ;
            int sketch = img.lineSketch() == null || img.lineSketch() <= 0 ? 0
                       : Math.min( com.sandy.colorstudio.image.filter.LineSketch.MAX_DETAIL, img.lineSketch() ) ;
            model.restoreImage( new ImageState( new File( img.path() ), img.valueView(), study, grid,
                                                pipeline( img.crop(), img.ops() ), sketch, sample ) ) ;
        }
    }

    // ---------------- Internals ----------------

    /**
     * Opens the session's palettes in tabs, its active one in front. If
     * exactly those palettes are open already with nothing unsaved, they are
     * kept as they are (with their undo history). Otherwise asks about
     * unsaved palette changes first. A palette that can't be read is left
     * out, with a note in {@code problems}.
     *
     * @return false if the user cancelled
     */
    private boolean loadPalettes( Session s, List<String> problems ) {
        List<File> wanted = new ArrayList<>() ;
        for( String p : s.openPalettes() ) wanted.add( new File( p ).getAbsoluteFile() ) ;
        File activeWanted = s.paletteFile() == null ? null : new File( s.paletteFile() ).getAbsoluteFile() ;

        List<StudioModel.OpenPaletteInfo> now = model.getOpenPalettes() ;
        boolean same = now.size() == wanted.size() || ( wanted.isEmpty() && now.size() == 1 ) ;
        for( int i = 0; same && i < now.size(); i++ ) {
            StudioModel.OpenPaletteInfo p = now.get( i ) ;
            if( p.dirty() ) same = false ;
            else if( wanted.isEmpty() ) same = p.file() == null && p.palette().members().isEmpty() ;
            else same = p.file() != null && p.file().getAbsoluteFile().equals( wanted.get( i ) ) ;
        }
        if( same ) {
            int a = activeWanted == null ? -1 : model.findOpenPalette( activeWanted ) ;
            if( a >= 0 ) model.activatePalette( a ) ;
            return true ;
        }
        if( !paletteDoc.confirmDiscardAll() ) return false ;

        List<StudioModel.PaletteContent> loaded = new ArrayList<>() ;
        int active = 0 ;
        for( File f : wanted ) {
            try {
                PaletteFile.Loaded l = PaletteFile.read( f, id -> model.findPaint( id ).isPresent() ) ;
                if( f.equals( activeWanted ) ) active = loaded.size() ;
                loaded.add( new StudioModel.PaletteContent( l.palette(), l.name(), f ) ) ;
                if( !l.unknownIds().isEmpty() ) {
                    problems.add( "These colours in " + f.getName() + " could not be loaded and were left out:\n  "
                                  + String.join( "\n  ", l.unknownIds() ) ) ;
                }
            }
            catch( IOException e ) {
                problems.add( "The session's palette " + f.getName() + " could not be opened, so it was left out:\n  "
                              + ( f.exists() ? e.getMessage() : f.getPath() + " (file not found)" ) ) ;
            }
        }
        model.replaceOpenPalettes( loaded, active ) ;
        return true ;
    }

    private boolean writeTo( File f ) {
        if( !ensurePaletteSaved() ) return false ;
        try {
            write( f ) ;
            return true ;
        }
        catch( IOException e ) {
            error( "Could not save the session", e ) ;
            return false ;
        }
    }

    private void write( File f ) throws IOException {
        Session s = capture( model ) ;
        if( shell != null ) s = s.withLayout( shell.captureLayout() ) ;
        SessionFile.write( f, s ) ;
        file  = f ;
        saved = comparable( s ) ;
        rememberLast( f ) ;
        refreshDirty() ;
        fireChanged() ;
    }

    /** What an autosave did. @param message for the status bar; null when there was nothing to do */
    public record AutosaveResult( Outcome outcome, String message ) {
        public enum Outcome { NOTHING_TO_SAVE, NOT_NAMED, WAITING_FOR_PALETTE, SAVED, FAILED }
    }

    /**
     * Saves the session to its file if it, or any open palette, has unsaved
     * changes, without asking anything: an autosave never opens a dialog.
     * Open palettes with a file are saved along with it. An untitled palette
     * with colours would need a file chosen, so nothing is saved until it
     * has one. An untitled session is left alone too.
     */
    public AutosaveResult autosave() {
        if( file == null ) return new AutosaveResult( AutosaveResult.Outcome.NOT_NAMED, null ) ;
        List<StudioModel.OpenPaletteInfo> palettes = model.getOpenPalettes() ;
        boolean anyPaletteDirty = palettes.stream().anyMatch( StudioModel.OpenPaletteInfo::dirty ) ;
        if( !dirty && !anyPaletteDirty ) return new AutosaveResult( AutosaveResult.Outcome.NOTHING_TO_SAVE, null ) ;
        for( StudioModel.OpenPaletteInfo p : palettes ) {
            if( p.file() == null && !p.palette().members().isEmpty() ) {
                return new AutosaveResult( AutosaveResult.Outcome.WAITING_FOR_PALETTE,
                                           "Autosave paused: save the palette \"" + p.name() + "\" once to give it a file" ) ;
            }
        }
        try {
            for( int i = 0; i < palettes.size(); i++ ) {
                if( palettes.get( i ).dirty() && palettes.get( i ).file() != null ) paletteDoc.writeQuietly( i ) ;
            }
            write( file ) ;
            return new AutosaveResult( AutosaveResult.Outcome.SAVED, "Autosaved " + getName() ) ;
        }
        catch( IOException e ) {
            return new AutosaveResult( AutosaveResult.Outcome.FAILED, "Autosave failed: " + e.getMessage() ) ;
        }
    }

    /**
     * The session only names the palette files, so unsaved palette changes
     * would be lost from it: save them first (an empty untitled palette is
     * fine as it is, and is left out of the session).
     */
    private boolean ensurePaletteSaved() {
        List<StudioModel.OpenPaletteInfo> palettes = model.getOpenPalettes() ;
        List<Integer> unsaved = new ArrayList<>() ;
        List<String>  names   = new ArrayList<>() ;
        for( int i = 0; i < palettes.size(); i++ ) {
            StudioModel.OpenPaletteInfo p = palettes.get( i ) ;
            boolean emptyUntitled = p.file() == null && p.palette().members().isEmpty() ;
            if( emptyUntitled ) continue ;
            if( p.dirty() || p.file() == null ) {
                unsaved.add( i ) ;
                names.add( "\"" + p.name() + "\"" ) ;
            }
        }
        if( unsaved.isEmpty() ) return true ;

        Object[] options = { unsaved.size() == 1 ? "Save palette" : "Save palettes", "Cancel" } ;
        int answer = JOptionPane.showOptionDialog( parent,
                "The session refers to the palette files, and "
                + ( unsaved.size() == 1 ? "the palette " + names.get( 0 ) + " has" : "the palettes " + String.join( ", ", names ) + " have" )
                + "\nunsaved changes. Save " + ( unsaved.size() == 1 ? "it" : "them" ) + " first?",
                "Save session", JOptionPane.OK_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE,
                null, options, options[0] ) ;
        if( answer != 0 ) return false ;
        int wasActive = model.getActivePaletteIndex() ;
        for( int i : unsaved ) {
            if( !paletteDoc.save( i ) ) return false ;
        }
        model.activatePalette( wasActive ) ;
        return true ;
    }

    /** The parts that count for "unsaved": everything but the selection and the window layout. */
    private static Session comparable( Session s ) {
        return s.withoutPresentation() ;
    }

    private void rememberLast( File f ) {
        prefs.put( PREF_LAST_SESSION, f.getAbsolutePath() ) ;
    }

    private void refreshDirty() {
        if( model.isRestoring() ) return ;
        boolean d = !Objects.equals( comparable( capture( model ) ), saved ) ;
        if( d != dirty ) {
            dirty = d ;
            fireChanged() ;
        }
    }

    private void fireChanged() {
        listeners.forEach( Runnable::run ) ;
    }

    private static <E extends Enum<E>> E parse( Class<E> type, String name, E fallback ) {
        if( name == null ) return fallback ;
        try {
            return Enum.valueOf( type, name ) ;
        }
        catch( IllegalArgumentException e ) {
            return fallback ;
        }
    }

    private JFileChooser chooser( String title ) {
        JFileChooser chooser = new JFileChooser( lastDir() ) ;
        chooser.setDialogTitle( title ) ;
        chooser.setFileFilter( new FileFilter() {
            @Override
            public boolean accept( File f ) {
                return f.isDirectory() || f.getName().endsWith( SessionFile.EXTENSION ) ;
            }

            @Override
            public String getDescription() {
                return "Sessions (*" + SessionFile.EXTENSION + ")" ;
            }
        } ) ;
        return chooser ;
    }

    private File lastDir() {
        File dir = new File( prefs.get( PREF_LAST_DIR, System.getProperty( "user.home" ) ) ) ;
        return dir.isDirectory() ? dir : new File( System.getProperty( "user.home" ) ) ;
    }

    private void rememberDir( File f ) {
        File dir = f.getAbsoluteFile().getParentFile() ;
        if( dir != null ) prefs.put( PREF_LAST_DIR, dir.getPath() ) ;
    }

    private void error( String what, IOException e ) {
        JOptionPane.showMessageDialog( parent, what + ":\n" + e.getMessage(),
                                       StudioFrame.APP_NAME, JOptionPane.ERROR_MESSAGE ) ;
    }
}
