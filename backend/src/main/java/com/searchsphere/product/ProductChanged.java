package com.searchsphere.product;

// Published inside the transaction that changes a product.
public record ProductChanged(long productId, long version) {
}
