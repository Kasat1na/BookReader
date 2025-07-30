package com.example.bookreader.widgets;

import android.view.View;
import android.content.Context;
import android.graphics.*;
import android.util.AttributeSet;
import android.view.MotionEvent;


public class ThicknessSliderView extends View {

    private int min = 1;
    private int max = 20;
    private int value = 10;

    private final Paint inactivePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint activePaint   = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint thumbPaint    = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path  wedgePath     = new Path();

    private float thinPx;   // толщина с левой стороны (px)
    private float thickPx;  // толщина с правой стороны (px)
    private float padH;     // горизонтальные отступы
    private float thumbR;   // радиус бегунка
    private float minThumbR;   // при минимальной толщине
    private float maxThumbR;
    public interface OnValueChangeListener { void onValueChange(int value); }
    private OnValueChangeListener listener;

    public ThicknessSliderView(Context c) { this(c, null); }
    public ThicknessSliderView(Context c, AttributeSet a) { this(c, a, 0); }
    public ThicknessSliderView(Context c, AttributeSet a, int defStyle) {
        super(c, a, defStyle);

        inactivePaint.setColor(Color.parseColor("#4A3326"));
        activePaint.setColor(Color.parseColor("#A45B2E"));
        thumbPaint.setColor(Color.parseColor("#BF6418"));

        thinPx  = dp(2);
        thickPx = dp(18);
        padH    = dp(16);

        // радиус от 8dp до 14dp (подгони под себя)
        minThumbR = dp(8);
        maxThumbR = dp(14);
    }


    public void setRange(int min, int max) {
        this.min = min; this.max = Math.max(min + 1, max);
        setValue(value);
        invalidate();
    }

    public void setValue(int v) {
        int nv = Math.max(min, Math.min(max, v));
        if (nv != value) {
            value = nv;
            invalidate();
            if (listener != null) listener.onValueChange(value);
        }
    }
    public int getValue() { return value; }
    public void setOnValueChangeListener(OnValueChangeListener l) { listener = l; }

    @Override protected void onMeasure(int w, int h) {
        int desiredH = (int) dp(56);
        setMeasuredDimension(
                resolveSize(getSuggestedMinimumWidth(), w),
                resolveSize(desiredH, h));
    }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);

        float left  = padH;
        float right = getWidth() - padH;
        float cx    = getHeight() / 2f;

        // клин
        wedgePath.reset();
        float halfThin  = thinPx  / 2f;
        float halfThick = thickPx / 2f;
        wedgePath.moveTo(left,  cx - halfThin);
        wedgePath.lineTo(right, cx - halfThick);
        wedgePath.lineTo(right, cx + halfThick);
        wedgePath.lineTo(left,  cx + halfThin);
        wedgePath.close();

        // фон и активная часть
        c.drawPath(wedgePath, inactivePaint);

        float p = (value - min) / (float) (max - min); // 0..1
        float thumbX = left + (right - left) * p;

        int save = c.save();
        c.clipRect(left, 0, thumbX, getHeight());
        c.drawPath(wedgePath, activePaint);
        c.restoreToCount(save);

        // === РАЗМЕР БЕГУНКА ЗАВИСИТ ОТ ЗНАЧЕНИЯ ===
        float thumbR = lerp(minThumbR, maxThumbR, p);

        // сам бегунок
        c.drawCircle(thumbX, cx, thumbR, thumbPaint);
    }

    private float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }


    @Override public boolean onTouchEvent(MotionEvent e) {
        float left  = padH;
        float right = getWidth() - padH;
        float trackW = right - left;

        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_MOVE: {
                float x = Math.max(left, Math.min(right, e.getX()));
                float p = (x - left) / trackW;
                setValue(min + Math.round(p * (max - min)));
                getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            }
        }
        return super.onTouchEvent(e);
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }
}
