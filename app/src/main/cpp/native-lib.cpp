#include <jni.h>
#include <string>
#include "libdjvu/ddjvuapi.h"
#include <android/log.h>
#include "stb/stb_image_write.h"

#define STB_IMAGE_WRITE_IMPLEMENTATION
#include "stb/stb_image_write.h"

extern "C" JNIEXPORT jobjectArray JNICALL
Java_com_example_bookreader_DjVuConverter_nativeRenderPages(JNIEnv *env, jobject /* this */, jstring inputPath, jstring outputDir) {
    const char *input = env->GetStringUTFChars(inputPath, nullptr);
    const char *output = env->GetStringUTFChars(outputDir, nullptr);

    ddjvu_context_t *ctx = ddjvu_context_create("djvu_converter");
    if (!ctx) {
        env->ReleaseStringUTFChars(inputPath, input);
        env->ReleaseStringUTFChars(outputDir, output);
        return nullptr;
    }

    // Обработка ошибок
    ddjvu_message_t *msg;
    while ((msg = ddjvu_message_peek(ctx))) {
        if (msg->m_any.tag == DDJVU_ERROR) {
            __android_log_print(ANDROID_LOG_ERROR, "DJVU", "Ошибка: %s", msg->m_error.message);
        }
        ddjvu_message_pop(ctx);
    }

    ddjvu_document_t *doc = ddjvu_document_create_by_filename(ctx, input, 1);
    if (!doc) {
        ddjvu_context_release(ctx);
        env->ReleaseStringUTFChars(inputPath, input);
        env->ReleaseStringUTFChars(outputDir, output);
        return nullptr;
    }

    while (!ddjvu_document_decoding_done(doc)) {
        // Ожидание завершения декодирования
    }

    if (ddjvu_document_decoding_error(doc)) {
        ddjvu_document_release(doc);
        ddjvu_context_release(ctx);
        env->ReleaseStringUTFChars(inputPath, input);
        env->ReleaseStringUTFChars(outputDir, output);
        return nullptr;
    }

    int page_count = ddjvu_document_get_pagenum(doc);
    if (page_count <= 0) {
        ddjvu_document_release(doc);
        ddjvu_context_release(ctx);
        env->ReleaseStringUTFChars(inputPath, input);
        env->ReleaseStringUTFChars(outputDir, output);
        return nullptr;
    }

    jobjectArray result = env->NewObjectArray(page_count, env->FindClass("java/lang/String"), env->NewStringUTF(""));
    for (int i = 0; i < page_count; ++i) {
        ddjvu_page_t *page = ddjvu_page_create_by_pageno(doc, i);
        if (!page) continue;

        while (!ddjvu_page_decoding_done(page)) {
            // Обработка сообщений
        }

        if (ddjvu_page_decoding_error(page)) {
            ddjvu_page_release(page);
            continue;
        }

        // Получение размеров страницы
        int width = ddjvu_page_get_width(page);
        int height = ddjvu_page_get_height(page);
        ddjvu_rect_t page_rect = {
                0, 0,
                static_cast<unsigned int>(width),
                static_cast<unsigned int>(height)
        };

        // Рендеринг в битмап
        char *buffer = new char[width * height * 3];
        ddjvu_format_t *format = ddjvu_format_create(DDJVU_FORMAT_RGB24, 0, nullptr);
        ddjvu_page_render(page, DDJVU_RENDER_COLOR, &page_rect, &page_rect, format, width * 3, buffer);

        // Сохранение в PNG
        std::string imagePath = std::string(output) + "/page_" + std::to_string(i) + ".png";

        // Переворот изображения
        int row_size = width * 3; // 3 байта на пиксель (RGB)
        char *flipped_buffer = new char[width * height * 3];
        for (int y = 0; y < height; ++y) {
            memcpy(flipped_buffer + (height - y - 1) * row_size, buffer + y * row_size, row_size);
        }

        stbi_write_png(imagePath.c_str(), width, height, 3, flipped_buffer, width * 3);
        delete[] flipped_buffer;

        env->SetObjectArrayElement(result, i, env->NewStringUTF(imagePath.c_str()));
        delete[] buffer;
        ddjvu_format_release(format);
        ddjvu_page_release(page);
    }

    ddjvu_document_release(doc);
    ddjvu_context_release(ctx);
    env->ReleaseStringUTFChars(inputPath, input);
    env->ReleaseStringUTFChars(outputDir, output);
    return result;
}