# GH-53. Toda a infraestrutura no Floci, nada no host

Estado: concluído com as três partes: [#63](https://github.com/mateusmacedo/process-platform/issues/63) pelo PR [#66](https://github.com/mateusmacedo/process-platform/pull/66) (`ff73485fc`), [#64](https://github.com/mateusmacedo/process-platform/issues/64) pelo PR [#67](https://github.com/mateusmacedo/process-platform/pull/67) (`376687ff3`) e [#65](https://github.com/mateusmacedo/process-platform/issues/65) pelo PR da rule `floci-only`; o registro do merge final fica num comentário da #53 | Issue: [#53](https://github.com/mateusmacedo/process-platform/issues/53) (transversal, milestone `Transversal`), em três partes: [#63](https://github.com/mateusmacedo/process-platform/issues/63), [#64](https://github.com/mateusmacedo/process-platform/issues/64) e [#65](https://github.com/mateusmacedo/process-platform/issues/65) | Depende de: a [GH-39](./GH-39-temporal-no-floci.md) (Temporal no ECS e no RDS do Floci) | Relatório: [GH-53-relatorio-de-decisoes.md](./GH-53-relatorio-de-decisoes.md)

## Objetivo

Cumprir a definição do mantenedor de 20/12/2026: toda a infraestrutura sobe no Floci, e nada sobe no host, nem em desenvolvimento, agora e nos desenvolvimentos futuros. O host só roda clientes: CLI, testes e navegador.

## Estado atual (com evidência)

- Sobem no host: o painel (`backoffice:dev`, `start` e `serve-static`, porta 3000), o `backoffice-bff:serve` (4020) e o binário do `backoffice-bff:smoke` (4021), o `quarkusDev` dos 12 projetos Java e o modo dev do `run-worker`, o `docker:run` dos dois workers e dos geradores, e o `invoke-local` do `nx-serverless` (inventário no relatório).
- A Lambda do BFF não serve `/access/*` nem o SSE do tempo real; os dois só existem no modo HTTP ([ADR 0045](../../docs/adr/0045-tempo-real-do-painel-por-sse-no-bff.md)).
- O painel não tem imagem nem serviço; a origem `http://localhost:3000` é o `backoffice/panel/base-url` do contrato (callback do Cognito e `PUBLIC_BASE_URL` do BFF).
- Floci 2.6.0: tarefa ECS monta pasta do host com `FLOCI_SERVICES_ECS_HOST_VOLUME_ROOTS`; o listener do ALB abre em qualquer porta, publicada no compose, e repassa WebSocket; publicar a porta da tarefa no host é uma flag global, e os dois workers publicariam a 8080.
- O Fargate não aceita volume do host: a tarefa do painel em desenvolvimento só existe no ambiente local.

## Escopo

### Parte (a), #63: o BFF e o painel no Floci

- Imagem do `backoffice-bff` (Dockerfile distroless, como a do `activity-worker`) e os alvos `docker:build` e `docker:push-floci`; repositório no ECR pelo `platform`.
- O BFF em modo HTTP como serviço ECS (L4), num env próprio aplicado depois dos deploys das APIs, com nome no Cloud Map publicado no SSM; as variáveis com o endereço do navegador onde o navegador usa e o da rede dos containers onde o servidor chama.
- Listener HTTPS do ALB na 3000 (L1), com a porta no compose e no SG do ALB; o `backoffice/panel/base-url` passa a `https://localhost:3000`.
- O painel em `next dev` numa tarefa ECS, por um módulo só do ambiente local: a imagem do Node espelhada no ECR do Floci, o repositório montado do host, o usuário do host, o `BFF_URL` do Cloud Map, atrás do listener da 3000.
- ADR 0050, ambiente de desenvolvimento inteiro no Floci, revendo os ADRs que dizem que o BFF não tem container (0045, 0008, 0023, 0021, 0006, 0009 e 0004).
- Guias do fluxo novo: subir o painel, entrar, desenvolver com hot reload.

### Parte (b), #64: a retirada do que sobe no host

- Sai o `backoffice-bff:serve`, o `docker:run` dos workers e dos geradores, o `invoke-local` do `nx-serverless`, e o `quarkusDev` e o modo dev do `run-worker` saem dos guias.
- O `backoffice-bff:smoke` e o e2e local contra o que roda no Floci.
- READMEs, onboarding, guias e `AGENTS.md`.

### Parte (c), #65: a garantia

- Rule da raiz `floci-only`, sem `paths:`, com o critério de servidor e cliente.
- Checagem no `pnpm lint` e num passo próprio do `ci.yml`, com caso de teste; o `bash-guard.mjs` nega os comandos conhecidos.

## Fora de escopo

- O e2e do CI segue no runner, com o `next start` e o BFF simulado no navegador: o runner do CI não é a máquina de desenvolvimento, e o CI não tem Floci (rule `login-required`). O critério da parte (c) diz isso.
- A borda (L5) e o deploy do painel fora do ambiente local.

## Passos

0. Prova no Floci, sem Terraform: o BFF e o painel em tarefas, o listener HTTPS na 3000, o login, `/access/*`, o SSE por mais de 30 s, o hot reload e o certificado.
1. Parte (a): imagem e alvos do BFF; módulos e envs; o compose; o ADR; os guias; a subida do zero no Floci e o login pelo navegador; a esteira; o PR.
2. Parte (b): a retirada, os smokes e o e2e local; a esteira; o PR.
3. Parte (c): a rule, a checagem com testes, o passo do CI e o hook; a esteira; o PR.

## Validação

- Por parte, a esteira da rule `local-ci-first` (com a análise do Sonar sobre o delta).
- Parte (a): o painel em `https://localhost:3000` com login pelo BFF do Floci, a gestão de acesso e o tempo real; o `local:provision` e os smokes verdes.
- Parte (b): os smokes e o e2e local contra o Floci.
- Parte (c): a checagem falha no caso de teste e passa na `main`.

## Critérios de aceite

Os da #53, divididos nas três partes (corpo de cada issue).

## Riscos e como voltar atrás

- O certificado autoassinado da 3000 pede aceite no navegador, no Playwright local e no `next-devtools`.
- O hot reload com o código montado pode ficar lento; a prova mede.
- O registro do Cloud Map fica para trás quando uma tarefa cai sozinha, até o reinício do Floci.
- Voltar atrás: cada parte é um PR; reverter a (a) devolve o BFF e o painel ao host, e as partes (b) e (c) só entram depois dela.

## Registro

Decisões no [relatório](./GH-53-relatorio-de-decisoes.md).
