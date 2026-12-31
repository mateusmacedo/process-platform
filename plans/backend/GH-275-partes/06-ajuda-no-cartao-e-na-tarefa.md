# Operação assistida, parte 6 (#281): ajuda no cartão e na tarefa (OA-04)

Issue: [#281](https://github.com/mateusmacedo/process-platform/issues/281) | Mãe: [#275](https://github.com/mateusmacedo/process-platform/issues/275) | Pontos: 13 | Prioridade: P2 | Depende de: parte 1 | Libera: parte 7 | Plano geral: [GH-275-operacao-assistida.md](../GH-275-operacao-assistida.md)

O escopo e os critérios de aceite estão na issue. Aqui ficam a evidência, os passos e os riscos.

## Estado atual, com a evidência (29/12/2026)

- A resposta da execução (`run`) traz `processVersion`, `activations`, `stepStates` e os dados por etapa (`values`, `exit`, `note`, `inputs` e `uncheckedFields`). O tipo é `StepStates.StepData`, em `apps/backend/run/core/src/main/java/dev/processplatform/run/core/domain/model/StepStates.java`.
- A linha do tempo traz `run.step-decided.v1`, com a saída tomada, e não o motivo nem os valores.
- No `task`, os dados da abertura (`ProcessData`, com `inputs`, `steps` e `omittedFields`) são um retrato, `eligible` diz se quem pede pode responder, e a leitura pede `tasks:read`.
- A janela de decisão da tarefa (`apps/frontend/backoffice/src/shared/process/task-decision-dialog.tsx`) é aberta por `quadro/details/process-steps.tsx`, `quadro/details/delegated-step-section.tsx`, `quadro/pending-steps-view.tsx` e `processos/tarefas/task-inbox.tsx`, todos em `apps/frontend/backoffice/src/app/(painel)/`.
- A consulta entre serviços é só de leitura (ADR 0024), com o token da pessoa (ADR 0033).
- **Não conferido**: se uma nova visita à mesma etapa regrava o valor guardado. Os dados são um mapa por etapa, o que indica um valor só por etapa.

## Passos

**Registro (31/12/2026)**: passos 6.1 a 6.3 com teste verde. O 6.4 está em construção; o 6.5 abre o editor no bloco e espera o e2e.

- [x] 6.1 Levantar o que o `run`, o `task` e o `board` devolvem a cada permissão, e conferir o caso da etapa repetida. Pronto quando o levantamento está em `GH-275-levantamento/` e diz o que dá e o que não dá para provar.
- [x] 6.2 Serviço: "Explicar caminho" montado com os registros (versão, regra da versão, dado, saída e referências), sem chamada a modelo, com as limitações explícitas. Pronto quando os testes do núcleo cobrem o pedido de R$ 1.000,00, a falta de `executions:read` e a etapa repetida.
- [x] 6.3 Painel: "Explicar caminho" no cartão, com as referências, o que falta e as ações permitidas. Pronto quando os estados têm teste de unidade.
- [x] 6.4 Serviço e painel: "Ajudar a preencher", com os trechos usados, o texto anterior, a confirmação da troca e o envio separado; antes do envio, a tela relê as permissões e o estado da tarefa. Pronto quando o teste prova que a tarefa não é enviada e que a mudança de estado é percebida. **Registro (31/12/2026)**: servidor, consumidor e tela prontos; `task-field-help`, `task-decision-recheck` e `RequestFillSuggestionTest` verdes (entradas 136 a 139).
- [x] 6.5 "Propor ajuste no processo": abrir o rascunho autorizado com a sugestão localizada, pelas partes 3 e 4 quando existirem. Pronto quando o cartão em curso segue na versão dele, com teste. **Registro (31/12/2026)**: `process-card-explanation.spec.ts` ("o ajuste abre o rascunho na etapa, e o cartão em curso segue na versão dele depois de publicar"), e conferido pela tela.
- [x] 6.6 Falhas: instrução maliciosa no texto do cartão, identificador de outro espaço e fonte omitida. Pronto quando cada uma tem teste. **Registro (31/12/2026)**: instrução maliciosa em `RequestFillSuggestionTest` e no e2e da tarefa; outro espaço em `ExplainPathTest` e `FillSuggestionResourceTest`; fonte omitida em `FillSuggestionResourceTest` (`omitted=3`).
- [x] 6.7 E2E do cartão e da tarefa, com a medida das afirmações sem evidência. Pronto quando o e2e passa contra os OpenAPI do `run`, do `task` e do `board`. **Registro (31/12/2026)**: `process-card-explanation.spec.ts` e `process-task-field-help.spec.ts` verdes no PR #371; as afirmações sem evidência saem em `unsupported`, na linha `path_explained`, com teste em `PathExplanationResourceTest`.
- [x] 6.8 Checagens locais, PR em rascunho, esteira verde e merge. Pronto quando a #281 fecha com a prova de cada critério. **Registro (31/12/2026)**: #281 fechada pelo PR #371, com `Checks`, `E2E` e `Análise` verdes. A conferência pela tela achou a frase falsa com a execução fora do ar, corrigida na #374.

## Riscos e o que conferir

- **O que não está nos registros**: a explicação não deduz motivo. Sem registro, o texto diz o limite.
- **Dado da tarefa**: "Ajudar a preencher" manda ao fornecedor só os campos que a pessoa já pode ler, e depende da autorização de envio do mantenedor.
- **"Propor ajuste" antes das partes 3 e 4**: se esta parte andar em paralelo, o ajuste abre o rascunho sem a sugestão, e a ligação entra quando as outras estiverem na `main`.
- **Fronteira com agentes operadores**: posse e delegação de tarefa são da outra proposta. Esta parte só respeita o estado e as ações que a API permite.
