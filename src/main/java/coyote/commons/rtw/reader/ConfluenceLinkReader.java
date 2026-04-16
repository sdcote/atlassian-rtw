package coyote.commons.rtw.reader;

import com.sdcote.atlassian.ApiResponse;
import com.sdcote.atlassian.Atlassian;
import com.sdcote.atlassian.PageInfo;
import coyote.commons.DataFrameUtil;
import coyote.commons.StringUtil;
import coyote.commons.cfg.Config;
import coyote.commons.cfg.ConfigurationException;
import coyote.commons.dataframe.DataFrame;
import coyote.commons.dataframe.DataFrameException;
import coyote.commons.log.Log;
import coyote.commons.rtw.ConfigTag;
import coyote.commons.rtw.FrameReader;
import coyote.commons.rtw.context.TransactionContext;
import coyote.commons.rtw.context.TransformContext;

import java.net.URI;
import java.net.URISyntaxException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/**
 * The purpose of this reader is to retrieve information about confluence pages.
 *
 * <p>The primary use case is to collect links to pages that meet some criteria, such as age, or authors. Other listeners and
 * transforms can operate on that list. Additionally, the list can be output to a variety of formats and read as input to other jobs
 * that can use the links to perform more detailed processing.</p>
 */
public class ConfluenceLinkReader extends AbstractFrameReader implements FrameReader {
    private static final String DEFAULT_BATCH_SIZE = "250";

    /**
     * The current batch of records received.
     */
    private final List<DataFrame> currentPage = new ArrayList<>();
    /**
     * The details about the current page of data received from the API.
     */
    private final PageInfo pageInfo = new PageInfo();
    /**
     * This is the basicAuth string to use for authentication.
     */
    protected String authToken = null;
    /**
     * The current row index, what has been read by the reader (not the batch).
     */
    private int currentRow = 0;

    /**
     * Set the configuration for this component
     *
     * @param cfg the configuration to set
     * @throws ConfigurationException if the configuration is not valid for this component in any way.
     */
    @Override
    public void setConfiguration(Config cfg) throws ConfigurationException {
        super.setConfiguration(cfg);

        // check our configuration
        if (StringUtil.isBlank(cfg.getString(ConfigTag.USERNAME)))
            throw new ConfigurationException("'" + ConfigTag.USERNAME + "' is required");

        if (StringUtil.isBlank(cfg.getString(ConfigTag.PASSWORD)))
            throw new ConfigurationException("'" + ConfigTag.PASSWORD + "' is required");

        if (StringUtil.isBlank(cfg.getString(ConfigTag.SOURCE)))
            throw new ConfigurationException("'" + ConfigTag.SOURCE + "' is required");

        if (StringUtil.isBlank(cfg.getString(ConfigTag.QUERY)))
            throw new ConfigurationException("'" + ConfigTag.QUERY + "' is required");

        if (StringUtil.isBlank(cfg.getString(ConfigTag.BATCH))) {
            getConfiguration().set(ConfigTag.BATCH, DEFAULT_BATCH_SIZE);
        } else {
            try {
                configuration.getAsInt(ConfigTag.BATCH);
            } catch (DataFrameException e) {
                throw new ConfigurationException(String.format("The configuration value of '%s' in '%s' is not a valid integer", cfg.getString(ConfigTag.BATCH), ConfigTag.BATCH));
            }
        }

        try {
            getEndPoint(pageInfo);
        } catch (Exception e) {
            throw new ConfigurationException("Could not generate a valid URI from configuration setting (query string may be invalid)");
        }
    }

    /**
     * @return true if the reader is to flatten data into dotted-name notation,
     * false (default) to keep the dataframe nesting.
     */
    private boolean isFlattening() {
        if (configuration.containsIgnoreCase(ConfigTag.FLATTEN)) {
            return configuration.getBoolean(ConfigTag.FLATTEN);
        } else return false;
    }

    /**
     * @return the number of records to be retrieved at a time from the source.
     */
    public int getBatch() {
        try {
            return configuration.getAsInt(ConfigTag.BATCH);
        } catch (DataFrameException e) {
            return 0;
        }
    }

    /**
     * All components are initialized through the {@code open(TransformContext)} method.
     *
     * <p>A last check of the configuration parameters should be performed here
     * to make sure there are no issues or conflicts with other settings. For
     * example, settings that were present during configuration may have changed
     * at the time of initialization. If there are any issues during
     * initialization, place an error in the Transform context:
     * {@code context.setError("Initialization error");}</p>
     *
     * <p>Once all components have been initialized, the engine will start
     * running, unless there is an error in the Transform context.</p>
     *
     * @param context The transform context all components share.
     */
    @Override
    public void open(TransformContext context) {
        super.open(context);
        // perform our configuration

        String credentials = getConfiguration().getString(ConfigTag.USERNAME) + ":" + getConfiguration().getString(ConfigTag.PASSWORD);
        authToken = "Basic " + Base64.getEncoder().encodeToString(credentials.getBytes());

        pageInfo.setBatchSize(getConfiguration().getInt(ConfigTag.BATCH));
    }

    /**
     * Read and return a frame.
     *
     * <p>It is possible to return a null frame. This may be caused by a timeout
     * waiting for data to arrive. In such cases, the engine will continue the
     * loop, skipping any frame processing. The loop will only be exited if the
     * transform context is in error or if the reader returns true on the call
     * to check {@code eof()}.
     *
     * @param context the context containing data related to the current transaction.
     * @return the dataframe containing the data record, null if no record was read
     */
    @Override
    public DataFrame read(TransactionContext context) {
        // If we have no idea how many to expect OR are not at EOF
        if (pageInfo.getResultSize() < 0 || currentRow <= pageInfo.getResultSize()) {

            // if there is no data in the current page
            if (currentPage.isEmpty()) {
                // load the next page of data
                nextPage(context);
            }

            // if we still have no records...assume a premature EOF condition
            if (currentPage.isEmpty()) {
                if (StringUtil.isNotBlank(context.getErrorMessage())) Log.error(context.getErrorMessage());
                context.setError("Unexpected end of data: expected " + pageInfo.getResultSize() + " read in " + currentRow);

                // make sure we register as EOF
                pageInfo.setResultSize(currentRow);
                return null;
            }

            // increment the current row
            currentRow++;

            // if the current row matches the expected result size, flag this as the
            // last frame in the transaction context
            if ((currentRow == pageInfo.getResultSize()) || (getReadLimit() > 0 && currentRow == getReadLimit())) {
                context.setLastFrame(true);
            }

            // take the next record from the top of the page
            return currentPage.removeFirst();

        } // !eof

        // support TransactionContext.setLastFrame( true )
        if (this.pageInfo.getResultSize() >= 0 && pageInfo.getResultSize() == currentRow) {
            context.setLastFrame(true);
        }

        return null;
    }


    /**
     * @return true if there are no more records to be read, false to keep
     * reading.
     */
    @Override
    public boolean eof() {
        if (pageInfo.getResultSize() >= 0)
            return currentRow >= pageInfo.getResultSize();
        else
            return getReadLimit() > 0 && currentRow >= getReadLimit();
    }


    /**
     * Retrieve the next batch of records into our buffer.
     */
    private void nextPage(TransactionContext context) {
        Log.trace(String.format("loading page - %s", pageInfo));

        try {
            // Get the next batch of records
            ApiResponse response = Atlassian.callApi(authToken, getEndPoint(pageInfo));
            Log.debug(this.getClass().getSimpleName() + " - Response reports total size as " + response.getTotalSize());
            pageInfo.setResultSize(response.getTotalSize());

            // add them to the current page
            for (final DataFrame frame : response.getResults()) {
                if (isFlattening()) currentPage.add(DataFrameUtil.flatten(frame));
                else currentPage.add(frame);
            }

            if(StringUtil.isNotBlank(response.getNextLink())) {
                pageInfo.setNextLink(response.getNextLink());
                Log.debug("Using the next link of "+ pageInfo.getNextLink());
            } else{
                Log.debug("Next link is not detected. This is the last batch of data.");
            }

        } catch (Exception e) {
            context.setError("The Reader could not query the instance: " + e.getMessage());
            context.setState("Read Error");
        }

    }

    private URI getEndPoint(PageInfo pageInfo) throws URISyntaxException {
        StringBuilder b = new StringBuilder();
        b.append(getConfiguration().getString(ConfigTag.SOURCE));

        // If we have a link to the next batch of data use it
        if (StringUtil.isNotBlank(pageInfo.getNextLink())){
            b.append(pageInfo.getNextLink());
        } else {
            // ... otherwise assume this is the first call
            b.append("/wiki/rest/api/search?cql=");
            b.append(URLEncoder.encode(getConfiguration().getString(ConfigTag.QUERY), StandardCharsets.UTF_8));
            b.append("&limit=");
            b.append(pageInfo.getBatchSize());
            if (!retrieveExcerpt()) b.append("&excerpt=none");
        }
        return new URI(b.toString());
    }

    private boolean retrieveExcerpt() {
        return false;
    }
}
