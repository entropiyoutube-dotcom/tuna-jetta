package com.jetta.launcher;

import android.content.Context;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.Scroller;

/** Tablet gibi parmağı takip eden yatay sayfalar. Sayfa değişince haber verir. */
class Pager extends ViewGroup {
    interface Listener { void onPage(int page, int count); }

    private final Scroller scroller;
    private final int slop, minFling;
    private VelocityTracker vt;
    private float downX, downY, lastX;
    private boolean dragging;
    private int page;
    private Listener listener;

    Pager(Context c) {
        super(c);
        scroller = new Scroller(c, new DecelerateInterpolator(2.2f));
        ViewConfiguration vc = ViewConfiguration.get(c);
        slop = vc.getScaledTouchSlop() * 2;
        minFling = Ui.dp(c, 500);
    }

    void setListener(Listener l) { listener = l; }
    int page() { return page; }
    int count() { return getChildCount(); }

    @Override protected void onMeasure(int w, int h) {
        int W = MeasureSpec.getSize(w), H = MeasureSpec.getSize(h);
        for (int i = 0; i < getChildCount(); i++)
            getChildAt(i).measure(MeasureSpec.makeMeasureSpec(W, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(H, MeasureSpec.EXACTLY));
        setMeasuredDimension(W, H);
    }

    @Override protected void onLayout(boolean ch, int l, int t, int r, int b) {
        int w = r - l;
        for (int i = 0; i < getChildCount(); i++) getChildAt(i).layout(i * w, 0, (i + 1) * w, b - t);
        if (!scroller.isFinished()) return;
        scrollTo(page * w, 0);
    }

    void goTo(int p, boolean anim) {
        p = Math.max(0, Math.min(getChildCount() - 1, p));
        int target = p * getWidth();
        if (anim) {
            scroller.startScroll(getScrollX(), 0, target - getScrollX(), 0, 340);
            postInvalidateOnAnimation();
        } else {
            scroller.forceFinished(true);
            scrollTo(target, 0);
        }
        if (p != page) {
            page = p;
            if (listener != null) listener.onPage(page, getChildCount());
        }
    }

    @Override public void computeScroll() {
        if (scroller.computeScrollOffset()) {
            scrollTo(scroller.getCurrX(), 0);
            postInvalidateOnAnimation();
        }
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = lastX = e.getX(); downY = e.getY(); dragging = !scroller.isFinished();
                if (dragging) scroller.forceFinished(true);
                track(e);
                break;
            case MotionEvent.ACTION_MOVE:
                float dx = Math.abs(e.getX() - downX), dy = Math.abs(e.getY() - downY);
                if (dx > slop && dx > dy * 1.4f) { dragging = true; lastX = e.getX(); getParent().requestDisallowInterceptTouchEvent(true); }
                track(e);
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (!dragging) recycle();
                break;
        }
        return dragging;
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        track(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: return true;
            case MotionEvent.ACTION_MOVE: {
                float x = e.getX();
                if (!dragging && Math.abs(x - downX) > slop) dragging = true;
                if (dragging) {
                    int max = (getChildCount() - 1) * getWidth();
                    float d = lastX - x;
                    int sx = getScrollX();
                    if (sx + d < 0 || sx + d > max) d *= 0.35f; // kenarda yumuşak direnç
                    scrollBy(Math.round(d), 0);
                }
                lastX = x;
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                if (dragging) {
                    vt.computeCurrentVelocity(1000);
                    float v = vt.getXVelocity();
                    int w = Math.max(1, getWidth());
                    int target = Math.round(getScrollX() / (float) w);
                    if (v < -minFling) target = page + 1;
                    else if (v > minFling) target = page - 1;
                    goTo(target, true);
                }
                dragging = false;
                recycle();
                return true;
            }
        }
        return true;
    }

    private void track(MotionEvent e) {
        if (vt == null) vt = VelocityTracker.obtain();
        vt.addMovement(e);
    }

    private void recycle() { if (vt != null) { vt.recycle(); vt = null; } }

    @Override protected void onScrollChanged(int l, int t, int ol, int ot) {
        super.onScrollChanged(l, t, ol, ot);
        // cam paneller arkalarını yeniden hesaplasın
        for (int i = 0; i < getChildCount(); i++) invalidateGlass(getChildAt(i));
    }

    private static void invalidateGlass(View v) {
        if (v instanceof Glass.Panel) v.invalidate();
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) invalidateGlass(g.getChildAt(i));
        }
    }
}
