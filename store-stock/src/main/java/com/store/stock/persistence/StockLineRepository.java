package com.store.stock.persistence;

import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.time.LocalDate;
import java.util.Optional;

public interface StockLineRepository
        extends JpaRepository<StockLineEntity, Long>, JpaSpecificationExecutor<StockLineEntity> {

    default Optional<StockLineEntity> findByExactTuple(Long productId, String lot, LocalDate expirationDate) {
        Specification<StockLineEntity> spec = (root, query, cb) -> cb.and(
                cb.equal(root.get("productId"), productId),
                lot == null 
                		? cb.isNull(root.get("lot"))
                		: cb.equal(root.get("lot"), lot),
                expirationDate == null
                        ? cb.isNull(root.get("expirationDate"))
                        : cb.equal(root.get("expirationDate"), expirationDate)
        );
        return findOne(spec);
    }
}
