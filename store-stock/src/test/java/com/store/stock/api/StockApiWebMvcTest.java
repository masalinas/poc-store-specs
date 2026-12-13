package com.store.stock.api;

import com.store.stock.client.ProductServiceUnavailableException;
import com.store.stock.generated.model.StockOperationAccepted;
import com.store.stock.service.OperationNotFoundException;
import com.store.stock.service.StockCommandService;
import com.store.stock.service.StockQueryService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {StockController.class, OperationsController.class})
@Import(GlobalExceptionHandler.class)
@ActiveProfiles("api")
class StockApiWebMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private StockCommandService stockCommandService;

    @MockitoBean
    private StockQueryService stockQueryService;

    @Test
    void postAddReturns202WithLocationHeader() throws Exception {
        UUID opId = UUID.fromString("550e8400-e29b-41d4-a716-446655440000");
        when(stockCommandService.submitAdd(any())).thenReturn(new StockOperationAccepted()
                .operationId(opId)
                .status(StockOperationAccepted.StatusEnum.ACCEPTED)
                .acceptedAt(OffsetDateTime.of(2026, 12, 12, 22, 30, 0, 0, ZoneOffset.UTC)));

        mockMvc.perform(post("/api/v1/stock/add")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "productId": 1,
                                  "quantity": 12.5,
                                  "lot": "LOT-01"
                                }
                                """))
                .andExpect(status().isAccepted())
                .andExpect(header().string("Location", "/api/v1/stock/operations/" + opId))
                .andExpect(jsonPath("$.operationId").value(opId.toString()))
                .andExpect(jsonPath("$.status").value("ACCEPTED"));
    }

    @Test
    void postAddRejectsNonPositiveQuantityWith400ProblemDetail() throws Exception {
        mockMvc.perform(post("/api/v1/stock/add")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "productId": 1,
                                  "quantity": 0
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.title").value("Bad Request"));
    }

    @Test
    void getUnknownOperationReturns404ProblemDetail() throws Exception {
        UUID opId = UUID.randomUUID();
        when(stockQueryService.getOperationStatus(opId)).thenThrow(new OperationNotFoundException(opId));

        mockMvc.perform(get("/api/v1/stock/operations/{operationId}", opId))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.title").value("Not Found"));
    }

    @Test
    void getStockReturns503ProblemDetailWhenProductServiceUnavailable() throws Exception {
        when(stockQueryService.listStock(any(), any(), any(), anyInt(), anyInt()))
                .thenThrow(new ProductServiceUnavailableException("store-product down"));

        mockMvc.perform(get("/api/v1/stock"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(503))
                .andExpect(jsonPath("$.title").value("Service Unavailable"));
    }
}
