package com.sandy.colorstudio.colorwheel.palette;

/**
 * Search criteria for {@link PaletteManager#search(PaletteQuery)}. Every
 * criterion is optional; the ones that are set are ANDed together.
 *
 * <pre>
 * PaletteQuery q = new PaletteQuery()
 *                      .name( "blue" )
 *                      .luminosity( 0.2, 0.6 )
 *                      .angle( -30, 30 ) ;
 * </pre>
 */
public class PaletteQuery {

    private String name ;
    private Double minR ;
    private Double maxR ;
    private Double fromAngle ;
    private Double toAngle ;

    /** Fuzzy match on color name. */
    public PaletteQuery name( String name ) {
        this.name = name ;
        return this ;
    }

    /** Inclusive luminosity (r) range. */
    public PaletteQuery luminosity( double minR, double maxR ) {
        if( minR > maxR ) {
            throw new IllegalArgumentException( "minR " + minR + " > maxR " + maxR ) ;
        }
        this.minR = minR ;
        this.maxR = maxR ;
        return this ;
    }

    /**
     * Inclusive angle range, swept anticlockwise (increasing angle) from
     * fromAngle to toAngle. The sweep may cross 180, so (150, -150) means
     * the 60 degree arc around orange, while (-150, 150) is the 300 degree
     * arc through blue.
     */
    public PaletteQuery angle( double fromAngle, double toAngle ) {
        this.fromAngle = fromAngle ;
        this.toAngle   = toAngle ;
        return this ;
    }

    String getName()       { return name ;      }
    Double getMinR()       { return minR ;      }
    Double getMaxR()       { return maxR ;      }
    Double getFromAngle()  { return fromAngle ; }
    Double getToAngle()    { return toAngle ;   }

    boolean hasName()       { return name != null && !name.isBlank() ; }
    boolean hasLuminosity() { return minR != null ; }
    boolean hasAngle()      { return fromAngle != null ; }
}
