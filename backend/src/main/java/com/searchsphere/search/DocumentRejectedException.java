package com.searchsphere.search;

// Solr is working but refuses this data, so sending it again unchanged will not help.
public class DocumentRejectedException extends SearchUnavailableException {

    public DocumentRejectedException(Throwable cause) {
        super(cause);
    }
}
