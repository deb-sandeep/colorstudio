package com.sandy.colorstudio.core.mixing;

import java.util.List ;

/** The available mixing models. */
public final class MixingModels {

    public static final MixingModel WHEEL_VECTOR = new WheelVectorModel() ;
    public static final MixingModel LINEAR_RGB   = new LinearRgbModel() ;

    public static final MixingModel       DEFAULT = WHEEL_VECTOR ;
    public static final List<MixingModel> ALL     = List.of( WHEEL_VECTOR, LINEAR_RGB ) ;

    private MixingModels() {}

    /** The model with this id; the default for null or an unknown id. */
    public static MixingModel byId( String id ) {
        for( MixingModel m : ALL ) {
            if( m.id().equals( id ) ) return m ;
        }
        return DEFAULT ;
    }
}
