# MachiGuide

A local-life review platform in the style of Tabelog and Yelp. Users browse nearby shops, post reviews with photos, follow each other and grab limited flash-sale vouchers.

The backend is built with Spring Boot, MySQL, Redis and Kafka.

## Highlights

**Flash sale (seckill)**
- The sale time window is checked against a Caffeine cache of the voucher, so requests do not hit MySQL.
- A Lua script in Redis checks stock and the one-order-per-user rule, then deducts stock, all in one atomic step.
- The order is sent to Kafka (`acks=all`, idempotent producer, keyed by user ID). A consumer writes it to MySQL in a transaction, with a duplicate check and an optimistic `stock > 0` update. A unique index on `(user_id, voucher_id)` backs the one-order-per-user rule.
- Ordering is rate-limited per user, to slow down scripts.
- A failed message is retried twice, then moved to the dead-letter topic `seckill-voucher-order.DLT`.
- If the order cannot be handed to Kafka, the Redis stock and the user's order mark are rolled back so the user can try again.

**Caching**
- Shop details go through a generic `CacheClient` that handles cache penetration (caching empty results) and cache breakdown (mutex lock or logical expiration). Updates write MySQL first, then delete the cache entry.
- Voucher lists use a multi-level cache: Caffeine (L1), then Redis (L2), then MySQL. Switch modes with `machi-guide.cache.voucher-list.mode` (`caffeine`, `redis` or `mysql`).

**Other Redis features**
- Login: SMS verification code plus a token stored as a Redis hash. Interceptors refresh the token's TTL, protect private routes and check the admin token on admin endpoints.
- Rate limiting: a `@RateLimiter` annotation (per method, per IP or per user), enforced by an aspect running a sliding-window Lua script on a sorted set.
- Likes ordered by time (sorted set), follows and common follows (set intersection), a push-model feed with scroll pagination (sorted-set inbox).
- Nearby shops with Redis GEO (`GEOSEARCH`), daily sign-in with bitmaps, globally unique order IDs from a timestamp plus `INCR`.

## Seckill flow

```mermaid
sequenceDiagram
    participant C as Client
    participant A as VoucherOrderService
    participant R as Redis
    participant K as Kafka
    participant W as SeckillVoucherConsumer
    participant D as MySQL
    C->>A: POST /voucher-order/seckill/{id}
    A->>A: Check sale time (Caffeine cache)
    A->>R: seckill.lua: check stock and one order per user, deduct stock
    R-->>A: 0 ok / 1 no stock / 2 duplicate
    A->>K: Send order (key = userId), wait for ack
    A-->>C: Order ID
    K->>W: Deliver order
    W->>D: Transaction: duplicate check, stock - 1 where stock > 0, insert order
```

## Tech stack

| Area | Technology |
| --- | --- |
| Framework | Spring Boot 2.3.12, MyBatis-Plus 3.4.3 |
| Storage | MySQL 8, Redis 6.2+ (Spring Data Redis 2.6, Lettuce) |
| Messaging | Apache Kafka (spring-kafka) |
| Local cache | Caffeine |
| Utilities | Hutool, Lombok |
| Frontend | Static HTML / Vue pages served by Nginx |

The code targets Java 8 and builds on JDK 17 and JDK 21.

## Project structure

```
.
├── frontend/                 Static pages served by Nginx
└── src/main
    ├── java/com/machiguide
    │   ├── config/           MVC, MyBatis and Kafka (topics, retry, DLT) setup
    │   ├── consumer/         Kafka consumer that writes seckill orders to MySQL
    │   ├── controller/       REST endpoints
    │   ├── limiter/          @RateLimiter annotation, aspect and exception
    │   ├── service/          Business logic, including the multi-level voucher cache
    │   └── utils/            CacheClient, RedisIdWorker, interceptors
    └── resources
        ├── application.yaml
        ├── db/hmdp.sql       Schema and sample data
        ├── seckill.lua       Stock and one-order-per-user check
        └── limiter.lua       Sliding-window rate limiter
```

## Getting started

### Prerequisites

JDK 17 or 21, Maven 3.6+, MySQL 8, Redis 6.2+, Kafka on `localhost:9092`, and Nginx.

### 1. Create the database

```bash
mysql -u root -p -e "CREATE DATABASE hmdp DEFAULT CHARACTER SET utf8mb4"
mysql -u root -p hmdp < src/main/resources/db/hmdp.sql
```

### 2. Configure

Credentials are read from environment variables. Redis and Kafka addresses are in `application.yaml` and default to localhost.

| Variable | Default | Purpose |
| --- | --- | --- |
| `MYSQL_USERNAME` | `root` | MySQL user |
| `MYSQL_PASSWORD` | `root` | MySQL password |
| `IMAGE_UPLOAD_DIR` | `frontend/imgs` | Where uploaded review photos are saved; point it at the `imgs` folder Nginx serves |
| `ADMIN_TOKEN` | none | Secret for the admin endpoints that create or update shops and vouchers, sent in the `X-Admin-Token` header. While it is unset, those endpoints are disabled |

### 3. Run the backend

```bash
export MYSQL_PASSWORD=your_password
export ADMIN_TOKEN=choose_a_long_random_secret
mvn spring-boot:run
```

The API listens on port 8081. The Kafka topics are created on startup.

To enable the "nearby shops" feature, load the shop coordinates into Redis once:

```bash
mvn test -Dtest=MachiGuideApplicationTests#loadShopData
```

### 4. Serve the frontend

Add a server block like this to your Nginx config:

```nginx
server {
    listen 8080;

    location / {
        root  /path/to/machi-guide/frontend;
        index index.html;
    }

    location /api {
        rewrite /api(/.*) $1 break;
        proxy_set_header X-Real-IP $remote_addr;  # the client address, used for per-IP rate limits
        proxy_pass http://127.0.0.1:8081;
    }
}
```

Open http://localhost:8080 and log in with a mainland China mobile number, for example `13686869696` from the sample data. The verification code is printed in the backend log.

### Try the flash sale

Create flash-sale vouchers through the admin API so their stock is preloaded into Redis:

```bash
curl -X POST http://localhost:8081/voucher/seckill \
  -H 'Content-Type: application/json' \
  -H "X-Admin-Token: $ADMIN_TOKEN" \
  -d '{
    "shopId": 1,
    "title": "100 off 150",
    "subTitle": "Weekdays only",
    "rules": "Valid for all dishes",
    "payValue": 10000,
    "actualValue": 15000,
    "type": 1,
    "stock": 100,
    "beginTime": "2025-01-01T00:00:00",
    "endTime": "2030-12-31T23:59:59"
  }'
```

Then place an order with the token you got at login:

```bash
curl -X POST http://localhost:8081/voucher-order/seckill/{voucherId} -H 'authorization: <token>'
```
