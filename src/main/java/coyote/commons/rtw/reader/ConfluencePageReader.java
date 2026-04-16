package coyote.commons.rtw.reader;

import com.sdcote.atlassian.ApiResponse;
import com.sdcote.atlassian.Atlassian;
import coyote.commons.dataframe.DataFrame;
import coyote.commons.log.Log;
import coyote.commons.rtw.ConfigTag;
import coyote.commons.rtw.context.TransactionContext;

import java.net.URI;
import java.net.URISyntaxException;

/**
 * Retreives the entire page content for each page found in the search results.
 */
public class ConfluencePageReader extends ConfluenceLinkReader {

    private static final String CONTENT_FIELD = "content";
    private static final String ID_FIELD = "id";
    private static final String TYPE_FIELD = "type";
    private static final String PAGE_TYPE = "page";

    private static final String CONTENT_TYPE_FIELD = CONTENT_FIELD + "." + TYPE_FIELD;
    private static final String CONTENT_ID_FIELD = CONTENT_FIELD + "." + ID_FIELD;


    @Override
    public DataFrame read(TransactionContext context) {
        DataFrame frame = super.read(context);

        if (isPage(frame)) {
            String pageId = getPageId(frame);
            if (pageId != null) {
                try {
                    String baseUrl = getConfiguration().getString(ConfigTag.SOURCE);
                    // Use API v2 to get page content: /wiki/api/v2/pages/{id}?body-format=storage
                    URI endPoint = new URI(baseUrl + "/wiki/api/v2/pages/" + pageId + "?body-format=storage");
                    ApiResponse response = Atlassian.callApi(authToken, endPoint);

                    if (response != null && response.getHttpStatusCode() == 200 && !response.getResults().isEmpty()) {
                        DataFrame pageDetails = response.getResults().get(0);
                        if( pageDetails != null) frame.merge( pageDetails);
                    } else {
                        Log.warn("Could not retrieve content for page " + pageId + " (Status: " + (response != null ? response.getHttpStatusCode() : "null") + ")");
                    }
                } catch (URISyntaxException e) {
                    Log.error("Invalid URI for page content retrieval: " + e.getMessage());
                }
            }
        }

        return frame;
    }
    /**
     * Check if the given frame represents a Confluence page.
     *
     * @param frame the frame to check
     * @return true if the frame is a page, false otherwise
     */
    protected boolean isPage(DataFrame frame) {
        if (frame == null) return false;

        // Check for flattened format: content.type
        if (PAGE_TYPE.equalsIgnoreCase(frame.getAsString(CONTENT_TYPE_FIELD))) {
            return true;
        }

        // Check for hierarchical format: content { type: page }
        Object contentObj = frame.getObject(CONTENT_FIELD);
        if (contentObj instanceof DataFrame) {
            return PAGE_TYPE.equalsIgnoreCase(((DataFrame) contentObj).getAsString(TYPE_FIELD));
        }

        // Fallback to root type field if it exists (legacy or other formats)
        return PAGE_TYPE.equalsIgnoreCase(frame.getAsString(TYPE_FIELD));
    }


    /**
     * Extract the page ID from the given frame.
     *
     * @param frame the frame to check
     * @return the page ID if found, null otherwise
     */
    protected String getPageId(DataFrame frame) {
        if (frame == null) return null;

        // Check for flattened format: content.id
        String id = frame.getAsString(CONTENT_ID_FIELD);
        if (id != null) return id;

        // Check for hierarchical format: content { id: ... }
        Object contentObj = frame.getObject(CONTENT_FIELD);
        if (contentObj instanceof DataFrame) {
            return ((DataFrame) contentObj).getAsString(ID_FIELD);
        }

        // Fallback to root id field
        return frame.getAsString(ID_FIELD);
    }
}
