package com.example.bookreader;

public class DjVuConverter {
    static {
        System.loadLibrary("native-lib");
    }
    public native String[] nativeRenderPages(String inputPath, String outputDir);
}
