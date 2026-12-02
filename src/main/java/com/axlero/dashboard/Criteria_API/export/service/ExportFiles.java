package com.axlero.dashboard.Criteria_API.export.service;

import com.axlero.dashboard.Criteria_API.export.enums.ExportFormat;

/** File names for downloads: only letters, digits, dot, dash and underscore survive, so the header cannot be broken. */
public final class ExportFiles {

    private ExportFiles() {
    }

    public static String fileName(String title, ExportFormat format) {
        String base = title == null ? "" : title.trim().replaceAll("[^A-Za-z0-9._-]+", "-").replaceAll("^[-._]+|[-._]+$", "");
        if (base.length() > 60) {
            base = base.substring(0, 60);
        }
        if (base.isEmpty()) {
            base = "widget";
        }
        return base + "." + format.extension();
    }
}
