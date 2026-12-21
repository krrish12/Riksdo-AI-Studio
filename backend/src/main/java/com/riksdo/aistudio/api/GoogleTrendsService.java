package com.riksdo.aistudio.api;

import org.springframework.stereotype.Service;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
public class GoogleTrendsService {
  private static final String FEED_URL = "https://trends.google.com/trending/rss?geo=IN";
  private static final String TRENDS_NAMESPACE = "https://trends.google.com/trending/rss";

  private static final List<String> RESTRICTED_PHRASES = List.of(
      "betting", "sports betting", "casino", "gambling", "lottery",
      "adult content", "explicit content", "porn", "xxx", "nude",
      "illegal drugs", "drug trafficking", "cocaine", "heroin", "meth",
      "marijuana", "cannabis", "opioid", "fentanyl",
      "suicide", "self harm", "eating disorder",
      "murder", "mass shooting", "terrorism", "terrorist", "bomb",
      "firearm", "weapon", "knife attack",
      "alcohol", "beer", "wine", "vodka", "whisky", "cigarette",
      "tobacco", "vape", "vaping"
  );

  public record TrendItem(int rank, String title, String category,
                          String approximateTraffic, String publishedAt) {}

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
          trends.add(new TrendItem(trends.size() + 1, title, classifyTopic(title), traffic, published));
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
    String normalized = " " + normalize(title) + " ";
    return RESTRICTED_PHRASES.stream()
        .map(GoogleTrendsService::normalize)
        .anyMatch(phrase -> !phrase.isBlank() && normalized.contains(" " + phrase + " "));
  }

  private String classifyTopic(String title) {
    String value = normalize(title);
    if (containsAny(value, "cricket", "football", "soccer", "ipl", "match", "tournament",
        "player", "olympic", "badminton", "tennis", "hockey")) return "Sports";
    if (containsAny(value, "movie", "film", "actor", "actress", "music", "song",
        "concert", "series", "trailer", "celebrity")) return "Entertainment";
    if (containsAny(value, "technology", "artificial intelligence", " ai ",
        " smartphone", " app ", "software", "launch", "gadget", "space")) return "Technology";
    if (containsAny(value, "exam", "education", "university", "school", "result",
        "admission", "scholarship", " syllabus")) return "Education";
    if (containsAny(value, "business", "market", "company", "startup", "economy",
        "stock", "industry", "finance")) return "Business";
    return "General";
  }

  private boolean containsAny(String value, String... terms) {
    for (String term : terms) {
      String normalizedTerm = normalize(term);
      if ((" " + value + " ").contains(" " + normalizedTerm + " ")) return true;
    }
    return false;
  }

  private static String normalize(String value) {
    String ascii = Normalizer.normalize(value.toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
        .replaceAll("\\p{M}+", "");
    return ascii.replaceAll("[^a-z0-9]+", " ").trim().replaceAll("\\s+", " ");
  }
}
