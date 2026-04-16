package coyote.commons.rtw.reader;

import coyote.commons.dataframe.DataFrame;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

public class ConfluencePageReaderTest {

    @Test
    public void testIsPage() {
        ConfluencePageReader reader = new ConfluencePageReader();

        // Hierarchical format
        DataFrame hierarchical = new DataFrame();
        DataFrame content = new DataFrame();
        content.add("type", "page");
        hierarchical.add("content", content);
        // The current implementation in ConfluencePageReader checks for a root "type" field
        // which matches the description in the issue, even if it might be wrong based on common sense.
        // Let's re-read the issue description to be sure.
        // "check the "type" field in the nested "content" frame."
        // Wait, the current code (ConfluencePageReader.java line 31) does:
        // if (frame != null && PAGE_TYPE.equalsIgnoreCase(frame.getAsString(TYPE_FIELD)))
        // where TYPE_FIELD = "type". This checks the ROOT "type" field.
        // The issue says: "supporting a normal hierarchical frame and check the "type" field in the nested "content" frame."
        // AND "check the "content.type" field in the flattened format"
        
        // Actually, looking at the JSON in the issue description:
        // Hierarchical:
        // "content": { "id": "4364632078", "type": "page", ... }
        // Flattened:
        // "content.type": "page", ...

        // So the current code `frame.getAsString("type")` is WRONG even for hierarchical if it's supposed to be under "content".
        // HOWEVER, the hierarchical JSON also has "entityType": "content" and "iconCssClass": "aui-icon content-type-page".
        // Wait, let me look at the hierarchical JSON again.
        /*
        {
          "content": {
            "id": "4364632078",
            "type": "page",
            ...
          },
          ...
        }
        */
        // There is no root "type" field in the provided JSON.
        // If the current code checks `frame.getAsString("type")`, it's probably always returning null for the provided JSON.
        
        // Let's implement the test cases based on the description.
        
        // 1. Hierarchical: content.type == "page"
        DataFrame normal = new DataFrame();
        DataFrame c = new DataFrame();
        c.add("type", "page");
        c.add("id", "123");
        normal.add("content", c);
        
        // 2. Flattened: content.type == "page"
        DataFrame flattened = new DataFrame();
        flattened.add("content.type", "page");
        flattened.add("content.id", "123");

        assertTrue(reader.isPage(normal), "Should recognize hierarchical page");
        assertTrue(reader.isPage(flattened), "Should recognize flattened page");
        
        DataFrame notAPage = new DataFrame();
        notAPage.add("content.type", "blogpost");
        assertFalse(reader.isPage(notAPage), "Should not recognize blogpost as page");
    }

    @Test
    public void testGetPageId() {
        ConfluencePageReader reader = new ConfluencePageReader();

        // Hierarchical format
        DataFrame hierarchical = new DataFrame();
        DataFrame content = new DataFrame();
        content.add("type", "page");
        content.add("id", "12345");
        hierarchical.add("content", content);

        // Flattened format
        DataFrame flattened = new DataFrame();
        flattened.add("content.type", "page");
        flattened.add("content.id", "67890");

        assertEquals("12345", reader.getPageId(hierarchical));
        assertEquals("67890", reader.getPageId(flattened));
    }
}
