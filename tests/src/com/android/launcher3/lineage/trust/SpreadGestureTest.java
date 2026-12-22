package com.android.launcher3.lineage.trust;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SpreadGestureTest {
    private final SpreadGesture gesture = new SpreadGesture();

    @Test
    public void spreadFiresOnlyOnce() {
        gesture.begin(80);
        assertFalse(gesture.update(143));
        assertTrue(gesture.update(144));
        assertFalse(gesture.update(160));
    }

    @Test
    public void wideStartRequiresProportionalGrowth() {
        gesture.begin(240);
        assertFalse(gesture.update(314));
        assertTrue(gesture.update(325));
    }

    @Test
    public void pinchAndScrollDoNotOpen() {
        gesture.begin(100);
        assertFalse(gesture.update(100));
        assertFalse(gesture.update(75));
        assertFalse(gesture.update(180));
    }

    @Test
    public void rejectsAccidentalTouchesAndCancelledStreams() {
        gesture.begin(10);
        assertFalse(gesture.update(100));
        gesture.begin(60);
        gesture.reset();
        assertFalse(gesture.update(140));
    }
}
