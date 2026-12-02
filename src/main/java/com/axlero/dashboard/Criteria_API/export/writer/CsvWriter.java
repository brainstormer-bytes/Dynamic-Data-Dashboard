package com.axlero.dashboard.Criteria_API.export.writer;

import com.axlero.dashboard.Criteria_API.metric.dto.MetricPoint;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * RFC 4180 CSV: "label header,value" then one line per point. Cells with a comma, quote or line break are quoted.
 * CSV-injection guard: a LABEL (text that came from table data) starting with = + - @ tab or CR gets a leading apostrophe,
 * so a spreadsheet shows it as text instead of running it as a formula. Values are numbers and are written as plain numbers.
 */
public final class CsvWriter {

    private CsvWriter() {
    }

    public static byte[] write(String labelHeader, List<MetricPoint> points) {
        StringBuilder out = new StringBuilder();
        out.append(cell(labelHeader, false)).append(",value\n");
        for (MetricPoint point : points) {
            out.append(cell(point.label(), true)).append(',').append(point.value().toPlainString()).append('\n');
        }
        return out.toString().getBytes(StandardCharsets.UTF_8);
    }

    static String cell(String text, boolean guardFormula) {
        String value = text == null ? "" : text;
        if (guardFormula && !value.isEmpty() && "=+-@\t\r".indexOf(value.charAt(0)) >= 0) {
            value = "'" + value;
        }
        boolean quote = value.indexOf(',') >= 0 || value.indexOf('"') >= 0 || value.indexOf('\n') >= 0 || value.indexOf('\r') >= 0;
        return quote ? "\"" + value.replace("\"", "\"\"") + "\"" : value;
    }
}
