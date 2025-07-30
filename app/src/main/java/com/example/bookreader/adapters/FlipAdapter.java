package com.example.bookreader.adapters;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.util.LruCache;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.example.bookreader.R;
import com.example.bookreader.fragments.StylusFragment;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.rendering.PDFRenderer;

import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class FlipAdapter extends BaseAdapter {
    private final Context context;
    private final PDFRenderer renderer;
    private final int pageCount;

    private final LruCache<Integer, Bitmap> pageCache;
    private final ExecutorService backgroundExecutor = Executors.newSingleThreadExecutor(); // предзагрузка
    private final Object renderLock = new Object(); // защита рендера

    private final int backgroundColor = Color.parseColor("#24170F");
    private final int textColor = Color.parseColor("#CCA88F");
    private final float renderScale;
    private final ViewGroup flipParent;
    private boolean isPreloadingStarted = false;

    public FlipAdapter(Context context, PDDocument document, float renderScale, ViewGroup flipParent) {
        this.context = context;
        this.renderer = new PDFRenderer(document);
        this.pageCount = document.getNumberOfPages();
        this.renderScale = renderScale;

        int maxMemory = (int) (Runtime.getRuntime().maxMemory() / 1024);
        int cacheSize = maxMemory / 8;
        this.pageCache = new LruCache<>(cacheSize);

        this.flipParent = flipParent; // <-- вот это было неинициализировано
    }



    @Override
    public int getCount() {
        return pageCount;
    }

    @Override
    public Object getItem(int position) {
        return pageCache.get(position);
    }

    @Override
    public long getItemId(int position) {
        return position;
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        View pageView = LayoutInflater.from(context).inflate(R.layout.pdf_page, parent, false);

        // Верх/низ – "съедают" события, чтобы не триггерить перелистывание/зум страницы
        View topBar = pageView.findViewById(R.id.topBar);
        View bottomBar = pageView.findViewById(R.id.pageProgressLayout);
        View.OnTouchListener eatAll = (v, e) -> true;
        if (topBar != null) topBar.setOnTouchListener(eatAll);
        if (bottomBar != null) bottomBar.setOnTouchListener(eatAll);

        // Страница — ZoomImageView
        com.example.bookreader.widgets.ZoomImageView imageView = pageView.findViewById(R.id.pageImage);
        imageView.setImageResource(R.drawable.pdf_page_placeholder);
        imageView.setScaleType(ImageView.ScaleType.MATRIX); // важно для матрицы
        imageView.setTag(position);

        // Блокируем перехват родителем (листалкой) при пинче/зуме/скролле
        imageView.setOnTouchListener((v, ev) -> {
            boolean blockParent = ev.getPointerCount() >= 2 || imageView.getCurrentScale() > 1.01f;
            if (flipParent != null) flipParent.requestDisallowInterceptTouchEvent(blockParent);
            return false; // события идут в ZoomImageView (он зумит/панит)
        });

        // Пытаемся взять из кэша
        Bitmap cached = pageCache.get(position);
        if (cached != null) {
            imageView.setImageBitmap(cached);
            // Центрируем bitmap в видимой области (после layout)
            imageView.post(() -> fitAndCenter(imageView, cached));
        } else {
            loadAndDisplayPage(position, imageView); // подгрузится асинхронно и сам установится
        }

        // Предзагрузка следующей (через 2 страницы — меньше конфликтов)
        int next = position + 2;
        if (next < pageCount && pageCache.get(next) == null) {
            preloadPage(next);
        }

        // Запускаем единожды фоновую предзагрузку
        if (!isPreloadingStarted) {
            isPreloadingStarted = true;
            startPreloadingAllPages();
        }
        ImageView actionTwo = pageView.findViewById(R.id.actionTwo);
        if (actionTwo != null) {
            actionTwo.setOnClickListener(v -> {
                if (context instanceof AppCompatActivity) {
                    AppCompatActivity activity = (AppCompatActivity) context;
                    activity.getSupportFragmentManager()
                            .beginTransaction()
                            .replace(R.id.main_container, new StylusFragment()) // fragment_container — id контейнера в activity
                            .addToBackStack(null)
                            .commit();
                }
            });
        }
        // Обновление UI прогресса
        ((Activity) context).runOnUiThread(() -> {
            TextView pageText = pageView.findViewById(R.id.pageIndicator);
            TextView rightPage = pageView.findViewById(R.id.pageRightNumber);
            ProgressBar progressBar = pageView.findViewById(R.id.pageProgressBar);

            int currentPage = position + 1;

            if (pageText != null) {
                pageText.setText("Страница " + currentPage + " из " + pageCount);
            }
            if (rightPage != null) {
                rightPage.setText(String.valueOf(currentPage));
            }
            if (progressBar != null) {
                int progressPercent = (int) ((currentPage / (float) pageCount) * 100);
                progressBar.setProgress(progressPercent);
            }
        });

        return pageView;
    }
    private void fitAndCenter(com.example.bookreader.widgets.ZoomImageView iv, Bitmap bmp) {
        int vw = iv.getWidth();
        int vh = iv.getHeight();
        if (vw == 0 || vh == 0 || bmp == null) return;

        float bw = bmp.getWidth();
        float bh = bmp.getHeight();

        // Масштаб так, чтобы влезло по обеим сторонам
        float scale = Math.min(vw / bw, vh / bh);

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
                Bitmap bitmap;
                synchronized (renderLock) {
                    bitmap = renderer.renderImage(position, renderScale);
                }
                Bitmap recolored = recolorPdfPage(bitmap, backgroundColor, textColor);
                pageCache.put(position, recolored);

                ((Activity) context).runOnUiThread(() -> {
                    if ((int) imageView.getTag() == position) {
                        imageView.setImageBitmap(recolored);
                    }
                });
            } catch (IOException e) {
                e.printStackTrace();
            }
        }).start();
    }


    private void preloadPage(int position) {
        backgroundExecutor.execute(() -> {
            if (pageCache.get(position) != null) return;
            try {
                Bitmap bitmap;
                synchronized (renderLock) {
                    bitmap = renderer.renderImage(position, 2.0f);
                }
                Bitmap recolored = recolorPdfPage(bitmap, backgroundColor, textColor);
                pageCache.put(position, recolored);
            } catch (IOException e) {
                e.printStackTrace();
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
                    Thread.sleep(150); // мягкая задержка, чтобы не грузить CPU
                } catch (InterruptedException ignored) {}
            }
        });
    }

    private Bitmap recolorPdfPage(Bitmap original, int backgroundColor, int textColor) {
        Bitmap result = Bitmap.createBitmap(original.getWidth(), original.getHeight(), Bitmap.Config.ARGB_8888);
        int width = original.getWidth();
        int height = original.getHeight();

        int[] pixels = new int[width * height];
        original.getPixels(pixels, 0, width, 0, 0, width, height);

        for (int i = 0; i < pixels.length; i++) {
            int color = pixels[i];
            int alpha = Color.alpha(color);
            int r = Color.red(color);
            int g = Color.green(color);
            int b = Color.blue(color);

            int brightness = (r + g + b) / 3;

            if (brightness < 128) {
                pixels[i] = Color.argb(alpha, Color.red(textColor), Color.green(textColor), Color.blue(textColor));
            } else {
                pixels[i] = Color.argb(alpha, Color.red(backgroundColor), Color.green(backgroundColor), Color.blue(backgroundColor));
            }
        }

        result.setPixels(pixels, 0, width, 0, 0, width, height);
        return result;
    }
}
