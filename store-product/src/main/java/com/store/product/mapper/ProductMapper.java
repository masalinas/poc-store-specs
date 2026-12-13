package com.store.product.mapper;

import com.store.product.generated.model.CreateProductRequest;
import com.store.product.generated.model.Product;
import com.store.product.generated.model.ProductPage;
import com.store.product.generated.model.UpdateProductRequest;
import com.store.product.persistence.ProductEntity;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.ReportingPolicy;
import org.springframework.data.domain.Page;

import java.util.List;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface ProductMapper {

    Product toDto(ProductEntity entity);

    List<Product> toDtoList(List<ProductEntity> entities);

    @Mapping(target = "productId", ignore = true)
    @Mapping(target = "active", defaultValue = "true")
    ProductEntity toEntity(CreateProductRequest request);

    @Mapping(target = "productId", ignore = true)
    @Mapping(target = "active", expression = "java(Boolean.TRUE.equals(request.getActive()))")
    void updateEntity(UpdateProductRequest request, @MappingTarget ProductEntity entity);

    default ProductPage toPageDto(Page<ProductEntity> entityPage) {
        return new ProductPage(
                toDtoList(entityPage.getContent()),
                entityPage.getNumber(),
                entityPage.getSize(),
                entityPage.getTotalElements(),
                entityPage.getTotalPages()
        );
    }
}
