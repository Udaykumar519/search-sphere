package com.searchsphere.product;

// Published inside the transaction that changes a product.
public record ProductChanged(Type type, long productId, long version) {

    public enum Type { CREATED, UPDATED, DELETED }
}
