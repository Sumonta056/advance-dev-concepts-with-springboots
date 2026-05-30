# How to Run the RabbitMQ Demo (Full Docker Setup)

## Prerequisites

- **Docker** + Docker Compose (`docker --version` to check)
- That's it. Java/Maven are NOT required on your machine — they run inside containers.

---

## Step 1: Start Everything

From the project folder (`rabbitmq-with-spring/`):

```bash
docker-compose up -d --build
```

This will:
1. Build the Spring Boot app inside a Maven container (multi-stage build)
2. Start RabbitMQ
3. Wait until RabbitMQ is **healthy**
4. Start the Spring Boot app, which auto-connects to RabbitMQ

First run takes a few minutes (downloads images + Maven dependencies). Subsequent runs are fast.

**Verify both containers are running:**
```bash
docker ps
```
You should see `rabbitmq` and `rabbitmq-demo-app`.

---

## Step 2: Open the RabbitMQ Dashboard

- URL: http://localhost:15672
- Username: `guest`
- Password: `guest`

Go to the **Queues** tab — you'll see `order.queue` and `notification.queue` were auto-created by the app.

---

## Step 3: Test the API

### Quick test (GET)
```bash
curl http://localhost:8080/api/orders/test
```

### Custom order (POST)
```bash
curl -X POST http://localhost:8080/api/orders \
  -H "Content-Type: application/json" \
  -d '{
    "customerName": "Alice",
    "product": "Mechanical Keyboard",
    "quantity": 1,
    "totalPrice": 129.99
  }'
```

Both return immediately with a `QUEUED` status — the actual processing happens in the background.

---

## Step 4: Watch the Flow in Logs

```bash
docker logs -f rabbitmq-demo-app
```

You'll see the full flow:

```
=== REST API: New order received: ... ===
>>> PRODUCER: Sending order to queue [order.queue] with routing key [order.created]
>>> PRODUCER: Message sent successfully!
>>> PRODUCER: Sending notification event with routing key [order.notification]
>>> PRODUCER: Notification event sent!
<<< CONSUMER [Order]: Received message from queue [order.queue]
<<< CONSUMER [Order]: Processing order: ...
<<< CONSUMER [Notification]: Received notification event!
<<< CONSUMER [Notification]: Sending email to customer 'Alice' for order 'dc729809'
    [Email] Dear Alice, your order 'dc729809' for 1 x Mechanical Keyboard ($129.99) has been received!
<<< CONSUMER [Notification]: Notification sent successfully for order dc729809!
<<< CONSUMER [Order]: Order dc729809 has been PROCESSED!
```

**Notice:**
- The API responded INSTANTLY — consumer processing took ~2 seconds (simulated work).
- The two consumers (`Order` and `Notification`) run **in parallel** on different threads (`ntContainer#0-1`, `ntContainer#1-1`).

---

## Stopping Everything

```bash
docker-compose down          # Stop containers (keeps RabbitMQ data)
docker-compose down -v       # Stop AND delete all data (queues, messages)
```

---

## How the Docker Setup Works

```
┌──────────────────────────────────────────────────────────┐
│              Docker Network (auto-created)                │
│                                                          │
│  ┌─────────────────┐         ┌────────────────────────┐ │
│  │   rabbitmq      │◄────────│   rabbitmq-demo-app    │ │
│  │   container     │ port    │   (Spring Boot)        │ │
│  │   (broker)      │ 5672    │                        │ │
│  └─────────────────┘         └────────────────────────┘ │
│         ▲                              ▲                 │
└─────────│──────────────────────────────│─────────────────┘
          │ 15672 (UI)                   │ 8080 (REST API)
          │                              │
       Your browser              curl / Postman
```

**Key things to understand:**

1. **The app connects to `rabbitmq` (not `localhost`)** — inside Docker, each container is its own machine. They find each other by service name on the shared network. This is set via environment variables in `docker-compose.yml`:
   ```yaml
   environment:
     SPRING_RABBITMQ_HOST: rabbitmq
   ```
   These override the `localhost` setting in `application.yml`.

2. **`depends_on` + `healthcheck`** ensures the app waits until RabbitMQ is actually ready to accept connections (not just "started").

3. **Multi-stage Dockerfile** builds the JAR in a Maven image, then copies just the JAR to a slim JRE image (smaller final image).

---

## How to Change the Flow

### Add a new queue (e.g., `inventory.queue`)

1. **In `RabbitMQConfig.java`:**
   - Add constants: `INVENTORY_QUEUE`, `INVENTORY_ROUTING_KEY`
   - Add `@Bean` for the queue
   - Add `@Bean` for the binding (queue → exchange with routing key)

2. **Create `InventoryConsumer.java`** with `@RabbitListener(queues = RabbitMQConfig.INVENTORY_QUEUE)`.

3. **In `OrderProducer.java`:** add a `sendInventoryEvent(...)` method.

4. **In `OrderController.java`:** call the new producer method.

5. Rebuild:
   ```bash
   docker-compose up -d --build
   ```

### Change message data

Edit `OrderMessage.java`. The JSON converter handles serialization automatically.

### See messages pile up

In `OrderConsumer.java`, change `simulateWork(2000)` → `simulateWork(10000)`. Rebuild, then send 5 orders rapidly:

```bash
for i in 1 2 3 4 5; do curl http://localhost:8080/api/orders/test; done
```

Watch the queue depth grow in the RabbitMQ dashboard.

---

## Troubleshooting

| Problem | Solution |
|---------|----------|
| `Connection refused` on 5672 | RabbitMQ container isn't running. Run `docker ps` to check. |
| Port 8080 / 5672 / 15672 already in use | Stop the other process or change the port mapping in `docker-compose.yml`. |
| App container exits immediately | Check `docker logs rabbitmq-demo-app` for stacktrace. |
| Code changes don't appear | Rebuild with `docker-compose up -d --build` (the `--build` flag is required). |
| Want to wipe everything | `docker-compose down -v` (deletes volumes too). |

---

## Optional: Run Locally Without Docker (Dev Mode)

If you have Java 17 + Maven installed and want faster rebuilds during development:

```bash
# Start ONLY RabbitMQ via Docker
docker-compose up -d rabbitmq

# Run the app on your host
./mvnw spring-boot:run
```

In this mode, the app uses `localhost:5672` (from `application.yml`).
