package com.riksdo.aistudio.api;

import org.springframework.stereotype.Service;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
public class GoogleTrendsService {
  private static final String FEED_URL = "https://trends.google.com/trending/rss?geo=IN";
  private static final String TRENDS_NAMESPACE = "https://trends.google.com/trending/rss";

  public record TrendItem(int rank, String title, String approximateTraffic, String publishedAt) {}

  public List<TrendItem> fetchIndiaTrends() {
    HttpURLConnection connection = null;
    try {
      connection = (HttpURLConnection) new URL(FEED_URL).openConnection();
      connection.setRequestMethod("GET");
      connection.setConnectTimeout(8000);
      connection.setReadTimeout(10000);
      connection.setRequestProperty("User-Agent", "RIKSDO-AI-Studio/1.0");
      connection.setRequestProperty("Accept", "application/rss+xml, application/xml, text/xml");
      int status = connection.getResponseCode();
      if (status < 200 || status >= 300) {
        throw new IllegalStateException("Google Trends feed returned HTTP " + status);
      }

      DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
      factory.setNamespaceAware(true);
      factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
      factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
      factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
      factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
      factory.setXIncludeAware(false);
      factory.setExpandEntityReferences(false);

      try (InputStream input = connection.getInputStream()) {
        var document = factory.newDocumentBuilder().parse(input);
        NodeList nodes = document.getElementsByTagName("item");
        List<TrendItem> trends = new ArrayList<>();
        for (int i = 0; i < nodes.getLength() && trends.size() < 10; i++) {
          if (!(nodes.item(i) instanceof Element item)) continue;
          String title = childText(item, "title");
          if (title.isBlank() || isRestrictedTopic(title)) continue;
          String traffic = namespaceText(item, "approx_traffic");
          String published = childText(item, "pubDate");
          trends.add(new TrendItem(trends.size() + 1, title, traffic, published));
        }
        return List.copyOf(trends);
      }
    } catch (Exception error) {
      throw new IllegalStateException("India trend feed is temporarily unavailable.", error);
    } finally {
      if (connection != null) connection.disconnect();
    }
  }

  private String childText(Element parent, String name) {
    NodeList nodes = parent.getElementsByTagName(name);
    return nodes.getLength() == 0 ? "" : nodes.item(0).getTextContent().trim();
  }

  private String namespaceText(Element parent, String localName) {
    NodeList nodes = parent.getElementsByTagNameNS(TRENDS_NAMESPACE, localName);
    if (nodes.getLength() == 0) nodes = parent.getElementsByTagName("ht:" + localName);
    return nodes.getLength() == 0 ? "" : nodes.item(0).getTextContent().trim();
  }

  private boolean isRestrictedTopic(String title) {
    String value = title.toLowerCase(Locale.ROOT);
    String[] blocked = {
        "betting", "casino", "gambling", "lottery", "porn", "xxx", "nude",
        "cocaine", "heroin", "methamphetamine", "marijuana", "cannabis",
        "suicide", "self-harm", "self harm", "murder", "terrorism", "terrorist",
        "bomb", "firearm", "gun", "weapon", "knife", "alcohol", "beer", "wine",
        "vodka", "cigarette", "vape", "smoking"
    };
    for (String term : blocked) {
      if (value.contains(term)) return true;
    }
    return false;
  }
}
