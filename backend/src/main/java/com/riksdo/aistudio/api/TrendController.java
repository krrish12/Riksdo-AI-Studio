package com.riksdo.aistudio.api;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/trends")
public class TrendController {
  private final GoogleTrendsService trendsService;

  public TrendController(GoogleTrendsService trendsService) {
    this.trendsService = trendsService;
  }

  @GetMapping
  public Map<String, Object> indiaTrends() {
    return Map.of(
        "country", "IN",
        "source", "Google Trends Trending Now RSS",
        "updatedAt", Instant.now().toString(),
        "items", trendsService.fetchIndiaTrends());
  }
}
