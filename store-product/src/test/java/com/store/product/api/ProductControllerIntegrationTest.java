package com.store.product.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.store.product.persistence.ProductEntity;
import com.store.product.persistence.ProductRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class ProductControllerIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        productRepository.deleteAll();
    }

    @Test
    void createAndGetProductDefaultsActiveToTrue() throws Exception {
        String createPayload = """
                {
                  "code": "PROD-001",
                  "description": "Organic Whole Milk 1L"
                }
                """;

        MvcResult createResult = mockMvc.perform(post("/api/v1/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createPayload))
                .andExpect(status().isCreated())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.productId").isNumber())
                .andExpect(jsonPath("$.code").value("PROD-001"))
                .andExpect(jsonPath("$.description").value("Organic Whole Milk 1L"))
                .andExpect(jsonPath("$.active").value(true))
                .andReturn();

        JsonNode created = objectMapper.readTree(createResult.getResponse().getContentAsString());
        long productId = created.get("productId").asLong();

        mockMvc.perform(get("/api/v1/products/{productId}", productId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.productId").value(productId))
                .andExpect(jsonPath("$.code").value("PROD-001"))
                .andExpect(jsonPath("$.description").value("Organic Whole Milk 1L"))
                .andExpect(jsonPath("$.active").value(true));
    }

    @Test
    void listProductsSupportsPaginationAndOptionalActiveFilter() throws Exception {
        productRepository.save(ProductEntity.builder().code("PROD-001").description("Milk").active(true).build());
        productRepository.save(ProductEntity.builder().code("PROD-002").description("Bread").active(false).build());
        productRepository.save(ProductEntity.builder().code("PROD-003").description("Cheese").active(true).build());

        mockMvc.perform(get("/api/v1/products")
                        .param("page", "0")
                        .param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(2)))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2));

        mockMvc.perform(get("/api/v1/products")
                        .param("page", "0")
                        .param("size", "20")
                        .param("active", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(2)))
                .andExpect(jsonPath("$.totalElements").value(2));

        mockMvc.perform(get("/api/v1/products")
                        .param("page", "0")
                        .param("size", "20")
                        .param("active", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].code").value("PROD-002"))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void softDeleteRetainsRecordAndPutReactivatesProduct() throws Exception {
        ProductEntity saved = productRepository.save(ProductEntity.builder()
                .code("PROD-010")
                .description("Juice")
                .active(true)
                .build());
        Long productId = saved.getProductId();

        mockMvc.perform(delete("/api/v1/products/{productId}", productId))
                .andExpect(status().isNoContent());

        ProductEntity afterDelete = productRepository.findById(productId).orElseThrow();
        assertThat(afterDelete.isActive()).isFalse();

        String reactivatePayload = """
                {
                  "code": "PROD-010",
                  "description": "Fresh Orange Juice 1L",
                  "active": true
                }
                """;

        mockMvc.perform(put("/api/v1/products/{productId}", productId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reactivatePayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.productId").value(productId))
                .andExpect(jsonPath("$.description").value("Fresh Orange Juice 1L"))
                .andExpect(jsonPath("$.active").value(true));

        ProductEntity afterUpdate = productRepository.findById(productId).orElseThrow();
        assertThat(afterUpdate.isActive()).isTrue();
    }

    @Test
    void duplicateCodeReturns409ProblemDetailOnCreateAndUpdate() throws Exception {
        ProductEntity first = productRepository.save(ProductEntity.builder().code("PROD-001").description("Milk").active(true).build());
        ProductEntity second = productRepository.save(ProductEntity.builder().code("PROD-002").description("Bread").active(true).build());

        String duplicateCreate = """
                {
                  "code": "PROD-001",
                  "description": "Duplicate Milk"
                }
                """;

        mockMvc.perform(post("/api/v1/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(duplicateCreate))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.title").value("Conflict"))
                .andExpect(jsonPath("$.detail").isNotEmpty())
                .andExpect(jsonPath("$.instance").value("/api/v1/products"));

        String duplicateUpdate = """
                {
                  "code": "%s",
                  "description": "Updated Bread",
                  "active": true
                }
                """.formatted(first.getCode());

        mockMvc.perform(put("/api/v1/products/{productId}", second.getProductId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(duplicateUpdate))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.title").value("Conflict"))
                .andExpect(jsonPath("$.detail").isNotEmpty());
    }

    @Test
    void unknownProductIdReturns404ProblemDetail() throws Exception {
        mockMvc.perform(get("/api/v1/products/{productId}", 9999L))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.title").value("Not Found"))
                .andExpect(jsonPath("$.detail").isNotEmpty())
                .andExpect(jsonPath("$.instance").value("/api/v1/products/9999"));

        String updatePayload = """
                {
                  "code": "PROD-999",
                  "description": "Missing",
                  "active": true
                }
                """;

        mockMvc.perform(put("/api/v1/products/{productId}", 9999L)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updatePayload))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404));

        mockMvc.perform(delete("/api/v1/products/{productId}", 9999L))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void invalidPayloadAndQueryParamsReturn400ProblemDetail() throws Exception {
        String invalidCreate = """
                {
                  "code": "",
                  "description": ""
                }
                """;

        mockMvc.perform(post("/api/v1/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidCreate))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.title").value("Bad Request"))
                .andExpect(jsonPath("$.detail").isNotEmpty())
                .andExpect(jsonPath("$.instance").value("/api/v1/products"));

        mockMvc.perform(get("/api/v1/products")
                        .param("page", "-1")
                        .param("size", "20"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.title").value("Bad Request"))
                .andExpect(jsonPath("$.detail").isNotEmpty());
    }

    @Test
    void actuatorHealthAndProbesReportUp() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components.db.status").value("UP"));

        mockMvc.perform(get("/actuator/health/liveness"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        mockMvc.perform(get("/actuator/health/readiness"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void swaggerUiAndOpenApiDocsAreAccessible() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.openapi").isNotEmpty())
                .andExpect(jsonPath("$.paths['/api/v1/products']").exists());

        mockMvc.perform(get("/swagger-ui.html"))
                .andExpect(status().is3xxRedirection());

        mockMvc.perform(get("/swagger-ui/index.html"))
                .andExpect(status().isOk());
    }
}
