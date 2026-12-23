package com.android.launcher3.lineage.trust;

import static com.android.launcher3.lineage.trust.SpreadGesture.FIRED;
import static com.android.launcher3.lineage.trust.SpreadGesture.IGNORED;
import static com.android.launcher3.lineage.trust.SpreadGesture.PENDING;
import static com.android.launcher3.lineage.trust.SpreadGesture.SPREADING;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class SpreadGestureTest {
    private final SpreadGesture gesture = new SpreadGesture();

    @Test
    public void spreadFiresOnlyOnce() {
        gesture.begin(80, 0, 0);
        assertEquals(SPREADING, gesture.update(143, 0, 0));
        assertEquals(FIRED, gesture.update(144, 0, 0));
        assertEquals(IGNORED, gesture.update(160, 0, 0));
    }

    @Test
    public void wideStartRequiresProportionalGrowth() {
        gesture.begin(240, 0, 0);
        assertEquals(SPREADING, gesture.update(314, 0, 0));
        assertEquals(FIRED, gesture.update(325, 0, 0));
    }

    @Test
    public void movesAreHeldBackUntilDecided() {
        // One finger still, the other moving up: the center moves by half the growth.
        gesture.begin(80, 0, 100);
        assertEquals(PENDING, gesture.update(90, 0, 95));
        assertEquals(PENDING, gesture.update(95, 0, 92.5f));
        assertEquals(SPREADING, gesture.update(96, 0, 92));
        assertEquals(FIRED, gesture.update(144, 0, 68));
    }

    @Test
    public void pinchAndScrollAreReleased() {
        gesture.begin(100, 0, 0);
        assertEquals(PENDING, gesture.update(100, 0, 10));
        assertEquals(IGNORED, gesture.update(100, 0, 17));
        assertEquals(IGNORED, gesture.update(180, 0, 17));
        gesture.begin(100, 0, 0);
        assertEquals(IGNORED, gesture.update(75, 0, 0));
        assertEquals(IGNORED, gesture.update(180, 0, 0));
    }

    @Test
    public void rejectsAccidentalTouchesAndCancelledStreams() {
        gesture.begin(10, 0, 0);
        assertEquals(IGNORED, gesture.update(100, 0, 0));
        gesture.begin(60, 0, 0);
        gesture.reset();
        assertEquals(IGNORED, gesture.update(140, 0, 0));
    }
}
