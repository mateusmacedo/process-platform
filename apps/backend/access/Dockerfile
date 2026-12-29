# Imagem do access, a API de autorização, para o ECS (ADR 0066): fast-jar do
# Quarkus em JVM (ADR 0008). O contexto é a raiz do workspace:
# `pnpm nx docker:build access`.
#
# WHY: o jar sai de um Gradle dentro da imagem, e não do build do Nx, para a
# imagem ser construída do mesmo jeito em qualquer máquina.
# NOTE: sem `# syntax=`: o frontend do BuildKit do Docker 29 já cobre
# `--mount=type=cache`, e a diretiva puxaria uma imagem sem digest a cada build.

FROM eclipse-temurin:21-jdk-noble@sha256:43151467884a80872f6b3683c08969a8d07188ce3d0c357da52bb7e931c350c1 AS build

WORKDIR /workspace

# WHY: o Gradle da raiz vem antes do código-fonte; mudar um .java não invalida
# a camada do wrapper. Os locks e a verificação de dependências (em gradle/)
# vêm junto para a imagem usar as mesmas versões e os mesmos checksums do
# repositório. Os projetos vão inteiros (apps/backend e packages), porque o
# Gradle 9 recusa um projeto do settings.gradle sem a pasta dele.
COPY gradlew settings.gradle build.gradle gradle.properties buildscript-gradle.lockfile ./
COPY gradle ./gradle
COPY tools/java/eclipse-formatter.xml ./tools/java/eclipse-formatter.xml
COPY packages ./packages
COPY apps/backend ./apps/backend

# NOTE: o cache do Gradle (distribuição do wrapper e dependências) fica num
# cache mount, fora das camadas da imagem. Os testes rodam no Nx, não aqui.
# WHY: o runtime container tira a extensão da Lambda; com ela, o mesmo código só
# roda dentro da Lambda.
RUN --mount=type=cache,target=/root/.gradle \
    ./gradlew :access:quarkusBuild -Pruntime=container --no-daemon --console=plain

FROM eclipse-temurin:21-jre-noble@sha256:d8c4be3c3bfbb003cf84ce7ad32dd73533cee8f21bd8a0a1f9a38eaddcdfd443

# NOTE: o ARG fica no fim para trocar o commit não invalidar o cache do build.
ARG REVISION=desconhecida
LABEL org.opencontainers.image.title="access" \
      org.opencontainers.image.revision="${REVISION}"

# WHY: UID numérico fixo, para o `runAsNonRoot` do Kubernetes e a política do
# ECS conseguirem verificar o usuário sem consultar /etc/passwd.
RUN groupadd --system --gid 10001 app \
 && useradd --system --uid 10001 --gid 10001 --no-create-home \
      --shell /usr/sbin/nologin app

WORKDIR /app

# WHY: lib/ muda só quando as dependências mudam, e app/ e quarkus/ a cada
# build; em camadas separadas, o push e o pull reaproveitam lib/.
COPY --from=build /workspace/apps/backend/access/build/quarkus-app/lib/ ./lib/
COPY --from=build /workspace/apps/backend/access/build/quarkus-app/quarkus-run.jar ./quarkus-run.jar
COPY --from=build /workspace/apps/backend/access/build/quarkus-app/app/ ./app/
COPY --from=build /workspace/apps/backend/access/build/quarkus-app/quarkus/ ./quarkus/

# WHY: o heap cabe numa task de 512 MiB a 1 GiB: 60% da memória do cgroup, GC
# serial (sem threads extras de coleta) e saída do processo no
# OutOfMemoryError, para o orquestrador reiniciar a réplica. JAVA_OPTS e não
# JDK_JAVA_OPTIONS: este imprime "NOTE: Picked up" no stderr, uma linha fora do
# JSON dos logs. O valor é sobrescrevível por ambiente, sem novo build.
ENV JAVA_OPTS="-XX:MaxRAMPercentage=60 -XX:+UseSerialGC -XX:+ExitOnOutOfMemoryError"

USER 10001:10001
EXPOSE 8080

# WHY: `exec` faz a JVM virar o PID 1 e receber o SIGTERM direto; sem ele, o
# Quarkus não termina os pedidos em andamento antes de sair.
ENTRYPOINT ["sh", "-c", "exec java ${JAVA_OPTS} -jar /app/quarkus-run.jar"]
