package com.store.stock.client;

import com.store.stock.generated.model.ProductSummary;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.Optional;

@Component
public class ProductClient {

    private final RestClient restClient;

    public ProductClient(
            RestClient.Builder restClientBuilder,
            @Value("${store.product.base-url:http://localhost:8080}") String baseUrl) {
        this.restClient = restClientBuilder.baseUrl(baseUrl).build();
    }

    public Optional<ProductSummary> findProductById(Long productId) {
        try {
            ProductSummary product = restClient.get()
                    .uri("/api/v1/products/{productId}", productId)
                    .retrieve()
                    .body(ProductSummary.class);
            return Optional.ofNullable(product);
        } catch (HttpClientErrorException ex) {
            if (ex.getStatusCode() == HttpStatus.NOT_FOUND) {
                return Optional.empty();
            }
            throw new ProductServiceUnavailableException(
                    "Unexpected client error calling store-product for productId=" + productId, ex);
        } catch (RestClientException ex) {
            throw new ProductServiceUnavailableException(
                    "store-product is unavailable while fetching productId=" + productId, ex);
        }
    }
}
