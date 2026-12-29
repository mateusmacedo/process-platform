# Toda a infraestrutura sobe no Floci

Definição do mantenedor (20/12/2026, issue #53): toda a infraestrutura sobe no Floci, e nada sobe no host, nem em desenvolvimento, agora e nos desenvolvimentos futuros. A decisão e o ambiente estão no [ADR 0050](../../docs/adr/0050-ambiente-de-desenvolvimento-inteiro-no-floci.md).

Esta rule não tem `paths:`: vale em toda sessão e para qualquer tarefa, em qualquer escopo do repositório.

## A regra

- **OBRIGATÓRIO**: cada coisa sobe pelo caminho dela, no Floci:
  - o painel e o BFF, no env `backoffice`: por `pnpm nx docker:run backoffice` o painel compilado, a mesma imagem de produção, e por `pnpm nx dev backoffice` o modo de desenvolvimento, com hot reload; um por vez, os dois em `https://localhost:3000` (com a borda opcional do `infra-local-edge` no ar, o compilado atende só em `https://backoffice.localhost:3000`);
  - as APIs, na Lambda do Floci, por `pnpm nx deploy <projeto>`, menos o `access`, que atende em container no ECS do Floci, por `pnpm nx docker:run access` ([ADR 0066](../../docs/adr/0066-access-no-ecs.md));
  - os workers, em container no ECS do Floci, por `pnpm nx docker:run <projeto>`.
- **PROIBIDO**: alvo do Nx, script, guia, rule ou skill que suba, no host ou no Docker do host, um serviço, um servidor de desenvolvimento ou um container fora do Floci: `next dev`, `next start` fora do CI, `go run` de serviço, o modo dev do Quarkus (`quarkusDev`, `quarkusRun` e `quarkusRemoteDev`), `java -jar` do artefato, `docker run` sem `--rm`, `serverless invoke local` (o `invoke-local`) e `nx serve` (o alvo `serve`).
- **MOTIVO**: até 20/12/2026 o painel, o BFF, o `quarkusDev` e os workers subiam no host, e o ambiente local divergia do que roda no Floci ([ADR 0050](../../docs/adr/0050-ambiente-de-desenvolvimento-inteiro-no-floci.md)).

## Servidor e cliente

O critério é quem fica de pé: o que **serve** (painel, BFF, API, worker) sobe no Floci; o que **chama** e termina pode rodar no host. Ficam no host só:

- **o cliente que roda e sai**: uma CLI, inclusive o `docker run --rm` de uso único de uma CLI, como o `infra/local/scripts/temporal-cli.sh`;
- **o teste**, inclusive o servidor de teste que o próprio teste abre e fecha só durante ele, como o receptor HTTP do `integration:smoke`;
- **o navegador**;
- **o próprio Floci**: o compose de `infra/local` e o `floci-bootstrap`.

O runner do CI não é a máquina de desenvolvimento: o e2e do CI sobe o painel no runner (a imagem de produção, por `apps/frontend/backoffice/scripts/start-image.sh`, que recusa rodar fora do CI), porque o CI não tem Floci (rule [`login-required`](./login-required.md)). Na máquina de desenvolvimento a porta 3000 é do Floci.

Na dúvida se algo é servidor ou cliente, pergunte antes de criar o alvo ou o script.

## Garantia

- **A checagem**: `node tools/ai/check-floci-only.mjs` lê os arquivos versionados e os novos (o que o git ignora fica de fora) e recusa os padrões acima, com `arquivo:linha: motivo`, em:
  - comandos dos alvos do Nx (`project.json`, a chave `nx` dos `package.json` e o `nx.json`) e `scripts` dos `package.json`;
  - scripts `*.sh`, `*.mjs` e `*.ts` de `tools/`, `infra/` e `apps/**/scripts/`, e os `playwright.config.*`;
  - blocos de código de shell dos Markdown (`bash`, `sh`, `zsh`, `shell` e sem linguagem), inclusive os `README.md__tmpl__` dos geradores do `nx-serverless`.
- Os ADRs e os planos (registro do que já rodou no host) e as skills geradas do Nx não são lidos. A checagem roda no `pnpm lint` e num passo próprio do `ci.yml`.
- **O hook**: `tools/ai/hooks/bash-guard.mjs` nega os mesmos comandos na ferramenta Bash, inclusive dentro de `bash -c` e `heavy-run`, e diz o caminho do Floci.
- **Exceção**: só na lista `EXCEPTIONS` da checagem, com o motivo (`WHY:`) acima dela; exceção nova é decisão do mantenedor.
- A checagem e o hook leem o comando escrito por inteiro: `spawn('next', ['dev'])` ou um alvo com outro nome escapam. Na revisão vale o critério de servidor e cliente, e não só o que a checagem acusa.
