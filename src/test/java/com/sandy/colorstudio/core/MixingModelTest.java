package com.sandy.colorstudio.core;

import com.sandy.colorstudio.colorwheel.RgbColor ;
import com.sandy.colorstudio.colorwheel.WheelMapper ;
import com.sandy.colorstudio.colorwheel.palette.PaletteColor ;
import com.sandy.colorstudio.core.mixing.MixingModel.Part ;
import com.sandy.colorstudio.core.mixing.MixingModels ;
import com.sandy.colorstudio.core.mixing.ResolvedColor ;
import org.junit.Test ;

import java.util.List ;

import static org.junit.Assert.* ;

public class MixingModelTest {

    private static ResolvedColor paint( double r, double theta, double L ) {
        return ResolvedColor.of( new PaletteColor( "p", r, theta, L ) ) ;
    }

    @Test
    public void complementsCancelToGrey() {
        ResolvedColor blue   = paint( 0.8,    0, 0.4 ) ;
        ResolvedColor orange = paint( 0.8,  180, 0.7 ) ;
        ResolvedColor mix = MixingModels.WHEEL_VECTOR.mix( List.of( new Part( blue, 1 ), new Part( orange, 1 ) ) ) ;
        assertEquals( 0, mix.r(), 1e-9 ) ;
        assertEquals( 0.55, mix.lightness(), 1e-9 ) ;   // parts-weighted average L
    }

    @Test
    public void partsWeightTheVectorAndLightness() {
        ResolvedColor blue   = paint( 1.0,   0, 0.3 ) ;
        ResolvedColor yellow = paint( 1.0, 120, 0.9 ) ;
        ResolvedColor mix = MixingModels.WHEEL_VECTOR.mix( List.of( new Part( blue, 2 ), new Part( yellow, 1 ) ) ) ;

        double x = ( 2 * 1 + 1 * Math.cos( Math.toRadians( 120 ) ) ) / 3 ;
        double y = ( 1 * Math.sin( Math.toRadians( 120 ) ) ) / 3 ;
        assertEquals( Math.hypot( x, y ), mix.r(), 1e-9 ) ;
        assertEquals( Math.toDegrees( Math.atan2( y, x ) ), mix.theta(), 1e-9 ) ;   // towards green, nearer blue
        assertEquals( 0.5, mix.lightness(), 1e-9 ) ;
        assertEquals( WheelMapper.toRgb( mix.placement() ).toHex(), mix.rgb().toHex() ) ;
    }

    @Test
    public void singleIngredientIsItself() {
        ResolvedColor p = paint( 0.6, -155, 0.45 ) ;
        ResolvedColor mix = MixingModels.WHEEL_VECTOR.mix( List.of( new Part( p, 3 ) ) ) ;
        assertEquals( p.r(), mix.r(), 1e-9 ) ;
        assertEquals( p.theta(), mix.theta(), 1e-9 ) ;
    }

    @Test
    public void linearRgbAveragesLight() {
        ResolvedColor white = new ResolvedColor( WheelMapper.fromRgb( new RgbColor( 255, 255, 255 ) ), new RgbColor( 255, 255, 255 ) ) ;
        ResolvedColor black = new ResolvedColor( WheelMapper.fromRgb( new RgbColor( 0, 0, 0 ) ), new RgbColor( 0, 0, 0 ) ) ;
        ResolvedColor mix = MixingModels.LINEAR_RGB.mix( List.of( new Part( white, 1 ), new Part( black, 1 ) ) ) ;
        assertEquals( "#BCBCBC", mix.rgb().toHex().toUpperCase() ) ;   // 50% linear light, not #808080
        assertEquals( 0, mix.r(), 1e-6 ) ;
    }

    @Test
    public void unknownModelIdFallsBackToDefault() {
        assertSame( MixingModels.WHEEL_VECTOR, MixingModels.byId( "kubelka-munk" ) ) ;
        assertSame( MixingModels.LINEAR_RGB,   MixingModels.byId( "linear-rgb" ) ) ;
    }
}
