# ADR 0026: Apps agrupados em backend e frontend

- **Status**: Aceito
- **Data**: 2026-12-01

## Contexto

O repositório nasceu do template `mateusmacedo/playground` e passou a ser a plataforma de processos (`mateusmacedo/process-platform`). Na separação, os serviços de exemplo do template saíram, e ficaram cinco apps: o painel (`backoffice`), o e2e dele (`backoffice-e2e`) e o contrato e o mock da API do painel (`backoffice-mock`) direto em `apps/`, e os serviços `backoffice-bff` (Go) e `access` (Java com Quarkus) em `apps/services`.

A estrutura misturava dois critérios: os serviços ficavam num grupo, e os apps de frontend ficavam soltos em `apps/`, no mesmo nível do grupo dos serviços. Um app mobile está previsto e entraria solto também, sem lugar para o que vale para todo app de frontend. As instruções de IA por escopo ([ADR 0012](./0012-instrucoes-de-ia-por-projeto.md)) já tinham o grupo `apps/services` para o que vale para todo serviço, mas as skills de React, que servem a qualquer app React, ficavam no escopo do painel.

## Decisão

- Os apps ficam em dois grupos, cada um com os seus apps **no mesmo nível**:
  - `apps/backend`: os serviços (`access`, `board`, `process`, `run` e `task`, cada um com o subprojeto `core/`, e `backoffice-bff`);
  - `apps/frontend`: os apps de frontend (`backoffice`, `backoffice-e2e` e `backoffice-mock`; o mobile, quando vier).
- `apps/services` deixa de existir. "Serviço" continua sendo o nome do conceito; muda só a pasta.
- Os nomes dos projetos do Nx não mudam. O módulo Go passa a ser `apps/backend/backoffice-bff`, e o `settings.gradle` aponta `:access` e `:access-core` para `apps/backend`.
- As instruções compartilhadas ficam no escopo do grupo: `apps/backend` herda o escopo de `apps/services` (rules e skills de serviço), e `apps/frontend` é um escopo novo, com as skills de React. A rule `nextjs-16` continua no painel. Este ADR altera a estrutura de pastas descrita no ADR 0012; o modelo de escopos dele continua valendo.
- Os geradores `service-go` e `service-java` do `tools/serverless` passam a criar em `apps/backend/<nome>`.

## Consequências

- **Ganhos**: a pasta diz de que lado o app está; o mobile entra em `apps/frontend` sem nova decisão; o que vale para todo app React tem um escopo próprio, sem repetir em cada app.
- **Custos e riscos**: os apps de frontend ficam um nível mais fundos, e os caminhos relativos até a raiz (`tsconfig`, `eslint.config.mjs`, `cacheDir` do Vitest, raiz do monorepo no `next.config.js`, links da documentação) ganham um `../`; os serviços continuam na mesma profundidade. Os ADRs citam a estrutura nova, porque descrevem o que está em vigor ([índice dos ADRs](./README.md)); a estrutura antiga fica no histórico do git.
- **Gatilho de revisão**: um app que não seja nem serviço nem frontend (por exemplo, um worker de dados ou uma CLI), ou o crescimento de um dos grupos a ponto de pedir subgrupos.
