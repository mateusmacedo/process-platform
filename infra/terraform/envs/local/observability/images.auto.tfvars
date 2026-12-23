# Imagens oficiais da pilha de observabilidade, sem modificação, espelhadas no
# ECR do Floci por scripts/push-images-floci.sh, com a tag de origem seguida dos
# 12 primeiros caracteres do digest. O Renovate acompanha as cinco linhas (custom
# manager do renovate.json).

# renovate: datasource=docker depName=otel/opentelemetry-collector-contrib
collector_image = "otel/opentelemetry-collector-contrib:0.160.0@sha256:799dc6cf12c96192af37b5bdba804da8c10b3bc563b43cb90c3f3c58d9572ad6"

# renovate: datasource=docker depName=grafana/tempo
tempo_image = "grafana/tempo:3.0.0@sha256:78439f7f7cf3c97122846c13a832e060c6c7ef67dcc814dccf0a5f3f78393a93"

# renovate: datasource=docker depName=grafana/loki
loki_image = "grafana/loki:3.7.7@sha256:d70e4659623f3e109af669cae76fe2a5dd5be54e2298fe8aed380d982fbc2500"

# renovate: datasource=docker depName=prom/prometheus
prometheus_image = "prom/prometheus:v3.14.0@sha256:5ce7540c3c00ef4ab0c9d2c995c6a5b9c421f44b4a115d97a2c7af3b1c21cbb0"

# renovate: datasource=docker depName=grafana/grafana
grafana_image = "grafana/grafana:13.2.1@sha256:f772d434e8fab0049deb2b1b30abd43342bcfca1537614aa8d36080232cf4283"
