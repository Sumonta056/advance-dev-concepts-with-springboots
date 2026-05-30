# How to Run the Webhook Demo

A practical guide for junior developers. This project shows how two Spring Boot services communicate via webhooks — order-service fires events, notification-service receives and verifies them.

---

## 1. Prerequisites

Before you start, make sure you have:

- **Docker Desktop** installed and running
- Ports **8080**, **8081**, and **5432** free on your machine

Check that ports are free:

```bash
lsof -i :8080
lsof -i :8081
lsof -i :5432
```

If any command returns output, something is already using that port. Stop the conflicting process before continuing.

---

## 2. Project Structure

```
webhook-implementation/
├── docker-compose.yml              # Orchestrates all three services
├── init-db.sql                     # Creates the two databases on first start
├── order-service/                  # Port 8080 — creates orders, fires webhooks
│   ├── Dockerfile
│   └── src/main/java/com/demo/orderservice/
│       ├── controller/
│       │   ├── OrderController.java
│       │   └── WebhookRegistrationController.java
│       ├── model/
│       │   ├── Order.java
│       │   ├── WebhookRegistration.java
│       │   └── WebhookDeliveryLog.java
│       ├── service/
│       │   ├── OrderService.java
│       │   └── WebhookRegistrationService.java
│       └── webhook/
│           ├── WebhookDispatcher.java   # Sends HTTP POST to registered URLs
│           ├── WebhookSigner.java       # Signs payload with HMAC-SHA256
│           └── WebhookEvent.java
└── notification-service/           # Port 8081 — receives webhooks, creates notifications
    ├── Dockerfile
    └── src/main/java/com/demo/notificationservice/
        ├── controller/
        │   ├── WebhookController.java       # Receives incoming webhooks
        │   └── NotificationController.java
        ├── security/
        │   └── WebhookSignatureVerifier.java  # Verifies HMAC signature
        └── service/
            ├── WebhookProcessingService.java  # Handles event types
            └── NotificationQueryService.java
```

---

## 3. Step-by-Step: First Time Setup

### Step 1: Build and start all services

From the `webhook-implementation/` directory, run:

```bash
docker-compose up --build
```

This will:
- Build both Spring Boot services from source
- Start PostgreSQL and run `init-db.sql` (creates `orderdb` and `notificationdb`)
- Start notification-service on port 8081
- Start order-service on port 8080

Wait until you see both services print something like:
```
order-service          | Started OrderServiceApplication in X.XXX seconds
notification-service   | Started NotificationServiceApplication in X.XXX seconds
```

> **Note:** The first build takes a few minutes because Maven downloads dependencies. Subsequent builds are faster.

---

### Step 2: Register the webhook

This tells order-service where to send webhook events. Run this command from your host machine:

```bash
curl -X POST http://localhost:9080/api/webhooks/register \
  -H "Content-Type: application/json" \
  -d '{"url": "http://notification-service:8081/api/webhooks/orders"}'
```

> **Why `notification-service` as the hostname?**
> Inside Docker Compose, services communicate with each other using their service name (as defined in `docker-compose.yml`), not `localhost`. The URL `http://notification-service:8081/...` is what order-service will use when it sends the HTTP request internally.

You will get back a response like this:

```json
{
  "id": "some-uuid",
  "url": "http://notification-service:8081/api/webhooks/orders",
  "secret": "abc123def456...",
  "active": true
}
```

**Copy the `secret` value. You need it in the next step.**

---

### Step 3: Update WEBHOOK_SECRET in docker-compose.yml

> **This is the critical manual step.** Without this, notification-service will reject every webhook with a 401 Unauthorized error because the HMAC signature won't match.

Open `docker-compose.yml` and find this line under `notification-service`:

```yaml
WEBHOOK_SECRET: REPLACE_WITH_SECRET_FROM_REGISTRATION
```

Replace `REPLACE_WITH_SECRET_FROM_REGISTRATION` with the secret you got in Step 2:

```yaml
WEBHOOK_SECRET: abc123def456...
```

Save the file.

---

### Step 4: Restart notification-service

Apply the new secret without rebuilding everything:

```bash
docker-compose restart notification-service
```

Wait about 10–15 seconds for it to come back up. You can confirm it is ready by checking:

```bash
curl http://localhost:9081/api/notifications/events
```

If you get a `200 OK` (even with an empty array `[]`), the service is up.

---

### Step 5: Create an order

```bash
curl -X POST http://localhost:9080/api/orders \
  -H "Content-Type: application/json" \
  -d '{
    "customerName": "Alice Smith",
    "customerEmail": "alice@example.com",
    "productName": "Laptop Pro",
    "amount": 1299.99
  }'
```

You should get back the created order with an `id`. When this order is saved, order-service automatically fires an `order.created` webhook to notification-service.

---

### Step 6: Check the notification was created

```bash
curl "http://localhost:9081/api/notifications?email=alice@example.com"
```

You should see a notification like:

```json
[
  {
    "id": "...",
    "recipient": "alice@example.com",
    "subject": "Order Confirmation - <orderId>",
    "message": "Dear customer, your order for 'Laptop Pro' worth $1299.99 has been received..."
  }
]
```

If you see this, the full flow is working correctly.

---

## 4. All API Endpoints

### order-service (port 8080)

| Method | URL | Description | Example |
|--------|-----|-------------|---------|
| `POST` | `/api/orders` | Create a new order (fires `order.created` webhook) | See Step 5 above |
| `GET` | `/api/orders` | List all orders | `curl http://localhost:9080/api/orders` |
| `PATCH` | `/api/orders/{id}/status` | Update order status (fires `order.status_changed` webhook) | See below |
| `POST` | `/api/webhooks/register` | Register a webhook URL and get a secret | See Step 2 above |
| `GET` | `/api/webhooks` | List all registered webhooks | `curl http://localhost:9080/api/webhooks` |
| `DELETE` | `/api/webhooks/{id}` | Deactivate a webhook registration | `curl -X DELETE http://localhost:9080/api/webhooks/{id}` |
| `GET` | `/api/webhooks/logs/{orderId}` | Get delivery log for a specific order | `curl http://localhost:9080/api/webhooks/logs/{orderId}` |

**Update order status:**

```bash
curl -X PATCH http://localhost:9080/api/orders/{ORDER_ID}/status \
  -H "Content-Type: application/json" \
  -d '{"status": "CONFIRMED"}'
```

Valid status values: `PENDING`, `CONFIRMED`, `SHIPPED`, `DELIVERED`, `CANCELLED`

---

### notification-service (port 8081)

| Method | URL | Description | Example |
|--------|-----|-------------|---------|
| `POST` | `/api/webhooks/orders` | Receive a webhook event (called by order-service, not you directly) | Internal only |
| `GET` | `/api/notifications/events` | List all raw webhook events received | `curl http://localhost:9081/api/notifications/events` |
| `GET` | `/api/notifications?email={email}` | Get notifications for a specific customer | `curl "http://localhost:9081/api/notifications?email=alice@example.com"` |

---

## 5. Simulate the Full Flow

Here is a complete script you can run from top to bottom. Replace `YOUR_ORDER_ID` with the actual ID returned by the create order call.

```bash
# ── SETUP ──────────────────────────────────────────────────────────────────

# 1. Register webhook (do this ONCE after first docker-compose up --build)
curl -X POST http://localhost:9080/api/webhooks/register \
  -H "Content-Type: application/json" \
  -d '{"url": "http://notification-service:8081/api/webhooks/orders"}'

# Copy the "secret" from the response, update docker-compose.yml, then run:
# docker-compose restart notification-service


# ── FULL LIFECYCLE ─────────────────────────────────────────────────────────

# 2. Create an order
curl -X POST http://localhost:9080/api/orders \
  -H "Content-Type: application/json" \
  -d '{
    "customerName": "Alice Smith",
    "customerEmail": "alice@example.com",
    "productName": "Laptop Pro",
    "amount": 1299.99
  }'

# Copy the "id" from the response — used below as ORDER_ID

# 3. Check Alice's notification was created (order.created event)
curl "http://localhost:9081/api/notifications?email=alice@example.com"

# 4. Update the order status (triggers order.status_changed webhook)
curl -X PATCH http://localhost:9080/api/orders/YOUR_ORDER_ID/status \
  -H "Content-Type: application/json" \
  -d '{"status": "CONFIRMED"}'

# 5. Check Alice's notifications again (should now have a second one)
curl "http://localhost:9081/api/notifications?email=alice@example.com"

# 6. See all webhook events received by notification-service
curl http://localhost:9081/api/notifications/events

# 7. See the delivery log for this order (from order-service's perspective)
curl http://localhost:9080/api/webhooks/logs/YOUR_ORDER_ID

# 8. See all orders
curl http://localhost:9080/api/orders
```

---

## 6. How to Change the Flow

### Example: Add a new event type `order.cancelled`

When a developer calls the cancel endpoint (which you would also add), you want notification-service to send the customer a cancellation message. Here is exactly what to change in each service.

#### In order-service

**`OrderService.java`** — dispatch the new event when an order is cancelled.

Inside the `updateStatus` method, order-service already fires `order.status_changed` for any status change. If you want a dedicated `order.cancelled` event with a richer payload, add a condition:

```java
// In OrderService.updateStatus(), after saving:
if (newStatus == Order.OrderStatus.CANCELLED) {
    webhookDispatcher.dispatch("order.cancelled", saved.getId(), Map.of(
        "orderId", saved.getId(),
        "customerEmail", saved.getCustomerEmail(),
        "customerName", saved.getCustomerName(),
        "cancelledAt", LocalDateTime.now().toString()
    ));
} else {
    webhookDispatcher.dispatch("order.status_changed", saved.getId(), Map.of(...));
}
```

No changes needed to `WebhookDispatcher`, `WebhookSigner`, or `WebhookRegistrationController` — they are event-type agnostic.

#### In notification-service

**`WebhookProcessingService.java`** — add a new `case` to the `handleEvent` switch block:

```java
switch (event.getEventType()) {
    case "order.created"        -> handleOrderCreated(event, data);
    case "order.status_changed" -> handleOrderStatusChanged(event, data);
    case "order.cancelled"      -> handleOrderCancelled(event, data);   // add this
    default -> log.info("Unhandled event type: {}", event.getEventType());
}
```

Then add the handler method in the same file:

```java
private void handleOrderCancelled(WebhookEvent event, JsonNode data) {
    String email = data.path("customerEmail").asText();
    String orderId = data.path("orderId").asText();

    Notification notification = new Notification();
    notification.setWebhookEventId(event.getId());
    notification.setRecipient(email);
    notification.setSubject("Order Cancelled - " + orderId);
    notification.setMessage(String.format(
        "Your order %s has been cancelled. Contact support if this was a mistake.",
        orderId
    ));
    notificationRepository.save(notification);
}
```

That is all. No changes to the controller, signature verifier, or database schema are needed.

#### Summary of files to touch

| File | Change |
|------|--------|
| `order-service/.../service/OrderService.java` | Dispatch the new event type |
| `notification-service/.../service/WebhookProcessingService.java` | Add a `case` in `handleEvent()` and a handler method |

After making changes, rebuild and restart:

```bash
docker-compose up --build
```

---

## 7. Useful Docker Commands

```bash
# Start all services (with rebuild)
docker-compose up --build

# Start without rebuild (faster when code hasn't changed)
docker-compose up

# Start in the background (detached)
docker-compose up -d

# Stop all services (keeps data volumes)
docker-compose down

# Stop and delete all data (fresh start — wipes the database)
docker-compose down -v

# Restart a single service (e.g. after updating its config)
docker-compose restart notification-service

# View live logs for all services
docker-compose logs -f

# View live logs for one service only
docker-compose logs -f order-service
docker-compose logs -f notification-service

# View logs for the database
docker-compose logs -f postgres

# Check running containers
docker-compose ps
```

---

## 8. Troubleshooting

### Port already in use

**Symptom:** Docker fails to start with an error like `Bind for 0.0.0.0:8080 failed: port is already allocated`.

**Fix:** Find and stop the process using the port:

```bash
# Find what is using port 8080
lsof -i :8080
# Kill it by PID
kill -9 <PID>
```

---

### Signature mismatch — 401 Unauthorized on all webhooks

**Symptom:** order-service fires a webhook, but the delivery log shows HTTP 401. notification-service logs say `Invalid signature`.

**Cause:** The `WEBHOOK_SECRET` in `docker-compose.yml` does not match the secret that was generated when you registered the webhook.

**Fix:**
1. Register the webhook again (Step 2) — this gives you a fresh secret.
2. Update `WEBHOOK_SECRET` in `docker-compose.yml` with the new secret (Step 3).
3. Run `docker-compose restart notification-service` (Step 4).

> **Alternative cause:** You restarted the database with `docker-compose down -v`, which wiped all registrations. You need to re-register and update the secret again.

---

### Database not ready — services crash on startup

**Symptom:** order-service or notification-service exits with a connection refused or `FATAL: the database system is starting up` error.

**Cause:** PostgreSQL was not yet ready when the Spring Boot services tried to connect.

**Fix:** The `docker-compose.yml` already has a `healthcheck` on postgres and `depends_on: condition: service_healthy`, so this should be rare. If it still happens, just restart the failing service:

```bash
docker-compose restart order-service
```

---

### Webhook delivered but no notification created

**Symptom:** The delivery log shows HTTP 200, but `GET /api/notifications?email=...` returns an empty list.

**Cause:** The event type fired by order-service does not match any `case` in `WebhookProcessingService.handleEvent()`. The event is logged with status `RECEIVED` but no notification is created (the `default` branch just logs and continues).

**Fix:** Check the raw events to see what type was received:

```bash
curl http://localhost:9081/api/notifications/events
```

Look at the `eventType` field. Make sure notification-service has a matching `case` for it (see Section 6).

---

### Changes to code are not reflected after restart

**Symptom:** You edited Java code but the behavior hasn't changed.

**Fix:** You must rebuild the Docker images after any code change:

```bash
docker-compose up --build
```

`docker-compose restart` only restarts the container — it does not rebuild the image from source.
