# contracts

Os esquemas das mensagens entre os serviços (comandos, eventos e atividades), em JSON Schema 2020-12, com os exemplos válidos e inválidos de cada um ([ADR 0031](../../docs/adr/0031-contratos-entre-linguagens.md)). O contrato HTTP de cada serviço não mora aqui: é o OpenAPI gerado e versionado na pasta do serviço (`apps/backend/<serviço>/openapi/openapi.yaml`).

Projeto Nx `contracts` (tags `type:lib` e `scope:shared`), criado pelo gerador `@nx/js:library`. O que ele entrega são os arquivos JSON; o `build` (`tsc`) só compila a conferência em `dist/`, que o `validate` roda.

## Mensagens

| Esquema                                             | Produtor | Consumidor previsto        | O que é                                                                 |
| --------------------------------------------------- | -------- | -------------------------- | ----------------------------------------------------------------------- |
| [`card.created.v1`](./schemas/card.created.v1.json) | `board`  | `run` (início de execução) | Cartão criado numa coluna, por uma pessoa ou por uma política do quadro |
| [`card.moved.v1`](./schemas/card.moved.v1.json)     | `board`  | `run` (início de execução) | Cartão que mudou de lugar, para outra coluna ou dentro da mesma         |

Só o fato com consumidor fora do serviço vira mensagem com esquema; os demais fatos do `board` ficam na outbox dele, sem esquema ([ADR 0037](../../docs/adr/0037-modelo-de-dominio-do-board.md)). Hoje nenhum evento sai do `board`: o barramento chega com o primeiro consumidor, e o publicador valida cada evento contra o esquema antes de publicar.

## Estrutura

```text
packages/contracts/
  schemas/<nome>.v<n>.json                 um arquivo por mensagem e versão
  examples/<nome>.v<n>/valid/<caso>.json   exemplos que o esquema aceita
  examples/<nome>.v<n>/invalid/<caso>.json exemplos que o esquema recusa
  src/check-contracts.ts                   a conferência do target validate: o relatório e a entrada
  src/contract-sources.ts                  a leitura dos esquemas e dos exemplos
  src/schema-check.ts                      o nome, a identidade e a compilação de cada esquema
  src/example-check.ts                     os exemplos válidos e inválidos de cada esquema
```

Cada esquema:

- declara `$schema` `https://json-schema.org/draft/2020-12/schema` e `$id` `urn:playground:contracts:<nome>.v<n>`;
- traz o envelope do [ADR 0032](../../docs/adr/0032-outbox-eventos-e-idempotencia.md) inteiro, com `type` fixo no nome do arquivo (`const`), e o corpo do fato em `body`, um objeto. O envelope se repete em cada arquivo, sem `$ref` entre arquivos, para cada linguagem ler um esquema sozinho; um teste confere que ele é o mesmo em todos os esquemas;
- usa `format` só como anotação (`date-time` no `occurredAt`) e confere o formato pelo `pattern`, que o Ajv e o validador do Java aplicam do mesmo jeito;
- não fecha o objeto (`additionalProperties`): acrescentar um campo opcional na mesma versão é compatível, e o consumidor ignora o campo que não conhece.

A outbox do `board` grava os mesmos campos do envelope, com o `body` como o texto JSON do fato; na mensagem, o `body` é o objeto.

## Evolução

Acrescentar campo opcional é compatível e fica na mesma versão. Tirar ou renomear campo, mudar tipo ou tornar obrigatório pede a versão nova (`<nome>.v<n+1>.json`), e as duas convivem enquanto houver produtor ou consumidor da antiga (ADR 0031).

Para uma mensagem nova: crie o esquema em `schemas/`, pelo menos um exemplo em `valid/` e um em `invalid/`, e rode a validação. O exemplo inválido mostra um erro que o produtor pode cometer (campo ausente, tipo errado, o `body` como texto).

## Como cada linguagem lê

- **Java**: lê os esquemas como recurso e valida com o `com.networknt:json-schema-validator` (ADR 0031), no publicador que entra com o barramento.
- **Go**: um target deste projeto vai copiar os esquemas para o módulo do worker, que o `go:embed` só lê de dentro dele; entra com o primeiro worker.
- **Painel**: não lê os esquemas de mensagem; fala com os serviços só por HTTP, pelo BFF.

## Comandos

```bash
pnpm nx run contracts:validate   # cada esquema no Ajv (modo estrito) e os exemplos de cada um
pnpm nx test contracts           # os testes da conferência, com os esquemas do projeto
pnpm nx lint contracts
pnpm nx typecheck contracts
```

O `validate` roda no CI pelo `nx affected -t validate`, depois do `build`, com o compilado (`node dist/check-contracts.js`): o Node não troca o `.js` dos imports pelo `.ts` do fonte. Ele confere o nome de cada arquivo, o `$schema`, o `$id` e o `type`, compila o esquema no Ajv 8 (`Ajv2020`, modo estrito) e exige que cada exemplo válido passe e cada inválido falhe.
