package com.sandy.colorstudio.ui.mixing;

import com.sandy.colorstudio.colorwheel.RgbColor ;
import com.sandy.colorstudio.model.Target ;
import org.junit.Test ;

import static org.junit.Assert.* ;

public class MixSearchRunnerTest {

    @Test
    public void onlyALightnessChangeWaitsForTheSliderToSettle() {
        Target sample = Target.ofImage( new RgbColor( 42, 27, 179 ), 5, 5 ) ;
        assertTrue( MixSearchRunner.lightnessOnly( sample, sample.withLightness( 0.7 ) ) ) ;
        assertFalse( "a new sample", MixSearchRunner.lightnessOnly( sample, Target.ofImage( new RgbColor( 42, 27, 179 ), 6, 5 ) ) ) ;
        assertFalse( "a wheel pick", MixSearchRunner.lightnessOnly( Target.atWheel( 0.3, 40, 0.6 ), Target.atWheel( 0.4, 40, 0.6 ) ) ) ;
        assertFalse( "the first target", MixSearchRunner.lightnessOnly( null, sample ) ) ;
    }
}
