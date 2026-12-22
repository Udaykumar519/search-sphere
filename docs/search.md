# How search works

`GET /api/search` queries Solr. Browsing without search text (`GET /api/products`)
queries PostgreSQL, which stays the source of truth. The Solr index is a copy, updated
automatically as described in [indexing.md](indexing.md).

## Schema

Defined in `infrastructure/solr/products/conf/schema.xml`.

| Fields | Type | Used for |
|---|---|---|
| `name`, `description` | Text, split into words | Searching |
| `brandText`, `categoryText`, `tagsText` | Text copies of the exact fields | Searching |
| `nameSuggest` | Beginnings of each word in the name | Suggestions while typing |
| `spelling` | Unstemmed copy of all the text above | Correcting typos |
| `brand`, `category`, `tags` | Exact strings | Filtering |
| `version` | Number | Ignoring updates older than the indexed one |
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
- If there is no correction either, products matching only some of the words are shown. The
  response sets `partialMatch`, and the website says so.
- Names with the words next to each other and in order are preferred.
- Category and brand counts ignore their own filter, so other choices stay visible.
- Matching words are returned as marked text pieces in `highlights`, not as HTML.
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

**Stemming** (number of results, searching all text):

| Search | Plain words | Stemmed | Stemmed index, plain query |
|---|---|---|---|
| shoe | 60 | 240 | 240 |
| boot | 0 | 180 | 180 |
| running | 120 | 120 | 0 |
| shoes | 180 | 240 | 0 |
| insulation | 0 | 180 | 0 |
| used | 0 | 720 | 0 |

- Without stemming, "boot" misses every pair of boots.
- Stemming also has false matches: "used" finds products described as "for daily use" or
  "useful", because all three words share a stem.
- The last column shows why both sides need the same analysis. The index holds "run" and
  "shoe", so an unstemmed search for "running" or "shoes" finds nothing.

## Relevance measurements

`relevance/queries.json` holds 40 searches with the product types that should be found.
`relevance/evaluate.py` turns them into product ids and scores the first 10 results:

- **Precision@10:** the share of those results that are relevant.
- **MRR@10:** how near the top the first relevant result is.
- **NDCG@10:** whether the most relevant results come first.

```bash
python3 relevance/evaluate.py --verbose   # the search API, plus latency
python3 relevance/evaluate.py --stages    # earlier ranking setups
```

Results on 22 December 2026, 2,880 products:

| Setup | Precision, MRR and NDCG | No results |
|---|---|---|
| Name only | 0.325 | 27 of 40 |
| All fields | 0.575 | 17 of 40 |
| All fields, synonyms | 0.750 | 10 of 40 |
| All fields, synonyms, typo correction | 0.825 | 7 of 40 |
| All of these, partial matches (current) | 0.950 | 2 of 40 |

The two searches that still find nothing are "phone charger" and "lunch box".

Latency of the search API over 1,000 requests, sent one at a time on a MacBook Air M4 with
everything in Docker: p50 4.8 ms, p95 9.0 ms, p99 11.2 ms. This is not a load test.

How far to trust these numbers:

- All three measures are equal because each search either found only relevant products or
  found nothing. The demo names are so regular that ranking is hardly tested: boosts and
  phrase preference made no measurable difference here.
- The expected results were written by the developer, not collected from real shoppers.
- Some searches use words from the synonym list, which flatters the synonym result.

## Known limitations

- Typo correction needs the first letter to be right, a word of at least 4 letters, and at
  most 2 mistakes per word.
- Synonyms are a small hand-written list. Misspelled ones ("trianers") are not corrected,
  because corrections come only from words in the catalogue.
- Partial matches can be very broad: "mouse for work" finds 1,485 products because "for" is
  a common word. The best matches still come first.
- Suggestions are product names, so similar products can fill the list.
