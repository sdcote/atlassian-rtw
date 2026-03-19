package com.sdcote.atlassian;

import coyote.commons.dataframe.DataFrame;

import java.net.http.HttpRequest;
import java.util.ArrayList;
import java.util.List;

public class ApiResponse {
    private final List<DataFrame> results = new ArrayList<>();
    private HttpRequest request = null;
    /**
     * multipurpose attribute normally used with 300 series errors containing a link to the redirected location
     */
    private String link = null;
    private int httpStatusCode = 0;
    private int totalSize = -1;
    /** Tells us what to use to get our next batch. */
    private String nextLink = null;

    public ApiResponse(HttpRequest request) {
        this.request = request;
    }

    public String getLink() {
        return link;
    }

    public void setLink(String link) {
        this.link = link;
    }

    public List<DataFrame> getResults() {
        return results;
    }

    /**
     * @return the HTTP status code (the 200 part of "200 OK")
     */
    public int getHttpStatusCode() {
        return httpStatusCode;
    }

    /**
     * @param status the HTTP status code
     */
    public void setStatusCode(final int status) {
        httpStatusCode = status;
    }

    /**
     * Add the frame to the result list.
     *
     * @param frame The next frame to add
     */
    public void add(final DataFrame frame) {
        if (frame != null) {
            results.add(frame);
        }
    }

    public int getTotalSize() {
        return totalSize;
    }

    public void setTotalSize(int size) {
        this.totalSize = size;
    }

    public void setNextLink(String link) {
        this.nextLink = link;
    }

    public String getNextLink() {
        return nextLink;
    }
}
