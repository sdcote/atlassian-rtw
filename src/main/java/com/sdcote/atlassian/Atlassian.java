package com.sdcote.atlassian;

import coyote.commons.ExceptionUtil;
import coyote.commons.StringUtil;
import coyote.commons.dataframe.DataField;
import coyote.commons.dataframe.DataFrame;
import coyote.commons.dataframe.DataFrameException;
import coyote.commons.dataframe.marshal.JSONMarshaler;
import coyote.commons.log.Log;
import coyote.commons.rtw.TransformEngine;
import coyote.commons.vault.Vault;
import coyote.commons.vault.VaultBuilder;
import coyote.commons.vault.VaultEntry;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;

public class Atlassian {

    private static final String RESULTS_FIELD = "results";
    private static final String TOTAL_SIZE_FIELD = "totalSize";
    private static final String LINKS_FIELD = "_links";
    private static final String CONTEXT_FIELD = "context";
    private static final String NEXT_FIELD = "next";

    // Throttling attributes
    private static final int MAX_CALLS_PER_MINUTE = 20;
    private static final long INTERVAL_MS = 60000L / MAX_CALLS_PER_MINUTE;
    private static long lastCallTime = 0;

    private static Vault vaultInstance = null;

    /**
     * @return the secrets vault for this project
     */
    public static Vault getVault() {
        if (vaultInstance == null) {
            VaultBuilder builder = new VaultBuilder()
                    .setProvider("Local") // case-sensitive name of the provider to load
                    .setMethod("file")
                    .setProperty("filename", "C:/Users/scote/Tools/Snap/sdcote.vault") // use complete path
                    .setProperty("password", System.getProperty("vault.password"));
            try {
                vaultInstance = builder.build();
            } catch (Exception e) {
                Log.error("Could not build the vault. Did you forget the `vault.password` system property?", e);
            }
        }
        return vaultInstance;
    }


    /**
     * Retrieve the vault entry with the given name
     *
     * @param entryName the name of the entry to retrieve
     * @return the entry in the current vault with that name or null if an entry with that name does not exist.
     */
    public static VaultEntry getVaultEntry(String entryName) {
        VaultEntry retval = null;
        Vault vault = getVault();
        if (vault != null) {
            retval = vault.getEntry(entryName);
        }
        return retval;
    }


    /**
     * Run the given engine, catching the exceptions and closing the engine when done.
     *
     * @param engine the TransformEngine to run.
     */
    public static void run(TransformEngine engine) {
        try {
            engine.run();
        } catch (final Exception e) {
            Log.fatal(String.format("%s exception: '%s' thrown running %s (%s)", e.getClass().getSimpleName(), e.getMessage(), engine.getName(), engine.getClass().getSimpleName()));
            Log.fatal(ExceptionUtil.toString(e));
            if (Log.isLogging(Log.DEBUG_EVENTS)) {
                Log.debug(ExceptionUtil.stackTrace(e));
            }
        } finally {
            try {
                engine.close();
            } catch (final IOException ignore) {
            }
            Log.trace("Transform completed: " + engine.getName());
        }
    }


    /**
     * Call the Atlassian API.
     *
     * @param authToken The token to place in the "Authorization" header
     * @param endPoint  the URI to call
     * @return an API response containing all the response data
     */
    public static ApiResponse callApi(String authToken, URI endPoint) {
        ApiResponse apiResponse = null;
        if (StringUtil.isNotBlank(authToken)) {
            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(10))
                    .build();

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(endPoint)
                    .header("Authorization", authToken)
                    .header("Accept", "application/json")
                    .GET()
                    .build();

            apiResponse = new ApiResponse(request);

            try {
                Atlassian.throttle();
                HttpResponse<String> httpResponse = client.send(request, HttpResponse.BodyHandlers.ofString());

                final int status = httpResponse.statusCode();
                apiResponse.setStatusCode(status);

                String body = httpResponse.body();


                // Debug messages
                if (Log.isLogging(Log.DEBUG_EVENTS)) {
                    Log.debug(String.format("Request:%n   %s%nResponse:%n    %s", request.toString(), status));
                    if ((status >= 200) && (status < 300)) {
                        Log.debug(String.format("Success - %s", status));
                    } else if ((status >= 300) && (status < 400)) {
                        Log.debug(String.format("Unexpected Response - %s", status));
                    } else if ((status >= 400) && (status < 500)) {
                        Log.debug(String.format("Access error - %s", status));
                    } else if (status >= 500) {
                        Log.debug(String.format("Server error - %s", status));
                    }

                    // Show error body
                    if (status >= 400 ) {
                        Log.debug(String.format("Error Response body: %s", body));
                    }
                }

                // Status of a 301 or a 302, look for a Location: header in the response and use that URL
                if (status >= 300 && status < 400) {
                    apiResponse.setLink(httpResponse.headers().firstValue("Location").toString());
                }


                if (status == 200) {
                    Log.debug(String.format("Marshaling response body of '%s%s", body.substring(0, Math.min(body.length(), 500)), body.length() <= 500 ? "'" : " ...'"));

                    // Parse the body into frames
                    List<DataFrame> frames = null;
                    try {
                        frames = JSONMarshaler.marshal(body);
                    } catch (Exception e) {
                        Log.fatal("Marshaling error.", e);
                    }

                    // Because it is possible for responses to have multiple set of data,
                    // make sure just to retrieve the first full frame of data
                    if (frames != null && !frames.isEmpty()) {
                        if (frames.size() > 1) {
                            Log.error("The response contained more than one object - only using first response object");
                        }
                        final DataFrame responseFrame = frames.getFirst();

                        final DataFrame results = (DataFrame) responseFrame.getObject(RESULTS_FIELD);

                        if (responseFrame.contains(TOTAL_SIZE_FIELD)) {
                            try {
                                apiResponse.setTotalSize(responseFrame.getAsInt(TOTAL_SIZE_FIELD));
                            } catch (DataFrameException e) {
                                Log.warn(String.format("Could not get the total size of query results - response field '%s' is not numeric (%s)", TOTAL_SIZE_FIELD, responseFrame.getAsString(TOTAL_SIZE_FIELD)));
                            }
                        }

                        // Cursor-based pagination mean we have to use the link provided for the next batch
                        if (responseFrame.contains(LINKS_FIELD)) {
                            DataFrame links = (DataFrame) responseFrame.getObject(LINKS_FIELD);
                            if (links.contains(NEXT_FIELD)) {
                                apiResponse.setNextLink(links.getAsString(CONTEXT_FIELD) + links.getAsString(NEXT_FIELD));
                            }
                        }

                        if (results != null) {
                            // Multiple results come as an array, single results are their own frame
                            if (results.isArray()) {
                                for (final DataField field : results.getFields()) {
                                    if (field.isFrame()) {
                                        apiResponse.add((DataFrame) field.getObjectValue());
                                    } else {
                                        Log.warn(String.format("Malformed response: array of records contained a %s field: %s ", field.getTypeName(), field));
                                    }
                                }
                            } else {
                                apiResponse.add(results); // This is a single result, add it to the return value
                            }
                        } else {
                            Log.info("No results assuming a singlular response");
                            apiResponse.add(responseFrame);
                        }
                    } else {
                        Log.debug("There were no valid frames in the response body");
                    }
                } else {
                    Log.fatal("Call to Asset service resulted in an HTTP response code: " + status);
                    if (Log.isLogging(Log.DEBUG_EVENTS)) Log.fatal("Failed response body: \n" + httpResponse.body());
                }
            } catch (Exception e) {
                Log.fatal("Web service call failed.", e);
            }
        } else {
            Log.fatal("Could not retrieve access token.");
        }

        return apiResponse;
    }


    /**
     * Pause a short time between batches to keep from overwhelming the service.
     */
    private static void throttle() {
        long now = System.currentTimeMillis();
        long timeSinceLastCall = now - lastCallTime;
        if (timeSinceLastCall < INTERVAL_MS) {
            long sleepTime = INTERVAL_MS - timeSinceLastCall;
            try {
                TimeUnit.MILLISECONDS.sleep(sleepTime);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new RuntimeException("Thread was interrupted during throttling", e);
            }
        }
        lastCallTime = System.currentTimeMillis();
    }

}
