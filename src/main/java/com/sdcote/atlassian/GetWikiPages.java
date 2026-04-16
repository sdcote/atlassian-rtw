package com.sdcote.atlassian;

import coyote.commons.cfg.Config;
import coyote.commons.cfg.ConfigurationException;
import coyote.commons.log.Log;
import coyote.commons.rtw.*;
import coyote.commons.rtw.reader.ConfluenceLinkReader;
import coyote.commons.rtw.reader.ConfluencePageReader;
import coyote.commons.rtw.writer.ConsoleWriter;
import coyote.commons.rtw.writer.CsvWriter;
import coyote.commons.vault.VaultEntry;

import java.io.IOException;

/**
 * https://developer.atlassian.com/server/confluence/advanced-searching-using-cql/
 */
public class GetWikiPages {

    static {
        Log.initDevelopmentLogging();
        //Log.stopLogging(Log.DEBUG);
        //Log.stopLogging(Log.TRACE);
    }


    /**
     * This is used to help develop a reusable RTW component that can be used
     * to read a variety of data types into a DataFrame.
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
        config.set(ConfigTag.FLATTEN, false);
        config.set(ConfigTag.LIMIT, 3);

        config.set(ConfigTag.QUERY, "space=\"NAV\" AND type = \"page\" ORDER BY lastModified ASC"); // all content oldest to newest


        // Create and configure our reader
        FrameReader reader = new ConfluencePageReader();
        reader.setConfiguration(config);

        // Create a transformation engine to run the reader
        TransformEngine engine = new DefaultTransformEngine();

        // Add the reader to the engine
        engine.setReader(reader);

        // We can add other components if we want
        engine.addWriter(new ConsoleWriter());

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
