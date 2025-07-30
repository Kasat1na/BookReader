package com.example.bookreader.model;

import java.io.Serializable;

public class Book implements Serializable {

    private String title;
    private String filePath;
    private int currentPage = 0;
    private int totalPages = 0;

    public Book(String title, String filePath) {
        this.title = title;
        this.filePath = filePath;
    }
    public int getCurrentPage() { return currentPage; }
    public void setCurrentPage(int currentPage) { this.currentPage = currentPage; }

    public int getTotalPages() { return totalPages; }
    public void setTotalPages(int totalPages) { this.totalPages = totalPages; }

    public int getProgressPercent() {
        return totalPages == 0 ? 0 : (int) ((currentPage / (float) totalPages) * 100);
    }

    // Геттеры
    public String getTitle() {
        return title;
    }

    public String getFilePath() {
        return filePath;
    }

    // Сеттеры
    public void setTitle(String title) {
        this.title = title;
    }

    public void setFilePath(String filePath) {
        this.filePath = filePath;
    }
}
