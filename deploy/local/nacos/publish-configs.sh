#!/bin/sh
set -eu

base_url="http://hotel-nacos:8848/nacos/v1/cs/configs"

publish() {
  data_id="$1"
  content_file="$2"
  body="$(curl -fsS -X POST "$base_url" \
    --data-urlencode "dataId=$data_id" \
    --data-urlencode "group=DEFAULT_GROUP" \
    --data-urlencode "type=yaml" \
    --data-urlencode "content@$content_file")"
  if [ "$body" != "true" ]; then
    echo "failed to publish $data_id: $body" >&2
    exit 1
  fi
  echo "published $data_id"
}

# Publish shared configuration first, then one data-id per Spring application.
publish "application-dev.yml" "/configs/application-dev.yml"
publish "ruoyi-auth-dev.yml" "/configs/ruoyi-auth-dev.yml"
publish "ruoyi-gateway-dev.yml" "/configs/ruoyi-gateway-dev.yml"
publish "ruoyi-system-dev.yml" "/configs/ruoyi-system-dev.yml"
publish "hotel-platform-dev.yml" "/configs/hotel-platform-dev.yml"
publish "hotel-merchant-dev.yml" "/configs/hotel-merchant-dev.yml"
publish "hotel-product-dev.yml" "/configs/hotel-product-dev.yml"
publish "hotel-inventory-dev.yml" "/configs/hotel-inventory-dev.yml"
publish "hotel-order-dev.yml" "/configs/hotel-order-dev.yml"
publish "hotel-trade-dev.yml" "/configs/hotel-trade-dev.yml"
publish "hotel-member-dev.yml" "/configs/hotel-member-dev.yml"
publish "hotel-message-dev.yml" "/configs/hotel-message-dev.yml"
publish "hotel-ops-dev.yml" "/configs/hotel-ops-dev.yml"
