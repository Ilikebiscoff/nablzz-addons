package com.nablzz.addons.flint.logic;

import com.nablzz.addons.flint.path.Pos;
import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;

class RecordingTextTest {
    @Test
    void headerAndSmallLines() {
        assertEquals("H,1,2.0.5,650.00,300.00,100.00,4.20", RecordingText.header("2.0.5", 650, 300, 100, 4.2));
        assertEquals("I,50,FLINT_SHOVEL", RecordingText.item(50, "FLINT_SHOVEL"));
        assertEquals("I,50,a_b_c", RecordingText.item(50, "a,b\nc"));
        assertEquals("A,100,-200,70,-300", RecordingText.appeared(100, new Pos(-200, 70, -300)));
        assertEquals("B,150,-200,70,-300", RecordingText.broken(150, new Pos(-200, 70, -300)));
        assertEquals("E,60000,1200,340", RecordingText.end(60000, 1200, 340));
    }

    @Test
    void tickHasTheSameNumberOfValuesWithAndWithoutABlock() {
        int keys = RecordingText.ATTACK | RecordingText.FORWARD | RecordingText.ON_GROUND;
        String with = RecordingText.tick(50, -200.126, 70, -300.5, 190, 12.34, keys, new Pos(-201, 71, -300), true);
        String without = RecordingText.tick(50, 1, 2, 3, 0, 0, 0, null, true);
        assertEquals("T,50,-200.13,70.00,-300.50,-170.0,12.3,517,-201,71,-300,1", with);
        assertEquals("T,50,1.00,2.00,3.00,0.0,0.0,0,,,,0", without);
        assertEquals(with.split(",", -1).length, without.split(",", -1).length);
        assertTrue(RecordingText.tick(0, 0, 0, 0, 0, 0, 0, new Pos(1, 2, 3), false).endsWith(",1,2,3,0"));
    }

    @Test
    void anglesWrapAndNothingIsMinusZero() {
        assertEquals(-180, RecordingText.wrap(180), 1e-9);
        assertEquals(1, RecordingText.wrap(721), 1e-9);
        assertEquals(-10, RecordingText.wrap(-370), 1e-9);
        assertTrue(RecordingText.tick(0, -0.001, 0, 0, -0.01, 0, 0, null, false).startsWith("T,0,0.00,0.00,0.00,0.0,"));
    }

    @Test
    void numbersDoNotDependOnTheLanguage() {
        Locale before = Locale.getDefault();
        try {
            Locale.setDefault(Locale.GERMANY);
            assertEquals("H,1,dev,1.50,0.00,0.00,4.50", RecordingText.header("dev", 1.5, 0, 0, 4.5));
        } finally {
            Locale.setDefault(before);
        }
    }
}
