package com.searchsphere.search;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

// Talks to the "products" core over Solr's JSON HTTP API.
@Component
public class SolrClient {

    private final RestClient http;

    public SolrClient(@Value("${solr.url}") String url) {
        // Without timeouts, a stuck Solr would also tie up our own request threads.
        HttpClient client = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(2))
                .build();
        JdkClientHttpRequestFactory requests = new JdkClientHttpRequestFactory(client);
        requests.setReadTimeout(Duration.ofSeconds(30));
        this.http = RestClient.builder().baseUrl(url).requestFactory(requests).build();
    }

    // Adds documents, replacing any that have the same id.
    public void add(List<ProductDocument> documents) {
        update(documents);
    }

    // Makes everything sent so far durable and visible to searches.
    public void commit() {
        update(Map.of("commit", Map.of()));
    }

    public SearchResult search(MultiValueMap<String, String> params) {
        try {
            return http.post().uri("/select").contentType(MediaType.APPLICATION_FORM_URLENCODED).body(params)
                    .retrieve().body(SearchResult.class);
        } catch (RestClientException exception) {
            throw new SearchUnavailableException(exception);
        }
    }

    private void update(Object body) {
        try {
            http.post().uri("/update").contentType(MediaType.APPLICATION_JSON).body(body)
                    .retrieve().toBodilessEntity();
        } catch (RestClientException exception) {
            throw new SearchUnavailableException(exception);
        }
    }

    public record SearchResult(Matches response, Spellcheck spellcheck, Facets facets,
            Map<String, Map<String, List<String>>> highlighting) {

        // The corrected spelling of the whole query, or null if Solr has none.
        public String correction() {
            return spellcheck == null || spellcheck.collations() == null
                    ? null : spellcheck.collations().get("collation");
        }
    }

    public record Matches(long numFound, List<ProductDocument> docs) {
    }

    // Names match the facets requested in SearchService. Solr omits a facet it did not calculate.
    public record Facets(Facet categories, Facet brands) {
    }

    public record Facet(List<Bucket> buckets) {
    }

    public record Bucket(String val, long count) {
    }

    // Solr calls a corrected version of the whole query a "collation".
    public record Spellcheck(Map<String, String> collations) {
    }
}
