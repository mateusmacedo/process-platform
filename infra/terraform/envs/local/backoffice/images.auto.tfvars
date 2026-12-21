# Imagem oficial do Node que roda o painel em desenvolvimento (ADR 0050),
# espelhada no ECR do Floci (L3) por scripts/push-images-floci.sh, com a tag de
# origem seguida dos 12 primeiros caracteres do digest. A versão maior é a do Node
# do repositório (Node 24, AGENTS.md da raiz); o Renovate acompanha a linha
# (custom manager do renovate.json).

# renovate: datasource=docker depName=node
panel_image = "node:24-bookworm-slim@sha256:57701ab7c5e907b8a28c043c4ae5dad66156fc2016bc05602f07d688cf2c0202"
