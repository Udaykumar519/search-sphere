package com.searchsphere.product;

import java.math.BigDecimal;
import java.util.List;

import com.searchsphere.TestContainersConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestContainersConfiguration.class)
class ProductApiTests {

    private static final String VALID_BODY = """
            {"name": "Camp Mug", "description": "Enamel mug", "brand": "Campfolk", "category": "Outdoors",
             "price": 12.50, "rating": 4.2, "inStock": true, "tags": ["camping", "mug"]}
            """;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ProductRepository repository;

    private long shoesId;

    @BeforeEach
    void setUp() {
        repository.deleteAllInBatch();
        shoesId = save("Trail Shoes", "Northpeak", "Footwear", "90.00", 4.5, true);
        save("Road Shoes", "Stridewell", "Footwear", "70.00", 4.0, false);
        save("Tent 100% Waterproof", "Northpeak", "Outdoors", "150.00", 4.8, true);
    }

    @Test
    void listsNewestFirstWithPagingDetails() throws Exception {
        mockMvc.perform(get("/api/products"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].name",
                        contains("Tent 100% Waterproof", "Road Shoes", "Trail Shoes")))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalItems").value(3))
                .andExpect(jsonPath("$.totalPages").value(1));
    }

    @Test
    void returnsRequestedPage() throws Exception {
        mockMvc.perform(get("/api/products?sort=price_asc&size=2&page=1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].name", contains("Tent 100% Waterproof")))
                .andExpect(jsonPath("$.totalPages").value(2));
    }

    @ParameterizedTest
    @CsvSource({
            "price_asc, Road Shoes", "price_desc, Tent 100% Waterproof",
            "rating, Tent 100% Waterproof", "name, Road Shoes"})
    void sorts(String sort, String expectedFirst) throws Exception {
        mockMvc.perform(get("/api/products").param("sort", sort))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].name").value(expectedFirst));
    }

    @Test
    void equalSortValuesDoNotRepeatAcrossPages() throws Exception {
        repository.deleteAllInBatch();
        for (int i = 0; i < 4; i++) {
            save("Same " + i, "Brand", "Category", "10.00", 4.0, true);
        }
        mockMvc.perform(get("/api/products?sort=price_asc&size=2&page=0"))
                .andExpect(jsonPath("$.items[*].name", contains("Same 0", "Same 1")));
        mockMvc.perform(get("/api/products?sort=price_asc&size=2&page=1"))
                .andExpect(jsonPath("$.items[*].name", contains("Same 2", "Same 3")));
    }

    @Test
    void combinesFilters() throws Exception {
        mockMvc.perform(get("/api/products?category=Footwear&brand=Northpeak&inStock=true&minPrice=90&maxPrice=90"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].name", contains("Trail Shoes")));
    }

    @Test
    void searchesNamesIgnoringCase() throws Exception {
        mockMvc.perform(get("/api/products").param("q", "SHOES"))
                .andExpect(jsonPath("$.items[*].name", containsInAnyOrder("Trail Shoes", "Road Shoes")));
    }

    @Test
    void searchTreatsPercentAsPlainText() throws Exception {
        mockMvc.perform(get("/api/products").param("q", "%"))
                .andExpect(jsonPath("$.items[*].name", contains("Tent 100% Waterproof")));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "sort=unknown", "size=0", "size=101", "page=-1", "page=abc", "minPrice=-1", "minPrice=20&maxPrice=10"})
    void rejectsInvalidQueries(String query) throws Exception {
        mockMvc.perform(get("/api/products?" + query))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errors.length()").value(1));
    }

    @Test
    void listsDistinctFilterValues() throws Exception {
        mockMvc.perform(get("/api/products/filters"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.categories", contains("Footwear", "Outdoors")))
                .andExpect(jsonPath("$.brands", contains("Northpeak", "Stridewell")));
    }

    @Test
    void returnsOneProduct() throws Exception {
        mockMvc.perform(get("/api/products/{id}", shoesId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(shoesId))
                .andExpect(jsonPath("$.price").value(90.00))
                .andExpect(jsonPath("$.inStock").value(true))
                .andExpect(jsonPath("$.tags", contains("demo", "test")));
    }

    @Test
    void unknownProductReturns404Problem() throws Exception {
        mockMvc.perform(get("/api/products/0"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Product 0 was not found"));
    }

    @Test
    void nonNumericIdReturns400Problem() throws Exception {
        mockMvc.perform(get("/api/products/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void createsProduct() throws Exception {
        String location = mockMvc.perform(post("/api/products").contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.name").value("Camp Mug"))
                .andReturn().getResponse().getHeader("Location");

        mockMvc.perform(get(location))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.price").value(12.50))
                .andExpect(jsonPath("$.tags", contains("camping", "mug")));
    }

    @Test
    void updatesProductAndKeepsCreationTime() throws Exception {
        Product before = repository.findById(shoesId).orElseThrow();

        mockMvc.perform(put("/api/products/{id}", shoesId).contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Camp Mug"));

        Product after = repository.findById(shoesId).orElseThrow();
        assertThat(after.getName()).isEqualTo("Camp Mug");
        assertThat(after.getCreatedAt()).isEqualTo(before.getCreatedAt());
        assertThat(after.getUpdatedAt()).isAfter(before.getUpdatedAt());
    }

    @Test
    void updatingUnknownProductReturns404() throws Exception {
        mockMvc.perform(put("/api/products/0").contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isNotFound());
    }

    @Test
    void invalidBodyReportsEachField() throws Exception {
        String body = VALID_BODY.replace("Camp Mug", " ").replace("12.50", "-1").replace("\"mug\"", "\"\"");

        mockMvc.perform(post("/api/products").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field", containsInAnyOrder("name", "price", "tags[1]")));
        assertThat(repository.count()).isEqualTo(3);
    }

    @Test
    void malformedJsonReturns400Problem() throws Exception {
        mockMvc.perform(post("/api/products").contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    private long save(String name, String brand, String category, String price, double rating, boolean inStock) {
        ProductRequest request = new ProductRequest(name, name + " description", brand, category,
                new BigDecimal(price), rating, inStock, List.of("demo", "test"));
        return repository.save(new Product(request)).getId();
    }
}
