# Certificate for Team 11's Kafka broker

Only needed once Team 11 switches their broker to `SASL_SSL`. The local broker and `SASL_PLAINTEXT` need nothing here.

Compose mounts this folder read-only into the backend as `/run/certs`. Git ignores everything in it except this README.

1. Save the certificate Team 11 sends (their CA, in PEM format: a text file that starts with
   `-----BEGIN CERTIFICATE-----`) in this folder, for example as `team11-ca.pem`. We never need their private key.
   On Linux or macOS, run `chmod 644 team11-ca.pem`: the backend runs as its own user and must be able to read it.
2. In `infra/.env`:

   ```
   KAFKA_SECURITY_PROTOCOL=SASL_SSL
   KAFKA_CA_FILE=/run/certs/team11-ca.pem
   ```

   This is the path **inside the container**. A backend started from the IDE doesn't read `infra/.env`: there,
   `KAFKA_CA_FILE` is the path on your own machine.
3. From `infra/`, start the backend again and check that the container can see the file. Use the same `-f` files as
   when you started the stack; without them the test data and the reviews are switched off:

   ```
   docker compose -f docker-compose.yml -f compose.full.yml up -d backend
   docker compose -f docker-compose.yml -f compose.full.yml exec backend ls -l /run/certs
   ```

If the file is missing or the path is wrong, the backend stops at start-up and the log names `KAFKA_CA_FILE`. The
certificate must cover the host name or IP address in `KAFKA_BOOTSTRAP_SERVERS`, because Kafka checks that too.
