package community.common.csv;

import org.apache.commons.csv.CSVRecord;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Locale;

public final class CsvValueParser {
    private static final DateTimeFormatter DEFAULT_DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private CsvValueParser() {
    }

    public static String getString(CSVRecord row, String column) {
        if (!row.isMapped(column)) {
            return null;
        }
        String value = row.get(column);
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    public static Integer getInt(CSVRecord row, String column) {
        String value = getString(row, column);
        if (!StringUtils.hasText(value)) {
            return null;
        }
        try {
            return Integer.parseInt(value.replace(",", ""));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static Double getDouble(CSVRecord row, String column) {
        String value = getString(row, column);
        if (!StringUtils.hasText(value)) {
            return null;
        }
        try {
            return Double.parseDouble(value);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static LocalDate getDate(CSVRecord row, String column) {
        String value = getString(row, column);
        if (!StringUtils.hasText(value)) {
            return null;
        }
        try {
            return LocalDate.parse(value, DEFAULT_DATE_FORMATTER);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    public static String normalizeYn(String yn) {
        if (!StringUtils.hasText(yn)) {
            return null;
        }
        String normalized = yn.trim().toUpperCase(Locale.ROOT);
        if ("Y".equals(normalized) || "N".equals(normalized)) {
            return normalized;
        }
        return null;
    }
}
