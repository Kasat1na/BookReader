package com.example.bookreader.adapters;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.util.LruCache;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.example.bookreader.R;
import com.example.bookreader.data.AnnotationStore;
import com.example.bookreader.widgets.StylusDrawingView;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.rendering.PDFRenderer;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;

import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import androidx.core.content.ContextCompat;

public class FlipAdapter extends BaseAdapter {
    private final Context context;
    private final PDFRenderer renderer;
    private final int pageCount;
    private boolean isDrawingMode = false;
    private long firstTapAtMs = 0L;
    private static final int TAP_GAP_MS = 280;       // макс. пауза между тапами
    private static final int TRIPLE_WINDOW_MS = 650; // окно для тройного тапа (с 1-го по 3-й)

    private final LruCache<Integer, Bitmap> pageCache;
    private final ExecutorService backgroundExecutor = Executors.newSingleThreadExecutor();
    private final Object renderLock = new Object();
    private final com.example.bookreader.model.Book currentBook;

    private final int backgroundColor = Color.parseColor("#24170F");
    private final int textColor = Color.parseColor("#CCA88F");

    private final int targetDpi;    // качество битмапа
    private final float userZoomFactor;  // стартовый визуальный зум

    private final ViewGroup flipParent;
    private boolean isPreloadingStarted = false;
    private boolean isBookBookmarked;

    private static final String PREFS = "reader_prefs";
    private static final String KEY_FONT_SIZE_SP = "font_size_sp";

    // БАЗОВЫЕ НАСТРОЙКИ
    private static final float BASE_SP = 18f;

    // масштаб рендера (качество)
    private static final float BASE_RENDER_SCALE = 1.2f;
    private static final float MIN_RENDER_SCALE  = 0.8f;
    private static final float MAX_RENDER_SCALE  = 3.0f;
    private boolean chromeHidden = false;   // скрыт ли UI (top/bottom/tools)
    private long lastTapTimeMs = 0L;
    private int tapCount = 0;
    // стартовый визуальный зум
    private static final float MIN_USER_ZOOM = 0.8f;
    private static final float MAX_USER_ZOOM = 2.5f;
    private boolean toolsPanelVisible = false;
    private com.example.bookreader.widgets.StylusDrawingView.Tool currentTool =
            com.example.bookreader.widgets.StylusDrawingView.Tool.PEN;

    public FlipAdapter(Context context,
                       PDDocument document,
                       ViewGroup flipParent,
                       com.example.bookreader.model.Book currentBook) {

        this.context = context;
        this.renderer = new PDFRenderer(document);
        this.pageCount = document.getNumberOfPages();
        this.flipParent = flipParent;
        this.currentBook = currentBook;

        this.isBookBookmarked = com.example.bookreader.data.BookmarkStore
                .isBookmarked(context, currentBook.getFilePath());

        int sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getInt(KEY_FONT_SIZE_SP, Math.round(BASE_SP));

        this.targetDpi = computeTargetDpi(context, sp);
        // 2) стартовый визуальный зум страницы
        float uz = sp / BASE_SP; // 18sp => 1.0; больше sp — крупнее
        uz = Math.max(MIN_USER_ZOOM, Math.min(MAX_USER_ZOOM, uz));
        this.userZoomFactor = uz;

        int maxKb = (int) (Runtime.getRuntime().maxMemory() / 1024) / 8; // 1/8 heap
        this.pageCache = new LruCache<Integer, Bitmap>(maxKb) {
            @Override protected int sizeOf(Integer key, Bitmap value) {
                return value == null ? 0 : value.getByteCount() / 1024; // считаем реально занятые КБ
            }
        };

// просто лог для контроля
        android.util.DisplayMetrics dm = context.getResources().getDisplayMetrics();
        android.util.Log.d("FlipAdapter", "init: densityDpi=" + dm.densityDpi +
                ", targetDpi=" + targetDpi + ", pageCount=" + pageCount +
                ", userZoom=" + userZoomFactor + ", cacheLimitKb=" + maxKb);

    }
    private static int computeTargetDpi(Context ctx, int fontSp) {
        android.util.DisplayMetrics dm = ctx.getResources().getDisplayMetrics();
        // База — от физического DPI устройства
        float base = Math.max(200, dm.densityDpi * 1.5f); // телефон ~ 360dpi, планшет выше
        // Модификатор от «размера шрифта» (твоя настройка)
        float factor = Math.max(0.8f, Math.min(2.0f, fontSp / BASE_SP));
        // Округляем и ограничиваем
        int dpi = Math.round(base * factor);
        return Math.max(200, Math.min(480, dpi));
    }
    @Override public int getCount() { return pageCount; }
    @Override public Object getItem(int position) { return pageCache.get(position); }
    @Override public long getItemId(int position) { return position; }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        final int pagePos = position;

        // ♻️ используем convertView, чтобы не пересоздавать layout каждый раз
        View pageView = convertView;
        if (pageView == null) {
            pageView = LayoutInflater.from(context).inflate(R.layout.pdf_page, parent, false);
        }

        final StylusDrawingView drawLayer = pageView.findViewById(R.id.drawLayer);
        final com.example.bookreader.widgets.ZoomImageView imageView = pageView.findViewById(R.id.pageImage);

        // ставим тег страницы (важно для асинхронного рендера)
        if (imageView != null) {
            imageView.setTag(pagePos);
            imageView.setScaleType(ImageView.ScaleType.MATRIX);

            Bitmap cached = pageCache.get(pagePos);
            if (cached != null) {
                // есть готовый рендер → сразу показываем
                imageView.setImageBitmap(cached);
                imageView.post(() -> fitAndCenter(imageView, cached));
            } else {
                // даже если convertView реиспользован → очищаем картинку
                imageView.setImageResource(R.drawable.pdf_page_placeholder);
                loadAndDisplayPage(pagePos, imageView);
            }
        }



        final View topBar = pageView.findViewById(R.id.topBar);
        final View bottomBar = pageView.findViewById(R.id.pageProgressLayout);
        final View toolsPanel = pageView.findViewById(R.id.toolsPanel);
        final TextView titleTv = pageView.findViewById(R.id.titleText);

        // --- заголовок ---
        if (titleTv != null) titleTv.setText(resolveDisplayTitle());

        // Разрешаем детям (кнопкам/seekbar) получать события,
// но запрещаем их перехватывать FlipView'у
        final View.OnTouchListener disallowParentIntercept = (v, ev) -> {
            if (ev.getActionMasked() == MotionEvent.ACTION_DOWN
                    || ev.getActionMasked() == MotionEvent.ACTION_MOVE) {
                android.view.ViewParent p = v.getParent();
                if (p != null) p.requestDisallowInterceptTouchEvent(true);
                if (flipParent != null) flipParent.requestDisallowInterceptTouchEvent(true);
            }
            return false; // ВАЖНО: не съедаем — даём детям обработать
        };

        if (topBar != null)    topBar.setOnTouchListener(disallowParentIntercept);
        if (bottomBar != null) bottomBar.setOnTouchListener(disallowParentIntercept);


        // --- стартовая видимость с учётом «чистого режима» ---
        if (topBar != null)    topBar.setVisibility(chromeHidden ? View.GONE : View.VISIBLE);
        if (bottomBar != null) bottomBar.setVisibility(chromeHidden ? View.GONE : View.VISIBLE);
        if (toolsPanel != null) {
            toolsPanel.setVisibility(chromeHidden ? View.GONE : (toolsPanelVisible ? View.VISIBLE : View.GONE));
            toolsPanel.bringToFront();
            toolsPanel.setOnTouchListener((v, e) -> true); // панель сама съедает тачи
        }
        syncActivityUiChrome(chromeHidden);
        // --- слой рисования: заметки всегда видны, рисовать — только при открытой панели ---
        final Runnable applyDrawingMode = () -> {
            if (drawLayer == null) return;
            final boolean enable = toolsPanelVisible && !chromeHidden;
            isDrawingMode = enable;
            drawLayer.setEnabledDrawing(enable);
            drawLayer.setClickable(enable);
            drawLayer.setVisibility(View.VISIBLE);
        };

        final View pvFinal = pageView;
        final Runnable applyDrawingModeFinal = applyDrawingMode;


        // --- слой рисования ---
        if (drawLayer != null) {
            drawLayer.setStylusOnly(false);
            drawLayer.setVisibility(View.VISIBLE);

            // загрузка сохранённых пометок
            pageView.post(() -> {
                Bitmap saved = AnnotationStore.load(context, currentBook.getFilePath(), pagePos);
                int w = drawLayer.getWidth();
                int h = drawLayer.getHeight();
                if ((w <= 0 || h <= 0) && imageView != null) { w = imageView.getWidth(); h = imageView.getHeight(); }
                drawLayer.setBaseBitmap(saved, w, h);
                applyDrawingMode.run();
            });

            // автосейв по отпусканию
            drawLayer.setOnTouchListener((v, ev) -> {
                if (!drawLayer.isDrawingEnabled()) return false;
                if (flipParent != null) flipParent.requestDisallowInterceptTouchEvent(true);
                if (ev.getActionMasked() == MotionEvent.ACTION_UP) {
                    Bitmap bmp = drawLayer.getBitmap();
                    if (bmp != null) AnnotationStore.save(context, currentBook.getFilePath(), pagePos, bmp);
                }
                return false;
            });
        }

        // --- инструменты (кнопки/шторка) ---
        final androidx.appcompat.widget.AppCompatImageButton btnToolPen         = pageView.findViewById(R.id.btnToolPen);
        final androidx.appcompat.widget.AppCompatImageButton btnToolHighlighter = pageView.findViewById(R.id.btnToolHighlighter);
        final androidx.appcompat.widget.AppCompatImageButton btnToolEraser      = pageView.findViewById(R.id.btnToolEraser);
        final View toolsContent = pageView.findViewById(R.id.toolsContent);

        final Runnable applyToolUi = () -> {
            final boolean isPen  = currentTool == StylusDrawingView.Tool.PEN;
            final boolean isHigh = currentTool == StylusDrawingView.Tool.HIGHLIGHTER;
            final boolean isErase= currentTool == StylusDrawingView.Tool.ERASER;

            if (btnToolPen != null)         { btnToolPen.setSelected(isPen);  btnToolPen.setImageResource(isPen ? R.drawable.pen_active : R.drawable.pen); }
            if (btnToolHighlighter != null) { btnToolHighlighter.setSelected(isHigh); btnToolHighlighter.setImageResource(isHigh ? R.drawable.highlighting2 : R.drawable.ihighlighting); }
            if (btnToolEraser != null)      { btnToolEraser.setSelected(isErase); btnToolEraser.setImageResource(isErase ? R.drawable.eraser2 : R.drawable.eraser); }
            if (toolsContent != null) toolsContent.setVisibility((isPen || isHigh) ? View.VISIBLE : View.GONE);
        };

        final View.OnClickListener chooseTool = v -> {
            if (v == btnToolPen) currentTool = StylusDrawingView.Tool.PEN;
            else if (v == btnToolHighlighter) currentTool = StylusDrawingView.Tool.HIGHLIGHTER;
            else if (v == btnToolEraser) currentTool = StylusDrawingView.Tool.ERASER;

            if (drawLayer != null) drawLayer.setTool(currentTool);
            if (toolsPanel != null) toolsPanel.bringToFront();
            applyToolUi.run();
            applyDrawingMode.run();
        };
        if (btnToolPen != null)         btnToolPen.setOnClickListener(chooseTool);
        if (btnToolHighlighter != null) btnToolHighlighter.setOnClickListener(chooseTool);
        if (btnToolEraser != null)      btnToolEraser.setOnClickListener(chooseTool);
        applyToolUi.run();

        // --- пресеты толщины/цвета ---
        final android.widget.ImageButton sizeS = pageView.findViewById(R.id.sizeS);
        final android.widget.ImageButton sizeM = pageView.findViewById(R.id.sizeM);
        final android.widget.ImageButton sizeL = pageView.findViewById(R.id.sizeL);
        final android.widget.ImageButton colorPink = pageView.findViewById(R.id.colorPink);
        final android.widget.ImageButton colorMint = pageView.findViewById(R.id.colorMint);
        final android.widget.ImageButton colorBlue = pageView.findViewById(R.id.colorBlue);

        final Runnable updateSelections = () -> {
            if (drawLayer == null) return;
            final float s = drawLayer.getSizeScale();
            final int c = drawLayer.getStrokeColor();
            if (sizeS != null) sizeS.setSelected(Math.abs(s - 0.8f) < 1e-3);
            if (sizeM != null) sizeM.setSelected(Math.abs(s - 1.0f) < 1e-3);
            if (sizeL != null) sizeL.setSelected(Math.abs(s - 1.3f) < 1e-3);
            if (colorPink != null) colorPink.setSelected(c == 0xFFFFB6C1);
            if (colorMint != null) colorMint.setSelected(c == 0xFF8FF5D2);
            if (colorBlue != null) colorBlue.setSelected(c == 0xFF89B5FF);
        };

        final View.OnClickListener sizeClick = v -> {
            if (drawLayer == null) return;
            if (v == sizeS)      drawLayer.setSizeScale(0.8f);
            else if (v == sizeM) drawLayer.setSizeScale(1.0f);
            else if (v == sizeL) drawLayer.setSizeScale(1.3f);
            updateSelections.run();
        };
        final View.OnClickListener colorClick = v -> {
            if (drawLayer == null) return;
            final int color = (v == colorPink) ? 0xFFFFB6C1 : (v == colorMint) ? 0xFF8FF5D2 : 0xFF89B5FF;
            drawLayer.setStrokeColor(color);
            drawLayer.setTool(currentTool);
            if (toolsPanel != null) toolsPanel.bringToFront();
            applyDrawingMode.run();
            updateSelections.run();
        };
        if (sizeS != null) sizeS.setOnClickListener(sizeClick);
        if (sizeM != null) sizeM.setOnClickListener(sizeClick);
        if (sizeL != null) sizeL.setOnClickListener(sizeClick);
        if (colorPink != null) colorPink.setOnClickListener(colorClick);
        if (colorMint != null) colorMint.setOnClickListener(colorClick);
        if (colorBlue != null) colorBlue.setOnClickListener(colorClick);
        updateSelections.run();

        // --- показать/скрыть панель инструментов по "points" ---
        final ImageView actionPoints = pageView.findViewById(R.id.actionOne);
        if (actionPoints != null && toolsPanel != null) {
            actionPoints.setImageResource(R.drawable.points);
            actionPoints.setOnClickListener(v -> {
                toolsPanelVisible = !toolsPanelVisible;
                if (toolsPanelVisible) toolsPanel.bringToFront();
                toolsPanel.setVisibility(toolsPanelVisible ? View.VISIBLE : View.GONE);
                toolsPanel.setAlpha(toolsPanelVisible ? 0f : 1f);
                toolsPanel.animate().alpha(toolsPanelVisible ? 1f : 0f).setDuration(120).start();
                applyDrawingMode.run();
            });
        }

        // --- клик вне панели — спрятать её (без тройного тапа!) ---
        pageView.setOnTouchListener((v, ev) -> {
            if (toolsPanelVisible
                    && ev.getActionMasked() == MotionEvent.ACTION_DOWN
                    && toolsPanel != null) {
                int[] loc = new int[2];
                toolsPanel.getLocationOnScreen(loc);
                float x = ev.getRawX(), y = ev.getRawY();
                boolean hit = x >= loc[0] && x <= loc[0] + toolsPanel.getWidth()
                        && y >= loc[1] && y <= loc[1] + toolsPanel.getHeight();
                if (!hit) {
                    toolsPanelVisible = false;
                    toolsPanel.setVisibility(View.GONE);
                }
                applyDrawingMode.run();
            }
            return false; // не блокируем перелистывание
        });

        // --- тройной тап и остальная жестовая логика на самом pageImage ---
        if (imageView != null) {
            imageView.setOnTouchListener((v, ev) -> {
                // обработка тройного тапа — первой
                if (ev.getActionMasked() == MotionEvent.ACTION_DOWN && ev.getPointerCount() == 1) {
                    long now = System.currentTimeMillis();
                    if (now - lastTapTimeMs > TAP_GAP_MS) { // новое окно
                        tapCount = 0;
                        firstTapAtMs = now;
                    }
                }
                if (ev.getActionMasked() == MotionEvent.ACTION_UP && ev.getPointerCount() == 1) {
                    long now = System.currentTimeMillis();
                    if (now - lastTapTimeMs <= TAP_GAP_MS) {
                        tapCount++;
                    } else {
                        tapCount = 1;
                        firstTapAtMs = now;
                    }
                    lastTapTimeMs = now;

                    if (tapCount == 3 && (now - firstTapAtMs) <= TRIPLE_WINDOW_MS) {
                        tapCount = 0;
                        // 1) Сброс зума/позиции (вписать)
                        refitPage(imageView);
                        // 2) Переключить UI (панели + системные бары)
                        applyChromeVisibility(pvFinal, !chromeHidden, applyDrawingModeFinal);
                        return true; // съели третий тап
                    }
                }

                // обычные жесты (рисование/зум)
                if (isDrawingMode) {
                    if (flipParent != null) flipParent.requestDisallowInterceptTouchEvent(true);
                    return false;
                } else {
                    boolean blockParent = ev.getPointerCount() >= 2 || imageView.getCurrentScale() > 1.01f;
                    if (flipParent != null) flipParent.requestDisallowInterceptTouchEvent(blockParent);
                    return false;
                }
            });
        }

        // --- закладка ---
        final ImageView actionBookmark = pageView.findViewById(R.id.actionThree);
        if (actionBookmark != null && currentBook != null) {
            actionBookmark.setImageResource(isBookBookmarked ? R.drawable.note2 : R.drawable.note);
            actionBookmark.setOnClickListener(v -> {
                if (isBookBookmarked) {
                    com.example.bookreader.data.BookmarkStore.remove(context, currentBook.getFilePath());
                    isBookBookmarked = false;
                } else {
                    currentBook.setTotalPages(pageCount);
                    com.example.bookreader.data.BookmarkStore.add(context, currentBook);
                    isBookBookmarked = true;
                }
                actionBookmark.setImageResource(isBookBookmarked ? R.drawable.note2 : R.drawable.note);
                notifyDataSetChanged();
            });
        }

        // --- переход на другой экран (как было) ---
        final ImageView actionTwo = pageView.findViewById(R.id.actionTwo);
        if (actionTwo != null) {
            actionTwo.setOnClickListener(v -> {
                if (context instanceof AppCompatActivity) {
                    AppCompatActivity activity = (AppCompatActivity) context;
                    activity.getSupportFragmentManager()
                            .beginTransaction()
                            .replace(R.id.main_container, new com.example.bookreader.fragments.StylusFragment())
                            .addToBackStack(null)
                            .commit();
                }
            });
        }

        // --- прелоад ---
        final int next = pagePos + 2;
        if (next < pageCount && pageCache.get(next) == null) preloadPage(next);
        if (!isPreloadingStarted) { isPreloadingStarted = true; startPreloadingAllPages(); }

        // --- индикаторы страницы (локально, для первого показа) ---
        // --- индикаторы страницы (локально, для первого показа) ---
        final View pv = pageView;
        final int pos = pagePos;

        ((Activity) context).runOnUiThread(() -> {
            final TextView pageText   = pv.findViewById(R.id.pageIndicator);
            final TextView rightPage  = pv.findViewById(R.id.pageRightNumber);
            final android.widget.SeekBar seek = pv.findViewById(R.id.pageSeekBar);

            final int currentPage = pos + 1;

            if (pageText != null)  pageText.setText(currentPage + " / " + pageCount);
            if (rightPage != null) rightPage.setText(String.valueOf(currentPage));

            if (seek != null) {
                seek.setMax(Math.max(0, pageCount - 1));
                seek.setProgress(pos);

                seek.setOnSeekBarChangeListener(null);

                seek.setOnTouchListener((v, ev) -> {
                    android.view.ViewParent p = v.getParent();
                    if (p != null) p.requestDisallowInterceptTouchEvent(true);
                    if (flipParent != null) flipParent.requestDisallowInterceptTouchEvent(true);
                    return false;
                });
            }
        });




        return pageView;
    }




    private String resolveDisplayTitle() {
        String title = (currentBook != null) ? currentBook.getTitle() : null;
        if (title != null && !title.trim().isEmpty()) {
            android.util.Log.d("FlipAdapter", "resolveDisplayTitle: from Book.getTitle() = " + title);
            return title;
        }

        // Падать назад на имя файла из filePath
        String path = (currentBook != null) ? currentBook.getFilePath() : null;
        if (path == null || path.isEmpty()) {
            android.util.Log.w("FlipAdapter", "resolveDisplayTitle: filePath is empty, return 'Unknown'");
            return "Unknown";
        }

        try {
            // Достаём последний сегмент пути
            android.net.Uri uri = android.net.Uri.parse(path);
            String name = uri.getLastPathSegment(); // может быть URL-encoded
            if (name == null) name = path;

            // Декодируем на всякий случай (имена на кириллице и пробелы)
            try {
                name = java.net.URLDecoder.decode(name, "UTF-8");
            } catch (Exception ignore) {}

            // Убираем расширение (.pdf, .djvu)
            int dot = name.lastIndexOf('.');
            if (dot > 0) name = name.substring(0, dot);

            android.util.Log.d("FlipAdapter", "resolveDisplayTitle: from filePath = " + name);
            return name;
        } catch (Throwable t) {
            android.util.Log.e("FlipAdapter", "resolveDisplayTitle failed", t);
            return "Unknown";
        }
    }
    private void refitPage(final com.example.bookreader.widgets.ZoomImageView iv) {
        if (iv == null) return;

        Bitmap bmp = null;

        // пробуем из кэша по tag
        Object tag = iv.getTag();
        if (tag instanceof Integer) {
            bmp = pageCache.get((Integer) tag);
        }

        // если нет — из drawable
        if (bmp == null) {
            Drawable d = iv.getDrawable();
            if (d instanceof BitmapDrawable) {
                bmp = ((BitmapDrawable) d).getBitmap();
            }
        }

        // делаем финальную копию для лямбды/Runnable
        final Bitmap bmpFinal = bmp;
        if (bmpFinal != null) {
            // вариант 1: с лямбдой
            iv.post(() -> fitAndCenter(iv, bmpFinal));

            // либо вариант 2: без лямбды, если IDE всё ещё ворчит
            // iv.post(new Runnable() {
            //     @Override public void run() {
            //         fitAndCenter(iv, bmpFinal);
            //     }
            // });
        }
    }
    // ДОБАВЬТЕ в FlipAdapter:
    private void syncActivityUiChrome(boolean hide) {
        if (context instanceof com.example.bookreader.activities.MainActivity) {
            ((com.example.bookreader.activities.MainActivity) context)
                    .showBottomNavigation(!hide); // прячем/показываем нижнее меню Activity
        }
    }
    // ДОБАВЬТЕ в FlipAdapter (необязательно public):
    private void applyChromeToVisiblePages(boolean hide) {
        if (flipParent == null) return;
        for (int i = 0; i < flipParent.getChildCount(); i++) {
            View child = flipParent.getChildAt(i);
            if (child == null) continue;
            View tb = child.findViewById(R.id.topBar);
            View bb = child.findViewById(R.id.pageProgressLayout);
            View tp = child.findViewById(R.id.toolsPanel);

            if (tb != null) tb.setVisibility(hide ? View.GONE : View.VISIBLE);
            if (bb != null) bb.setVisibility(hide ? View.GONE : View.VISIBLE);
            if (tp != null) tp.setVisibility(hide ? View.GONE : (toolsPanelVisible ? View.VISIBLE : View.GONE));
        }
    }

    private void fitAndCenter(com.example.bookreader.widgets.ZoomImageView iv, Bitmap bmp) {
        int vw = iv.getWidth();
        int vh = iv.getHeight();
        if (vw == 0 || vh == 0 || bmp == null) return;

        float bw = bmp.getWidth();
        float bh = bmp.getHeight();

        float baseScale = Math.min(vw / bw, vh / bh);
        float scale = baseScale * userZoomFactor;

        float dx = (vw - bw * scale) * 0.5f;
        float dy = (vh - bh * scale) * 0.5f;

        android.graphics.Matrix m = new android.graphics.Matrix();
        m.setScale(scale, scale);
        m.postTranslate(dx, dy);
        iv.setImageMatrix(m);
    }

    private void loadAndDisplayPage(int position, ImageView imageView) {
        new Thread(() -> {
            try {
                long t0 = System.currentTimeMillis();
                Bitmap bitmap;
                synchronized (renderLock) {
                    bitmap = renderer.renderImageWithDPI(position, targetDpi);
                }
                long t1 = System.currentTimeMillis();
                android.util.Log.d("FlipAdapter", "render ok p=" + position + " dpi=" + targetDpi +
                        " time=" + (t1 - t0) + "ms size=" + bitmap.getWidth() + "x" + bitmap.getHeight());

                Bitmap recolored = recolorPdfPage(bitmap, backgroundColor, textColor);
                pageCache.put(position, recolored);

                ((Activity) context).runOnUiThread(() -> {
                    // всегда пробуем применить, даже если convertView переиспользован
                    Object tag = imageView.getTag();
                    Integer tagPos = (tag instanceof Integer) ? (Integer) tag : null;

                    if (tagPos != null && tagPos == position) {
                        imageView.setImageBitmap(recolored);
                        imageView.post(() ->
                                fitAndCenter((com.example.bookreader.widgets.ZoomImageView) imageView, recolored)
                        );
                    } else {
                        android.util.Log.w("FlipAdapter", "tag mismatch, skip apply pos=" + position);
                    }


                });
            } catch (Throwable t) {
                android.util.Log.e("FlipAdapter", "loadAndDisplayPage failed p=" + position, t);
            }
        }).start();
    }


    private void setImmersive(boolean enable) {
        if (!(context instanceof Activity)) return;
        Activity a = (Activity) context;
        try {
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                android.view.WindowInsetsController c = a.getWindow().getInsetsController();
                if (c != null) {
                    if (enable) {
                        c.hide(android.view.WindowInsets.Type.statusBars()
                                | android.view.WindowInsets.Type.navigationBars());
                        c.setSystemBarsBehavior(
                                android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                        );
                    } else {
                        c.show(android.view.WindowInsets.Type.statusBars()
                                | android.view.WindowInsets.Type.navigationBars());
                    }
                }
            } else {
                View decor = a.getWindow().getDecorView();
                int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;
                decor.setSystemUiVisibility(enable ? flags : View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
            }
        } catch (Throwable ignore) { /* безопасно молчим */ }
    }

    /** Показать/скрыть хром (панели) на конкретном pageView и синхронизировать режим рисования */

    private void applyChromeVisibility(View pageView, boolean hide, Runnable applyDrawingMode) {
        chromeHidden = hide;

        View topBar = pageView.findViewById(R.id.topBar);
        View bottomBar = pageView.findViewById(R.id.pageProgressLayout);
        View toolsPanel = pageView.findViewById(R.id.toolsPanel);

        if (hide) {
            toolsPanelVisible = false;
            if (toolsPanel != null) toolsPanel.setVisibility(View.GONE);
        } else {
            if (toolsPanel != null) toolsPanel.setVisibility(toolsPanelVisible ? View.VISIBLE : View.GONE);
        }

        if (topBar != null)    topBar.setVisibility(hide ? View.GONE : View.VISIBLE);
        if (bottomBar != null) bottomBar.setVisibility(hide ? View.GONE : View.VISIBLE);

        if (applyDrawingMode != null) applyDrawingMode.run();

        setImmersive(hide);
        syncActivityUiChrome(hide);
        applyChromeToVisiblePages(hide);

        // ❌ НЕ вызываем notifyDataSetChanged() — это и даёт мигание
    }


    private void preloadPage(int position) {
        backgroundExecutor.execute(() -> {
            if (pageCache.get(position) != null) {
                android.util.Log.d("FlipAdapter", "preload skip (cached) p=" + position);
                return;
            }
            try {
                long t0 = System.currentTimeMillis();
                Bitmap bitmap;
                synchronized (renderLock) {
                    bitmap = renderer.renderImageWithDPI(position, targetDpi);
                }
                long t1 = System.currentTimeMillis();
                android.util.Log.d("FlipAdapter", "preload render ok p=" + position +
                        " time=" + (t1 - t0) + "ms size=" + bitmap.getWidth() + "x" + bitmap.getHeight());

                Bitmap recolored = recolorPdfPage(bitmap, backgroundColor, textColor);
                pageCache.put(position, recolored);
            } catch (Throwable t) { // ВАЖНО
                android.util.Log.e("FlipAdapter", "preload failed p=" + position, t);
            }
        });
    }


    private void startPreloadingAllPages() {
        backgroundExecutor.execute(() -> {
            for (int i = 0; i < pageCount; i++) {
                if (pageCache.get(i) == null) {
                    preloadPage(i);
                }
                try {
                    Thread.sleep(150);
                } catch (InterruptedException ignored) {}
            }
        });
    }

    private Bitmap recolorPdfPage(Bitmap original, int backgroundColor, int textColor) {
        final String TAG = "FlipAdapter";
        if (original == null) return null;

        int width = original.getWidth();
        int height = original.getHeight();

        // компактный формат: вдвое меньше памяти
        Bitmap result;
        try {
            result = Bitmap.createBitmap(width, height, Bitmap.Config.RGB_565);
            result.setHasAlpha(false);
        } catch (OutOfMemoryError oom) {
            android.util.Log.e(TAG, "recolor: OOM on create result, return original", oom);
            return original;
        }

        // работаем полосами ~4 МБ
        final int maxBufferBytes = 4 * 1024 * 1024;
        int rowsPerStrip = Math.max(1, maxBufferBytes / (width * 4));
        rowsPerStrip = Math.min(rowsPerStrip, 1024);

        int[] buf = null;

        // распакуем цвета один раз
        final int ta = Color.alpha(textColor), tr = Color.red(textColor),
                tg = Color.green(textColor), tb = Color.blue(textColor);
        final int ba = Color.alpha(backgroundColor), br = Color.red(backgroundColor),
                bg = Color.green(backgroundColor), bb = Color.blue(backgroundColor);

        try {
            for (int y = 0; y < height; y += rowsPerStrip) {
                int rows = Math.min(rowsPerStrip, height - y);
                int count = width * rows;
                if (buf == null || buf.length != count) buf = new int[count];

                original.getPixels(buf, 0, width, 0, y, width, rows);

                for (int i = 0; i < count; i++) {
                    int c = buf[i];
                    int r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
                    int brightness = (r + g + b) / 3;
                    buf[i] = (brightness < 128)
                            ? (ta << 24) | (tr << 16) | (tg << 8) | tb
                            : (ba << 24) | (br << 16) | (bg << 8) | bb;
                }
                result.setPixels(buf, 0, width, 0, y, width, rows);
            }
            return result;
        } catch (OutOfMemoryError oom) {
            android.util.Log.e(TAG, "recolor: OOM during processing, return original", oom);
            try { result.recycle(); } catch (Throwable ignored) {}
            return original;
        } catch (Throwable t) {
            android.util.Log.e(TAG, "recolor: failed, return original", t);
            try { result.recycle(); } catch (Throwable ignored) {}
            return original;
        }
    }

}
