package com.unitbv.myquiz.thy.pagination;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PaginationViewTest {

    @Test
    void clampsPageAndPreservesFiltersInEveryLink() {
        Map<String, Object> filters = new LinkedHashMap<>();
        filters.put("courseId", 7L);
        filters.put("author", "Ana Pop");

        PaginationView pagination = PaginationView.of("/questions", 99, 20, 3, 42, filters);

        assertEquals(3, pagination.page());
        assertTrue(pagination.hasPrevious());
        assertFalse(pagination.hasNext());
        assertTrue(pagination.firstUrl().contains("courseId=7"));
        assertTrue(pagination.firstUrl().contains("author=Ana%20Pop"));
        assertTrue(pagination.lastUrl().contains("page=3"));
        assertEquals(41, pagination.firstElement());
        assertEquals(42, pagination.lastElement());
    }

    @Test
    void usesPageOneForEmptyResults() {
        PaginationView pagination = PaginationView.of("/courses", 5, 10, 0, 0, Map.of());

        assertEquals(1, pagination.page());
        assertEquals(0, pagination.totalPages());
        assertFalse(pagination.hasPages());
        assertFalse(pagination.hasPrevious());
        assertFalse(pagination.hasNext());
        assertEquals(0, pagination.firstElement());
        assertEquals(0, pagination.lastElement());
    }

    @Test
    void independentSectionPaginationPreservesOtherSectionPages() {
        var pagination = PaginationView.of("/questions", "tfPage", "pageSize", 2, 10, 4, 35,
                Map.of("mcPage", 3, "courseId", 7));
        assertEquals(11, pagination.firstElement());
        assertEquals(20, pagination.lastElement());
        assertTrue(pagination.nextUrl().contains("tfPage=3"));
        assertTrue(pagination.nextUrl().contains("mcPage=3"));
        assertTrue(pagination.nextUrl().contains("courseId=7"));
    }
}
