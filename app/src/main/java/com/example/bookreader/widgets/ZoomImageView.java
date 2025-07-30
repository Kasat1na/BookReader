// com/example/bookreader/widgets/ZoomImageView.java
package com.example.bookreader.widgets;

import android.content.Context;
import android.graphics.Matrix;
import android.graphics.PointF;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;

import androidx.appcompat.widget.AppCompatImageView;

public class ZoomImageView extends AppCompatImageView {

    private final Matrix matrix = new Matrix();
    private final float[] values = new float[9];

    private ScaleGestureDetector scaleDetector;
    private GestureDetector gestureDetector;

    private float minScale = 1f;
    private float maxScale = 3f;
    private float currentScale = 1f;

    private final PointF last = new PointF();
    private boolean isDragging = false;

    // Порог для старта drag, чтобы не было дерганий
    private final float dragSlop = 6f;
    private float accumulatedDrag = 0f;

    // Запоминаем размер view, чтобы корректно центрировать
    private int viewW = 0, viewH = 0;

    public ZoomImageView(Context context) { super(context); init(context); }
    public ZoomImageView(Context context, AttributeSet attrs) { super(context, attrs); init(context); }
    public ZoomImageView(Context context, AttributeSet attrs, int defStyle) { super(context, attrs, defStyle); init(context); }

    private void init(Context ctx) {
        setScaleType(ScaleType.MATRIX);
        setImageMatrix(matrix);

        scaleDetector = new ScaleGestureDetector(ctx, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScaleBegin(ScaleGestureDetector detector) {
                // Пока зумим — запрещаем родителю перехватывать (чтобы не листалось)
                requestParentDisallowIntercept(true);
                return true;
            }

            @Override public boolean onScale(ScaleGestureDetector detector) {
                float scaleFactor = detector.getScaleFactor();
                float target = clamp(currentScale * scaleFactor, minScale, maxScale);
                scaleFactor = target / currentScale;

                matrix.postScale(scaleFactor, scaleFactor, detector.getFocusX(), detector.getFocusY());
                currentScale = target;

                fixTranslation(); // не даём картинке убегать
                setImageMatrix(matrix);
                return true;
            }

            @Override public void onScaleEnd(ScaleGestureDetector detector) {
                // Если остались зумнутыми — продолжаем блокировать родителя при drag
                // Если вернулись к 1f — можно снова отдавать свайпы листалке
                requestParentDisallowIntercept(currentScale > 1f);
            }
        });

        gestureDetector = new GestureDetector(ctx, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDoubleTap(MotionEvent e) {
                float target = currentScale < 2f ? 2f : 1f;
                float factor = target / currentScale;
                matrix.postScale(factor, factor, e.getX(), e.getY());
                currentScale = target;
                centerOrClamp();
                setImageMatrix(matrix);
                // Если зум > 1 — блокируем перелистывание у родителя
                requestParentDisallowIntercept(currentScale > 1f);
                return true;
            }
        });
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        viewW = w;
        viewH = h;
        // При смене размеров — вписать и центрировать заново
        fitToCenter();
    }

    @Override
    public void setImageDrawable(Drawable drawable) {
        super.setImageDrawable(drawable);
        // Как только картинка появилась — вписываем и центрируем
        post(this::fitToCenter);
    }

    private void fitToCenter() {
        Drawable d = getDrawable();
        if (d == null || viewW == 0 || viewH == 0) return;

        matrix.reset();

        int dw = d.getIntrinsicWidth();
        int dh = d.getIntrinsicHeight();

        // Вписать по обоим измерениям (fit center)
        float scale = Math.min((float) viewW / dw, (float) viewH / dh);
        currentScale = 1f; // базовый уровень считаем как 1f — матрицу умножим, а minScale=1f
        matrix.postScale(scale, scale);

        // Центрировать
        float tx = (viewW - dw * scale) / 2f;
        float ty = (viewH - dh * scale) / 2f;
        matrix.postTranslate(tx, ty);

        // Обновить матрицу
        setImageMatrix(matrix);

        // Чтобы логика minScale=1f работала, перенормируем:
        // Устанавливаем matrix так, что это и есть наш "единичный" масштаб,
        // то есть сохраняем полученный scale/translate как base и сбрасываем currentScale.
        // Проще: оставляем как есть, но считаем currentScale=1f (дальше увеличиваем от этого состояния).
        currentScale = 1f;
    }

    private void centerOrClamp() {
        // Если картинка меньше контейнера — центрируем
        // Если больше — ограничиваем от выхода за края
        fixTranslation();
        setImageMatrix(matrix);
    }

    private void fixTranslation() {
        RectF rect = getImageRect();
        if (rect == null) return;

        float dx = 0, dy = 0;

        // По X
        if (rect.width() <= viewW) {
            dx = (viewW - rect.width()) / 2f - rect.left;
        } else {
            if (rect.left > 0) dx = -rect.left;
            if (rect.right < viewW) dx = viewW - rect.right;
        }

        // По Y
        if (rect.height() <= viewH) {
            dy = (viewH - rect.height()) / 2f - rect.top;
        } else {
            if (rect.top > 0) dy = -rect.top;
            if (rect.bottom < viewH) dy = viewH - rect.bottom;
        }

        matrix.postTranslate(dx, dy);
    }

    private RectF getImageRect() {
        Drawable d = getDrawable();
        if (d == null) return null;
        RectF rect = new RectF(0, 0, d.getIntrinsicWidth(), d.getIntrinsicHeight());
        Matrix m = new Matrix(matrix);
        m.mapRect(rect);
        return rect;
    }
    public float getCurrentScale() {
        // Мы ведём currentScale вручную (относительно базовой матрицы), его и возвращаем
        return currentScale;
    }
    public void setBaseMatrix(Matrix base) {
        if (base == null) return;
        this.matrix.set(base);
        this.currentScale = 1f;
        setImageMatrix(this.matrix);
        fixTranslation();
    }
    @Override
    public boolean onTouchEvent(MotionEvent event) {

        scaleDetector.onTouchEvent(event);
        gestureDetector.onTouchEvent(event);

        final int action = event.getActionMasked();

        if (action == MotionEvent.ACTION_DOWN) {
            accumulatedDrag = 0f;
            last.set(event.getX(), event.getY());
            // если уже зум >1 — сразу запрещаем родителю перехватывать
            requestParentDisallowIntercept(currentScale > 1f);
        }

        if (!scaleDetector.isInProgress()) {
            switch (action) {
                case MotionEvent.ACTION_MOVE: {
                    float dx = event.getX() - last.x;
                    float dy = event.getY() - last.y;
                    float dist = (float) Math.hypot(dx, dy);

                    // Запускаем реальный drag только после небольшого порога
                    if (!isDragging) {
                        accumulatedDrag += dist;
                        if (accumulatedDrag > dragSlop) {
                            isDragging = true;
                            requestParentDisallowIntercept(currentScale > 1f); // тоже блокируем листалку
                        }
                    }

                    if (isDragging && currentScale > 1f) {
                        matrix.postTranslate(dx, dy);
                        fixTranslation();
                        setImageMatrix(matrix);
                        last.set(event.getX(), event.getY());
                    }

                    break;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    isDragging = false;
                    // если масштаб 1 — отдаём свайпы родителю снова
                    requestParentDisallowIntercept(false);
                    break;
            }
        } else {
            // Пока pinch идёт — не даём родителю листать
            requestParentDisallowIntercept(true);
        }

        return true;
    }


    private void requestParentDisallowIntercept(boolean disallow) {
        if (getParent() != null) {
            getParent().requestDisallowInterceptTouchEvent(disallow);
        }
    }

    private float clamp(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }

    public void resetZoom() {
        fitToCenter();
    }
}
