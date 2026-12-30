# Imagem do activity-worker, worker em Go só de container (ECS, EKS ou EC2,
# ADR 0008). O contexto é a raiz do workspace: `pnpm nx docker:build activity-worker`.
# NOTE: sem `# syntax=`: o frontend do BuildKit do Docker 29 já cobre
# `--mount=type=cache`, e a diretiva puxaria uma imagem sem digest a cada build.

FROM --platform=$BUILDPLATFORM golang:1.26-alpine@sha256:d8fb4fff81351d1107e8cf6e1e542e556dcb78bb55e70631c65813e4a4e685dd AS build

ARG TARGETOS
ARG TARGETARCH

# WHY: a pasta do serviço fica como no repositório, para o `replace` relativo
# do go.mod achar a lib.
WORKDIR /src/apps/backend/activity-worker

# WHY: go.mod e go.sum antes do código; o download das dependências só refaz
# quando elas mudam. O curinga aceita o módulo ainda sem go.sum (sem
# dependência externa).
COPY apps/backend/activity-worker/go.* ./
COPY packages/go-tracing /src/packages/go-tracing
RUN --mount=type=cache,target=/go/pkg/mod \
    go mod download

COPY apps/backend/activity-worker/cmd ./cmd
COPY apps/backend/activity-worker/internal ./internal

# WHY: a lista embutida (go:embed) da lib sai da fonte única, como a cópia do
# contracts:sync-go faz no host.
COPY packages/contracts/telemetry/span-attributes.json /src/packages/go-tracing/

# WHY: o catálogo embutido (go:embed) sai da fonte única, packages/contracts,
# para a imagem não depender de o contracts:sync-go ter rodado no host; o
# critério dos arquivos é o mesmo do sync-go.
COPY packages/contracts/activities/*.v[0-9]*.json ./internal/catalog/entries/

# WHY: CGO desligado gera binário estático, que roda no distroless sem libc.
# GOARCH vem do alvo do build: a arquitetura do host, a menos que o build peça
# outra plataforma.
RUN --mount=type=cache,target=/go/pkg/mod \
    --mount=type=cache,target=/root/.cache/go-build \
    CGO_ENABLED=0 GOOS="${TARGETOS}" GOARCH="${TARGETARCH}" \
    go build -trimpath -buildvcs=false -ldflags "-s -w" \
      -o /out/activity-worker ./cmd/activity-worker

FROM gcr.io/distroless/static-debian12:nonroot@sha256:afa5c872c891853ca7fcf1f12c3edb23f7eeef36189728842dd51042ff57f7ab

# NOTE: o ARG fica no fim para trocar o commit não invalidar o cache do build.
ARG REVISION=desconhecida
LABEL org.opencontainers.image.title="activity-worker" \
      org.opencontainers.image.revision="${REVISION}"

COPY --from=build /out/activity-worker /activity-worker

# WHY: UID numérico fixo (o nonroot do distroless), para o `runAsNonRoot` do
# Kubernetes e a política do ECS conseguirem verificar o usuário sem consultar
# /etc/passwd. Sem HEALTHCHECK: quem checa é o orquestrador, com o subcomando
# `/activity-worker health`.
USER 65532:65532
EXPOSE 8080
ENTRYPOINT ["/activity-worker"]
