# Imagem do backoffice-bff no modo HTTP (container no ECS, EKS ou EC2, ADR 0008;
# no ambiente local, o env backoffice, ADR 0050), na PORT do orquestrador.
# O contexto é a raiz do workspace.
# NOTE: sem `# syntax=`: o frontend do BuildKit do Docker 29 já cobre
# `--mount=type=cache`, e a diretiva puxaria uma imagem sem digest a cada build.

FROM --platform=$BUILDPLATFORM golang:1.26-alpine@sha256:d8fb4fff81351d1107e8cf6e1e542e556dcb78bb55e70631c65813e4a4e685dd AS build

ARG TARGETOS
ARG TARGETARCH

# WHY: a pasta do serviço fica como no repositório, para o `replace` relativo
# do go.mod achar a lib.
WORKDIR /src/apps/backend/backoffice-bff

# WHY: go.mod e go.sum antes do código; o download das dependências só refaz
# quando elas mudam.
COPY apps/backend/backoffice-bff/go.* ./
COPY packages/go-tracing /src/packages/go-tracing
RUN --mount=type=cache,target=/go/pkg/mod \
    go mod download

COPY apps/backend/backoffice-bff/cmd ./cmd
COPY apps/backend/backoffice-bff/internal ./internal

# WHY: a lista embutida (go:embed) da lib sai da fonte única, como a cópia do
# contracts:sync-go faz no host.
COPY packages/contracts/telemetry/span-attributes.json /src/packages/go-tracing/

# WHY: CGO desligado gera binário estático, que roda no distroless sem libc.
# GOARCH vem do alvo do build: a arquitetura do host, a menos que o build peça
# outra plataforma.
RUN --mount=type=cache,target=/go/pkg/mod \
    --mount=type=cache,target=/root/.cache/go-build \
    CGO_ENABLED=0 GOOS="${TARGETOS}" GOARCH="${TARGETARCH}" \
    go build -trimpath -buildvcs=false -ldflags "-s -w" \
      -o /out/backoffice-bff ./cmd/backoffice-bff

FROM gcr.io/distroless/static-debian12:nonroot@sha256:afa5c872c891853ca7fcf1f12c3edb23f7eeef36189728842dd51042ff57f7ab

# NOTE: o ARG fica no fim para trocar o commit não invalidar o cache do build.
ARG REVISION=desconhecida
LABEL org.opencontainers.image.title="backoffice-bff" \
      org.opencontainers.image.revision="${REVISION}"

COPY --from=build /out/backoffice-bff /backoffice-bff

# WHY: UID numérico fixo (o nonroot do distroless), para o `runAsNonRoot` do
# Kubernetes e a política do ECS conseguirem verificar o usuário sem consultar
# /etc/passwd. Sem HEALTHCHECK: o binário não tem subcomando de saúde e a
# imagem não tem shell nem curl; quem checa é o orquestrador, em `GET /health`.
USER 65532:65532
EXPOSE 8080
ENTRYPOINT ["/backoffice-bff"]
