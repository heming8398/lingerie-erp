package com.factory.erp;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class OperationsControllerTest {
    private final JdbcTemplate db = mock(JdbcTemplate.class);
    private final OperationsController operations = new OperationsController(db);

    @Test
    void passingPatrolInspectionCannotReleaseFinishedStock() {
        verifyReceiptBlocked("PATROL", "PASS", 0L);
    }

    @Test
    void failedFinalInspectionCannotReleaseFinishedStock() {
        verifyReceiptBlocked("FINAL", "NG", 0L);
    }

    @Test
    void exhaustedFinalInspectionCannotReleaseFinishedStockAgain() {
        verifyReceiptBlocked("FINAL", "PASS", 10L);
    }

    private void verifyReceiptBlocked(String type, String result, long received) {
        when(db.queryForMap(anyString(), eq(5L))).thenReturn(Map.of(
                "inspection_type", type, "result", result, "passed_qty", 10, "production_line_id", 1L));
        when(db.queryForObject(anyString(), eq(Long.class), eq(5L))).thenReturn(received);

        var failure = assertThrows(ResponseStatusException.class,
                () -> operations.receiveFinished(new OperationsController.Receipt(1L, 2L, 1, 5L)));

        assertEquals(409, failure.getStatusCode().value());
        verify(db, never()).update(anyString(), any(Object[].class));
    }

    @Test
    void insufficientMaterialLotCannotBeIssued() {
        when(db.queryForMap(anyString(), eq(1L), eq(2L))).thenReturn(Map.of(
                "required_qty", BigDecimal.TEN, "issued_qty", BigDecimal.ZERO));
        when(db.queryForMap(anyString(), eq(3L))).thenReturn(Map.of(
                "available_qty", BigDecimal.ONE, "material_id", 2L));

        var failure = assertThrows(ResponseStatusException.class,
                () -> operations.issue(new OperationsController.Issue(1L, 2L, 3L, BigDecimal.valueOf(2))));

        assertEquals(409, failure.getStatusCode().value());
        verify(db, never()).update(anyString(), any(Object[].class));
    }
}
