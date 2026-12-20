/**
 * TablePulse — JavaScript Real-Time Data Synchronization Backend
 *
 * Bridges the Android TablePulse app and browser-based displays (Kitchen TV,
 * Host Stand, Floor Dashboard) using Firestore real-time snapshot listeners
 * (`onSnapshot`) pushed to connected web clients over Server-Sent Events (SSE).
 *
 * All collection paths mirror `firestore.rules` and `RestaurantRepository.kt` 1:1.
 */

const express = require("express");
const cors = require("cors");
const admin = require("firebase-admin");

const DATABASE_ID =
  process.env.FIRESTORE_DATABASE_ID ||
  "ai-studio-android-tablepul-f4e662ba-569c-4fb7-ac99-30f2a7883b4a";
const PORT = parseInt(process.env.PORT || "4100", 10);

admin.initializeApp({
  credential: admin.credential.applicationDefault(),
});

const db = admin.firestore();
db.settings({ databaseId: DATABASE_ID });

const app = express();
app.use(cors());
app.use(express.json());

const COLLECTIONS = ["tables", "menu_items", "orders", "reservations"];
const TERMINAL_ORDER_STATUSES = new Set(["SERVED", "CANCELLED"]);
const VALID_ORDER_STATUSES = new Set(["NEW", "PREPARING", "READY", "SERVED", "CANCELLED"]);

// Middleware: verify Firebase ID token sent by Android or web client
async function requireAuth(req, res, next) {
  const header = req.headers.authorization || "";
  const token = header.startsWith("Bearer ") ? header.slice(7) : req.query.token;
  if (!token) {
    return res.status(401).json({ error: "Missing Firebase ID token." });
  }
  try {
    req.user = await admin.auth().verifyIdToken(token);
    return next();
  } catch (err) {
    return res.status(401).json({ error: "Invalid or expired Firebase ID token." });
  }
}

app.get("/health", (_req, res) => {
  res.json({
    ok: true,
    service: "tablepulse-sync-backend",
    databaseId: DATABASE_ID,
    timestamp: new Date().toISOString(),
  });
});

// Real-time Server-Sent Events (SSE) stream for live kitchen/floor web dashboards
app.get("/api/stream", requireAuth, (req, res) => {
  const uid = req.user.uid;
  res.setHeader("Content-Type", "text/event-stream");
  res.setHeader("Cache-Control", "no-cache");
  res.setHeader("Connection", "keep-alive");
  res.flushHeaders();

  const sendEvent = (event, payload) => {
    res.write(`event: ${event}\n`);
    res.write(`data: ${JSON.stringify(payload)}\n\n`);
  };

  sendEvent("connected", { uid, databaseId: DATABASE_ID, ts: Date.now() });

  const unsubscribers = COLLECTIONS.map((collectionName) =>
    db
      .collection("users")
      .doc(uid)
      .collection(collectionName)
      .onSnapshot(
        (snapshot) => {
          const docs = snapshot.docs.map((doc) => ({ id: doc.id, ...doc.data() }));
          const changes = snapshot.docChanges().map((c) => ({
            type: c.type,
            id: c.doc.id,
          }));
          sendEvent("sync", {
            collection: collectionName,
            count: docs.length,
            changes,
            docs,
            syncedAt: new Date().toISOString(),
          });
        },
        (error) => {
          sendEvent("sync_error", {
            collection: collectionName,
            message: error.message,
          });
        }
      )
  );

  const heartbeat = setInterval(() => {
    sendEvent("heartbeat", { ts: Date.now() });
  }, 25000);

  req.on("close", () => {
    clearInterval(heartbeat);
    unsubscribers.forEach((unsub) => unsub());
  });
});

// REST endpoint: advance a KitchenOrder status with terminal state protection
app.patch("/api/orders/:orderId/status", requireAuth, async (req, res) => {
  const uid = req.user.uid;
  const { orderId } = req.params;
  const { status } = req.body || {};

  if (!VALID_ORDER_STATUSES.has(status)) {
    return res.status(400).json({ error: "Invalid order status." });
  }

  const ref = db.collection("users").doc(uid).collection("orders").doc(orderId);
  try {
    const snap = await ref.get();
    if (!snap.exists) {
      return res.status(404).json({ error: "Order not found." });
    }
    if (TERMINAL_ORDER_STATUSES.has(snap.data().status)) {
      return res.status(409).json({ error: "Order is already in a terminal state." });
    }
    await ref.update({
      status,
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    });
    return res.json({ ok: true, orderId, status });
  } catch (err) {
    return res.status(500).json({ error: err.message });
  }
});

// REST endpoint: toggle menu item availability (86 / back in stock)
app.patch("/api/menu/:itemId/availability", requireAuth, async (req, res) => {
  const uid = req.user.uid;
  const { itemId } = req.params;
  const { available } = req.body || {};

  if (typeof available !== "boolean") {
    return res.status(400).json({ error: "available must be a boolean." });
  }

  const ref = db.collection("users").doc(uid).collection("menu_items").doc(itemId);
  try {
    await ref.update({
      available,
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    });
    return res.json({ ok: true, itemId, available });
  } catch (err) {
    return res.status(500).json({ error: err.message });
  }
});

app.listen(PORT, () => {
  console.log(`TablePulse JS sync server listening on http://localhost:${PORT}`);
});
