package com.store.stock.mapper;

import com.store.stock.generated.model.ProductSummary;
import com.store.stock.generated.model.StockItem;
import com.store.stock.generated.model.StockOperationAccepted;
import com.store.stock.generated.model.StockOperationStatus;
import com.store.stock.generated.model.StockPage;
import com.store.stock.persistence.StockLineEntity;
import com.store.stock.persistence.StockOperationEntity;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;
import org.springframework.data.domain.Page;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface StockMapper {

    @Mapping(target = "status", constant = "ACCEPTED")
    @Mapping(target = "acceptedAt", source = "createdAt")
    StockOperationAccepted toOperationAccepted(StockOperationEntity entity);

    StockOperationStatus toOperationStatus(StockOperationEntity entity);

    @Mapping(target = "product", source = "product")
    StockItem toStockItem(StockLineEntity entity, ProductSummary product);

    default BigDecimal toQuantityDecimal(Double quantity) {
        if (quantity == null) {
            return null;
        }
        return BigDecimal.valueOf(quantity).setScale(4, RoundingMode.HALF_UP);
    }

    default Double toQuantityDouble(BigDecimal quantity) {
        return quantity == null ? null : quantity.doubleValue();
    }

    default OffsetDateTime toUtcOffsetDateTime(Instant instant) {
        return instant == null ? null : OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    default StockPage toStockPage(Page<StockLineEntity> page, Map<Long, ProductSummary> productsById) {
        List<StockItem> items = page.getContent().stream()
                .map(line -> toStockItem(line, productsById.get(line.getProductId())))
                .toList();
        return new StockPage()
                .items(items)
                .page(page.getNumber())
                .size(page.getSize())
                .totalElements(page.getTotalElements())
                .totalPages(page.getTotalPages());
    }
}
