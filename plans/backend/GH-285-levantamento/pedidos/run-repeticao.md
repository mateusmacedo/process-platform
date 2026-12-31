# Agente do `run` (#327, caso e): repetição reconhecida sem depender da contagem

Leia `construcao-comum.md` desta pasta e o adendo "borda que se repete e recomeço do histórico" do ADR 0029.

**Seus arquivos**: `apps/backend/run/**` (menos `scripts/`), `packages/run-persistence/**`, a permissão da tabela para o `run-worker` se faltar, e o ADR 0029.

## O defeito

O Temporal reconhece um update repetido só dentro do mesmo histórico. Entre históricos, o workflow leva os ids já aplicados, mas só os 1.000 mais novos de cada tipo (`ContinuationDraft.KEPT`). Depois disso, a mensagem e o sinal difundido que uma borda que não interrompe ainda escuta são aplicados de novo.

## O desenho (decidido)

1. **Arquivar antes de esquecer.** No ponto seguro, antes do recomeço, se alguma lista passa de `KEPT`, o workflow grava as mais antigas por uma atividade e só depois as tira da memória. Enquanto a gravação espera, pode chegar entrega nova: confira de novo o ponto seguro e as listas antes de recomeçar.
2. **Consultar quando não reconhece.** Se a execução já arquivou algo, a entrega que não está na memória é procurada no registro, por atividade, antes de ser aplicada. Achou: responde como a repetição de hoje (mesma linha e mesma medida). Execução que nunca arquivou não consulta nada, e o caminho comum não ganha atividade.
3. **Vale para as cinco listas**: respostas de marco, vencimentos de capacidade, sinais difundidos, pedidos com resposta e mensagens. A mensagem devolve o mesmo veredito da primeira entrega (`MessageVerdict.Accepted`), então o veredito é guardado junto.
4. **Validador não chama atividade.** Com registro arquivado, o validador deixa passar o que não conhece, e o tratador consulta e só então valida, como `admits` já faz ao esperar o estado do histórico anterior.
5. **Duas entregas iguais ao mesmo tempo**: marque o id antes de esperar a consulta, para a segunda não passar.
6. **Persistência**: porta no `run-core` e adaptador em `run-persistence`, na tabela do `run`, numa partição própria da execução (sem crescer a partição lida pela tela), uma linha por id, gravação que pode repetir sem efeito. Vida do item: a execução pode durar mais do que qualquer prazo fixo; decida e justifique.
7. **Falha do registro**: a atividade tenta de novo; sem resposta, a entrega espera, e nunca é aplicada às cegas.
8. **Históricos antigos**: marcador novo do Temporal (`Workflow.getVersion`), consultado só quando há o que arquivar. Os históricos gravados continuam passando no `RecordedHistoriesReplayTest` e no `WorkflowTracingReplayTest`, e o workflow não abre span.
9. **Observabilidade**: linha e medida do arquivamento (quantos ids, por tipo) e da repetição reconhecida pelo registro, sem valor da carga.
10. **ADR 0029**: o "Limite assumido" deixa de existir e o adendo novo diz como ficou.

Se a leitura do código mostrar que um ponto do desenho não se sustenta, pare nele e relate, com a prova.

Retorno em `plans/backend/GH-285-levantamento/retornos/construcao-run.md`.
