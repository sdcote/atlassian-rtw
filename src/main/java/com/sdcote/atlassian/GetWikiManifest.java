package com.sdcote.atlassian;

import coyote.commons.cfg.Config;
import coyote.commons.cfg.ConfigurationException;
import coyote.commons.log.Log;
import coyote.commons.rtw.*;
import coyote.commons.rtw.reader.ConfluenceLinkReader;
import coyote.commons.rtw.writer.ConsoleWriter;
import coyote.commons.rtw.writer.CsvWriter;
import coyote.commons.vault.VaultEntry;

import java.io.IOException;

/**
 * https://developer.atlassian.com/server/confluence/advanced-searching-using-cql/
 */
public class GetWikiManifest {

    static {
        Log.initDevelopmentLogging();
        //Log.stopLogging(Log.DEBUG);
        Log.stopLogging(Log.TRACE);
    }


    /**
     * This is used to help develop a reusable RTW component that can be used
     * to read a variety of data types into a DataFrame.
     *
     * <p>While it would be easier to just write a simple loop for retrieving
     * data, we are going to write code that can be reused in a variety of
     * situations. To that end, we will use the RTW cycle and read our data
     * through an RTW Reader that operates in a TransformContext. While this
     * code may be slightly obtuse, the resulting code will be highly reusable
     * for future tasks.</p>
     *
     * @param args
     * @throws IOException
     */
    public static void main(String[] args) throws IOException, ConfigurationException {
        // Read in our secrets
        VaultEntry vaultEntry = Atlassian.getVaultEntry("AtlassianAPI");

        // Create a configuration object. Normally this would be read in from a file.
        Config config = new Config();
        config.set(ConfigTag.SOURCE, vaultEntry.get("url"));
        config.set(ConfigTag.USERNAME, vaultEntry.get("username"));
        config.set(ConfigTag.PASSWORD, vaultEntry.get("password"));
        config.set(ConfigTag.FLATTEN, true);
        //config.set(ConfigTag.QUERY, "space=\"SI\" AND type = \"page\" AND lastmodified<=\"2023-01-01\"");
        //config.set(ConfigTag.QUERY, "space=\"NAV\"");

        // "Contains" uses the tilde
        //config.set(ConfigTag.QUERY, "space=\"SI\" AND title ~ \"ARIA\"");
        // Wildcards are supported
        //config.set(ConfigTag.QUERY, "space=\"SI\" AND title ~ \"ARIA*\"");


        // You must use the Atlassian Account ID to find content for users  This is me
        //config.set(ConfigTag.QUERY, "space=\"SI\" AND contributor=\"712020:fdfaf599-2030-48c5-95e6-2ddc9eb0fd03\"");

        // Perform a search for a user, click on their name and look in the URL for the ID after .../people/
        //config.set(ConfigTag.QUERY, "space=\"SI\" AND contributor=\"712020:4490d3b2-cc42-40bd-8a4e-a8c838f53517\""); // Chris M
        //config.set(ConfigTag.QUERY, "space=\"SI\" AND contributor=\"712020:af8f59d0-9891-467a-9e43-05e40f55bd54\""); // Jerry F.
        //config.set(ConfigTag.QUERY, "space=\"SI\" AND contributor=\"712020:cadf2699-a1ca-489b-81ef-bb85d3d93b6f\""); // Kayla S.
        //config.set(ConfigTag.QUERY, "space=\"SI\" AND contributor=\"712020:afc2d235-d62e-4f8c-bdf0-44e2365d871d\""); // Brad S.
        //config.set(ConfigTag.QUERY, "space=\"SI\" AND contributor=\"712020:fd5042c3-98b6-4c3a-8e8a-bb664a8d6fcc\""); // Jess A.
        //config.set(ConfigTag.QUERY, "space=\"SI\" AND contributor=\"712020:fd5042c3-98b6-4c3a-8e8a-bb664a8d6fcc\""); // Prabha T.

        //config.set(ConfigTag.QUERY, "space=\"NAV\" AND type = \"page\" ORDER BY lastModified ASC"); // all content oldest to newest

        // all pages not updated within the last year
        config.set(ConfigTag.QUERY, "space=\"NAV\" AND type = \"page\" AND lastModified <= now(\"-52w\") ORDER BY lastModified ASC");


        // Create and configure our reader
        FrameReader reader = new ConfluenceLinkReader();
        reader.setConfiguration(config);

        // Create a transformation engine to run the reader
        TransformEngine engine = new DefaultTransformEngine();

        // Add the reader to the engine
        engine.setReader(reader);

        // We can add other components if we want
        engine.addWriter(new ConsoleWriter());
        addCsvWriter(engine,"manifest.csv");

        // Have the fixture run the engine
        Atlassian.run(engine);

    }


    /**
     * Add a CSV writer to the engine, to write out all the retrieved data.
     *
     * @param engine the engine to update
     * @param filename the name for the CSV file.
     */
    private static void addCsvWriter(TransformEngine engine, String filename) {
        try {
            FrameWriter writer = new CsvWriter();
            Config writerConfig = new Config();
            writerConfig.set(ConfigTag.TARGET, filename);
            writerConfig.set(ConfigTag.HEADER, true);
            writer.setConfiguration(writerConfig);
            engine.addWriter(writer);
        } catch (ConfigurationException e) {
            // ignore
        }
    }
}
