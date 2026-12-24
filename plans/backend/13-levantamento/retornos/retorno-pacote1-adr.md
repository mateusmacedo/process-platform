# Retorno: ADRs do pacote F1 a F3 (#179, #180, #181)

Sem commit, push, PR nem issue. Rodados só `biome format --write docs/adr` (pelo `heavy-run`, 1 arquivo ajustado) e `check-legacy-name` (ok). Nenhum teste nem build.

## Arquivos

- Criado: `docs/adr/0057-eventos-mensagens-sinais-erros-e-escalacoes.md`
- Alterados: `docs/adr/0039-modelagem-simulacao-e-publicacao-de-processos.md`, `docs/adr/0043-controle-da-execucao-sinais-pausa-incidentes-e-execucoes-filhas.md`, `docs/adr/0044-atividades-automaticas-e-conectores-no-worker-go.md`, `docs/adr/README.md`
- Não alterado: `docs/adr/0048-*.md` (a entrada externa de sinal não está no código)
- Fora de `docs/adr`: nada. A busca por "20 tipos", versão 5 do catálogo e semântica 3 não achou afirmação que o pacote torne falsa.

## Pendência para quem orquestra (antes do commit dos docs)

A execução dos sinais estava sendo escrita durante este trabalho: no fim havia `BroadcastSignal`, `SignalSubscription*` e `SignalSubscriptionItems` sem commit em `apps/backend/run/core` e `packages/run-persistence`, e nada em `integration`, `contracts` nem `infra`. Quando ela fechar:

1. No 0057, mover "Sinal entre execuções" da seção "Decidido e ainda não implementado" para a "Decisão", conferindo no código (partição, outbox, marcador `bpmn-signals`, `PUBLISH_SIGNAL`); acrescentar o marcador à frase que cita `bpmn-errors` e `bpmn-escalations`.
2. Atualizar o 0048 (tipo de entrada do sinal).
3. No 0057, conferir a tabela de posições e o parágrafo "Sinais dentro da execução", se o núcleo mudar.

## Decisões

1. Data e status do 0057. Opções: Proposto; Aceito. Escolhida: Aceito, 2026-12-24 (decisões adotadas na entrega). Fonte: ADRs 0054 e 0056.
2. Forma das revisões. Opções: adendo datado; texto atualizado no lugar. Escolhida: no lugar. Porquê: o `docs/adr/README.md` ("ADR descreve o que está em vigor") manda atualizar o texto. O adendo do sinal externo no 0043 ficou como está.
3. F3 parcial. Opções: descrever a difusão como feita; descrever como decidida e não implementada. Escolhida: a segunda; o núcleo (declaração, lançamento, captura, entrega na própria execução, `RunSubscriptions`) está na "Decisão". Porquê: a execução não está completa no código.
4. Subseção para F4 a F9. Opções: nova seção `##`; subseção `###` dentro de "Decisão". Escolhida: subseção. Porquê: mantém as três seções do `TEMPLATE.md`.
5. `operationRef` com `messageRef` (D21). Opções: registrar a regra do desenho; dizer só que será revista. Escolhida: a segunda. Porquê: o relatório de decisões (24/12 14:20) registra que a D12 da parte 5 revê a D21 antes das mensagens.
6. Gatilho de revisão. Escolhida: XSD e XPath no intercâmbio XML (alternativas recusadas em D10 e D11 da parte).
7. 0043: troquei "os 20 tipos de nó" por "os tipos de nó" e "duas semânticas" por "mais de uma"; acrescentei também a origem de incidente por atividade automática, que o parágrafo não listava.

## Divergências entre desenho e código (o ADR segue o código)

1. Atributo de dados do sinal: `structureRef`, e não `itemRef`.
2. Falha definitiva de atividade sem captura **na execução filha**: o desenho (D14) diz "sem captura, incidente como hoje". No código, `RunErrors.activityFailed` propaga para a mãe quando a execução é chamada, e `InterpreterWorkflow.handled` trata `ErrorPropagated` como tratado: a filha termina sem incidente `activity-failed`, e a mãe sem captura abre `unhandled-error`, que só aceita `confirm` (perde o `retry`). **Vale levar ao mantenedor ou corrigir**; o Javadoc de `thrownToProcess` ("nenhuma borda (nem a mãe) o trata") sugere outra intenção.
3. Escalação da filha: entregue no lançamento (`childEscalated`), e não no fim dela (D24); já registrada no relatório de decisões.
4. Borda não interruptiva: erro não captura; escalação e sinal capturam.
5. Difusão pela própria execução é entregue pelo interpretador, depois das chegadas pendentes; o desenho descrevia só o caminho por outbox.

## Ficou para depois

Os itens da pendência acima e, no 0044, o conector SOAP (F8), e no 0039/0043/0048 o que é de mensagens e correlação (F4 a F9).
