package com.example.bi.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Date;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class SalesFilterTest {

    @Test
    void emptyFilterAddsNoConditions() {
        List<Object> params = new ArrayList<>();
        String where = new SalesFilter(null, null, null, null, null).where(params);

        assertEquals(" WHERE 1 = 1", where);
        assertTrue(params.isEmpty());
    }

    @Test
    void blankValuesAreIgnored() {
        List<Object> params = new ArrayList<>();
        String where = new SalesFilter(null, null, "  ", "", " ").where(params);

        assertEquals(" WHERE 1 = 1", where);
        assertTrue(params.isEmpty());
    }

    @Test
    void allFiltersAreBoundAsParameters() {
        List<Object> params = new ArrayList<>();
        String where = new SalesFilter(
                LocalDate.of(2025, 1, 1), LocalDate.of(2025, 12, 31), "Europe", "Sports", "mat")
                .where(params);

        assertTrue(where.contains("s.order_date >= ?"));
        assertTrue(where.contains("s.order_date <= ?"));
        assertTrue(where.contains("c.region = ?"));
        assertTrue(where.contains("p.category = ?"));
        assertEquals(7, params.size());
        assertEquals(Date.valueOf("2025-01-01"), params.get(0));
        assertEquals("Europe", params.get(2));
        assertEquals("%mat%", params.get(4));
    }

    @Test
    void searchWildcardsAreEscaped() {
        List<Object> params = new ArrayList<>();
        new SalesFilter(null, null, null, null, "50%_off").where(params);

        assertEquals("%50\\%\\_off%", params.get(0));
    }

    @Test
    void userInputNeverAppearsInSql() {
        List<Object> params = new ArrayList<>();
        String where = new SalesFilter(null, null, "x'; DROP TABLE sales;--", null, null).where(params);

        assertTrue(!where.contains("DROP"));
        assertEquals("x'; DROP TABLE sales;--", params.get(0));
    }
}
