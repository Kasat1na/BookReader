package com.example.bookreader.widgets;

import android.content.Context;
import android.graphics.*;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewParent;

public class StylusDrawingView extends View {

    // --- буфер ---
    private Bitmap buffer;
    private Canvas bufferCanvas;

    // --- рисование ---
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path  path  = new Path();

    private boolean stylusOnly = false;
    public  void setStylusOnly(boolean only) { this.stylusOnly = only; }

    private float  lastX, lastY;
    private boolean drawingEnabled = true;
    public  void setEnabledDrawing(boolean enabled) { this.drawingEnabled = enabled; }
    public  boolean isDrawingEnabled() { return drawingEnabled; }

    // --- инструменты ---
    public enum Tool { PEN, HIGHLIGHTER, ERASER }
    private Tool tool = Tool.PEN;

    // базовые размеры (в dp) и масштаб от UI
    private static final float PEN_BASE_DP         = 3f;
    private static final float HIGHLIGHTER_BASE_DP = 12f;
    private static final float ERASER_BASE_DP      = 18f;

    private float sizeScale = 1.0f;          // 0.8 / 1.0 / 1.3
    private int   strokeColor = Color.parseColor("#FFA54A"); // дефолт — оранжевый

    public StylusDrawingView(Context c) { this(c, null); }
    public StylusDrawingView(Context c, AttributeSet a) { this(c, a, 0); }
    public StylusDrawingView(Context c, AttributeSet a, int def) {
        super(c, a, def);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        // важен софт-слой для PorterDuff.Mode.CLEAR
        setLayerType(LAYER_TYPE_SOFTWARE, null);
        applyTool(); // стартуем с PEN
    }

    // --- API для адаптера (цвет/масштаб/инструмент) ---
    public void setTool(Tool t) {
        this.tool = t;
        applyTool();
        invalidate();
    }

    public float getSizeScale() { return sizeScale; }
    public void setSizeScale(float scale) {
        this.sizeScale = Math.max(0.4f, Math.min(2.0f, scale));
        applyTool();
        invalidate();
    }

    public int getStrokeColor() { return strokeColor; }
    public void setStrokeColor(int color) {
        this.strokeColor = color;
        applyTool();
        invalidate();
    }

    private void applyTool() {
        paint.setXfermode(null);
        paint.setAlpha(255);

        switch (tool) {
            case PEN:
                paint.setColor(strokeColor);
                paint.setStrokeWidth(dp(PEN_BASE_DP * sizeScale));
                break;

            case HIGHLIGHTER:
                paint.setColor(strokeColor);
                paint.setAlpha(120); // полупрозрачный
                paint.setStrokeWidth(dp(HIGHLIGHTER_BASE_DP * sizeScale));
                // рисуем поверх существующего (обычное смешивание)
                paint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_OVER));
                break;

            case ERASER:
                paint.setColor(Color.TRANSPARENT);
                paint.setStrokeWidth(dp(ERASER_BASE_DP * sizeScale));
                paint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
                break;
        }
    }

    // итоговая ширина штриха с учётом давления
    private float computeStrokeWidthPx(float pressure) {
        pressure = clamp(pressure, 0.05f, 1.2f);

        switch (tool) {
            case PEN: {
                float base = dp(PEN_BASE_DP * sizeScale);
                // для пера чуть «дышим» от давления
                return lerp(base * 0.7f, base * 1.8f, pressure);
            }
            case HIGHLIGHTER: {
                float base = dp(HIGHLIGHTER_BASE_DP * sizeScale);
                // маркер менее чувствителен
                return lerp(base * 0.85f, base * 1.25f, pressure);
            }
            case ERASER:
            default:
                // ластик фиксированный
                return dp(ERASER_BASE_DP * sizeScale);
        }
    }

    /** создать/установить буфер (при смене страницы или загрузке сохранённого) */
    public void setBaseBitmap(Bitmap bmp, int w, int h) {
        if (buffer != null && !buffer.isRecycled()) buffer.recycle();
        if (bmp != null) {
            buffer = bmp.copy(Bitmap.Config.ARGB_8888, true);
        } else {
            buffer = Bitmap.createBitmap(Math.max(1, w), Math.max(1, h), Bitmap.Config.ARGB_8888);
        }
        bufferCanvas = new Canvas(buffer);
        invalidate();
    }

    public Bitmap getBitmap() { return buffer; }

    // --- drawing ---
    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        if (buffer != null) c.drawBitmap(buffer, 0, 0, null);
        c.drawPath(path, paint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (!drawingEnabled) return false;

        boolean isStylus = hasStylus(e);

        if (stylusOnly && !isStylus) return false;

        ViewParent parent = getParent();
        if (parent != null) parent.requestDisallowInterceptTouchEvent(true);

        float x = e.getX();
        float y = e.getY();

        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                path.reset();
                path.moveTo(x, y);
                lastX = x; lastY = y;

                float p = isStylus ? e.getPressure() : 0.5f;
                paint.setStrokeWidth(computeStrokeWidthPx(p));

                invalidate();
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                int hist = e.getHistorySize();
                for (int i = 0; i < hist; i++) {
                    float hx = e.getHistoricalX(i);
                    float hy = e.getHistoricalY(i);
                    float mx = (lastX + hx) * 0.5f;
                    float my = (lastY + hy) * 0.5f;
                    path.quadTo(lastX, lastY, mx, my);
                    lastX = hx; lastY = hy;
                }
                float mx = (lastX + x) * 0.5f;
                float my = (lastY + y) * 0.5f;
                path.quadTo(lastX, lastY, mx, my);
                lastX = x; lastY = y;

                float p = isStylus ? e.getPressure() : 0.5f;
                paint.setStrokeWidth(computeStrokeWidthPx(p));

                invalidate();
                return true;
            }
            case MotionEvent.ACTION_POINTER_DOWN:
            case MotionEvent.ACTION_POINTER_UP: {
                if (!isStylus && e.getPointerCount() > 1) {
                    if (parent != null) parent.requestDisallowInterceptTouchEvent(false);
                    return false;
                }
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                if (bufferCanvas == null) {
                    if (buffer == null) {
                        buffer = Bitmap.createBitmap(
                                Math.max(1, getWidth()),
                                Math.max(1, getHeight()),
                                Bitmap.Config.ARGB_8888
                        );
                    }
                    bufferCanvas = new Canvas(buffer);
                }
                bufferCanvas.drawPath(path, paint);
                path.reset();
                invalidate();
                return true;
            }
        }
        return super.onTouchEvent(e);
    }

    // --- helpers ---
    private boolean hasStylus(MotionEvent e) {
        for (int i = 0; i < e.getPointerCount(); i++) {
            int tt = e.getToolType(i);
            if (tt == MotionEvent.TOOL_TYPE_STYLUS || tt == MotionEvent.TOOL_TYPE_ERASER) return true;
        }
        return false;
    }

    private static float lerp(float a, float b, float t) { return a + (b - a) * t; }
    private static float clamp(float v, float a, float b) { return Math.max(a, Math.min(b, v)); }
    private float dp(float v) { return v * getResources().getDisplayMetrics().density; }
}
