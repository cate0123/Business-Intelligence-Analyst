package com.example.bi.model;

import java.sql.Date;
import java.time.LocalDate;
import java.util.List;

/**
 * Filters shared by every dashboard endpoint. Spring binds it from the query string
 * (?from=2025-01-01&to=2025-12-31&region=Europe&category=Sports&search=chair).
 * Every field is optional.
 */
public record SalesFilter(LocalDate from, LocalDate to, String region, String category, String search) {

    /** Base join used by all analytical queries. */
    public static final String JOINS =
            " FROM sales s"
            + " JOIN customers c ON c.id = s.customer_id"
            + " JOIN products p ON p.id = s.product_id";

    /**
     * Builds the WHERE clause and appends the matching bind values to {@code params}.
     * Values are never concatenated into the SQL, so the filter is injection-safe.
     */
    public String where(List<Object> params) {
        StringBuilder sql = new StringBuilder(" WHERE 1 = 1");
        if (from != null) {
            sql.append(" AND s.order_date >= ?");
            params.add(Date.valueOf(from));
        }
        if (to != null) {
            sql.append(" AND s.order_date <= ?");
            params.add(Date.valueOf(to));
        }
        if (hasText(region)) {
            sql.append(" AND c.region = ?");
            params.add(region);
        }
        if (hasText(category)) {
            sql.append(" AND p.category = ?");
            params.add(category);
        }
        if (hasText(search)) {
            sql.append(" AND (c.name ILIKE ? OR p.name ILIKE ? OR s.order_ref ILIKE ?)");
            String like = "%" + escapeLike(search.trim()) + "%";
            params.add(like);
            params.add(like);
            params.add(like);
        }
        return sql.toString();
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
