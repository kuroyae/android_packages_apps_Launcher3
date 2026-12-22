package com.android.launcher3.lineage.trust;

/** Distances are in dp. Ignore pinches and two-finger scrolling. */
public final class SpreadGesture {
    private float initialSpan;
    private boolean tracking;

    public void begin(float span) {
        initialSpan = span;
        tracking = span >= 24;
    }

    public void reset() {
        tracking = false;
    }

    public boolean update(float span) {
        if (span < initialSpan - 12) reset();
        if (!tracking || span - initialSpan < Math.max(64, initialSpan * 0.35f)) {
            return false;
        }
        reset();
        return true;
    }
}
