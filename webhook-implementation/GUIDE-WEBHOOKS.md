# Webhooks: A Practical Guide for Junior Developers

This guide teaches you webhooks using the actual code in this project. By the end, you will understand
not just *what* webhooks are, but *why* every design decision exists.

---

## 1. What is a Webhook?

A webhook is an HTTP callback. Instead of your app repeatedly asking another service "did anything happen
yet?", the other service calls *you* the moment something happens.

To understand why this matters, compare the two models:

```
POLLING (what you might do without webhooks):
┌──────────────┐          ┌──────────────┐
│  Your App    │          │  Other App   │
│              │─────────>│              │  "Any new orders?"
│              │<─────────│              │  "Nope."
│              │─────────>│              │  (1 min later) "Any new orders?"
│              │<─────────│              │  "Nope."
│              │─────────>│              │  (1 min later) "Any new orders?"
│              │<─────────│              │  "Yes! Here it is."
└──────────────┘          └──────────────┘
  Wasteful: 99% of requests return nothing.

WEBHOOKS (event-driven):
┌──────────────┐          ┌──────────────┐
│  Order App   │          │  Notify App  │
│              │          │              │
│  [order      │          │              │
│   created]──>│─────────>│ POST /webhook│  "New order happened! Here's the data."
│              │<─────────│              │  "Got it. 200 OK."
└──────────────┘          └──────────────┘
  Efficient: Only fires when something actually happens.
```

**Polling problems:**
- Wastes network bandwidth and compute on empty responses.
- Adds latency — your app only knows about an event after the next poll cycle.
- Does not scale. If you have 1,000 integrations all polling every second, you have 1,000 requests/sec of noise.

**Webhook advantages:**
- Zero wasted requests. You get called exactly when something happens.
- Near real-time. The notification arrives in milliseconds, not minutes.
- The sender controls delivery. Your app is passive — it just exposes an endpoint and reacts.

The mental model shift: with polling, you are the client. With webhooks, you are the server.

---

## 2. Real World Examples

Almost every major API platform uses webhooks for event notification. Here are five you will encounter:

| Platform | Event | What they call you about |
|----------|-------|--------------------------|
| **Stripe** | `payment_intent.succeeded` | A customer just paid. Trigger sending a receipt. |
| **GitHub** | `push` | Code was pushed to a branch. Trigger your CI pipeline. |
| **Slack** | `message` | A message was sent to a channel your bot monitors. Trigger automation. |
| **Shopify** | `orders/create` | A customer placed an order. Trigger your fulfillment warehouse. |
| **Twilio** | `call.completed` | A phone call ended. Trigger logging the call duration to your CRM. |

Notice the pattern: something happened in System A, and System B needs to react to it. Webhooks are
the mechanism for that communication without System B needing to know anything about System A's internal
schedule or timing.

---

## 3. The Anatomy of a Webhook Request

A webhook is just an ordinary HTTP POST request. The sender is the HTTP client; you are the HTTP server.

Here is exactly what this project sends when an order is created:

```
POST /api/webhooks/orders HTTP/1.1
Host: notification-service:8081
Content-Type: application/json
X-Webhook-Signature: sha256=d4f3a1b2c9e8f76d5a4b3c2e1f0a9b8c7d6e5f4a3b2c1d0e9f8a7b6c5d4e3f2
X-Webhook-Event-Id: 7e4c2d91-1a3f-4b08-9e2c-d5f6a7b8c901
X-Webhook-Event-Type: order.created

{
  "eventId": "7e4c2d91-1a3f-4b08-9e2c-d5f6a7b8c901",
  "eventType": "order.created",
  "occurredAt": "2024-01-15T14:32:10",
  "data": {
    "orderId": "a1b2c3d4-...",
    "customerName": "Jane Smith",
    "customerEmail": "jane@example.com",
    "productName": "Mechanical Keyboard",
    "amount": 149.99,
    "status": "PENDING",
    "createdAt": "2024-01-15T14:32:10"
  }
}
```

**Breaking down the headers:**

- `Content-Type: application/json` — standard; tells the receiver the body is JSON.
- `X-Webhook-Signature: sha256=...` — a cryptographic signature of the body. The receiver uses this to
  verify the request is legitimate. (Covered in depth in Section 5.)
- `X-Webhook-Event-Id: <uuid>` — a unique ID for this specific delivery. The receiver uses this to
  detect and discard duplicate deliveries. (Covered in Section 6.)
- `X-Webhook-Event-Type: order.created` — tells the receiver which type of event occurred so it can
  route to the right handler without parsing the body first.

**The body structure (the WebhookEvent envelope):**

The body is a wrapper object, not just raw data. It contains:
- `eventId` — mirrors the header. Useful if the receiver wants to store the full payload with its ID.
- `eventType` — mirrors the header. Same reason.
- `occurredAt` — when the event happened on the sender side, not when it was delivered.
- `data` — the actual domain-specific payload. For `order.created` this is the order fields. For
  `order.status_changed` this would be the order ID, old status, and new status.

This envelope pattern is standard practice. It gives every webhook a consistent outer shape regardless
of what the inner `data` contains.

---

## 4. How This Project Works — Full Flow Diagram

This project has two Spring Boot services talking to each other via webhooks. Here is every step that
happens from the moment a client creates an order.

```
┌─────────────┐   POST /api/orders    ┌─────────────────────────┐
│   Client    │──────────────────────>│      Order Service       │
│  (curl/     │                       │        :8080             │
│   Postman)  │                       │                          │
└─────────────┘                       │  1. Save order to DB     │
                                      │  2. Dispatch webhook     │
                                      │     (async thread)       │
                                      └────────────┬─────────────┘
                                                   │
                                      ┌────────────▼─────────────┐
                                      │   WebhookDispatcher      │
                                      │                          │
                                      │  3. Build event payload  │
                                      │  4. Sign with HMAC-SHA256│
                                      │  5. POST to registered   │
                                      │     webhook URL          │
                                      └────────────┬─────────────┘
                                                   │ HTTP POST
                                                   │ + X-Webhook-Signature
                                                   │ + X-Webhook-Event-Id
                                                   ▼
                                      ┌─────────────────────────┐
                                      │  Notification Service   │
                                      │        :8081            │
                                      │                         │
                                      │  6. Extract signature   │
                                      │  7. Recompute HMAC      │
                                      │  8. Compare (reject if  │
                                      │     mismatch)           │
                                      │  9. Check event ID      │
                                      │     (reject if dup)     │
                                      │ 10. Handle event type   │
                                      │ 11. Create notification │
                                      │ 12. Return 200 OK       │
                                      └─────────────────────────┘
```

**Step-by-step walkthrough:**

**Steps 1–2 (OrderService.java):**
The order is saved to the database first. Then `webhookDispatcher.dispatch(...)` is called. Notice it
is annotated `@Async` — it runs on a separate thread. This means the HTTP response goes back to the
client immediately after the order is saved. The webhook delivery happens in the background without
making the client wait.

**Steps 3–5 (WebhookDispatcher.java):**
The dispatcher looks up all active webhook registrations from the database. For each one, it serializes
the event to JSON, signs the payload using the registration's secret, then sends the HTTP POST with the
signature and event headers attached.

**Steps 6–8 (WebhookController.java + WebhookSignatureVerifier.java):**
The notification service receives the POST. Before doing anything else, it verifies the signature. If
verification fails, it immediately returns HTTP 401. The payload is never processed if the signature
does not match.

**Steps 9–11 (WebhookProcessingService.java):**
If the signature is valid, the service checks whether this event ID has been seen before. If it is a
duplicate, it records it with status `DUPLICATE` and returns 200 anyway (more on why in Section 6). If
it is new, it parses the event type and routes to the appropriate handler — either `handleOrderCreated`
or `handleOrderStatusChanged` — which creates and saves a `Notification` record.

**Step 12:**
Return HTTP 200. The sender sees this 200 and considers the delivery successful. If anything other than
a 2xx is returned, the sender will retry.

---

## 5. Security: HMAC Signature Verification

This is the most important concept in webhook security. Without it, your webhook endpoint is a public
HTTP endpoint that anyone on the internet can POST to with fabricated data.

**The problem:**

If you expose `POST /api/webhooks/orders`, there is nothing inherently preventing a malicious actor
from sending:

```
POST /api/webhooks/orders
{"eventType": "order.created", "data": {"orderId": "fake", "amount": 999999}}
```

Your service would happily process it as if it came from the real Order Service.

**The solution — HMAC-SHA256:**

HMAC stands for Hash-based Message Authentication Code. Both the sender and receiver share a secret key.
The sender uses that key to produce a signature of the request body. The receiver, knowing the same key,
recomputes the signature independently. If the two signatures match, the message must have come from
someone who knows the secret.

The formula is:

```
signature = HMAC-SHA256(secret_key, payload_string)
```

An attacker without the secret key cannot produce a valid signature, even if they can see the payload.

Here is how the two sides work together:

```
Order Service (Sender)                  Notification Service (Receiver)
──────────────────────                  ────────────────────────────────
secret = "abc123"                       secret = "abc123"  (same secret!)
payload = "{...json...}"
signature = HMAC(secret,
              payload)
= "sha256=d4f..."

POST /webhook
  body: payload            ─────────>  receive payload
  header: sha256=d4f...                recompute: HMAC(secret, payload)
                                                  = "sha256=d4f..."
                                       compare header == recomputed?
                                         YES → trusted, process it
                                         NO  → reject 401
```

**The signing code (WebhookSigner.java):**

```java
public String sign(String payload, String secret) {
    Mac mac = Mac.getInstance("HmacSHA256");
    SecretKeySpec keySpec = new SecretKeySpec(
        secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"
    );
    mac.init(keySpec);
    byte[] rawHmac = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
    return "sha256=" + HexFormat.of().formatHex(rawHmac);
}
```

The sender computes the HMAC over the raw JSON string and prefixes it with `sha256=`. That full string
goes into the `X-Webhook-Signature` header.

**The verification code (WebhookSignatureVerifier.java):**

```java
public boolean verify(String payload, String signatureHeader) {
    if (signatureHeader == null || !signatureHeader.startsWith("sha256=")) {
        return false;
    }
    String expectedSignature = compute(payload);
    // Constant-time comparison to prevent timing attacks
    return MessageDigest.isEqual(
        signatureHeader.getBytes(StandardCharsets.UTF_8),
        expectedSignature.getBytes(StandardCharsets.UTF_8)
    );
}
```

The receiver recomputes the signature from the same payload using the same secret, then compares.

**Why `MessageDigest.isEqual` instead of `.equals()`?**

This is a timing attack defense. A naive `String.equals()` returns `false` as soon as it finds the
first mismatched character, meaning it returns faster for wrong signatures than for correct ones. A
sophisticated attacker can measure response times across thousands of requests to incrementally guess
the correct signature one character at a time.

`MessageDigest.isEqual` always takes the same amount of time regardless of where the strings differ.
This prevents that measurement from being useful. Always use constant-time comparison when checking
secrets.

---

## 6. Idempotency: Handling Duplicate Deliveries

**Why webhooks get delivered more than once:**

Networks are unreliable. Consider this scenario:

```
Order Service                        Notification Service
─────────────                        ──────────────────────
Send webhook  ────────────────────>  Process event
                                     Create notification
                                     Send "200 OK" ────>  X  (network drops the response)
                                                           (Order Service never sees 200)
Timeout!
Retry #1      ────────────────────>  Event arrives again
```

The Notification Service already processed this event and created the notification. If it processes it
again, the customer gets two emails. Or if it is a payment, they get charged twice.

This is why idempotency matters: processing the same event multiple times must produce the same result
as processing it once.

**The check in this project (WebhookProcessingService.java):**

```java
if (eventRepository.existsByEventId(eventId)) {
    log.warn("Duplicate webhook event received: {}", eventId);
    // Record it as DUPLICATE but don't re-process
    duplicate.setStatus(WebhookEvent.ProcessingStatus.DUPLICATE);
    return eventRepository.save(duplicate);
}
```

Before doing any real work, the service checks whether the event ID already exists in the database.
The `webhook_events` table has a unique constraint on `event_id`, so the first delivery inserts a row,
and any subsequent delivery with the same ID hits this check and skips processing.

**Critical: return 200 for duplicates, not 4xx.**

If you return a 4xx for a duplicate, the sender interprets that as a failure and keeps retrying. You
will be stuck in an infinite loop of retries — all of which will keep returning 4xx, and none of which
will ever succeed. Return 200 to tell the sender "I received this, everything is fine" even when you
chose not to process it again.

Here is the duplicate delivery scenario visually:

```
First delivery:
  Sender ──> POST (eventId=abc123) ──> Receiver
             Receiver: not seen before → process → save to DB → return 200
  Sender sees 200 → marks delivery successful ✓

Network failure scenario:
  Sender ──> POST (eventId=abc123) ──> Receiver
             Receiver: not seen before → process → save to DB → return 200
             200 OK ──> X (network drops it)
  Sender times out → retries

Second delivery (retry):
  Sender ──> POST (eventId=abc123) ──> Receiver
             Receiver: already in DB → skip processing → return 200
  Sender sees 200 → marks delivery successful ✓
  Customer gets ONE email, not two.
```

---

## 7. Retry Logic with Exponential Backoff

**Why retries are necessary:**

Your webhook receiver is not always available. It might be restarting after a deploy, briefly overloaded,
or experiencing a transient database hiccup. Without retries, any temporary downtime in the receiver
means permanently lost events.

**What this project does (WebhookDispatcher.java):**

```java
// exponential backoff: 1s, 2s, 4s
Thread.sleep(1000L * (long) Math.pow(2, attempt - 1));
```

The dispatcher tries up to 3 times. Between each attempt, it waits longer than the previous wait:

```
Attempt 1: send immediately
  ↓ fails (receiver down)
Wait 1 second  (2^0 = 1)
Attempt 2: send again
  ↓ fails (still down)
Wait 2 seconds  (2^1 = 2)
Attempt 3: send again
  ↓ fails
Give up. Log the failure to webhook_delivery_logs.
```

**Why exponential backoff, not fixed intervals?**

If every sender retries every 1 second, and your receiver goes down, you get hammered with requests at
a constant rate exactly when you can least handle it. Exponential backoff spreads retries out over time,
giving the receiver a chance to recover without being crushed.

**What real platforms do:**

- **Stripe** retries failed webhooks over 3 days with exponential backoff between each attempt.
- **GitHub** retries for a few hours and shows delivery status in the repository settings.
- **Shopify** retries for 48 hours.

In production systems, failed webhook deliveries are also surfaced to operators via dashboards and alerts
so they can manually investigate if a receiver is persistently down.

---

## 8. The Registration Flow

**The sender does not hardcode the receiver's URL.**

This is a design point that trips people up. When you sign up for Stripe webhooks, you go to the Stripe
dashboard and tell Stripe: "here is my URL, send events here." Stripe does not know your URL until you
register it. In return, Stripe gives you a secret key. That secret is what both sides use for HMAC
signing.

This project implements the same pattern:

```
┌─────────────┐   POST /api/webhooks/register    ┌─────────────────────────┐
│ Notification│  {"url": "http://notify:8081/    │      Order Service       │
│   Service   │─  api/webhooks/orders"}          │        :8080             │
│  (or admin) │ ─────────────────────────────────│                          │
│             │                                  │  Generate a secret       │
│             │                                  │  (UUID, no dashes)       │
│             │                                  │  Save: url + secret      │
│             │<────────────────────────────────  │  active=true             │
│             │  {                               └──────────────────────────┘
│             │    "id": "...",
│             │    "url": "http://notify:8081/...",
│             │    "secret": "a1b2c3d4e5f6...",   <── store this securely!
│             │    "active": true
│             │  }
└─────────────┘
```

The returned `secret` is what the Notification Service must configure on its side (via
`webhook.secret` in `application.yml`). From that point on:

- Every event the Order Service dispatches uses that secret to sign the payload.
- The Notification Service uses the same secret to verify incoming requests.

**WebhookRegistrationService.java generates the secret:**

```java
reg.setSecret(UUID.randomUUID().toString().replace("-", ""));
```

A UUID without dashes gives a 32-character hex string — enough entropy to be unguessable.

The registration is stored in the `webhook_registrations` table. When the dispatcher fires an event,
it queries `findByActiveTrue()` to get all registered, active receivers and delivers to each one.

---

## 9. What Happens in the Database

After a complete flow (register → create order → webhook delivered → notification created), here is
what each table holds:

**orderdb — managed by Order Service**

```
TABLE: orders
┌──────────────────────────────────────────────────────────────────────────┐
│ id (UUID) │ customer_name │ customer_email │ product_name │ amount │ ... │
├──────────────────────────────────────────────────────────────────────────┤
│ a1b2c3... │ Jane Smith    │ jane@ex.com    │ Keyboard     │ 149.99 │ ... │
└──────────────────────────────────────────────────────────────────────────┘

TABLE: webhook_registrations
┌──────────────────────────────────────────────────────────────────────────────────┐
│ id (UUID) │ url                              │ secret           │ active │ ...   │
├──────────────────────────────────────────────────────────────────────────────────┤
│ f9e8d7... │ http://notify:8081/api/webhooks  │ a1b2c3d4e5f6...  │ true   │ ...   │
└──────────────────────────────────────────────────────────────────────────────────┘
  One row per registered webhook consumer.
  secret is what both sides use for HMAC. Treat it like a password.

TABLE: webhook_delivery_logs
┌───────────────────────────────────────────────────────────────────────────────────┐
│ id │ registration_id │ event_id │ event_type    │ order_id │ http_status │ success │
├───────────────────────────────────────────────────────────────────────────────────┤
│ .. │ f9e8d7...       │ 7e4c2d.. │ order.created │ a1b2c3.. │ 200         │ true    │
└───────────────────────────────────────────────────────────────────────────────────┘
  One row per delivery attempt (including retries).
  This is your audit trail — you can always check whether a webhook was delivered,
  when, and what the receiver responded with.
```

**notificationdb — managed by Notification Service**

```
TABLE: webhook_events
┌────────────────────────────────────────────────────────────────────────────────┐
│ id │ event_id (UNIQUE) │ event_type    │ raw_payload (TEXT) │ status    │ ...  │
├────────────────────────────────────────────────────────────────────────────────┤
│ .. │ 7e4c2d91-...      │ order.created │ {"eventId":...}    │ PROCESSED │ ...  │
└────────────────────────────────────────────────────────────────────────────────┘
  One row per unique event received.
  event_id has a UNIQUE constraint — this is what enforces idempotency.
  raw_payload stores the full JSON so you can reprocess if needed.
  status can be: RECEIVED, PROCESSED, DUPLICATE, FAILED.

TABLE: notifications
┌───────────────────────────────────────────────────────────────────────────────────┐
│ id │ webhook_event_id │ recipient    │ subject                  │ message    │ ... │
├───────────────────────────────────────────────────────────────────────────────────┤
│ .. │ (FK to above)    │ jane@ex.com  │ Order Confirmation - ...  │ Dear cust. │ ... │
└───────────────────────────────────────────────────────────────────────────────────┘
  One row per notification generated from a webhook event.
  This is the actual business output — the thing that would trigger an email send
  in a real system.
```

The relationship between these tables tells the full story of every event end-to-end.

---

## 10. Key Takeaways

- **Webhooks are HTTP POST calls, not magic.** The sender is the client; you are the server. You expose
  an endpoint, and the sender calls it when something happens. Everything else builds on top of this.

- **Always verify the signature.** A webhook endpoint without HMAC verification is an open door for
  attackers to inject fake events. Verify before you process anything. Reject with 401 on mismatch.

- **Always handle duplicates.** Networks fail. Senders retry. Your handler will receive the same event
  more than once. Store the event ID, check it before processing, and return 200 even for duplicates
  or you will be trapped in a retry loop.

- **Make your handler fast.** The sender is waiting for your 200 response on a timeout. Do the minimum
  required work synchronously (verify, record, acknowledge), then handle heavy processing asynchronously
  after you have already returned 200.

- **Delivery logs are essential in production.** Without logs of what was sent, when, and what the
  receiver responded, you have no way to diagnose missed events or debug failures. The `webhook_delivery_logs`
  table in this project is that audit trail — never omit it in a real system.
