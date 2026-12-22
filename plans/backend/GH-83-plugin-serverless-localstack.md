# GH-83. O serverless-localstack fora, com o deploy no AWS SDK v3

Estado: concluído, PR [#101](https://github.com/mateusmacedo/process-platform/pull/101) mesclado em 22/12/2026 (`914172ecb`); registro pós-merge pela [#103](https://github.com/mateusmacedo/process-platform/issues/103) | Issue: [#83](https://github.com/mateusmacedo/process-platform/issues/83) (milestone `Security and Quality`) | Relatório: [GH-83-relatorio-de-decisoes.md](./GH-83-relatorio-de-decisoes.md)

## Objetivo

Fechar os alertas #4, #5, #6, #7, #8, #19 e #23 do Dependabot, tirando do lock o `adm-zip@0.5.18`, o `aws-sdk@2.1693.0` e o `uuid@8.0.0`, que chegavam só pelo `serverless-localstack@1.4.0`.

## Estado atual (com evidência)

- O `serverless-localstack` 1.4.0 é a última versão no npm e pede `adm-zip ^0.5.10` e `aws-sdk ^2.402.0`; o `aws-sdk` v2 não tem versão corrigida (alerta #4).
- O plugin só existia para levar ao Floci o deploy (CloudFormation e S3), que o Serverless v4 faz pelo AWS SDK v2 por padrão; com `SLS_AWS_SDK=3`, o deploy usa o SDK v3, que respeita o `AWS_ENDPOINT_URL`.

## Escopo

- `SLS_AWS_SDK: '3'` na configuration `floci` do `nx-serverless` (`stage-configurations.ts`), com o spec.
- O plugin e o `custom.localstack` fora dos 12 `serverless.yml` e dos 5 templates dos geradores; os geradores param de instalar o plugin.
- O plugin fora do `package.json`, do catálogo e do `allowBuilds` (o bloco do `aws-sdk`); o lock regenerado pelo `pnpm install`.
- O guia `servico-serverless.md` e o README do `nx-serverless`.

## Validação

- A prova no Floci, antes e depois da mudança: o deploy do `access` (Java HTTP, com o smoke), do `backoffice-bff` (Go) e do `run-consumer` (consumidor SQS).
- Os testes do `nx-serverless` e a esteira do PR do lote, com o e2e.

## Como voltar atrás

Reverter os commits devolve o plugin; o `pnpm install` o traz de volta ao lock.
