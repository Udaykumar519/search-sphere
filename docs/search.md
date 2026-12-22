# How search works

`GET /api/search` queries Solr. Browsing without search text (`GET /api/products`)
queries PostgreSQL, which stays the source of truth. The Solr index is a copy that
`POST /api/admin/reindex` rebuilds.

## Schema

Defined in `infrastructure/solr/products/conf/schema.xml`.

| Fields | Type | Used for |
|---|---|---|
| `name`, `description` | Text, split into words | Searching |
| `brandText`, `categoryText`, `tagsText` | Text copies of the exact fields | Searching |
| `spelling` | Unstemmed copy of all the text above | Correcting typos |
| `brand`, `category`, `tags` | Exact strings | Filtering |
| `price`, `rating`, `inStock`, `createdAt`, `updatedAt` | Numbers, boolean, dates | Filtering and sorting |

Text is split into words, lowercased and stemmed, so "Shoes" and "shoe" match.
Queries go through the same steps, plus synonyms. The product `id` is the unique key, so indexing
a product again replaces it.

## Query rules

- Every word must match, but each may match in a different field: "northpeak shoes"
  matches the brand and the name.
- Matches are weighted: name 5, brand 3, category 2, tags 2, description 1.
- Within those weights Solr ranks with BM25: rarer words count more, and a match in
  a short field counts more than one in a long field.
- Punctuation and Solr operators in the search text are ignored. Text with no words
  or numbers finds nothing; blank text returns a 400 error.
- Synonyms in `infrastructure/solr/products/conf/synonyms.txt` also match: "rucksack"
  finds backpacks. They work one way, from the shopper's word to the catalogue's word.
  They apply to searches only, so after editing the list run `docker compose restart solr`;
  no reindex is needed.
- If nothing matches, Solr looks for a similar spelling that does have results, with the
  same filters applied. The response then includes `correctedQuery`, and the website says
  what it searched for. A search that finds anything is never corrected.
- Filters narrow the results without changing the ranking.
- If Solr is down, search returns a 503 error and browsing keeps working.

## Experiments, 22 December 2026

2,880 generated demo products, Solr 10.1.0, every word required.

**Fields searched** (number of results):

| Search | Name only | All fields |
|---|---|---|
| shoes | 120 | 240 |
| camping | 120 | 300 |
| coffee | 0 | 60 |
| northpeak footwear | 0 | 96 |
| travel bag | 0 | 60 |
| sofa blanket | 0 | 60 |

Searching all fields answers queries that a name-only search misses completely.

**Boosts** (products with the word in their name, among the first 24 results):

| Search | Equal weights | Boosted |
|---|---|---|
| camp | 5 | 24 |
| bag, shoes, chair, watch, board | 24 | 24 |

Boosts made no difference for most of these searches, because BM25 already favours
short fields such as the name. They clearly helped "camp", which also appears in many
descriptions and tags. The weights are a starting point, not tuned values.

Not yet compared: stemming against plain word matching, and using different analysis
for indexing and queries.

## Known limitations

- Typo correction needs the first letter to be right, a word of at least 4 letters, and at
  most 2 mistakes per word.
- Synonyms are a small hand-written list. Misspelled ones ("trianers") are not corrected,
  because corrections come only from words in the catalogue.
- No autocomplete.
- Requiring every word means one unmatched word gives no results.
- Product changes appear in search only after a reindex.
