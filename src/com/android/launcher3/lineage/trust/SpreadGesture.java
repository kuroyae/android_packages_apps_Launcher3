package com.android.launcher3.lineage.trust;

/** Distances are in dp. Ignore pinches and two-finger scrolling. */
public final class SpreadGesture {
    /** Not a spread, children handle the touch. */
    public static final int IGNORED = 0;
    /** Undecided. Hold the move back, or children start their own swipe with the first finger. */
    public static final int PENDING = 1;
    /** Clearly spreading, children should be cancelled. */
    public static final int SPREADING = 2;
    /** Far enough to open. */
    public static final int FIRED = 3;

    private float initialSpan;
    private float initialX;
    private float initialY;
    private boolean tracking;

    public void begin(float span, float centerX, float centerY) {
        initialSpan = span;
        initialX = centerX;
        initialY = centerY;
        tracking = span >= 24;
    }

    public void reset() {
        tracking = false;
    }

    public int update(float span, float centerX, float centerY) {
        if (!tracking) return IGNORED;
        float growth = span - initialSpan;
        if (growth >= Math.max(64, initialSpan * 0.35f)) {
            reset();
            return FIRED;
        }
        if (growth >= 16) return SPREADING;
        if (growth < -12 || Math.hypot(centerX - initialX, centerY - initialY) > 16) {
            reset();
            return IGNORED;
        }
        return PENDING;
    }
}
