package com.axlero.dashboard.Criteria_API.export.enums;

/** openapi: format = CSV | XLSX (exact, upper case). */
public enum ExportFormat {
    CSV("text/csv", "csv"),
    XLSX("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "xlsx");

    private final String contentType;
    private final String extension;

    ExportFormat(String contentType, String extension) {
        this.contentType = contentType;
        this.extension = extension;
    }

    public String contentType() {
        return contentType;
    }

    public String extension() {
        return extension;
    }

    /** null for anything that is not exactly CSV or XLSX. */
    public static ExportFormat parse(String text) {
        if ("CSV".equals(text)) {
            return CSV;
        }
        if ("XLSX".equals(text)) {
            return XLSX;
        }
        return null;
    }
}
