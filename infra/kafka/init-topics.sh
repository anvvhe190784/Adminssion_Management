#!/usr/bin/env bash
set -euo pipefail

BOOTSTRAP="${KAFKA_BOOTSTRAP_SERVERS:-kafka:9092}"
TOPICS=(
  "admission.application.submitted"
  "admission.application.submitted.dlt"
  "admission.document.verified"
  "admission.document.verified.dlt"
  "admission.review.completed"
  "admission.review.completed.dlt"
  "admission.notification.requested"
  "admission.notification.requested.dlt"
)

echo "Initializing Kafka topics on ${BOOTSTRAP}..."
for topic in "${TOPICS[@]}"; do
  /opt/kafka/bin/kafka-topics.sh \
    --bootstrap-server "${BOOTSTRAP}" \
    --create --if-not-exists \
    --topic "${topic}" \
    --partitions 3 \
    --replication-factor 1
  echo "  Ensured topic: ${topic}"
done
echo "All Kafka topics ready."
