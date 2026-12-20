package com.riksdo.aistudio.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@CrossOrigin
public class GenerationController {
  @Value("${studio.inference.enabled:false}") private boolean inferenceEnabled;

  public record ImageRequest(@NotBlank @Size(max=2000) String prompt,
      @Pattern(regexp="16:9|9:16|1:1") String aspectRatio) {}
  public record VideoRequest(@NotBlank @Size(max=2000) String prompt,
      @NotBlank String imageUrl, @Pattern(regexp="16:9|9:16|1:1") String aspectRatio,
      Integer durationSeconds) {}

  @GetMapping("/health")
  public Map<String,Object> health() {
    return Map.of("status","UP","service","riksdo-ai-studio-api",
      "inferenceConfigured",inferenceEnabled,"time",Instant.now().toString());
  }

  @PostMapping("/generations/images")
  public ResponseEntity<?> image(@Valid @RequestBody ImageRequest request) {
    return unavailable("text-to-image", request.prompt());
  }

  @PostMapping("/generations/videos")
  public ResponseEntity<?> video(@Valid @RequestBody VideoRequest request) {
    if (request.durationSeconds() == null || request.durationSeconds() < 1 || request.durationSeconds() > 10)
      return ResponseEntity.badRequest().body(Map.of("error","durationSeconds must be between 1 and 10"));
    return unavailable("image-to-video", request.prompt());
  }

  private ResponseEntity<?> unavailable(String type, String prompt) {
    if (!inferenceEnabled) return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of(
      "status","MODEL_NOT_CONFIGURED","message","The Riksdo inference runtime is not connected yet. No generation was started."));
    return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).body(Map.of(
      "status","INFERENCE_ADAPTER_PENDING","message","Inference is enabled but the model adapter has not passed validation."));
  }
}