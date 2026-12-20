# Imagens oficiais do Temporal, espelhadas no ECR do Floci (L3) por
# scripts/push-images-floci.sh, com a tag de origem seguida dos 12 primeiros
# caracteres do digest. O servidor e as
# ferramentas mudam juntos, na mesma versão; o Renovate acompanha as duas
# linhas (custom manager do renovate.json).

# renovate: datasource=docker depName=temporalio/server
server_image = "temporalio/server:1.32.4@sha256:2626fe0b9d50c6db7337f079442c9ac2ea2b141306d16ba4ed1645e73b8e2139"

# renovate: datasource=docker depName=temporalio/admin-tools
admin_tools_image = "temporalio/admin-tools:1.32.4@sha256:23566c9013ff7d89f9e6cb30c92361e2f34110ebb52d0236a56b75fe8bd4fc08"
