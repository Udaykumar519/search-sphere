package com.searchsphere.search;

public class SearchUnavailableException extends RuntimeException {

    public SearchUnavailableException(Throwable cause) {
        super("The search engine is unavailable or rejected the request", cause);
    }
}
