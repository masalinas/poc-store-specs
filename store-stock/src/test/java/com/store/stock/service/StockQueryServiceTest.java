package com.store.stock.service;

import com.store.stock.client.ProductClient;
import com.store.stock.generated.model.ProductSummary;
import com.store.stock.generated.model.StockPage;
import com.store.stock.mapper.StockMapper;
import com.store.stock.persistence.StockLineEntity;
import com.store.stock.persistence.StockLineRepository;
import com.store.stock.persistence.StockOperationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StockQueryServiceTest {

    @Mock
    private StockLineRepository stockLineRepository;

    @Mock
    private StockOperationRepository stockOperationRepository;

    @Mock
    private ProductClient productClient;

    private StockQueryService queryService;

    @BeforeEach
    void setUp() {
        queryService = new StockQueryService(
                stockLineRepository, stockOperationRepository, productClient, Mappers.getMapper(StockMapper.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void listStockDeduplicatesProductLookupsPerPage() {
        StockLineEntity line1 = StockLineEntity.builder()
                .stockId(1L).productId(10L).quantity(new BigDecimal("5.0000")).lot("L1").build();
        StockLineEntity line2 = StockLineEntity.builder()
                .stockId(2L).productId(10L).quantity(new BigDecimal("3.0000")).lot("L2").build();

        when(stockLineRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(line1, line2)));
        when(productClient.findProductById(10L))
                .thenReturn(Optional.of(new ProductSummary()
                        .productId(10L).code("P-10").description("Item 10").active(true)));

        StockPage result = queryService.listStock(null, null, null, 0, 20);

        assertThat(result.getItems()).hasSize(2);
        assertThat(result.getItems().get(0).getProduct().getCode()).isEqualTo("P-10");
        assertThat(result.getItems().get(1).getProduct().getCode()).isEqualTo("P-10");
        verify(productClient, times(1)).findProductById(10L);
    }

    @Test
    void getOperationStatusThrowsNotFoundWhenMissing() {
        UUID missingId = UUID.randomUUID();
        when(stockOperationRepository.findById(missingId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> queryService.getOperationStatus(missingId))
                .isInstanceOf(OperationNotFoundException.class);
    }
}
