# TablePulse JavaScript Real-Time Sync Backend

This Node.js companion server connects directly to the same Cloud Firestore Enterprise database used by the TablePulse Android app (`ai-studio-android-tablepul-f4e662ba-569c-4fb7-ac99-30f2a7883b4a`) and streams live updates to browser dashboards (Kitchen TVs, Host Stands, POS consoles) over Server-Sent Events (SSE).

## Quick Start

```bash
cd backend
npm install
export GOOGLE_APPLICATION_CREDENTIALS="/path/to/service-account.json"
npm start
```

## Endpoints

- `GET /health` — Service and database connectivity status.
- `GET /api/stream` — Authenticated SSE stream (`Authorization: Bearer <firebase-id-token>`) broadcasting real-time `tables`, `menu_items`, `orders`, and `reservations` snapshots.
- `PATCH /api/orders/:orderId/status` — Advance a live kitchen ticket (`NEW` → `PREPARING` → `READY` → `SERVED` / `CANCELLED`).
- `PATCH /api/menu/:itemId/availability` — Toggle menu item stock (`available: true | false`) in real time.

## Collection Parity

Every path mirrors `firestore.rules` and `RestaurantRepository.kt` 1:1:

- `/users/{userId}/profile/settings`
- `/users/{userId}/tables/{tableId}`
- `/users/{userId}/menu_items/{itemId}`
- `/users/{userId}/orders/{orderId}`
- `/users/{userId}/reservations/{reservationId}`
