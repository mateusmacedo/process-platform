# GH-79. Os contratos e as limpezas de teste do Escoteiro

Estado: concluído, PR [#101](https://github.com/mateusmacedo/process-platform/pull/101) mesclado em 22/12/2026 (`914172ecb`); registro pós-merge pela [#103](https://github.com/mateusmacedo/process-platform/issues/103) | Issue: [#79](https://github.com/mateusmacedo/process-platform/issues/79) (milestone `Escoteiros`) | Relatório: [GH-79-relatorio-de-decisoes.md](./GH-79-relatorio-de-decisoes.md)

## Objetivo

Cobrir os testes que o Escoteiro apontou como faltantes: o contrato do `process` conferido contra o `openapi.yaml`, a paridade entre o contrato e o `serverless.yml` nos quatro serviços que ainda não a têm, e a limpeza da pessoa descartável no smoke do BFF. Os itens que dependem do Floci são reconferidos pela leitura do código, e o que a leitura não prova fica como pendência com o comando exato.

## Estado atual (com evidência)

- Nenhum teste do `process` confere o corpo das respostas contra o contrato: o `PermissionMatrixTest` só lê as operações de `/q/openapi`. O contrato versionado (`apps/backend/process/openapi/openapi.yaml`, OpenAPI 3.1.0) declara 24 operações: 22 com corpo JSON (200 ou 201) e 2 com 204 (`DELETE` de conexão e a desativação de versão). Os erros declarados são 400, 401 (sem corpo), 403, 404, 409, 412, 422, 428 e 500.
- Dos 68 esquemas de `components/schemas`, nenhum declara `additionalProperties: false`; só o `JsonObject` declara `additionalProperties: true`. Um campo a mais na resposta, ou o campo renomeado no contrato, hoje passa em silêncio.
- A `networknt` `json-schema-validator` 2.0.8 já é dependência do repositório (`apps/backend/board/build.gradle:44`, `packages/outbox/.../ContractSchemas.java`) e não está no classpath de teste do `process`.
- O `GatewayRoutesParityTest` existe no `board` e no `integration` (`adapters/in/rest`), idênticos fora do pacote e da rota do teste de remoção.
- O `cleanup()` do `apps/backend/backoffice-bff/scripts/smoke-local.sh` apaga o usuário do Cognito e os itens `WORKSPACE#` do `access`, mas não os da pessoa; o `delete_person` do smoke do `access` é o modelo.

## Escopo

- `process`: teste de contrato das respostas contra o `openapi.yaml` versionado, com os esquemas fechados em memória, inclusive por `required` (todo campo declarado sem `null` no tipo é obrigatório, menos os que o serviço omite quando nulos).
- `access`, `process`, `run` e `task`: o `GatewayRoutesParityTest`, copiado do `board`.
- `backoffice-bff`: o smoke apaga os itens da pessoa descartável e o item da outbox do workspace.
- `board-consumer`: o nome antigo `FlociFollowChildrenTest` e a `run-inbox` trocados, no Javadoc, no README e no comentário do `build.gradle`, pelo que o código faz hoje (só texto).
- Reconferência dos itens de Floci e de `act`, registrada no relatório.
- Fora do escopo: o helper compartilhado da paridade (Escoteiro); o teste de contrato dos outros serviços (Escoteiro); o `required` no `openapi.yaml` gerado (pendência para o mantenedor, abaixo); os arquivos com dono em outra issue (a #81 cuida do `workspaces-screen.spec.tsx` e a #80 do `FlociCapacityTest`, que ainda cita o nome antigo na linha 111).

## Reconferência pendente no Floci

Nada disto rodou: a rodada não usa o Floci. Com o Floci no ar, o `run-worker`, o publicador e o `board-consumer` implantados e a máquina sem outra validação pesada:

```bash
pnpm nx flociTest board-consumer
sleep 60
aws --endpoint-url http://localhost:4566 dynamodb scan --table-name process-platform-local-board \
  --filter-expression 'begins_with(pk, :ws)' --expression-attribute-values '{":ws":{"S":"WS#w-floci-"}}' \
  --query 'Items[].[pk.S,sk.S,type.S]' --output text
```

- Saída vazia: o órfão não se reproduz; registrar na issue como já resolvido.
- Saída com itens (em especial `card.run-released.v1`): o `FlociCommandsTest` e o `FlociPublisherTest` esperam a reação (consulta repetida, com prazo, até a partição `WS#<workspace>#` ficar quieta) antes de limpar.
- Na mesma rodada, ver se o `sendsTheStartThatThePublisherMissedThroughTheSweep` oscila no `assertTrue(isPending(...))` (`FlociPublisherTest.java:217`); se oscilar, é achado novo.

O smoke do BFF, para conferir a limpeza da pessoa descartável (`pnpm nx dev backoffice` e `pnpm nx deploy backoffice-bff` antes):

```bash
aws --endpoint-url http://localhost:4566 dynamodb scan --table-name process-platform-local-access --select COUNT
pnpm nx smoke backoffice-bff
aws --endpoint-url http://localhost:4566 dynamodb scan --table-name process-platform-local-access --select COUNT
```

- As duas contagens têm de ser iguais.

Os dois testes de `act` do `workspaces-screen.spec.tsx` ("não envia o formulário com o nome em branco" e "tem o título da página", do `WorkspacesPage`) seguem com a #81, dona do arquivo.

## Resultado

- `OpenApiResponsesTest`: 34 testes, um por operação com corpo (22), os dois de 204 e a segunda simulação, mais uma amostra por status de erro (400, 403, 404, 409, 412, 422 nas duas formas, 428 e 500). Nenhuma resposta divergiu do contrato: não houve correção de serviço nem mudança de contrato.
- `OpenApiContractTest`: 14 testes, entre eles o campo a mais, o campo renomeado e o tipo trocado no contrato adulterado em memória, o campo declarado que a resposta deixa de trazer, o corpo vazio, o campo que o serviço omite quando nulo e a guarda da lista dessas omissões, o `oneOf` fechado por ramo, o mapa e o `JsonObject` abertos, o `allOf` que para o teste, e a guarda de que toda operação do contrato tem teste de resposta.
- `GatewayRoutesParityTest`: 4 testes no `access` (sem a lista de exceções) e 5 no `process`, no `run` e no `task`.
- `process`: a `networknt` 2.0.8 em `testImplementation`, os dois locks regenerados e uma entrada nova no `gradle/verification-metadata.xml` (o metadado do `jackson-databind` 2.22.1 que ela pede).
- `backoffice-bff`: o smoke apaga a pessoa descartável e o item da outbox do workspace, conferido só com `bash -n`.

## Validação

- Os locks do `process` com a verificação de checksums, `classes`, `testClasses` e `:process:quarkusBuild`, o `spotlessApply` dos cinco projetos Java que mudaram e só os testes das classes novas dos quatro serviços e o `compileTestJava` do `board-consumer`, pelo `heavy-run`. A primeira execução parou na verificação de dependências; depois da geração dos checksums, a segunda passou (ver o relatório).
- A variante da rule `services-java` com `-Pcoverage test :process:quarkusBuild -Pruntime=container` não rodou: é a suíte inteira do `process`, da esteira de quem orquestra.
- `biome check` nos arquivos de Markdown alterados e `bash -n` no smoke.
- A esteira inteira (lint, typecheck, test, build, e2e e Sonar) é de quem orquestra.
- A contagem de itens da tabela do `access` antes e depois do smoke (acima) e o `pnpm nx smoke backoffice-bff` pedem o Floci e ficam para a esteira do lote.
- A rodada de correção da revisão rodou, uma vez, o `spotlessApply` dos projetos Java que mudaram, os testes `OpenApiContractTest` e `OpenApiResponsesTest`, e o `bash -n` do smoke (ver o relatório).

## Pendências para o mantenedor

- O `required` no contrato gerado: os 20 esquemas `*Response` do `openapi.yaml` não o declaram, e o teste o compensa em memória com uma lista de campos que o serviço omite quando nulos. A correção durável é anotar os registros (`@Schema(requiredMode = REQUIRED)`) e regenerar o contrato, o que muda o que o painel, o BFF e o e2e leem e pede a esteira inteira; a lista do teste some junto.
- O helper compartilhado do `GatewayRoutesParityTest` (seis cópias, uma por serviço), e o teste de contrato dos outros serviços.

## Como voltar atrás

Reverter os commits remove os testes novos e a limpeza do smoke; nada de contrato nem de comportamento do serviço muda, salvo a divergência real que o teste de contrato achar, que fica em commit próprio.
