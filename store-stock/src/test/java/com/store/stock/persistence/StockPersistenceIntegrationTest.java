package com.store.stock.persistence;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
class StockPersistenceIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    private StockLineRepository stockLineRepository;

    @Test
    void exactTupleUniquenessTreatsNullsAsEqual() {
        StockLineEntity first = StockLineEntity.builder()
                .productId(1L)
                .quantity(new BigDecimal("10.0000"))
                .lot(null)
                .expirationDate(null)
                .build();
        stockLineRepository.saveAndFlush(first);

        StockLineEntity duplicate = StockLineEntity.builder()
                .productId(1L)
                .quantity(new BigDecimal("5.0000"))
                .lot(null)
                .expirationDate(null)
                .build();

        assertThatThrownBy(() -> stockLineRepository.saveAndFlush(duplicate))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void findByExactTupleMatchesNullAndNonNullCombinations() {
        StockLineEntity nullTuple = stockLineRepository.saveAndFlush(StockLineEntity.builder()
                .productId(2L)
                .quantity(new BigDecimal("4.5000"))
                .lot(null)
                .expirationDate(null)
                .build());

        StockLineEntity lotTuple = stockLineRepository.saveAndFlush(StockLineEntity.builder()
                .productId(2L)
                .quantity(new BigDecimal("8.2500"))
                .lot("LOT-01")
                .expirationDate(LocalDate.of(2027, 6, 30))
                .build());

        Optional<StockLineEntity> foundNull = stockLineRepository.findByExactTuple(2L, null, null);
        Optional<StockLineEntity> foundLot = stockLineRepository.findByExactTuple(2L, "LOT-01", LocalDate.of(2027, 6, 30));
        Optional<StockLineEntity> notFound = stockLineRepository.findByExactTuple(2L, "LOT-01", null);

        assertThat(foundNull).isPresent().get().extracting(StockLineEntity::getStockId).isEqualTo(nullTuple.getStockId());
        assertThat(foundLot).isPresent().get().extracting(StockLineEntity::getStockId).isEqualTo(lotTuple.getStockId());
        assertThat(notFound).isEmpty();
    }
}
