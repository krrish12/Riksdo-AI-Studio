# Riksdo AI Studio

Android studio and backend gateway for cinematic text-to-image and image-to-video workflows.

## What is included
- Android Kotlin + Jetpack Compose app with Text-to-Image and Image-to-Video modes.
- Prompt, aspect-ratio and source-image URL inputs.
- Android networking to the backend; API responses and errors are shown in the app.
- Spring Boot 3 / Java 17 API with validation and health endpoint.
- Configurable server-side inference gateway. The API forwards generation requests to a separately hosted inference runtime when configured.
- Dockerfile for the API and GitHub Actions workflows for Android and backend builds.

## Repository layout
- `app/`: Android application.
- `backend/`: Spring Boot API gateway.
- `.github/workflows/`: CI builds.

## Run the backend
```bash
cd backend
mvn spring-boot:run
```
Health endpoint: `GET /api/v1/health`.

## Connect an inference runtime
Set `STUDIO_INFERENCE_BASE_URL` on the backend host to the HTTPS base URL of a compatible inference server. The inference server must implement:
- `POST /v1/images/generations` accepting `prompt`, `aspectRatio`.
- `POST /v1/videos/generations` accepting `prompt`, `imageUrl`, `aspectRatio`, `durationSeconds`.

Do not put provider credentials in the Android app or Git repository. Store credentials only as backend environment secrets. When the inference URL is empty, the API intentionally returns HTTP 503 with `MODEL_NOT_CONFIGURED`; this avoids pretending a generation happened.

## Build Android
Open in Android Studio and sync Gradle, or run:
```bash
gradle :app:assembleDebug
```
Configure the backend address in `gradle.properties`:
```properties
STUDIO_API_BASE_URL=https://your-backend-host
```
The default value is a placeholder and must be replaced before using the app against a deployed backend.

## Model ownership and current limitation
This repository does not contain trained model weights or training data, and it does not claim that a proprietary model has already been trained. The backend is a gateway; cinematic image/video generation requires a compatible inference runtime with licensed weights and sufficient GPU capacity. Creating a genuinely owned model requires a documented dataset/license review, training or fine-tuning, evaluation, and deployment. A normal free CPU web-service instance is not suitable for high-quality video inference.
