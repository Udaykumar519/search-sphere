#!/usr/bin/env python3
"""Measures search quality against queries.json. Read-only; needs only Python 3.

  python3 relevance/evaluate.py            the search API, as visitors use it
  python3 relevance/evaluate.py --stages   earlier ranking setups, sent directly to Solr

queries.json names product types instead of ids. This script turns them into the matching
product ids of the current catalogue: "best" counts 2 points, "acceptable" counts 1.
"""
import argparse
import json
import math
import time
import urllib.parse
import urllib.request
from pathlib import Path

K = 10
ALL_FIELDS = "name brandText categoryText tagsText description"
BOOSTED = "name^5 brandText^3 categoryText^2 tagsText^2 description"
STAGES = {
    "Name only": {"qf": "name"},
    "All fields, equal weights": {"qf": ALL_FIELDS},
    "All fields, boosted": {"qf": BOOSTED},
    "Boosted + phrase preference": {"qf": BOOSTED, "pf": "name^10"},
}


def get(url, **params):
    with urllib.request.urlopen(url + "?" + urllib.parse.urlencode(params)) as response:
        return json.load(response)


def grades(label, catalogue):
    """Points per product id; products that are not relevant are left out."""
    result = {}
    for product in catalogue:
        if label.get("brand", product["brand"]) != product["brand"]:
            continue
        for key, points in (("best", 2), ("acceptable", 1)):
            if any(product["name"].endswith(" " + kind) for kind in label.get(key, [])):
                result[str(product["id"])] = points
    return result


def score(ids, relevant):
    gains = [relevant.get(i, 0) for i in ids[:K]]
    dcg = sum(gain / math.log2(rank + 2) for rank, gain in enumerate(gains))
    ideal = sum(gain / math.log2(rank + 2) for rank, gain in enumerate(sorted(relevant.values(), reverse=True)[:K]))
    first = next((rank for rank, gain in enumerate(gains) if gain), None)
    return {
        "precision": sum(gain > 0 for gain in gains) / K,
        "mrr": 0 if first is None else 1 / (first + 1),
        "ndcg": dcg / ideal,
        "empty": not ids,
    }


def evaluate(name, search, labels, relevant, verbose):
    scores = [score(search(label["q"]), relevant[label["q"]]) for label in labels]
    mean = {key: sum(s[key] for s in scores) / len(scores) for key in scores[0]}
    print(f"| {name} | {mean['precision']:.3f} | {mean['mrr']:.3f} | {mean['ndcg']:.3f} | "
          f"{sum(s['empty'] for s in scores)} of {len(scores)} |")
    if verbose:
        for label, s in sorted(zip(labels, scores), key=lambda pair: pair[1]["ndcg"]):
            if s["ndcg"] < 0.95:
                print(f"    {label['q']:22} P@{K} {s['precision']:.1f}  NDCG {s['ndcg']:.2f}"
                      f"{'  (no results)' if s['empty'] else ''}")


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--api", default="http://localhost:8080")
    parser.add_argument("--solr", default="http://localhost:8983/solr/products")
    parser.add_argument("--stages", action="store_true")
    parser.add_argument("--verbose", action="store_true", help="also list the weakest queries")
    args = parser.parse_args()

    labels = json.loads(Path(__file__).with_name("queries.json").read_text())
    catalogue = get(args.solr + "/select", q="*:*", rows=100000, fl="id,name,brand")["response"]["docs"]
    relevant = {label["q"]: grades(label, catalogue) for label in labels}
    unmatched = [q for q, ids in relevant.items() if not ids]
    if unmatched:
        raise SystemExit(f"No product in the catalogue matches the labels of: {unmatched}")

    print(f"{len(labels)} queries, {len(catalogue)} products\n")
    print(f"| Setup | Precision@{K} | MRR@{K} | NDCG@{K} | No results |\n|---|---|---|---|---|")
    if args.stages:
        for name, params in STAGES.items():
            def search(q, params=params):
                found = get(args.solr + "/select", q=q.lower(), defType="edismax", mm="100%", rows=K,
                            sort="score desc, id asc", **params)
                return [doc["id"] for doc in found["response"]["docs"]]
            evaluate(name, search, labels, relevant, args.verbose)
        return

    def search(q):
        return [str(item["id"]) for item in get(args.api + "/api/search", q=q, size=K)["items"]]
    evaluate("Search API", search, labels, relevant, args.verbose)

    for label in labels:  # warm up, so the first slow requests do not distort the timings
        search(label["q"])
    times = []
    for _ in range(25):
        for label in labels:
            start = time.perf_counter()
            search(label["q"])
            times.append((time.perf_counter() - start) * 1000)
    times.sort()
    p50, p95, p99 = (times[int(len(times) * p)] for p in (0.50, 0.95, 0.99))
    print(f"\nLatency over {len(times)} requests, one at a time: p50 {p50:.1f} ms, p95 {p95:.1f} ms, p99 {p99:.1f} ms")


if __name__ == "__main__":
    main()
