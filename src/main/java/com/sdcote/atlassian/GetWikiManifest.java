package com.sdcote.atlassian;

import coyote.commons.cfg.Config;
import coyote.commons.cfg.ConfigurationException;
import coyote.commons.log.Log;
import coyote.commons.rtw.*;
import coyote.commons.rtw.writer.CsvWriter;
import coyote.commons.vault.VaultEntry;

import java.io.IOException;

public class GetWikiManifest {

    static {
        Log.initDevelopmentLogging();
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
        config.set(ConfigTag.QUERY, "space=\"NAV\"");

        // Create and configure our reader
        FrameReader reader = new ConfluenceFrameReader();
        reader.setConfiguration(config);

        // Create a transformation engine to run the reader
        TransformEngine engine = new DefaultTransformEngine();

        // Add the reader to the engine
        engine.setReader(reader);

        // We can add other components if we want
        FrameWriter writer = new CsvWriter();
        Config writerConfig = new Config();
        writerConfig.set(ConfigTag.TARGET,"manifest.csv");
        writerConfig.set(ConfigTag.HEADER, true);
        writer.setConfiguration(writerConfig);
        engine.addWriter(writer);

        // Have the fixture run the engine
        Atlassian.run(engine);


    }
}
