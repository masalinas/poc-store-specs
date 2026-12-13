package com.store.stock.service;

import com.store.stock.client.ProductClient;
import com.store.stock.client.ProductServiceUnavailableException;
import com.store.stock.generated.model.ProductSummary;
import com.store.stock.generated.model.StockOperationStatus;
import com.store.stock.generated.model.StockPage;
import com.store.stock.mapper.StockMapper;
import com.store.stock.persistence.StockLineEntity;
import com.store.stock.persistence.StockLineRepository;
import com.store.stock.persistence.StockOperationEntity;
import com.store.stock.persistence.StockOperationRepository;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@Profile("api")
@RequiredArgsConstructor
public class StockQueryService {

    private final StockLineRepository stockLineRepository;
    private final StockOperationRepository stockOperationRepository;
    private final ProductClient productClient;
    private final StockMapper stockMapper;

    @Transactional(readOnly = true)
    public StockPage listStock(Long productId, String lot, LocalDate expirationDate, int page, int size) {
        Specification<StockLineEntity> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (productId != null) {
                predicates.add(cb.equal(root.get("productId"), productId));
            }
            if (lot != null) {
                predicates.add(cb.equal(root.get("lot"), lot));
            }
            if (expirationDate != null) {
                predicates.add(cb.equal(root.get("expirationDate"), expirationDate));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        PageRequest pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "stockId"));
        Page<StockLineEntity> resultPage = stockLineRepository.findAll(spec, pageable);

        Set<Long> distinctProductIds = resultPage.getContent().stream()
                .map(StockLineEntity::getProductId)
                .collect(Collectors.toSet());

        Map<Long, ProductSummary> productsById = new HashMap<>();
        for (Long id : distinctProductIds) {
            ProductSummary product = productClient.findProductById(id)
                    .orElseThrow(() -> new ProductServiceUnavailableException(
                            "Product details not found in store-product for productId=" + id));
            productsById.put(id, product);
        }

        return stockMapper.toStockPage(resultPage, productsById);
    }

    @Transactional(readOnly = true)
    public StockOperationStatus getOperationStatus(UUID operationId) {
        StockOperationEntity operation = stockOperationRepository.findById(operationId)
                .orElseThrow(() -> new OperationNotFoundException(operationId));
        return stockMapper.toOperationStatus(operation);
    }
}
