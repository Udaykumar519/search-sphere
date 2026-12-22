package com.searchsphere.search;

import java.math.BigDecimal;
import java.util.List;

import com.searchsphere.TestContainersConfiguration;
import com.searchsphere.indexing.IndexingService;
import com.searchsphere.product.Product;
import com.searchsphere.product.ProductRepository;
import com.searchsphere.product.ProductRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.client.RestClient;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestContainersConfiguration.class)
class SearchApiTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ProductRepository repository;

    @Autowired
    private IndexingService indexing;

    @Value("${solr.url}")
    private String solrUrl;

    @BeforeEach
    void setUp() {
        repository.deleteAllInBatch();
        RestClient.create(solrUrl).post().uri("/update").contentType(MediaType.APPLICATION_JSON)
                .body("{\"delete\": {\"query\": \"*:*\"}}").retrieve().toBodilessEntity();
        save("Trail Running Shoes", "Grippy pair for mud", "Northpeak", "Footwear", "90.00", 4.5, true);
        save("Road Running Shoes", "Cushioned pair", "Stridewell", "Footwear", "70.00", 4.0, false);
        save("Gym Bag", "Has a pocket for shoes", "Stridewell", "Fitness", "40.00", 4.8, true);
        save("Desk Lamp", "Dimmable light", "O'Neil & Co", "Home", "30.00", 3.9, true);
        indexing.reindexAll();
    }

    @ParameterizedTest
    @CsvSource({
            "shoe trail, Trail Running Shoes",      // any order, singular or plural
            "NORTHPEAK shoes, Trail Running Shoes", // words may match in different fields
            "dimmable, Desk Lamp"})                 // description
    void findsProducts(String q, String expected) throws Exception {
        search("q", q)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].name", contains(expected)))
                .andExpect(jsonPath("$.totalItems").value(1));
    }

    @Test
    void filtersByMinimumRating() throws Exception {
        search("q", "shoes", "minRating", "4.5")
                .andExpect(jsonPath("$.items[*].name", containsInAnyOrder("Trail Running Shoes", "Gym Bag")));
    }

    @Test
    void prefersNamesWithTheWordsInOrder() throws Exception {
        save("Lamp Desk", "Other", "Nestwood", "Home", "30.00", 4.0, true);
        save("Blue Desk Lamp", "Other", "Nestwood", "Home", "30.00", 4.0, true);
        indexing.reindexAll();

        search("q", "desk lamp").andExpect(jsonPath("$.items[2].name").value("Lamp Desk"));
    }

    @Test
    void facetsCountResultsAndIgnoreTheirOwnFilter() throws Exception {
        search("q", "shoes")
                .andExpect(jsonPath("$.facets.categories[*].value", contains("Fitness", "Footwear")))
                .andExpect(jsonPath("$.facets.categories[*].count", contains(1, 2)))
                .andExpect(jsonPath("$.facets.brands[*].value", contains("Northpeak", "Stridewell")))
                .andExpect(jsonPath("$.facets.brands[*].count", contains(1, 2)));
        // Categories still offer Footwear; brands are limited to the chosen category.
        search("q", "shoes", "category", "Fitness")
                .andExpect(jsonPath("$.totalItems").value(1))
                .andExpect(jsonPath("$.facets.categories[*].count", contains(1, 2)))
                .andExpect(jsonPath("$.facets.brands[*].value", contains("Stridewell")));
    }

    @Test
    void facetsStillOfferAWayOutWhenAFilterLeavesNoResults() throws Exception {
        search("q", "shoes", "category", "Home")
                .andExpect(jsonPath("$.totalItems").value(0))
                .andExpect(jsonPath("$.facets.categories[*].value", contains("Fitness", "Footwear")))
                .andExpect(jsonPath("$.facets.brands").isEmpty());
    }

    @Test
    void showsPartialMatchesOnlyWhenNoProductHasEveryWord() throws Exception {
        search("q", "dimmable shoes")
                .andExpect(jsonPath("$.partialMatch").value(true))
                .andExpect(jsonPath("$.totalItems").value(4));
        search("q", "trail shoes")
                .andExpect(jsonPath("$.partialMatch").value(false))
                .andExpect(jsonPath("$.totalItems").value(1));
        search("q", "shoes AND (").andExpect(status().isOk()); // operators are treated as plain words
    }

    @Test
    void highlightsMatchingWords() throws Exception {
        String id = String.valueOf(repository.findAll().stream()
                .filter(product -> product.getName().equals("Gym Bag")).findFirst().orElseThrow().getId());
        String gymBag = "$.highlights['" + id + "']";

        search("q", "bag shoe")
                .andExpect(jsonPath(gymBag + ".name[*].text", contains("Gym ", "Bag")))
                .andExpect(jsonPath(gymBag + ".name[*].match", contains(false, true)))
                .andExpect(jsonPath(gymBag + ".description[*].text", contains("Has a pocket for ", "shoes")));
    }

    @ParameterizedTest
    @CsvSource({
            "run, 2", "trail runni, 1", "shoes tr, 1", "RUNNING, 2", // partial words, any order
            "pocket, 0", "zzz, 0", "!!, 0", "'', 0"})                // names only, never an error
    void suggestsProductNames(String typed, int expectedCount) throws Exception {
        mockMvc.perform(get("/api/search/suggestions").param("q", typed))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.suggestions.length()").value(expectedCount));
    }

    @Test
    void rejectsOverlongSuggestionText() throws Exception {
        mockMvc.perform(get("/api/search/suggestions").param("q", "a".repeat(201)))
                .andExpect(status().isBadRequest());
    }

    // The synonyms come from infrastructure/solr/products/conf/synonyms.txt.
    @ParameterizedTest
    @CsvSource({
            "rucksack, Hiking Backpack",             // one word to one word
            "skipping ropes, Speed Jump Rope",       // phrase to phrase
            "northpeak trainers, Trail Running Shoes", // word to phrase, with another field
            "trainers road, Road Running Shoes"})
    void findsProductsThroughSynonyms(String q, String expected) throws Exception {
        save("Hiking Backpack", "Ventilated", "Campfolk", "Outdoors", "95.00", 4.1, true);
        save("Speed Jump Rope", "Tangle-free", "Corepulse", "Fitness", "15.00", 4.2, true);
        save("Climbing Rope", "For climbing", "Campfolk", "Outdoors", "80.00", 4.2, true);
        indexing.reindexAll();

        search("q", q)
                .andExpect(jsonPath("$.items[*].name", contains(expected)))
                .andExpect(jsonPath("$.correctedQuery").isEmpty());
    }

    @ParameterizedTest
    @CsvSource({
            "sheos, shoes, 3",                       // swapped letters
            "runing, running, 2",                    // missing letter
            "trail runnning shose, trail running shoes, 1", // several mistakes
            "northpaek, northpeak, 1"})              // brand
    void correctsTyposWhenNothingMatches(String typed, String corrected, int expectedCount) throws Exception {
        search("q", typed)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.correctedQuery").value(corrected))
                .andExpect(jsonPath("$.totalItems").value(expectedCount));
    }

    @Test
    void correctionKeepsFiltersAndPaging() throws Exception {
        search("q", "sheos", "category", "Footwear", "sort", "price_asc", "size", "1", "page", "1")
                .andExpect(jsonPath("$.correctedQuery").value("shoes"))
                .andExpect(jsonPath("$.items[*].name", contains("Trail Running Shoes")))
                .andExpect(jsonPath("$.totalItems").value(2));
    }

    @Test
    void doesNotCorrectWhenTheWordsMatchOrOnlyFiltersExcludeEverything() throws Exception {
        search("q", "shoe").andExpect(jsonPath("$.correctedQuery").isEmpty());
        search("q", "shoes", "category", "Home")
                .andExpect(jsonPath("$.correctedQuery").isEmpty())
                .andExpect(jsonPath("$.totalItems").value(0));
    }

    @Test
    void ranksNameMatchesAboveDescriptionMatches() throws Exception {
        search("q", "shoes")
                .andExpect(jsonPath("$.items.length()").value(3))
                .andExpect(jsonPath("$.items[2].name").value("Gym Bag"));
    }

    @Test
    void returnsCompleteProducts() throws Exception {
        search("q", "lamp")
                .andExpect(jsonPath("$.items[0].id").isNumber())
                .andExpect(jsonPath("$.items[0].brand").value("O'Neil & Co"))
                .andExpect(jsonPath("$.items[0].price").value(30.0))
                .andExpect(jsonPath("$.items[0].tags").isEmpty())
                .andExpect(jsonPath("$.items[0].createdAt").exists());
    }

    @Test
    void combinesFilters() throws Exception {
        search("q", "shoes", "category", "Footwear", "inStock", "true", "minPrice", "90", "maxPrice", "90")
                .andExpect(jsonPath("$.items[*].name", contains("Trail Running Shoes")));
        search("q", "lamp", "brand", "O'Neil & Co")
                .andExpect(jsonPath("$.items[*].name", contains("Desk Lamp")));
        search("q", "shoes", "brand", "Stridewell")
                .andExpect(jsonPath("$.items[*].name", containsInAnyOrder("Road Running Shoes", "Gym Bag")));
    }

    @Test
    void filterValuesCannotInjectQuerySyntax() throws Exception {
        search("q", "shoes", "category", "* OR category:*")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(0));
    }

    @Test
    void sortsAndPages() throws Exception {
        search("q", "shoes", "sort", "price_asc", "size", "2")
                .andExpect(jsonPath("$.items[*].name", contains("Gym Bag", "Road Running Shoes")))
                .andExpect(jsonPath("$.totalPages").value(2));
        search("q", "shoes", "sort", "price_asc", "size", "2", "page", "1")
                .andExpect(jsonPath("$.items[*].name", contains("Trail Running Shoes")));
        search("q", "shoes", "sort", "rating")
                .andExpect(jsonPath("$.items[0].name").value("Gym Bag"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"*:*", "!!!", "\"", "{!func}price", "nosuchproduct"})
    void oddOrUnmatchedTextFindsNothingWithoutFailing(String q) throws Exception {
        search("q", q)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.totalItems").value(0));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "?q=", "?q= ", "?q=a&sort=name", "?q=a&size=101", "?q=a&minPrice=2&maxPrice=1", "?q=a&minRating=6"})
    void rejectsInvalidQueries(String query) throws Exception {
        mockMvc.perform(get("/api/search" + query))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errors.length()").value(1));
    }

    private ResultActions search(String... namesAndValues) throws Exception {
        var request = get("/api/search");
        for (int i = 0; i < namesAndValues.length; i += 2) {
            request.param(namesAndValues[i], namesAndValues[i + 1]);
        }
        return mockMvc.perform(request);
    }

    private void save(String name, String description, String brand, String category, String price,
            double rating, boolean inStock) {
        repository.save(new Product(new ProductRequest(name, description, brand, category,
                new BigDecimal(price), rating, inStock, List.of())));
    }
}
