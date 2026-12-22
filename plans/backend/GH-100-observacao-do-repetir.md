# GH-100. A observação da resolução `retry` de uma intervenção

Estado: concluído, PR [#105](https://github.com/mateusmacedo/process-platform/pull/105) mesclado em 22/12/2026 (`622c316f1`); registro pós-merge no relatório | Issue: [#100](https://github.com/mateusmacedo/process-platform/issues/100) (milestone `Escoteiros`) | Relatório: [GH-100-relatorio-de-decisoes.md](./GH-100-relatorio-de-decisoes.md)

## Objetivo

Quem resolve uma intervenção não deixa uma observação que se perde: ou ela fica registrada onde se lê, ou o campo não aparece.

## Estado atual (com evidência)

- O `run-worker` só leva a observação da resolução à etapa no `skip` e no `confirm`; o `retry` e o `reassign` reabrem a etapa (`RunEvent.Reopen`) sem ela (`Incidents.eventOf`, `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/Incidents.java:209-224`).
- A janela de resolver (`incident-resolution-dialog.tsx`) mostra o campo "Observação" em toda resolução, e o `use-incident-resolution.ts` a envia também no `retry` e no `reassign`.

## Escopo

- A janela mostra o campo "Observação" só no `skip` e no `confirm`, e não envia a nota no `retry` nem no `reassign`.
- O contrato do `run` e o BFF não mudam: a API continua aceitando a nota, que segue registrada no fato `IncidentResolutionRequested`.
- O README do painel e os testes da janela.

## Validação

- Os testes da janela, a esteira do PR e o e2e, se afetado.

## Como voltar atrás

Reverter o commit devolve o campo em toda resolução.
