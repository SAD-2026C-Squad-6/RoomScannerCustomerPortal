# Rating requests from the Provider Portal (#126)

## Start the listener

Use the [reviews setup](reviews.md) and set `CP_KAFKA_ENABLED=true` in `infra/.env`. From `infra`, run

```sh
docker compose --profile kafka -f docker-compose.yml -f compose.reviews.yml up -d --build --wait
```

The local init job creates `cp.requests` and `cp.responses`, each with one partition. For the demo with test data, follow [full-stack.md](full-stack.md) instead, and use only its own compose file. Team 11 provisions both topics on the shared broker. Keep their credentials outside Git.

The listener requires both the `reviews` Spring profile (#99) and Kafka. It uses the existing core `inbox_message` migration from #150. Startup checks that table before consuming. Leave the listener off on a stack without its review databases.

## Check the wire format

Send `rating.stats.get` from `sea:pp` to `sea:cp` on `cp.requests` using the [external contract](../api-contract/Team12_API_Contract_External.md#ep-rating-stats). Replies on `cp.responses` use the request's `correlationId` as their key.

1. For one provider, key the request by `providerId`. Unused fields such as `providerIds`, `scope`, `commentsCursor` and `commentsLimit` may be omitted or null. A request can carry `"error": null` and `"ok": null`. A real error or a Boolean reply flag does not belong on a rating request.
2. For a batch, send 1–50 distinct UUIDs in `providerIds`, with `scope: ["OVERALL"]` and no paging. Use `correlationId` as the key (agreed with Team 11, 28 Dec). Another valid non-empty batch key produces a warning and the request is answered. The provider IDs in the body determine the shards. A missing or invalid key, or a single-provider key that disagrees with its ID, gives `INVALID_REQUEST`.
3. Check both shards, input order, an unrated provider (null average, count zero), and no comments in the batch. A failed shard gives `REVIEW_READ_UNAVAILABLE` for the whole batch. Each shard has its own read transaction. There is no shared snapshot across shards or guaranteed five-second latency. The batch key, the limit and the failure rule are agreed with Team 11 (28 Dec).
4. Resend with the same IDs, key and data, including after a review changes. The exact first reply should come back, even for an error. Optional nulls and omissions are equivalent. Reusing a message ID with a changed key, correlation or different data gives `INVALID_REQUEST`. A request with the same field twice in `data` also gives `INVALID_REQUEST`, and `details[]` names the field. A resend gets that same saved reply, and the corrected request may keep its IDs, if the correlation ID and the key are the first ones too. For a fresh read after recovery, use new IDs.

## Verify recovery

K3 saves the reply text before publishing. The unique inbox key picks a single reply across replicas. If publishing fails, PP resends. If the core inbox is unavailable the listener cannot commit a reply and PP can time out. Log only the partition, offset and a fixed reason for a dropped request. Agree on retention before enabling a purge.

Run `./mvnw -B test "-Dtest=RatingListenerTest,ReviewFlowTest,PartnerMessagesTest"` in `backend`. The listener test uses local Kafka and PostgreSQL with a controlled ratings API. The flow test exercises the real shards separately. Repeat with fake PP #119 and with Team 11 on #139. Record redacted counts, timings, keys and replay outcomes on #126 for deployment evidence.
