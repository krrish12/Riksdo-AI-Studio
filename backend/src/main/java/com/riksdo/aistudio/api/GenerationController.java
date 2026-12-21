package com.riksdo.aistudio.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.time.Instant;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
public class GenerationController {
  private static final Logger log = LoggerFactory.getLogger(GenerationController.class);

  @Value("${studio.inference.base-url:}")
  private String inferenceBaseUrl;

  public record TextToVideoRequest(
      @NotBlank @Size(max = 2000) String prompt,
      @Pattern(regexp = "16:9|9:16|1:1") String aspectRatio,
      @Min(3) @Max(12) Integer durationSeconds) {}

  @GetMapping("/health")
  public Map<String, Object> health() {
    return Map.of(
        "status", "UP",
        "service", "riksdo-ai-studio-api",
        "inferenceConfigured", !inferenceBaseUrl.isBlank(),
        "time", Instant.now().toString());
  }

  @PostMapping("/generations/text-to-video")
  public ResponseEntity<?> createTextToVideo(@Valid @RequestBody TextToVideoRequest request) {
    return forward("/v1/videos/text/jobs", Map.of(
        "prompt", request.prompt().trim(),
        "aspect_ratio", safeRatio(request.aspectRatio()),
        "duration_seconds", safeDuration(request.durationSeconds())));
  }

  @GetMapping("/generations/text-to-video/{jobId}")
  public ResponseEntity<?> textToVideoStatus(@PathVariable String jobId) {
    if (!validJobId(jobId)) {
      return ResponseEntity.badRequest().body(Map.of(
          "status", "INVALID_JOB_ID",
          "message", "The video job ID is invalid."));
    }
    return forwardGet("/v1/videos/text/jobs/" + jobId);
  }

  @GetMapping("/generations/text-to-video/{jobId}/result")
  public ResponseEntity<?> textToVideoResult(@PathVariable String jobId) {
    if (!validJobId(jobId)) {
      return ResponseEntity.badRequest().body(Map.of(
          "status", "INVALID_JOB_ID",
          "message", "The video job ID is invalid."));
    }
    return forwardGet("/v1/videos/text/jobs/" + jobId + "/result");
  }

  private boolean validJobId(String jobId) {
    return jobId != null && jobId.matches("[a-f0-9]{32}");
  }

  private String safeRatio(String ratio) {
    return ratio == null ? "16:9" : ratio;
  }

  private int safeDuration(Integer duration) {
    return duration == null ? 5 : duration;
  }

  private ResponseEntity<?> forward(String path, Map<String, Object> payload) {
    long started = System.nanoTime();
    log.info("Inference POST started path={}", path);
    if (inferenceBaseUrl.isBlank()) {
      return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of(
          "status", "MODEL_NOT_CONFIGURED",
          "message", "The RIKSDO text-to-video model runtime is not connected. No video was generated."));
    }
    try {
      var response = RestClient.create(inferenceBaseUrl)
          .post().uri(path).body(payload).retrieve().toEntity(String.class);
      log.info("Inference POST completed path={} status={} duration_ms={}",
          path, response.getStatusCode().value(), (System.nanoTime() - started) / 1_000_000);
      return ResponseEntity.status(response.getStatusCode()).body(response.getBody());
    } catch (RestClientResponseException e) {
      log.warn("Inference POST rejected path={} status={} duration_ms={} response={}",
          path, e.getStatusCode().value(), (System.nanoTime() - started) / 1_000_000,
          e.getResponseBodyAsString());
      return ResponseEntity.status(e.getStatusCode()).body(e.getResponseBodyAsString());
    } catch (RestClientException e) {
      log.error("Inference POST failed path={} duration_ms={}",
          path, (System.nanoTime() - started) / 1_000_000, e);
      return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(Map.of(
          "status", "INFERENCE_UNREACHABLE",
          "message", "The configured RIKSDO model runtime could not be reached."));
    }
  }

  private ResponseEntity<?> forwardGet(String path) {
    long started = System.nanoTime();
    log.info("Inference GET started path={}", path);
    if (inferenceBaseUrl.isBlank()) {
      return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of(
          "status", "MODEL_NOT_CONFIGURED",
          "message", "The RIKSDO text-to-video model runtime is not connected."));
    }
    try {
      var response = RestClient.create(inferenceBaseUrl)
          .get().uri(path).retrieve().toEntity(String.class);
      log.info("Inference GET completed path={} status={} duration_ms={}",
          path, response.getStatusCode().value(), (System.nanoTime() - started) / 1_000_000);
      return ResponseEntity.status(response.getStatusCode()).body(response.getBody());
    } catch (RestClientResponseException e) {
      log.warn("Inference GET rejected path={} status={} duration_ms={} response={}",
          path, e.getStatusCode().value(), (System.nanoTime() - started) / 1_000_000,
          e.getResponseBodyAsString());
      return ResponseEntity.status(e.getStatusCode()).body(e.getResponseBodyAsString());
    } catch (RestClientException e) {
      log.error("Inference GET failed path={} duration_ms={}",
          path, (System.nanoTime() - started) / 1_000_000, e);
      return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(Map.of(
          "status", "INFERENCE_UNREACHABLE",
          "message", "The configured RIKSDO model runtime could not be reached."));
    }
  }
}
