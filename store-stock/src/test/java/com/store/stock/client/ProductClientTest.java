package com.store.stock.client;

import com.store.stock.generated.model.ProductSummary;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class ProductClientTest {

    private MockRestServiceServer server;
    private ProductClient productClient;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        productClient = new ProductClient(builder, "http://localhost:8080");
    }

    @Test
    void findProductByIdReturnsProductOn200() {
        server.expect(requestTo("http://localhost:8080/api/v1/products/1"))
                .andRespond(withSuccess("""
                        {
                          "productId": 1,
                          "code": "PROD-001",
                          "description": "Organic Whole Milk 1L",
                          "active": true
                        }
                        """, MediaType.APPLICATION_JSON));

        Optional<ProductSummary> result = productClient.findProductById(1L);

        assertThat(result).isPresent();
        assertThat(result.get().getProductId()).isEqualTo(1L);
        assertThat(result.get().getCode()).isEqualTo("PROD-001");
        assertThat(result.get().getActive()).isTrue();
        server.verify();
    }

    @Test
    void findProductByIdReturnsEmptyOn404() {
        server.expect(requestTo("http://localhost:8080/api/v1/products/999"))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        Optional<ProductSummary> result = productClient.findProductById(999L);

        assertThat(result).isEmpty();
        server.verify();
    }

    @Test
    void findProductByIdThrowsUnavailableOn5xx() {
        server.expect(requestTo("http://localhost:8080/api/v1/products/1"))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        assertThatThrownBy(() -> productClient.findProductById(1L))
                .isInstanceOf(ProductServiceUnavailableException.class);
        server.verify();
    }
}
