# ADR 0042: Espera por vaga na coluna do marco

- **Status**: Aceito
- **Data**: 2026-12-12

## Contexto

Um processo ligado a um quadro leva o cartão de coluna em coluna pelos marcos. O `run` pede o marco (`card.milestone-requested.v1`), o `board` move o cartão e responde (`card.milestone-applied.v1`, aplicado ou recusado), e o workflow do Temporal segue depois da resposta ([ADR 0040](./0040-topologia-de-mensagens-da-execucao.md)). Até aqui, o movimento por marco ignorava o limite rígido de WIP da coluna (`WipAdmission.BEYOND_LIMIT`) e só deixava o fato de entrada acima do limite no histórico do cartão. O movimento de pessoa respeita o limite, e o `409 column_wip_limit` é o árbitro.

Respeitar o limite no movimento automático pede uma espera. O cartão fica onde está, com a indicação de que aguarda vaga na coluna do marco, e o processo avança uma vez quando a vaga abre. Na disputa pela última vaga, só uma espera entra. A espera precisa de um prazo e de uma saída visível quando ele vence.

Algumas restrições já valem. O `run` e o `board` não se consultam (ADR 0040), e por isso o `run` não conhece ocupação nem limite. A ocupação é o campo `occupancy` do item da coluna, protegido pela condição de revisão da coluna na `TransactWriteItems` do movimento ([ADR 0037](./0037-modelo-de-dominio-do-board.md)). O `board-consumer` já lê o stream da tabela, e a varredura da outbox roda a cada minuto. O workflow esperava a resposta do marco dentro do laço principal e, com isso, travava os outros ramos durante a espera.

## Decisão

**O vínculo escolhe o que fazer com a coluna cheia.** `onAutomatedMoveAtCapacity` vale `wait` (esperar a vaga) ou `exceed` (passar do limite, o comportamento anterior). Ausente no pedido e nas versões já gravadas, vale `exceed`. O painel propõe `wait` no vínculo novo. A opção vale só para o movimento por marco e só para o limite rígido. O limite flexível continua aceitando o cartão acima dele, e as políticas do quadro que movem cartões continuam recusando no limite.

**A espera mora no `board`.** Quando a coluna do marco está cheia, ou quando já há esperas na fila dela (para um pedido novo não passar na frente das antigas), o `ApplyMilestone` grava, na mesma transação, o item da espera na partição do quadro e o resumo `capacityWait` no cartão. O item fica ordenado pela chegada (`WAIT#<coluna>#<chegada>#<cartão>`), para a mais antiga entrar primeiro, e entra também no `gsi2`, sob uma partição própria por workspace, para o reconciliador achar todas as esperas sem índice novo. A coluna travada recusa antes de esperar; as barreiras da coluna de conclusão são conferidas na entrada, quando a espera é admitida. O resumo leva coluna, marco, execução, o `eventId` do pedido, o instante da chegada, o prazo e o estado (`waiting` ou `expired`). A resposta ao `run` só sai quando o cartão entra na coluna. O `run` continua vendo a ativação como espera do marco, e o painel compõe o estado "aguardando vaga" com o cartão e as colunas do `board`. Um cartão espera uma coluna só. O pedido da mesma execução para a mesma coluna (o mesmo marco de outro ramo, ou outro marco ligado a ela) entra na espera aberta, sem mudar a chegada nem o prazo, e o desfecho dela vale para todos os pedidos. Com a espera vencida, o pedido da mesma execução a recoloca no fim da fila, com a chegada e o prazo contados de novo, como o "Tentar de novo" do cartão, e entra nela (fatos `card.capacity-wait-retried.v1`, com `actor` `system`, e `card.capacity-wait-joined.v1`); o pedido de outra execução só entra, e a espera segue vencida. O pedido de outra coluna substitui a espera: todos os pedidos dela respondem `refused` com `milestone_superseded` antes do pedido novo, na mesma transação. Cada resposta leva como causa e correlação as do próprio pedido, mesmo quando sai na transação de outro pedido ou comando, e as respostas são gravadas na ordem dos pedidos. O cartão que já está na coluna da espera, levado por outro caminho, encerra a espera com `applied` para todos os pedidos, sem mover e sem exigir vaga.

**A vaga liberada admite uma espera por vez.** A função `stream` do `board-consumer` lê os fatos que abrem vaga: a saída do cartão da coluna, o arquivamento (inclusive de descendente), o aumento ou a remoção do limite (os fatos de limite levam o `boardId` no corpo) e a nova tentativa de uma espera vencida. Ela então tenta a espera mais antiga daquela coluna. A admissão move o cartão, apaga a espera e grava a resposta `applied` numa transação, com a condição de revisão da coluna; na disputa pela última vaga, só uma espera entra. Uma admissão leva até 10 esperas, uma transação por vaga. A admissão lê primeiro a fila da coluna e para quando ela está vazia. Uma falha por disputa não trava o lote do stream, porque o reconciliador agendado (a cada minuto) tenta de novo as esperas com vaga. Ele lê todas as esperas do `gsi2`, trabalha em até 100 colunas e 100 vencimentos por execução, com a sobra registrada no log para a execução seguinte, e recupera também o aviso que se perdeu.

**O prazo é do `board`.** O prazo vem da configuração do serviço, com 24 horas por padrão. O reconciliador marca como vencida a espera com o prazo passado. Ela sai da fila, o cartão mostra a falha, e `POST /v1/workspaces/{workspaceId}/cards/{cardId}/capacity-retries` (com `boards:update`, como mover o cartão) devolve a espera ao fim da fila com prazo novo. O vencimento publica também o `card.capacity-wait-expired.v1` (`runId`, `milestone` e `columnId`), e o `run` abre um incidente na ativação do marco ([ADR 0043](./0043-controle-da-execucao-sinais-pausa-incidentes-e-execucoes-filhas.md)), que a tela "Intervenções" lista. A pessoa resolve com `retry` (o `run` pede o marco de novo ao `board`, com ativação nova, e esse pedido recoloca a espera vencida na fila, como descrito acima) ou `skip` (o processo segue sem o marco, e o cartão não se move). O "Tentar de novo" do cartão, depois do vencimento, não solta o processo: a ativação virou incidente, e a resposta do `board` a ela deixa de ser entregue.

**A espera tem fim sem vaga.** O `run.closed.v1` desfaz a espera da execução encerrada. Arquivar o cartão ou remover a coluna com espera aberta respondem `refused` (`card_archived` e `column_removed`), como o marco já fazia.

**O workflow não trava esperando o marco.** O resto do passo que vem depois do marco fica estacionado, e o laço principal continua atendendo decisões, pausa e vencimentos dos outros ramos. A resposta do `board` entra na fila do laço e projeta o que ficou. A resposta é casada pela chave do marco, na ordem das esperas. O código novo fica atrás de `Workflow.getVersion` (`milestone-parking`), e dois históricos gravados com marco entram no replay: `milestone-blocking`, do código anterior, e `milestone-parking`, do novo. O que fica estacionado é todo o resto do passo, inclusive a etapa de outro ramo aberta no mesmo passo, porque o interpretador não diz a que ramo cada efeito pertence. O ramo despachado num passo anterior segue livre.

Alternativas que ficaram de fora:

- **Mensagem nova `board → run` e um estado "aguardando capacidade" no `run`**: exigiria contrato e regra no barramento, e o `run` ainda não teria ocupação nem limite.
- **Reter o pedido novo atrás da espera aberta e respondê-lo depois**: aplicaria também o marco pedido antes, mas põe uma lista de pedidos retidos no cartão, para um caso raro (dois marcos ao mesmo tempo no mesmo cartão).
- **Recusar o marco no vencimento (`capacity_timeout`)**: o processo seguiria sozinho, sem a ação de tentar de novo.
- **Prazo medido pelo workflow**: uma versão nova do workflow só para isso, e o `board` sem saber da desistência.
- **Receber `card.moved.v1` pelo barramento**: pediria regra e fila novas no Terraform, e o stream da tabela já entrega o fato.

## Consequências

- **Ganhos**:
  - O limite rígido vale também para o processo, com a espera visível no cartão.
  - Na disputa pela última vaga, só uma espera entra.
  - Os outros ramos da execução seguem durante a espera.
- **Custos e riscos**:
  - A fila de esperas concentra escrita na partição do quadro; a disputa é medida com o padrão do teste de concorrência do `board`.
  - Uma espera vencida deixa o processo parado, com um incidente aberto no `run`, até alguém resolvê-lo (`retry` ou `skip`) ou cancelar a execução. No `skip`, o cartão segue mostrando a falha do vencimento até o próximo marco ou o fim da execução.
  - O workflow ganha um ponto versionado a mais. As execuções em andamento seguem pelo `Workflow.getVersion` e pelo replay dos históricos gravados.
  - Um marco logo depois de uma abertura paralela faz o outro ramo, aberto no mesmo passo, esperar a vaga junto. É raro, porque o cartão fica numa coluna só.
- **Gatilho de revisão**:
  - o prazo passar a variar por vínculo;
  - outra regra automática, além do marco, precisar esperar vaga.
