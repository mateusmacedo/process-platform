# GH-102. O grpc-gateway do activity-worker na 2.29.0

Estado: em andamento | Issue: [#102](https://github.com/mateusmacedo/process-platform/issues/102) (milestone `Security and Quality`) | Relatório: [GH-102-relatorio-de-decisoes.md](./GH-102-relatorio-de-decisoes.md)

## Objetivo

Fechar o alerta #40 do Dependabot (GHSA-6gx8-r37x-4vw8, crítico), levando o `github.com/grpc-ecosystem/grpc-gateway/v2` do `activity-worker` da 2.22.0 à 2.29.0.

## Estado atual (com evidência)

- `apps/backend/activity-worker/go.mod:36` requer a `v2.22.0` como indireta, que chega pelo SDK do Temporal; o aviso vale abaixo da 2.29.0.

## Escopo

- `go get github.com/grpc-ecosystem/grpc-gateway/v2@v2.29.0` e `go mod tidy` no `activity-worker`: muda só essa dependência (uma linha do `go.mod`, duas do `go.sum`).

## Validação

- A esteira do PR, com os alvos do `activity-worker`.

## Como voltar atrás

Reverter o commit devolve a 2.22.0.
