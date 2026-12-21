package com.example

import com.example.data.model.SearchEngine
import com.example.data.model.SearchEngineRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

  @Test
  fun addition_isCorrect() {
    assertEquals(4, 2 + 2)
  }

  @Test
  fun testAllNineSearchEnginesUrlEncodingAndRouting() {
    val sampleQuery = "silent browser 2026 & privacy"
    val engines = SearchEngine.values()
    assertEquals(9, engines.size)

    for (engine in engines) {
      val url = engine.buildSearchUrl(sampleQuery)
      assertTrue("Engine ${engine.name} URL should start with https", url.startsWith("https://"))
      assertTrue("Engine ${engine.name} URL should contain encoded query", url.contains("silent") && url.contains("privacy"))
    }

    // Explicitly test Yahoo Search & Microsoft Edge (Bing)
    val yahooUrl = SearchEngine.YAHOO.buildSearchUrl(sampleQuery)
    assertTrue(yahooUrl.startsWith("https://search.yahoo.com/search?p="))
    assertTrue(yahooUrl.contains("silent+browser"))

    val edgeUrl = SearchEngine.BING.buildSearchUrl(sampleQuery)
    assertTrue(edgeUrl.startsWith("https://www.bing.com/search?q="))
    assertTrue(edgeUrl.contains("form=EDGE"))

    // Test registry resolution for aliases
    assertEquals(SearchEngine.SILENT, SearchEngineRegistry.findById("silent_multi"))
    assertEquals(SearchEngine.BING, SearchEngineRegistry.findById("edge"))
    assertEquals(SearchEngine.BING, SearchEngineRegistry.findById("bing"))
    assertEquals(SearchEngine.YAHOO, SearchEngineRegistry.findById("yahoo"))
    assertEquals(SearchEngine.QWANT, SearchEngineRegistry.findById("qwant"))
  }
}
