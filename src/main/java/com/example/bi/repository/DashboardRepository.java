package com.example.bi.repository;

import com.example.bi.model.SalesFilter;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * All analytical SQL lives here. Every query takes a {@link SalesFilter}, so the same
 * date / region / category filters apply to every chart on the dashboard.
 */
@Repository
public class DashboardRepository {

    /** Revenue of one sales row. */
    private static final String REV = "s.quantity * s.unit_price";

    private static final Map<String, String> REPORT_SORT = Map.of(
            "date", "s.order_date",
            "order", "s.order_ref",
            "customer", "c.name",
            "product", "p.name",
            "category", "p.category",
            "region", "c.region",
            "qty", "s.quantity",
            "revenue", "(" + REV + ")");

    private static final String REPORT_COLUMNS =
            "SELECT s.order_ref, to_char(s.order_date, 'YYYY-MM-DD') AS order_date,"
            + " c.name AS customer, c.city, c.region, p.name AS product, p.category,"
            + " s.quantity, s.unit_price, ROUND(" + REV + ", 2) AS revenue";

    private final JdbcTemplate jdbc;

    public DashboardRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Runs "select + joins + where(filter) + tail" with all values bound as parameters. */
    private List<Map<String, Object>> run(String select, SalesFilter f, String tail, Object... tailParams) {
        List<Object> params = new ArrayList<>();
        String sql = select + SalesFilter.JOINS + f.where(params) + tail;
        params.addAll(Arrays.asList(tailParams));
        return jdbc.queryForList(sql, params.toArray());
    }

    // ---------------------------------------------------------------- filters

    public Map<String, Object> filterOptions() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("regions", jdbc.queryForList("SELECT DISTINCT region FROM customers ORDER BY region", String.class));
        result.put("categories", jdbc.queryForList("SELECT DISTINCT category FROM products ORDER BY category", String.class));
        result.putAll(jdbc.queryForMap(
                "SELECT to_char(MIN(order_date), 'YYYY-MM-DD') AS min_date,"
                + " to_char(MAX(order_date), 'YYYY-MM-DD') AS max_date FROM sales"));
        return result;
    }

    // --------------------------------------------------------------- overview

    public Map<String, Object> overview(SalesFilter f) {
        Map<String, Object> row = run(
                "SELECT COALESCE(ROUND(SUM(" + REV + "), 2), 0) AS revenue,"
                + " COUNT(DISTINCT s.order_ref) AS orders,"
                + " COUNT(DISTINCT s.customer_id) AS customers,"
                + " COUNT(DISTINCT s.product_id) AS products,"
                + " COALESCE(SUM(s.quantity), 0) AS units",
                f, "").get(0);
        BigDecimal revenue = (BigDecimal) row.get("revenue");
        long orders = ((Number) row.get("orders")).longValue();
        Map<String, Object> result = new LinkedHashMap<>(row);
        result.put("avg_order_value",
                orders == 0 ? BigDecimal.ZERO : revenue.divide(BigDecimal.valueOf(orders), 2, RoundingMode.HALF_UP));
        return result;
    }

    // ------------------------------------------------------------ sales trends

    public List<Map<String, Object>> monthlySales(SalesFilter f) {
        return salesByPeriod(f, "YYYY-MM");
    }

    public List<Map<String, Object>> yearlySales(SalesFilter f) {
        return salesByPeriod(f, "YYYY");
    }

    private List<Map<String, Object>> salesByPeriod(SalesFilter f, String pattern) {
        return run(
                "SELECT to_char(s.order_date, '" + pattern + "') AS period,"
                + " ROUND(SUM(" + REV + "), 2) AS revenue,"
                + " COUNT(DISTINCT s.order_ref) AS orders,"
                + " SUM(s.quantity) AS units",
                f, " GROUP BY 1 ORDER BY 1");
    }

    public List<Map<String, Object>> categorySales(SalesFilter f) {
        return run(
                "SELECT p.category,"
                + " ROUND(SUM(" + REV + "), 2) AS revenue,"
                + " SUM(s.quantity) AS units,"
                + " COUNT(DISTINCT s.order_ref) AS orders",
                f, " GROUP BY p.category ORDER BY revenue DESC");
    }

    // ---------------------------------------------------------------- products

    /** Best sellers when {@code ascending} is false, least sellers when true. */
    public List<Map<String, Object>> products(SalesFilter f, String metric, boolean ascending, int limit) {
        String orderBy = "units".equals(metric) ? "units" : "revenue";
        return run(
                "SELECT p.id, p.name, p.category,"
                + " SUM(s.quantity) AS units,"
                + " ROUND(SUM(" + REV + "), 2) AS revenue",
                f,
                " GROUP BY p.id, p.name, p.category"
                + " ORDER BY " + orderBy + (ascending ? " ASC" : " DESC") + ", p.name"
                + " LIMIT ?",
                limit);
    }

    // --------------------------------------------------------------- customers

    public List<Map<String, Object>> topCustomers(SalesFilter f, int limit) {
        return run(
                "SELECT c.id, c.name, c.city, c.region, c.segment,"
                + " COUNT(DISTINCT s.order_ref) AS orders,"
                + " SUM(s.quantity) AS units,"
                + " ROUND(SUM(" + REV + "), 2) AS revenue",
                f, " GROUP BY c.id ORDER BY revenue DESC, c.name LIMIT ?", limit);
    }

    /** How many customers fall into each "number of orders" bucket. */
    public List<Map<String, Object>> purchaseFrequency(SalesFilter f) {
        return run(
                "SELECT bucket, COUNT(*) AS customers FROM ("
                + "SELECT c.id, CASE"
                + " WHEN COUNT(DISTINCT s.order_ref) = 1 THEN '1 order'"
                + " WHEN COUNT(DISTINCT s.order_ref) <= 5 THEN '2-5 orders'"
                + " WHEN COUNT(DISTINCT s.order_ref) <= 10 THEN '6-10 orders'"
                + " WHEN COUNT(DISTINCT s.order_ref) <= 20 THEN '11-20 orders'"
                + " ELSE '21+ orders' END AS bucket",
                f, " GROUP BY c.id) t GROUP BY bucket");
    }

    public List<Map<String, Object>> segmentSales(SalesFilter f) {
        return run(
                "SELECT c.segment,"
                + " ROUND(SUM(" + REV + "), 2) AS revenue,"
                + " COUNT(DISTINCT s.order_ref) AS orders,"
                + " COUNT(DISTINCT s.customer_id) AS customers",
                f, " GROUP BY c.segment ORDER BY revenue DESC");
    }

    // ----------------------------------------------------------------- regions

    public List<Map<String, Object>> regionSales(SalesFilter f) {
        return run(
                "SELECT c.region,"
                + " ROUND(SUM(" + REV + "), 2) AS revenue,"
                + " COUNT(DISTINCT s.order_ref) AS orders,"
                + " COUNT(DISTINCT s.customer_id) AS customers",
                f, " GROUP BY c.region ORDER BY revenue DESC");
    }

    public List<Map<String, Object>> citySales(SalesFilter f, int limit) {
        return run(
                "SELECT c.city, c.region,"
                + " ROUND(SUM(" + REV + "), 2) AS revenue,"
                + " COUNT(DISTINCT s.order_ref) AS orders",
                f, " GROUP BY c.city, c.region ORDER BY revenue DESC LIMIT ?", limit);
    }

    // ----------------------------------------------------------------- reports

    public Map<String, Object> report(SalesFilter f, int page, int size, String sort, String dir) {
        String column = REPORT_SORT.getOrDefault(sort, REPORT_SORT.get("date"));
        String direction = "asc".equalsIgnoreCase(dir) ? "ASC" : "DESC";

        List<Object> countParams = new ArrayList<>();
        Map<String, Object> totals = jdbc.queryForMap(
                "SELECT COUNT(*) AS total, COALESCE(ROUND(SUM(" + REV + "), 2), 0) AS revenue"
                + SalesFilter.JOINS + f.where(countParams),
                countParams.toArray());
        long total = ((Number) totals.get("total")).longValue();

        List<Map<String, Object>> rows = run(
                REPORT_COLUMNS, f,
                " ORDER BY " + column + " " + direction + ", s.id " + direction + " LIMIT ? OFFSET ?",
                size, (long) page * size);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("rows", rows);
        result.put("total", total);
        result.put("revenue", totals.get("revenue"));
        result.put("page", page);
        result.put("size", size);
        result.put("pages", (total + size - 1) / size);
        return result;
    }

    /** Up to 100,000 rows for the CSV download. */
    public List<Map<String, Object>> exportRows(SalesFilter f) {
        return run(REPORT_COLUMNS, f, " ORDER BY s.order_date DESC, s.id DESC LIMIT 100000");
    }
}
