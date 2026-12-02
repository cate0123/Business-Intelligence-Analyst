package com.example.bi.config;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Fills an empty database with a realistic, reproducible demo dataset (fixed random seed):
 * 36 products, 500 customers across 5 regions and about 6,000 orders from Jan 2024 to Nov 2026,
 * with growth, seasonality, best sellers, slow movers and a few big-spending customers.
 *
 * To use your own data instead, set app.seed.enabled=false and load the three tables yourself.
 */
@Component
public class DataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    private static final String[][] PRODUCTS = {
        {"Wireless Headphones", "Electronics", "89.99"}, {"4K Monitor", "Electronics", "349.00"},
        {"Mechanical Keyboard", "Electronics", "129.50"}, {"HD Webcam", "Electronics", "59.99"},
        {"Portable Charger", "Electronics", "34.99"}, {"Smart Speaker", "Electronics", "79.00"},
        {"Ergonomic Chair", "Furniture", "249.00"}, {"Standing Desk", "Furniture", "499.00"},
        {"Bookshelf", "Furniture", "139.00"}, {"Filing Cabinet", "Furniture", "119.00"},
        {"Desk Lamp", "Furniture", "44.50"}, {"Sofa Bed", "Furniture", "689.00"},
        {"Notebook Pack", "Office Supplies", "12.99"}, {"Gel Pen Set", "Office Supplies", "9.50"},
        {"Printer Paper Box", "Office Supplies", "42.00"}, {"Stapler", "Office Supplies", "15.25"},
        {"Whiteboard", "Office Supplies", "64.00"}, {"Label Maker", "Office Supplies", "38.00"},
        {"Running Jacket", "Clothing", "94.00"}, {"Denim Jeans", "Clothing", "69.00"},
        {"Cotton T-Shirt", "Clothing", "19.99"}, {"Wool Sweater", "Clothing", "84.50"},
        {"Leather Belt", "Clothing", "29.00"}, {"Rain Coat", "Clothing", "110.00"},
        {"Garden Hose", "Home & Garden", "32.00"}, {"Coffee Maker", "Home & Garden", "74.99"},
        {"Air Purifier", "Home & Garden", "159.00"}, {"Plant Pot Set", "Home & Garden", "27.50"},
        {"Vacuum Cleaner", "Home & Garden", "199.00"}, {"Cookware Set", "Home & Garden", "129.00"},
        {"Yoga Mat", "Sports", "24.99"}, {"Dumbbell Set", "Sports", "119.00"},
        {"Tennis Racket", "Sports", "89.00"}, {"Cycling Helmet", "Sports", "54.00"},
        {"Football", "Sports", "21.99"}, {"Hiking Backpack", "Sports", "79.50"}
    };

    private static final Map<String, String[]> REGIONS = new LinkedHashMap<>();
    private static final double[] REGION_WEIGHTS = {35, 28, 20, 9, 8};

    static {
        REGIONS.put("North America", new String[] {"New York", "Toronto", "Chicago", "Los Angeles"});
        REGIONS.put("Europe", new String[] {"London", "Berlin", "Paris", "Madrid"});
        REGIONS.put("Asia Pacific", new String[] {"Sydney", "Singapore", "Tokyo", "Mumbai"});
        REGIONS.put("Africa", new String[] {"Johannesburg", "Lagos", "Nairobi", "Cairo"});
        REGIONS.put("Latin America", new String[] {"Sao Paulo", "Mexico City", "Buenos Aires", "Bogota"});
    }

    private static final String[] SEGMENTS = {"Consumer", "Corporate", "Home Office"};
    private static final double[] SEGMENT_WEIGHTS = {55, 30, 15};

    private static final String[] FIRST = {
        "Olivia", "Liam", "Amara", "Noah", "Sofia", "Mateo", "Chen", "Aisha", "Lucas", "Mei",
        "Ethan", "Zanele", "Hugo", "Priya", "Carlos", "Emma", "Kofi", "Yuki", "Isabella", "Omar"
    };
    private static final String[] LAST = {
        "Smith", "Garcia", "Nkosi", "Muller", "Tanaka", "Patel", "Dubois", "Okafor", "Rossi", "Kim",
        "Silva", "Johnson", "Haddad", "Novak", "Lopez", "Wang", "Eriksen", "Mensah", "Brown", "Singh"
    };

    private static final double[] MONTH_SEASONALITY = {0.80, 0.75, 0.85, 0.90, 0.95, 0.90, 0.90, 0.95, 1.00, 1.05, 1.30, 1.40};

    private final JdbcTemplate jdbc;
    private final boolean enabled;
    private final int orderCount;

    public DataSeeder(JdbcTemplate jdbc,
                      @Value("${app.seed.enabled:true}") boolean enabled,
                      @Value("${app.seed.orders:6000}") int orderCount) {
        this.jdbc = jdbc;
        this.enabled = enabled;
        this.orderCount = orderCount;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!enabled) {
            return;
        }
        Integer existing = jdbc.queryForObject("SELECT COUNT(*) FROM sales", Integer.class);
        if (existing != null && existing > 0) {
            log.info("Sales table already has {} rows, skipping demo data.", existing);
            return;
        }
        log.info("Seeding demo data ({} orders)...", orderCount);
        jdbc.execute("TRUNCATE TABLE sales, customers, products RESTART IDENTITY CASCADE");

        Random rnd = new Random(42);
        BigDecimal[] basePrices = seedProducts();
        seedCustomers(rnd);
        seedSales(rnd, basePrices);
        log.info("Demo data ready.");
    }

    private BigDecimal[] seedProducts() {
        List<Object[]> rows = new ArrayList<>();
        BigDecimal[] prices = new BigDecimal[PRODUCTS.length];
        for (int i = 0; i < PRODUCTS.length; i++) {
            prices[i] = new BigDecimal(PRODUCTS[i][2]);
            rows.add(new Object[] {i + 1, PRODUCTS[i][0], PRODUCTS[i][1], prices[i]});
        }
        jdbc.batchUpdate("INSERT INTO products (id, name, category, unit_price) VALUES (?, ?, ?, ?)", rows);
        resetSequence("products");
        return prices;
    }

    private void seedCustomers(Random rnd) {
        String[] regionNames = REGIONS.keySet().toArray(new String[0]);
        double[] regionCum = cumulative(REGION_WEIGHTS);
        double[] segmentCum = cumulative(SEGMENT_WEIGHTS);
        List<Object[]> rows = new ArrayList<>();
        for (int id = 1; id <= 500; id++) {
            String first = FIRST[rnd.nextInt(FIRST.length)];
            String last = LAST[rnd.nextInt(LAST.length)];
            String region = regionNames[pick(regionCum, rnd)];
            String[] cities = REGIONS.get(region);
            String city = cities[rnd.nextInt(cities.length)];
            String segment = SEGMENTS[pick(segmentCum, rnd)];
            LocalDate created = LocalDate.of(2023, 1, 1).plusDays(rnd.nextInt(360));
            String email = (first + "." + last + id + "@example.com").toLowerCase();
            rows.add(new Object[] {id, first + " " + last, email, segment, city, region, Date.valueOf(created)});
        }
        jdbc.batchUpdate(
                "INSERT INTO customers (id, name, email, segment, city, region, created_at) VALUES (?, ?, ?, ?, ?, ?, ?)",
                rows);
        resetSequence("customers");
    }

    private void seedSales(Random rnd, BigDecimal[] basePrices) {
        // Heavy-tailed popularity: a few best sellers and big customers, a long tail of slow ones.
        double[] productWeights = new double[PRODUCTS.length];
        for (int i = 0; i < productWeights.length; i++) {
            productWeights[i] = Math.exp(rnd.nextGaussian() * 0.9) / Math.pow(basePrices[i].doubleValue(), 0.3);
        }
        double[] productCum = cumulative(productWeights);

        double[] customerWeights = new double[500];
        for (int i = 0; i < customerWeights.length; i++) {
            customerWeights[i] = Math.exp(rnd.nextGaussian());
        }
        double[] customerCum = cumulative(customerWeights);

        LocalDate start = LocalDate.of(2024, 1, 1);
        LocalDate end = LocalDate.of(2026, 11, 30);
        long totalDays = ChronoUnit.DAYS.between(start, end) + 1;
        LocalDate[] dates = new LocalDate[orderCount];
        for (int i = 0; i < dates.length; i++) {
            dates[i] = randomDate(rnd, start, totalDays);
        }
        Arrays.sort(dates);

        List<Object[]> rows = new ArrayList<>();
        for (int o = 0; o < orderCount; o++) {
            String ref = String.format("ORD-%06d", o + 1);
            int customerId = pick(customerCum, rnd) + 1;
            double r = rnd.nextDouble();
            int lines = r < 0.60 ? 1 : r < 0.90 ? 2 : 3;
            Set<Integer> used = new HashSet<>();
            for (int l = 0; l < lines; l++) {
                int p;
                do {
                    p = pick(productCum, rnd);
                } while (!used.add(p));
                double price = basePrices[p].doubleValue();
                int quantity = 1 + rnd.nextInt(price < 50 ? 6 : price < 150 ? 3 : 2);
                BigDecimal unitPrice = basePrices[p]
                        .multiply(BigDecimal.valueOf(0.92 + 0.12 * rnd.nextDouble()))
                        .setScale(2, RoundingMode.HALF_UP);
                rows.add(new Object[] {ref, Date.valueOf(dates[o]), customerId, p + 1, quantity, unitPrice});
            }
        }
        jdbc.batchUpdate(
                "INSERT INTO sales (order_ref, order_date, customer_id, product_id, quantity, unit_price) VALUES (?, ?, ?, ?, ?, ?)",
                rows);
    }

    /** Rejection sampling: later dates and Nov/Dec are more likely, which gives growth and a holiday peak. */
    private static LocalDate randomDate(Random rnd, LocalDate start, long totalDays) {
        final double maxWeight = 1.40 * 1.6;
        while (true) {
            long offset = (long) (rnd.nextDouble() * totalDays);
            LocalDate date = start.plusDays(offset);
            double growth = 1.0 + 0.6 * offset / totalDays;
            double weight = MONTH_SEASONALITY[date.getMonthValue() - 1] * growth;
            if (rnd.nextDouble() < weight / maxWeight) {
                return date;
            }
        }
    }

    private void resetSequence(String table) {
        jdbc.execute("SELECT setval(pg_get_serial_sequence('" + table + "', 'id'), (SELECT MAX(id) FROM " + table + "))");
    }

    private static double[] cumulative(double[] weights) {
        double[] cum = new double[weights.length];
        double sum = 0;
        for (int i = 0; i < weights.length; i++) {
            sum += weights[i];
            cum[i] = sum;
        }
        return cum;
    }

    private static int pick(double[] cumulative, Random rnd) {
        double x = rnd.nextDouble() * cumulative[cumulative.length - 1];
        int lo = 0;
        int hi = cumulative.length - 1;
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (cumulative[mid] < x) {
                lo = mid + 1;
            } else {
                hi = mid;
            }
        }
        return lo;
    }
}
