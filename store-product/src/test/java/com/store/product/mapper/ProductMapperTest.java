package com.store.product.mapper;

import com.store.product.generated.model.CreateProductRequest;
import com.store.product.generated.model.Product;
import com.store.product.generated.model.ProductPage;
import com.store.product.generated.model.UpdateProductRequest;
import com.store.product.persistence.ProductEntity;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ProductMapperTest {

    private final ProductMapper mapper = Mappers.getMapper(ProductMapper.class);

    @Test
    void toDtoMapsAllProductFields() {
        ProductEntity entity = ProductEntity.builder()
                .productId(10L)
                .code("PROD-010")
                .description("Organic Milk")
                .active(true)
                .build();

        Product dto = mapper.toDto(entity);

        assertThat(dto.getProductId()).isEqualTo(10L);
        assertThat(dto.getCode()).isEqualTo("PROD-010");
        assertThat(dto.getDescription()).isEqualTo("Organic Milk");
        assertThat(dto.getActive()).isTrue();
    }

    @Test
    void toEntityDefaultsActiveToTrueWhenNullAndRespectsExplicitFalse() {
        CreateProductRequest defaultActiveRequest = new CreateProductRequest("PROD-001", "Milk");
        ProductEntity defaultEntity = mapper.toEntity(defaultActiveRequest);

        assertThat(defaultEntity.getProductId()).isNull();
        assertThat(defaultEntity.getCode()).isEqualTo("PROD-001");
        assertThat(defaultEntity.getDescription()).isEqualTo("Milk");
        assertThat(defaultEntity.isActive()).isTrue();

        CreateProductRequest inactiveRequest = new CreateProductRequest("PROD-002", "Old Bread").active(false);
        ProductEntity inactiveEntity = mapper.toEntity(inactiveRequest);

        assertThat(inactiveEntity.getProductId()).isNull();
        assertThat(inactiveEntity.isActive()).isFalse();
    }

    @Test
    void updateEntityMutatesTargetInPlaceAndPreservesProductId() {
        ProductEntity entity = ProductEntity.builder()
                .productId(42L)
                .code("OLD-CODE")
                .description("Old Desc")
                .active(false)
                .build();

        UpdateProductRequest request = new UpdateProductRequest("NEW-CODE", "New Desc", true);
        mapper.updateEntity(request, entity);

        assertThat(entity.getProductId()).isEqualTo(42L);
        assertThat(entity.getCode()).isEqualTo("NEW-CODE");
        assertThat(entity.getDescription()).isEqualTo("New Desc");
        assertThat(entity.isActive()).isTrue();
    }

    @Test
    void toPageDtoMapsItemsAndPaginationMetadata() {
        ProductEntity entity = ProductEntity.builder()
                .productId(1L)
                .code("PROD-001")
                .description("Milk")
                .active(true)
                .build();
        Page<ProductEntity> page = new PageImpl<>(List.of(entity), PageRequest.of(0, 20), 1);

        ProductPage dtoPage = mapper.toPageDto(page);

        assertThat(dtoPage.getItems()).hasSize(1);
        assertThat(dtoPage.getItems().getFirst().getCode()).isEqualTo("PROD-001");
        assertThat(dtoPage.getPage()).isEqualTo(0);
        assertThat(dtoPage.getSize()).isEqualTo(20);
        assertThat(dtoPage.getTotalElements()).isEqualTo(1L);
        assertThat(dtoPage.getTotalPages()).isEqualTo(1);
    }
}
