package com.searchsphere.search;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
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

    // Adds documents. Solr skips any whose version is not higher than the one it already has.
    public void addIfNewer(List<ProductDocument> documents) {
        update("/update", documents);
    }

    // Adds documents, replacing any that have the same id whatever their version.
    public void overwrite(List<ProductDocument> documents) {
        update("/update?update.chain=overwrite", documents);
    }

    public void delete(List<Long> productIds) {
        update("/update", Map.of("delete", productIds.stream().map(String::valueOf).toList()));
    }

    // The indexed version of every product, read in pages. An unknown version counts as 0.
    public Map<Long, Long> versions() {
        Map<Long, Long> versions = new HashMap<>();
        String cursor = "*";
        while (true) {
            MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
            params.add("q", "*:*");
            params.add("fl", "id,version");
            params.add("sort", "id asc");
            params.add("rows", "1000");
            params.add("cursorMark", cursor);
            VersionPage page = select(params, VersionPage.class);
            page.response().docs().forEach(doc ->
                    versions.put(Long.valueOf(doc.id()), doc.version() == null ? 0 : doc.version()));
            // Solr signals the end by returning the same cursor again.
            if (cursor.equals(page.nextCursorMark())) {
                return versions;
            }
            cursor = page.nextCursorMark();
        }
    }

    // Makes everything sent so far durable and visible to searches.
    public void commit() {
        update("/update", Map.of("commit", Map.of()));
    }

    public SearchResult search(MultiValueMap<String, String> params) {
        return select(params, SearchResult.class);
    }

    private <T> T select(MultiValueMap<String, String> params, Class<T> type) {
        try {
            return http.post().uri("/select").contentType(MediaType.APPLICATION_FORM_URLENCODED).body(params)
                    .retrieve().body(type);
        } catch (RestClientException exception) {
            throw new SearchUnavailableException(exception);
        }
    }

    private void update(String path, Object body) {
        try {
            http.post().uri(path).contentType(MediaType.APPLICATION_JSON).body(body)
                    .retrieve().toBodilessEntity();
        } catch (HttpClientErrorException.BadRequest exception) {
            throw new DocumentRejectedException(exception);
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

    private record VersionPage(VersionDocs response, String nextCursorMark) {
    }

    private record VersionDocs(List<VersionDoc> docs) {
    }

    private record VersionDoc(String id, Long version) {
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
