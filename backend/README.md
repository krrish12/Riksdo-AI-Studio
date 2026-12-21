# RIKSDO AI Studio API

Run locally:

```bash
cd backend
mvn spring-boot:run
```

Health: `GET /api/v1/health`.

## Text-to-video only

Create a job:

```http
POST /api/v1/generations/text-to-video
Content-Type: application/json
```

```json
{
  "prompt": "A cinematic shot of a bird flying through a forest",
  "aspectRatio": "16:9",
  "durationSeconds": 5
}
```

Allowed aspect ratios: `16:9`, `9:16`, `1:1`. Allowed durations: 3–12 seconds.

The backend forwards requests to the configured RIKSDO inference runtime:
- `POST /v1/videos/text/jobs`
- `GET /v1/videos/text/jobs/{jobId}`
- `GET /v1/videos/text/jobs/{jobId}/result`

The create response must include `job_id`. Status responses should use `queued`, `running` or `processing`, `completed`, or `failed`. The result response must contain `video_base64` after successful completion.

Set `STUDIO_INFERENCE_BASE_URL` as a server-side environment variable. Keep any model secrets on the backend; never put them in the Android app or Git repository.

Until a compatible, validated RIKSDO text-to-video inference runtime is configured, the API intentionally returns HTTP 503 `MODEL_NOT_CONFIGURED`. The app must not fabricate a generated video. A CPU web service is an API host, not a practical GPU video inference machine.
