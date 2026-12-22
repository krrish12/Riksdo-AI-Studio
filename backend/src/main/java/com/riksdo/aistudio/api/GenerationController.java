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
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.net.URI;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
public class GenerationController {
  private static final Logger log = LoggerFactory.getLogger(GenerationController.class);
  private static final String FAL_BASE_URL = "https://queue.fal.run";
  private static final String FAL_MODEL_PATH = "/fal-ai/veo3.1/lite";

  @Value("${studio.inference.base-url:}")
  private String inferenceBaseUrl;
  @Value("${studio.video.provider:local}")
  private String videoProvider;
  @Value("${studio.video.fal.api-key:}")
  private String falApiKey;

  public record TextToVideoRequest(
      @NotBlank @Size(max = 2000) String prompt,
      @Pattern(regexp = "16:9|9:16|1:1") String aspectRatio,
      @Min(3) @Max(12) Integer durationSeconds) {}

  @GetMapping("/health")
  public Map<String, Object> health() {
    return Map.of("status", "UP", "service", "riksdo-ai-studio-api",
        "inferenceConfigured", !inferenceBaseUrl.isBlank(),
        "videoProvider", normalizedProvider(), "falConfigured", !falApiKey.isBlank(),
        "time", Instant.now().toString());
  }

  @PostMapping("/generations/text-to-video")
  public ResponseEntity<?> createTextToVideo(@Valid @RequestBody TextToVideoRequest request) {
    String ratio = safeRatio(request.aspectRatio());
    int duration = safeDuration(request.durationSeconds());
    if ("fal".equals(normalizedProvider())) {
      return createFalVideo(request.prompt().trim(), ratio, duration);
    }
    return forward("/v1/videos/text/jobs", Map.of("prompt", request.prompt().trim(),
        "aspect_ratio", ratio, "duration_seconds", duration));
  }

  @GetMapping("/generations/text-to-video/{jobId}")
  public ResponseEntity<?> textToVideoStatus(@PathVariable String jobId) {
    if (!validJobId(jobId)) return invalidJobId();
    return "fal".equals(normalizedProvider()) ? falVideoStatus(jobId)
        : forwardGet("/v1/videos/jobs/" + jobId);
  }

  @GetMapping("/generations/text-to-video/{jobId}/result")
  public ResponseEntity<?> textToVideoResult(@PathVariable String jobId) {
    if (!validJobId(jobId)) return invalidJobId();
    return "fal".equals(normalizedProvider()) ? falVideoResult(jobId)
        : forwardGet("/v1/videos/jobs/" + jobId + "/result");
  }

  private String normalizedProvider() {
    return "fal".equalsIgnoreCase(videoProvider == null ? "" : videoProvider.trim()) ? "fal" : "local";
  }

  private boolean validJobId(String id) {
    return id != null && (id.matches("[a-f0-9]{32}")
        || id.matches("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}"));
  }

  private ResponseEntity<?> invalidJobId() {
    return ResponseEntity.badRequest().body(Map.of("status", "INVALID_JOB_ID", "message", "The video job ID is invalid."));
  }

  private String safeRatio(String ratio) { return ratio == null ? "16:9" : ratio; }
  private int safeDuration(Integer duration) { return duration == null ? 5 : duration; }

  private ResponseEntity<?> createFalVideo(String prompt, String ratio, int durationSeconds) {
    if (falApiKey.isBlank()) return providerNotConfigured();
    if ("1:1".equals(ratio)) {
      return ResponseEntity.badRequest().body(Map.of("status", "UNSUPPORTED_ASPECT_RATIO",
          "message", "Veo 3.1 Lite supports 16:9 and 9:16. Choose one of those ratios."));
    }
    String falDuration = switch (durationSeconds) {
      case 3 -> "4s";
      case 5 -> "6s";
      case 8 -> "8s";
      default -> null;
    };
    if (falDuration == null) {
      return ResponseEntity.badRequest().body(Map.of("status", "UNSUPPORTED_DURATION",
          "message", "Veo 3.1 Lite supports 4, 6, or 8 seconds. Choose 3, 5, or 8 seconds in the app."));
    }
    try {
      Map<String, Object> input = Map.of("prompt", prompt, "aspect_ratio", ratio,
          "duration", falDuration, "resolution", "720p", "generate_audio", false, "auto_fix", true);
      Map response = falClient().post().uri(FAL_MODEL_PATH).contentType(MediaType.APPLICATION_JSON)
          .body(input).retrieve().body(Map.class);
      String requestId = response == null ? null : String.valueOf(response.get("request_id"));
      if (requestId == null || "null".equals(requestId) || !validJobId(requestId)) {
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(Map.of("status", "PROVIDER_INVALID_RESPONSE",
            "message", "The video provider did not return a valid job ID."));
      }
      log.info("fal video job submitted request_id={} duration={} ratio={}", requestId, falDuration, ratio);
      return ResponseEntity.accepted().body(Map.of("job_id", requestId, "status", "queued", "provider", "fal"));
    } catch (RestClientResponseException e) {
      log.warn("fal video submission rejected status={} response={}", e.getStatusCode().value(), e.getResponseBodyAsString());
      return ResponseEntity.status(e.getStatusCode()).body(Map.of("status", "PROVIDER_REJECTED",
          "message", "The video provider rejected the request. Check provider configuration and request limits."));
    } catch (RestClientException e) {
      log.error("fal video submission failed", e);
      return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(Map.of("status", "PROVIDER_UNREACHABLE",
          "message", "The external video provider could not be reached."));
    }
  }

  private ResponseEntity<?> falVideoStatus(String requestId) {
    if (falApiKey.isBlank()) return providerNotConfigured();
    try {
      Map status = falClient().get().uri(FAL_MODEL_PATH + "/requests/" + requestId + "/status")
          .retrieve().body(Map.class);
      String falStatus = status == null ? "UNKNOWN" : String.valueOf(status.get("status"));
      String appStatus = switch (falStatus) {
        case "IN_QUEUE" -> "queued";
        case "IN_PROGRESS" -> "running";
        case "COMPLETED" -> "completed";
        default -> "unknown";
      };
      return ResponseEntity.ok(Map.of("job_id", requestId, "status", appStatus, "stage", "video_generation"));
    } catch (RestClientResponseException e) {
      return ResponseEntity.status(e.getStatusCode()).body(Map.of("status", "PROVIDER_STATUS_ERROR",
          "message", "Could not retrieve the external video job status."));
    } catch (RestClientException e) {
      log.error("fal status lookup failed request_id={}", requestId, e);
      return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(Map.of("status", "PROVIDER_UNREACHABLE",
          "message", "The external video provider could not be reached."));
    }
  }

  private ResponseEntity<?> falVideoResult(String requestId) {
    if (falApiKey.isBlank()) return providerNotConfigured();
    try {
      Map result = falClient().get().uri(FAL_MODEL_PATH + "/requests/" + requestId)
          .retrieve().body(Map.class);
      Object value = result == null ? null : result.get("video");
      if (!(value instanceof Map<?, ?> video) || video.get("url") == null) {
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(Map.of("status", "PROVIDER_RESULT_INVALID",
            "message", "The video provider did not return a downloadable video."));
      }
      URI videoUri = URI.create(String.valueOf(video.get("url")));
      String host = videoUri.getHost();
      if (!"https".equalsIgnoreCase(videoUri.getScheme()) || host == null
          || !(host.equals("fal.media") || host.endsWith(".fal.media"))) {
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(Map.of("status", "PROVIDER_URL_REJECTED",
            "message", "The video provider returned an untrusted download URL."));
      }
      byte[] bytes = RestClient.create().get().uri(videoUri).retrieve().body(byte[].class);
      if (bytes == null || bytes.length == 0) {
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(Map.of("status", "PROVIDER_EMPTY_VIDEO",
            "message", "The video provider returned an empty file."));
      }
      return ResponseEntity.ok(Map.of("video_base64", Base64.getEncoder().encodeToString(bytes)));
    } catch (RestClientResponseException e) {
      log.warn("fal result unavailable request_id={} status={}", requestId, e.getStatusCode().value());
      return ResponseEntity.status(e.getStatusCode()).body(Map.of("status", "PROVIDER_RESULT_ERROR",
          "message", "The video result is not ready or the provider reported a generation error."));
    } catch (RestClientException | IllegalArgumentException e) {
      log.error("fal result download failed request_id={}", requestId, e);
      return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(Map.of("status", "PROVIDER_RESULT_ERROR",
          "message", "RIKSDO could not retrieve the generated video."));
    }
  }

  private ResponseEntity<?> providerNotConfigured() {
    return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of("status", "PROVIDER_NOT_CONFIGURED",
        "message", "The fal video provider is selected, but FAL_KEY is not configured on the backend."));
  }

  private RestClient falClient() {
    return RestClient.builder().baseUrl(FAL_BASE_URL)
        .defaultHeader("Authorization", "Key " + falApiKey).build();
  }

  private ResponseEntity<?> forward(String path, Map<String, Object> payload) {
    long started = System.nanoTime();
    log.info("Inference POST started path={}", path);
    if (inferenceBaseUrl.isBlank()) {
      return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of("status", "MODEL_NOT_CONFIGURED",
          "message", "The RIKSDO text-to-video model runtime is not connected. No video was generated."));
    }
    try {
      var response = RestClient.create(inferenceBaseUrl).post().uri(path).body(payload).retrieve().toEntity(String.class);
      log.info("Inference POST completed path={} status={} duration_ms={}", path, response.getStatusCode().value(),
          (System.nanoTime() - started) / 1_000_000);
      return ResponseEntity.status(response.getStatusCode()).body(response.getBody());
    } catch (RestClientResponseException e) {
      log.warn("Inference POST rejected path={} status={} response={}", path, e.getStatusCode().value(), e.getResponseBodyAsString());
      return ResponseEntity.status(e.getStatusCode()).body(e.getResponseBodyAsString());
    } catch (RestClientException e) {
      log.error("Inference POST failed path={}", path, e);
      return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(Map.of("status", "INFERENCE_UNREACHABLE",
          "message", "The configured RIKSDO model runtime could not be reached."));
    }
  }

  private ResponseEntity<?> forwardGet(String path) {
    long started = System.nanoTime();
    log.info("Inference GET started path={}", path);
    if (inferenceBaseUrl.isBlank()) {
      return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of("status", "MODEL_NOT_CONFIGURED",
          "message", "The RIKSDO text-to-video model runtime is not connected."));
    }
    try {
      var response = RestClient.create(inferenceBaseUrl).get().uri(path).retrieve().toEntity(String.class);
      log.info("Inference GET completed path={} status={} duration_ms={}", path, response.getStatusCode().value(),
          (System.nanoTime() - started) / 1_000_000);
      return ResponseEntity.status(response.getStatusCode()).body(response.getBody());
    } catch (RestClientResponseException e) {
      log.warn("Inference GET rejected path={} status={} response={}", path, e.getStatusCode().value(), e.getResponseBodyAsString());
      return ResponseEntity.status(e.getStatusCode()).body(e.getResponseBodyAsString());
    } catch (RestClientException e) {
      log.error("Inference GET failed path={}", path, e);
      return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(Map.of("status", "INFERENCE_UNREACHABLE",
          "message", "The configured RIKSDO model runtime could not be reached."));
    }
  }
}
