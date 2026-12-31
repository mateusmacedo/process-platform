# Operação assistida, parte 5 (#280): diagnóstico e teste comparativo (OA-03)

Issue: [#280](https://github.com/mateusmacedo/process-platform/issues/280) | Mãe: [#275](https://github.com/mateusmacedo/process-platform/issues/275) | Pontos: 8 | Prioridade: P1 | Depende de: parte 4 | Libera: parte 7 | Plano geral: [GH-275-operacao-assistida.md](../GH-275-operacao-assistida.md)

O escopo e os critérios de aceite estão na issue. Aqui ficam a evidência, os passos e os riscos.

## Estado atual, com a evidência (29/12/2026)

- O e2e `apps/frontend/backoffice-e2e/src/process-data-flow.spec.ts` já tem a regra `etapas.pedido.valor > 1000`, a condição com o dado inexistente `etapas.pedido.total > 1000` e a mensagem da validação: `Valor alto?: a condição do ramo Alto: o bloco Pedido não tem o dado "total".`
- A simulação é a rota `POST /processes/{id}/simulations` do `process`, chamada pelo painel sobre a cópia do desenho.
- O painel relata erro pelo `POST /panel-api/v1/client-events`, e não tempo de tela nem desistência: a medida do tempo até a primeira simulação correta é nova.
- Na decisão automática com erro de avaliação, a escolha fica com uma pessoa (`RunRules`, em `packages/process-graph`).

## Passos

**Registro (31/12/2026)**: passos 5.1 a 5.3 e 5.5 com teste verde. O 5.4 tem teste no editor inteiro e espera o e2e; o 5.6 tem teste no painel e no BFF e espera a pilha local.

- [x] 5.1 Levantar o que a resposta da simulação traz (problemas, ramos efetivos e tarefas abertas) e os parâmetros da consulta de candidatos. Pronto quando o levantamento está em `GH-275-levantamento/`.
- [x] 5.2 Painel: a tabela de expectativas ao lado do percurso simulado, com os seis casos, e a divergência mostrada como divergência. Pronto quando os seis casos têm teste com "acima de" e com "a partir de".
- [x] 5.3 Antes e depois: a diferença só do caso de fronteira, com identificadores, posições, ligações e demais regras conservados, e a distinção entre simular e publicar. Pronto quando o teste compara os dois documentos.
- [x] 5.4 Diagnóstico do dado inexistente: localizar a condição, propor Valor, pedir confirmação e repetir a simulação. Pronto quando o caso do `total` tem teste de ponta a ponta. **Registro (31/12/2026)**: o painel reconhece o `rule-condition` do serviço (entrada 137); `diagnose-data` e `expectations-editor` verdes. O e2e está escrito em `process-expectations.spec.ts` e roda na esteira.
- [x] 5.5 Validade: marcar o resultado como desatualizado quando o desenho muda. Pronto quando a alteração posterior tem teste.
- [x] 5.6 Medida do tempo até a primeira simulação correta e do acerto da fronteira, sem o conteúdo das entradas. Pronto quando a medida aparece na pilha local e tem teste. **Registro (31/12/2026)**: medida `ClientSimulationVerified` no painel "Tempo real e BFF" do Grafana, com teste no BFF (`verification_client_event_test.go`) e no módulo de observabilidade.
- [x] 5.7 Checagens locais, PR em rascunho com a comparação visual, as entradas e a trilha da simulação, esteira verde e merge. Pronto quando a #280 fecha com a prova de cada critério. **Registro (31/12/2026)**: #280 fechada pelo PR #371, com `Checks`, `E2E` e `Análise` verdes. Conferido pela tela: entradas, trilha e a comparação dos seis casos ("muda o percurso: de Demais para Valor alto").

## Riscos e o que conferir

- **Resposta 200 não prova o percurso**: a tela lê os ramos efetivos, e não só o código da resposta.
- **Medida nova no painel**: o canal de eventos do painel hoje leva erro. Levar uma medida por ele pede conferir o contrato do `client-events` e o que o BFF aceita.
- **Candidatos**: a simulação mostra os parâmetros da consulta; quem está no diretório depende de leitura autorizada própria.
