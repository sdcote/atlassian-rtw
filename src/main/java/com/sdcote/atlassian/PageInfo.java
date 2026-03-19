package com.sdcote.atlassian;


import coyote.commons.log.Log;

/**
 * This tracks pagination of data between requests.
 *
 * <p>If you have 100 records, but the API only allows you to retrieve 25
 * records at a time, this keeps track of what page you are on so you can
 * request the next "page" of data.</p>
 */
public class PageInfo {
    private int resultSize = -1;
    private int batchSize = 250;
    /**
     * Tells us what to use to get our next batch.
     */
    private String nextLink = null;


    public int getResultSize() {
        return resultSize;
    }

    public PageInfo setResultSize(int resultSize) {
        if (this.resultSize >= 0 && this.resultSize != resultSize) {
            Log.warn(String.format("!!!!! Row count was %d and is now %d - POSSIBLE DUPLICATES OR MISSING DATA !!!!!", this.resultSize, resultSize));
        }
        this.resultSize = resultSize;
        return this;
    }

    public int getBatchSize() {
        return this.batchSize;
    }

    public PageInfo setBatchSize(int size) {
        this.batchSize = size;
        return this;
    }

    public String getNextLink() {
        return nextLink;
    }

    public void setNextLink(String link) {
        this.nextLink = link;
    }

    @Override
    public String toString() {
        return "PageInfo [batchSize=" + batchSize + ", resultSize=" + resultSize + "]";
    }
}
