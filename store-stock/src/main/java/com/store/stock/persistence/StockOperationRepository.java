package com.store.stock.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface StockOperationRepository extends JpaRepository<StockOperationEntity, UUID> {
}
