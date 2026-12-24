# Retorno: segunda passada dos ADRs do pacote F1 a F3 (#179, #180, #181)

Sem commit, push, PR nem issue. Rodados só `pnpm exec biome format --write docs/adr` (59 arquivos, nenhum ajuste) e `node tools/ai/check-legacy-name.mjs` (ok). Nenhum teste nem build. As afirmações foram conferidas por leitura do código da worktree.

Raiz: ``.

## Arquivos alterados

- `docs/adr/0057-eventos-mensagens-sinais-erros-e-escalacoes.md`
  - "Sinal entre execuções" saiu de "Decidido e ainda não implementado" e virou "Sinais entre execuções" na "Decisão": quem recebe, inscrições, caminho, entrega, linha do tempo e entrada de fora.
  - O item "Execução filha" virou três: erro, falha de atividade (com `CaughtByCaller` e `RunInput`) e escalação. O texto da escalação não mudou.
  - "Sinais dentro da execução": acrescentada a precedência na mesma atividade (nome antes de qualquer sinal); a menção a `RunSubscriptions` foi para o item das inscrições.
  - Marcador `bpmn-signals` na frase da semântica 4.
  - Três alternativas recusadas novas e dois riscos novos (laço de sinais e pausa).
- `docs/adr/0048-servico-de-integracoes-webhooks-e-entrada-externa.md`: item novo "Tipos de entrada", a mensagem `run.signal-publication-requested.v1` em "Efeito só por mensagem" e um risco novo.
- `docs/adr/0044-atividades-automaticas-e-conectores-no-worker-go.md`: uma frase (decisão 1).

Não alterados: `docs/adr/0043-*.md` (não descreve o erro que sobe da filha) e `docs/adr/README.md` (nenhum título ou status mudou). A tabela de posições do 0057 confere com o catálogo (versão 6, 21 tipos) e ficou como estava.

## Decisões

1. **Frase do 0044, fora da lista do pedido.** Ela dizia que, na filha, "o erro sobe para a mãe", o que deixou de valer. Opções: só relatar; corrigir. Escolhida: corrigir essa frase. Por quê: é a mesma regra do item 2 do pedido, e os dois ADRs se contradiriam. Fonte: `RunErrors.activityFailed`.
2. **Forma no 0048.** Opções: adendo datado, como os que o arquivo já tem; texto no lugar. Escolhida: no lugar. Por quê: o pedido e o `docs/adr/README.md`.
3. **"O nome desse comando fica para a implementação" (0048, sinal de uma etapa).** Já estava desatualizada antes desta entrega: o comando é o `run.external-signal-requested.v1`, citado no adendo do próprio ADR. Opções: corrigir; relatar. Escolhida: relatar, por estar fora do pedido.
4. **Entrada externa do sinal sem afirmar prova no Floci.** Opções: citar a mensagem no adendo que diz "pronta de ponta a ponta no Floci"; descrever só a decisão. Escolhida: a segunda. Por quê: não achei prova do `PUBLISH_SIGNAL` no Floci.
5. **Alternativas recusadas no 0057.** Opções: só descrever o que existe; registrar também o que foi recusado. Escolhida: registrar três (falha da filha sempre ou nunca subindo; inscrição à parte da execução; update por ativação). Fonte: `plans/backend/13-relatorio-de-decisoes.md`, entradas de 15:37 e 15:46.
6. **Riscos no 0057 e no 0048.** Opções: deixar só no relatório de decisões; pôr no ADR. Escolhida: pôr no ADR os que conferi no código. No 0057: sem proteção contra laço (`BroadcastSignal` não olha a cadeia) e o sinal lançado com a pausa pedida (`InterpreterWorkflow.projectSegments`, `gating` e o caminho do cancelamento). No 0048: o cadastro não limita os nomes de sinal (`InboundDefinition`, `InboundPayload`).

## Divergências

Entre o desenho e o código (o ADR segue o código):

1. **Quem recebe**: o desenho fala nas capturas inscritas "no momento do lançamento"; o código lê os inscritos quando o worker difunde. Quem se inscreve nesse intervalo também recebe.
2. **Falha de atividade na filha**: resolvida pelo `CaughtByCaller`, que o desenho não descreve.
3. Já conhecidas: `structureRef` no sinal; um sinal do Temporal por instância; escalação da filha entregue no lançamento.

Dentro do próprio código, **vale uma decisão**: a ordem de entrega muda conforme a origem do sinal.

- Na própria execução (`RunSignalEvents.deliver`), as bordas que interrompem agem de fora para dentro, e as esperas ficam por último: a borda de fora tira a espera de dentro antes de ela receber.
- No sinal vindo de outra execução ou de fora (`SignalTargets`), a ordem é da ativação mais interna para a mais externa: a espera de dentro recebe e segue, e só depois a borda de fora interrompe.
- Efeito: o mesmo desenho pode dar resultados diferentes. O ADR descreve as duas ordens, sem justificar a diferença.

## Pendências fora do que foi pedido

- `docs/adr/0040-topologia-de-mensagens-da-execucao.md`: a tabela de mensagens não tem `run.signal-thrown.v1` nem `run.signal-publication-requested.v1`. O mesmo ADR diz, no adendo de 17/12, que o nome do comando do sinal externo fica para a implementação, e o adendo de 18/12 já o dá.
- A frase do 0048 da decisão 3.

## Não conferido

- Nada foi executado: nem os testes nem o Floci. A deduplicação, a paginação e a exclusão de quem lançou têm testes no repositório (`InterpreterWorkflowSignalEventsTest`, `SignalSubscriptionsPersistenceTest`, `BroadcastSignalTest`), que não rodei.
- O limite de tamanho da mensagem no barramento (os 256 KB citados no retorno 181): não conferi na documentação e não pus no ADR.
- O que está em "Decidido e ainda não implementado" (mensagens, correlação, interfaces): só busquei `MessageDeclaration`, `correlationKeys` e `PUBLISH_MESSAGE` no Java de `packages` e `apps/backend`, sem resultado.
- Os trechos do 0057 que não dependem destas pendências (casamento, Fim com mais de um tipo, escalação) vêm da primeira passada; não os reconferi por inteiro.
