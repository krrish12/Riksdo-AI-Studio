package com.riksdo.aistudio.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.time.Instant;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
public class GenerationController {
  private static final Logger log = LoggerFactory.getLogger(GenerationController.class);
  @Value("$"+"{studio.inference.base-url:}") private String inferenceBaseUrl;

  public record ImageRequest(@NotBlank @Size(max=2000) String prompt,
      @Pattern(regexp="16:9|9:16|1:1") String aspectRatio) {}
  public record VideoRequest(@NotBlank @Size(max=2000) String prompt,
      @NotBlank @Size(max=12000000) String imageBase64, @Pattern(regexp="16:9|9:16|1:1") String aspectRatio) {}

  @GetMapping("/health")
  public Map<String,Object> health() {
    return Map.of("status","UP","service","riksdo-ai-studio-api",
      "inferenceConfigured",!inferenceBaseUrl.isBlank(),"time",Instant.now().toString());
  }

  @PostMapping("/generations/images")
  public ResponseEntity<?> image(@Valid @RequestBody ImageRequest request) {
    return forward("/v1/images/generations", Map.of("prompt",request.prompt(),"aspectRatio",safeRatio(request.aspectRatio())));
  }

  @PostMapping("/generations/videos")
  public ResponseEntity<?> video(@Valid @RequestBody VideoRequest request) {
    return forward("/v1/videos/jobs", Map.of(
      "prompt",request.prompt(),"image_base64",request.imageBase64(),"aspect_ratio",safeRatio(request.aspectRatio()),"steps",12,"fps",8));
  }

  @GetMapping("/generations/videos/{jobId}")
  public ResponseEntity<?> videoStatus(@PathVariable String jobId) {
    if (!jobId.matches("[a-f0-9]{32}")) return ResponseEntity.badRequest().body(Map.of(
      "status","INVALID_JOB_ID","message","The video job ID is invalid."));
    return forwardGet("/v1/videos/jobs/" + jobId);
  }

  @GetMapping("/generations/videos/{jobId}/result")
  public ResponseEntity<?> videoResult(@PathVariable String jobId) {
    if (!jobId.matches("[a-f0-9]{32}")) return ResponseEntity.badRequest().body(Map.of(
      "status","INVALID_JOB_ID","message","The video job ID is invalid."));
    return forwardGet("/v1/videos/jobs/" + jobId + "/result");
  }

  private String safeRatio(String ratio) { return ratio == null ? "16:9" : ratio; }

  private ResponseEntity<?> forward(String path, Map<String,Object> payload) {
    long started = System.nanoTime();
    log.info("Inference POST started path={}", path);
    if (inferenceBaseUrl.isBlank()) return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of(
      "status","MODEL_NOT_CONFIGURED","message","The Riksdo inference runtime is not connected. No generation was started."));
    try {
      var response = RestClient.create(inferenceBaseUrl).post().uri(path).body(payload).retrieve().toEntity(String.class);
      log.info("Inference POST completed path={} status={} duration_ms={}", path, response.getStatusCode().value(), (System.nanoTime()-started)/1_000_000);
      return ResponseEntity.status(response.getStatusCode()).body(response.getBody());
    } catch (RestClientResponseException e) {
      log.warn("Inference POST rejected path={} status={} duration_ms={} response={}", path, e.getStatusCode().value(), (System.nanoTime()-started)/1_000_000, e.getResponseBodyAsString());
      return ResponseEntity.status(e.getStatusCode()).body(e.getResponseBodyAsString());
    } catch (RestClientException e) {
      log.error("Inference POST failed path={} duration_ms={}", path, (System.nanoTime()-started)/1_000_000, e);
      return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(Map.of(
        "status","INFERENCE_UNREACHABLE","message","The configured model runtime could not be reached."));
    }
  }
  private ResponseEntity<?> forwardGet(String path) {
    long started = System.nanoTime();
    log.info("Inference GET started path={}", path);
    if (inferenceBaseUrl.isBlank()) return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of(
      "status","MODEL_NOT_CONFIGURED","message","The Riksdo inference runtime is not connected."));
    try {
      var response = RestClient.create(inferenceBaseUrl).get().uri(path).retrieve().toEntity(String.class);
      log.info("Inference GET completed path={} status={} duration_ms={}", path, response.getStatusCode().value(), (System.nanoTime()-started)/1_000_000);
      return ResponseEntity.status(response.getStatusCode()).body(response.getBody());
    } catch (RestClientResponseException e) {
      log.warn("Inference GET rejected path={} status={} duration_ms={} response={}", path, e.getStatusCode().value(), (System.nanoTime()-started)/1_000_000, e.getResponseBodyAsString());
      return ResponseEntity.status(e.getStatusCode()).body(e.getResponseBodyAsString());
    } catch (RestClientException e) {
      log.error("Inference GET failed path={} duration_ms={}", path, (System.nanoTime()-started)/1_000_000, e);
      return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(Map.of(
        "status","INFERENCE_UNREACHABLE","message","The configured model runtime could not be reached."));
    }
  }

}
