package com.example.bi.web;

import com.example.bi.model.SalesFilter;
import com.example.bi.repository.DashboardRepository;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * JSON API consumed by the Chart.js frontend. Every endpoint accepts the optional filters
 * from, to, region, category (and search, which only affects reports).
 */
@RestController
@RequestMapping("/api")
public class DashboardController {

    private static final String[] CSV_COLUMNS = {
        "order_ref", "order_date", "customer", "city", "region", "product", "category",
        "quantity", "unit_price", "revenue"
    };

    private final DashboardRepository repo;

    public DashboardController(DashboardRepository repo) {
        this.repo = repo;
    }

    @GetMapping("/filters")
    public Map<String, Object> filters() {
        return repo.filterOptions();
    }

    // 1. Overview
    @GetMapping("/overview")
    public Map<String, Object> overview(SalesFilter f) {
        return repo.overview(f);
    }

    // 2. Sales analysis
    @GetMapping("/sales/monthly")
    public List<Map<String, Object>> monthly(SalesFilter f) {
        return repo.monthlySales(f);
    }

    @GetMapping("/sales/yearly")
    public List<Map<String, Object>> yearly(SalesFilter f) {
        return repo.yearlySales(f);
    }

    @GetMapping("/sales/categories")
    public List<Map<String, Object>> categories(SalesFilter f) {
        return repo.categorySales(f);
    }

    // 3. Product analysis
    @GetMapping("/products/top")
    public List<Map<String, Object>> topProducts(SalesFilter f,
            @RequestParam(defaultValue = "revenue") String metric,
            @RequestParam(defaultValue = "10") int limit) {
        return repo.products(f, metric, false, clamp(limit, 1, 50));
    }

    @GetMapping("/products/bottom")
    public List<Map<String, Object>> bottomProducts(SalesFilter f,
            @RequestParam(defaultValue = "revenue") String metric,
            @RequestParam(defaultValue = "10") int limit) {
        return repo.products(f, metric, true, clamp(limit, 1, 50));
    }

    // 4. Customer analysis
    @GetMapping("/customers/top")
    public List<Map<String, Object>> topCustomers(SalesFilter f, @RequestParam(defaultValue = "10") int limit) {
        return repo.topCustomers(f, clamp(limit, 1, 100));
    }

    @GetMapping("/customers/frequency")
    public List<Map<String, Object>> frequency(SalesFilter f) {
        return repo.purchaseFrequency(f);
    }

    @GetMapping("/customers/segments")
    public List<Map<String, Object>> segments(SalesFilter f) {
        return repo.segmentSales(f);
    }

    // 5. Regional analysis
    @GetMapping("/regions")
    public List<Map<String, Object>> regions(SalesFilter f) {
        return repo.regionSales(f);
    }

    @GetMapping("/regions/cities")
    public List<Map<String, Object>> cities(SalesFilter f, @RequestParam(defaultValue = "10") int limit) {
        return repo.citySales(f, clamp(limit, 1, 50));
    }

    // 6. Reports
    @GetMapping("/reports")
    public Map<String, Object> reports(SalesFilter f,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "15") int size,
            @RequestParam(defaultValue = "date") String sort,
            @RequestParam(defaultValue = "desc") String dir) {
        return repo.report(f, Math.max(page, 0), clamp(size, 5, 100), sort, dir);
    }

    @GetMapping("/reports/export")
    public ResponseEntity<String> export(SalesFilter f) {
        StringBuilder csv = new StringBuilder(String.join(",", CSV_COLUMNS)).append("\r\n");
        for (Map<String, Object> row : repo.exportRows(f)) {
            for (int i = 0; i < CSV_COLUMNS.length; i++) {
                if (i > 0) {
                    csv.append(',');
                }
                csv.append(csvCell(row.get(CSV_COLUMNS[i])));
            }
            csv.append("\r\n");
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"sales-report.csv\"")
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .body(csv.toString());
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    /** Quotes the value for CSV and neutralises spreadsheet formulas in text cells. */
    private static String csvCell(Object value) {
        if (value == null) {
            return "";
        }
        String text = value.toString();
        if (value instanceof String && !text.isEmpty() && "=+-@".indexOf(text.charAt(0)) >= 0) {
            text = "'" + text;
        }
        if (text.contains(",") || text.contains("\"") || text.contains("\n") || text.contains("\r")) {
            text = "\"" + text.replace("\"", "\"\"") + "\"";
        }
        return text;
    }
}
