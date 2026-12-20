# Riksdo AI Studio API
Run locally: `cd backend && mvn spring-boot:run`.
Health: `GET /api/v1/health`.
Image request: `POST /api/v1/generations/images` with `{"prompt":"...","aspectRatio":"16:9"}`.
Video request: `POST /api/v1/generations/videos` with `{"prompt":"...","imageUrl":"https://...","aspectRatio":"16:9","durationSeconds":5}`.
The endpoints deliberately return MODEL_NOT_CONFIGURED (503) until a validated inference adapter and model runtime are installed. Set secrets only as server environment variables; never commit tokens or model credentials. A CPU web service is an API host, not a practical GPU video inference machine.
