# RIKSDO AI Studio

RIKSDO AI Studio is an Android app and Spring Boot backend for AI-assisted short-video creation, with a text-to-video creator and an optional external video provider. Users enter a text prompt, choose duration and aspect ratio, and receive an MP4 when a compatible RIKSDO inference runtime is connected.

## App features
- Text-to-Video creation plus a Creator Hub with reusable prompt starters for cinematic nature, mini stories, motivation, food and product showcase videos.
- Creator Hub templates prefill the existing Text-to-Video prompt; generation still uses the existing RIKSDO pipeline.
- Creator Pro subscription presentation is a preview only; billing and paid entitlements are not implemented yet.
- Script & Caption Studio creates editable short-video outlines, captions and hashtag ideas in English, Telugu and Hindi using local templates; it is not connected to a generative AI text model yet.
- Trend Discovery displays current India search topics from Google's public Trending Now RSS feed, labels broad topic categories and can turn a selected topic into a video prompt. The server screens titles with a phrase filter, but filtering is not a guarantee that every unsuitable topic will be caught. Search interest does not guarantee video views or growth.
- Creator Analytics shows completed generations, videos saved to the device and total generated video duration using local on-device counters. It does not claim to show social-platform views, subscribers, watch time or earnings; platform connections and monetization are not implemented.
- Content Planner lets creators save video ideas, choose a planned date and platform, and track their own Planned / Ready / Published checklist status. Items are stored locally; the app does not automatically publish or verify social posts.
- Saved Drafts stores reusable video prompt drafts locally, supports deleting drafts, and can load a saved prompt into the existing Text-to-Video creator. Drafts are not uploaded to the backend.
- Creator Profile stores a display name, optional channel handle, short bio, primary platform and preferred language locally on the device. It does not provide social sign-in, account verification or cloud sync.
- Video Library lists videos in the device's Movies/RIKSDO folder, shows basic file details and opens a selected video in an installed player. It requests Android video-library permission and does not upload, edit or delete media.
- One generation mode: Text-to-Video. No image upload, text-to-image, or image-to-video workflow.
- Prompt input, aspect ratios (16:9, 9:16, 1:1), and durations (3, 5, 8, or 12 seconds).
- Asynchronous generation status: queued, running/processing, completed, or failed.
- MP4 preview and save to the device's Movies/RIKSDO folder.
- Android networking calls the backend only; model access stays server-side.

## Repository layout
- `app/`: Android Kotlin + Jetpack Compose application.
- `backend/`: Spring Boot 3 / Java 17 API gateway.
- `.github/workflows/`: CI builds.

## Run the backend
```bash
cd backend
mvn spring-boot:run
```

Health endpoint: `GET /api/v1/health`.

Trend endpoint: `GET /api/v1/trends` returns India feed items, broad category labels, approximate traffic labels and publish times. The backend fetches the public Google Trends RSS feed; no API key is required.

## Text-to-video API
The Android app submits:

```http
POST /api/v1/generations/text-to-video
Content-Type: application/json
```

```json
{
  "prompt": "A flock of birds flying above a misty forest at sunrise",
  "aspectRatio": "16:9",
  "durationSeconds": 5
}
```

The backend forwards this to the configured inference runtime at `POST /v1/videos/text/jobs` using `prompt`, `aspect_ratio`, and `duration_seconds`. The runtime must return a `job_id`. The app then polls:
- `GET /v1/videos/jobs/{jobId}` for `queued`, `running`/ `processing`, `completed`, or `failed` status and the current pipeline stage.
- `GET /v1/videos/jobs/{jobId}/result` for a JSON response containing `video_base64` when complete.

The corresponding public backend routes are under `/api/v1/generations/text-to-video`.

Set `STUDIO_INFERENCE_BASE_URL` on the backend host to the HTTPS base URL of the RIKSDO inference runtime. Do not put credentials in the Android app or Git repository; keep any secrets in backend environment settings.

The inference runtime uses `RIKSDO_TEXT_VIDEO_STEPS` to control temporal diffusion iterations (default `12`, bounded to 5–50). The default is tuned for the CPU-only free instance; increasing it may improve sampling refinement but will increase generation time. Configure it only in the Model API service environment.


## Optional external video provider (fal.ai)

The backend includes an optional fal.ai Veo 3.1 Lite text-to-video adapter. It uses fal's asynchronous queue API and returns the same job/status/result contract consumed by the Android app. The adapter requests 720p silent video so Telugu narration can be added separately in a later editing milestone.

It is disabled by default. To enable it on the backend host, set these environment variables:

- `RIKSDO_VIDEO_PROVIDER=fal`
- `FAL_KEY=<secret stored only in the backend environment>`

Keep `FAL_KEY` out of Android resources, Gradle properties, source control, logs, and client requests. The health endpoint reports whether the provider is configured, but never returns the key. Leave `RIKSDO_VIDEO_PROVIDER=local` to keep using the existing RIKSDO inference runtime.

Veo 3.1 Lite accepts 4, 6, or 8 second outputs and 16:9 or 9:16 aspect ratios. The current app's 3-second and 5-second choices are mapped to the nearest supported 4-second and 6-second output; 12 seconds and 1:1 are rejected by this provider. The model page lists 720p silent output at $0.03 per generated second. Provider usage is paid and requires prepaid credits; do not enable paid generation or add billing details without an adult/guardian's involvement. No paid generation request is made merely by deploying this integration.

## Build Android
Open the project in Android Studio and sync Gradle, or run:

```bash
gradle :app:assembleDebug
```

Configure the backend address in `gradle.properties`:

```properties
STUDIO_API_BASE_URL=https://your-backend-host
```

The default URL in the Gradle configuration is a placeholder and must be replaced with the deployed backend URL.

## Model status and limitations
This app/backend change provides the text-to-video interface and job API contract. It does **not** mean a production-ready text-to-video model is already trained or deployed. The text-to-video pipeline first runs the RIKSDO text-to-image checkpoint to create a starting frame, then passes that frame and the original prompt into the RIKSDO temporal video checkpoint. The current temporal model is image-conditioned, so this two-stage pipeline is the supported text-prompt workflow; both checkpoints must be trained and mounted. The quality of the final video depends on both models and must be evaluated. The default local pipeline does not use a third-party generation API. An optional fal.ai provider can be enabled separately as documented below.

The project goal remains an independently trained RIKSDO model. Preserve the original checkpoint; use a separate experimental checkpoint for further training and evaluation. A normal free CPU web-service instance is not suitable for high-quality video inference.
