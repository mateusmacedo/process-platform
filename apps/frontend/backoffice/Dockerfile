# Imagem de produção do painel (container no ECS, EKS ou EC2, ADR 0008), sobre a
# saída standalone do Next. A mesma imagem serve a todo ambiente: a configuração
# é lida das variáveis APP_* na partida, e nenhuma entra no build (só a
# identificação da imagem entra).
# O contexto é a raiz do workspace.
# NOTE: sem `# syntax=`: o frontend do BuildKit do Docker 29 já cobre
# `--mount=type=cache`, e a diretiva puxaria uma imagem sem digest a cada build.

FROM node:24-bookworm-slim@sha256:57701ab7c5e907b8a28c043c4ae5dad66156fc2016bc05602f07d688cf2c0202 AS build

ENV COREPACK_ENABLE_DOWNLOAD_PROMPT=0 \
    NEXT_TELEMETRY_DISABLED=1 \
    PNPM_HOME=/pnpm
RUN corepack enable

WORKDIR /src

# WHY: os manifestos antes do código; a instalação só refaz quando uma
# dependência muda.
COPY package.json pnpm-lock.yaml pnpm-workspace.yaml .npmrc ./
COPY apps/frontend/backoffice/package.json ./apps/frontend/backoffice/
COPY packages/contracts/package.json ./packages/contracts/

# WHY: a raiz entra na instalação porque é ela que declara o TypeScript, o Sass e
# os tipos que o `next build` usa. Os scripts de instalação ficam desligados: o
# único que o workspace libera instala os hooks do git, que não existe aqui.
RUN --mount=type=cache,id=pnpm-store,target=/pnpm/store \
    pnpm install --frozen-lockfile --ignore-scripts \
      --filter @org/source --filter @org/backoffice

# NOTE: só os tsconfig dos contratos: o do painel os referencia, mas quem os
# importa são os testes, que ficam fora do build.
COPY tsconfig.base.json ./
COPY packages/contracts/tsconfig*.json ./packages/contracts/
COPY apps/frontend/backoffice ./apps/frontend/backoffice

# WHY: a identificação da imagem entra no build, e só aqui, porque o Next a grava
# nas telas pré-montadas: é por ela que a aba aberta percebe que a versão mudou e
# recarrega. É a mesma da tag, e não muda com o ambiente.
ARG NEXT_DEPLOYMENT_ID
RUN --mount=type=cache,id=backoffice-next,target=/src/apps/frontend/backoffice/.next/cache \
    : "${NEXT_DEPLOYMENT_ID:?informe a identificação da imagem (tools/container/image.sh)}" && \
    pnpm --filter @org/backoffice exec next build
RUN mkdir /assets

FROM gcr.io/distroless/nodejs24-debian12:nonroot@sha256:14d42e2511532589a7c7e01a753667a74fcc96266e137e8125006b87b0c32d0a

# NOTE: o ARG fica no fim para trocar o commit não invalidar o cache do build.
ARG REVISION=desconhecida
LABEL org.opencontainers.image.title="backoffice" \
      org.opencontainers.image.revision="${REVISION}"

WORKDIR /app

COPY --from=build /src/apps/frontend/backoffice/.next/standalone ./
COPY --from=build /src/apps/frontend/backoffice/.next/static ./apps/frontend/backoffice/.next/static
COPY --from=build /src/apps/frontend/backoffice/public ./apps/frontend/backoffice/public
COPY --from=build /src/apps/frontend/backoffice/scripts/copy-static.mjs ./apps/frontend/backoffice/scripts/copy-static.mjs

# WHY: na troca de versão, o copy-static.mjs grava aqui os estáticos que as duas
# versões dividem na tarefa. O ECS só entrega o volume com este dono, em vez do
# root, quando a pasta já existe na imagem e é declarada VOLUME.
COPY --from=build --chown=65532:65532 /assets /assets
VOLUME ["/assets"]

# WHY: HOSTNAME fixo, porque o Docker põe nele o id do container, e o servidor
# escutaria só nesse nome. KEEP_ALIVE_TIMEOUT acima dos 60 s do ALB: se o painel
# fechar antes a conexão ociosa, o pedido que o balanceador mandar por ela falha.
ENV NODE_ENV=production \
    NEXT_TELEMETRY_DISABLED=1 \
    HOSTNAME=0.0.0.0 \
    PORT=3000 \
    KEEP_ALIVE_TIMEOUT=65000

# WHY: UID numérico fixo (o nonroot do distroless), para o `runAsNonRoot` do
# Kubernetes e a política do ECS conseguirem verificar o usuário sem consultar
# /etc/passwd. Os arquivos são do root: o servidor lê e não altera. Sem
# HEALTHCHECK: a imagem não tem shell nem curl; quem checa é o orquestrador, em
# `GET /health`.
USER 65532:65532
EXPOSE 3000
CMD ["apps/frontend/backoffice/server.js"]
