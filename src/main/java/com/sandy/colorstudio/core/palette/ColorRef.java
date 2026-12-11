package com.sandy.colorstudio.core.palette;

/**
 * A reference to a colour: a supply paint or a custom mix. References are
 * values: two refs to the same colour are equal.
 *
 * Every ref has a string id, used in files and for selection:
 * <ul>
 *   <li>a paint's id is its name, e.g. "Burnt Sienna";</li>
 *   <li>a mix's id starts with {@value #MIX_PREFIX}, e.g. "mix:3".</li>
 * </ul>
 */
public sealed interface ColorRef {

    String MIX_PREFIX = "mix:" ;

    String id() ;

    /** A supply paint, by name. */
    record PaintRef( String name ) implements ColorRef {
        public PaintRef {
            if( name == null || name.isBlank() ) throw new IllegalArgumentException( "Paint name is blank" ) ;
            if( name.startsWith( MIX_PREFIX ) ) throw new IllegalArgumentException( "Paint name looks like a mix id: " + name ) ;
        }

        @Override
        public String id() { return name ; }
    }

    /** A custom mix (M4), by id. */
    record MixRef( String id ) implements ColorRef {
        public MixRef {
            if( id == null || !id.startsWith( MIX_PREFIX ) ) throw new IllegalArgumentException( "Not a mix id: " + id ) ;
        }
    }

    /** The ref for an id, as written by {@link #id()}. */
    static ColorRef of( String id ) {
        return id.startsWith( MIX_PREFIX ) ? new MixRef( id ) : new PaintRef( id ) ;
    }
}
