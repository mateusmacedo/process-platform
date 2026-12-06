# ADR 0037: Modelo de domínio do board: comandos, fatos e políticas

- **Status**: Aceito
- **Data**: 2026-12-05

## Contexto

O serviço `board` ([ADR 0030](./0030-fronteira-dos-servicos-de-quadros-e-processos.md)) recebeu as primeiras rotas de quadros, colunas e cartões como um CRUD. O `PATCH` do quadro muda nome, prefixo, regras e coluna de conclusão de uma vez; o `PATCH` da coluna muda nome, lugar, limite, oculta e travada; os métodos dos agregados são setters (`withRules`, `withWip`, `withLocked`). Nenhum agregado devolve o fato da mudança, como pede a skill `skill-ddd`; nenhum comando grava a outbox do [ADR 0032](./0032-outbox-eventos-e-idempotencia.md); e não há autor nem instante em nada que o serviço registra.

Três partes do domínio já existiam e o serviço não as aproveitava:

- O histórico do cartão no painel tem um vocabulário de fatos: criado, movido, limite excedido, renomeado, descrição, pai, etiquetas, prazo, prazo concluído, checklist, arquivado, restaurado, duplicado, responsável, tipo, anexo, bloqueio, relação e item de checklist que virou cartão.
- O quadro tem seis regras opcionais (`BoardRule`): três barreiras, que recusam a ida para a coluna de conclusão (o pai espera os filhos, o cartão espera o processo, o cartão espera os bloqueios); duas reações (o pai acompanha os filhos, o fim do processo move o cartão); e uma regra de criação (o filho herda responsável e etiquetas do pai).
- No painel, o processo começa quando uma mudança põe o cartão numa coluna vinculada a ele, inclusive ao criar o cartão nela, e não quando quem o moveu foi uma regra do quadro. Pelo [ADR 0030](./0030-fronteira-dos-servicos-de-quadros-e-processos.md), esse início passa ao `run`, que consome o evento do `board`.

Criar um cartão grava cartão, quadro e coluna numa só `TransactWriteItems`, e mover vai gravar cartão e duas colunas, contra a regra "uma transação altera um agregado" da `skill-ddd`, sem exceção registrada. O limite de cartões por coluna (WIP) só é garantido na hora se a ocupação da coluna e o cartão mudarem juntos.

## Decisão

### Comandos

- Toda mudança de **política** é um comando com o nome da intenção, numa rota própria, e não um campo de `PATCH`. Ação sem valor é `POST` num sub-recurso com o nome da ação; política com valor é `PUT` no sub-recurso da política para definir e `DELETE` para tirar.
- `PATCH` só para **texto descritivo**: nome e prefixo do quadro, nome e cor da etiqueta do catálogo do quadro, nome da coluna, nome e cor do tipo de cartão, título e descrição do cartão e os valores dos campos do tipo do cartão, que se editam juntos num formulário, como título e descrição. Cada campo mudado gera o fato dele; sem mudança, nada é gravado.
- Todo pedido de escrita exige `Idempotency-Key` (ADR 0032), inclusive as criações. `If-Match` é obrigatório no `PATCH` e no `DELETE` do recurso. Nos comandos, é opcional e, quando vem, é conferido: o caso de uso lê o agregado, aplica a intenção e grava com a condição da revisão lida, tentando de novo em disputa. Assim, quem trava uma coluna não recebe `412` só porque um cartão entrou nela.
- O método do agregado tem o nome da intenção (`lock`, `limitTo`, `retitle`) e devolve o estado novo junto com os fatos da mudança. Os agregados não têm setters.

Rotas de política (prefixo `/v1/workspaces/{workspaceId}`):

| Intenção                                      | Rota                                                                   |
| --------------------------------------------- | ---------------------------------------------------------------------- |
| Escolher ou tirar a coluna de conclusão       | `PUT` e `DELETE {ws}/boards/{boardId}/done-column`                     |
| Ligar ou desligar uma regra                   | `PUT` e `DELETE {ws}/boards/{boardId}/rules/{rule}`                    |
| Pôr ou tirar o limite da coluna               | `PUT` e `DELETE {ws}/boards/{boardId}/columns/{columnId}/wip-limit`    |
| Travar e destravar a coluna                   | `POST {ws}/boards/{boardId}/columns/{columnId}/lock` e `.../unlock`    |
| Ocultar e mostrar a coluna                    | `POST {ws}/boards/{boardId}/columns/{columnId}/hide` e `.../show`      |
| Mudar a coluna de lugar                       | `POST {ws}/boards/{boardId}/columns/{columnId}/moves`                  |
| Mover, arquivar, restaurar e copiar o cartão  | `POST {ws}/cards/{cardId}/moves`, `/archive`, `/restore` e `/copies`   |
| Definir os campos do tipo de cartão           | `PUT {ws}/boards/{boardId}/card-types/{typeId}/fields`                 |
| Pôr o cartão num tipo ou voltá-lo ao padrão   | `PUT` e `DELETE {ws}/cards/{cardId}/type`                              |
| Pôr e tirar etiqueta do cartão                | `PUT` e `DELETE {ws}/cards/{cardId}/labels/{labelId}`                  |
| Pôr e tirar o prazo do cartão                 | `PUT` e `DELETE {ws}/cards/{cardId}/due`                               |
| Cumprir e reabrir o prazo                     | `POST {ws}/cards/{cardId}/due/complete` e `.../reopen`                 |
| Pôr e tirar o responsável do cartão           | `PUT` e `DELETE {ws}/cards/{cardId}/assignee`                          |
| Acrescentar e tirar item do checklist         | `POST {ws}/cards/{cardId}/checklist` e `DELETE .../checklist/{itemId}` |
| Marcar e desmarcar item do checklist          | `POST {ws}/cards/{cardId}/checklist/{itemId}/check` e `.../uncheck`    |
| Anexar arquivo e link ao cartão               | `POST {ws}/cards/{cardId}/attachments` e `.../attachments/links`       |
| Tirar o anexo do cartão                       | `DELETE {ws}/cards/{cardId}/attachments/{attachmentId}`                |
| Pôr e tirar o pai do cartão                   | `PUT` e `DELETE {ws}/cards/{cardId}/parent`                            |
| Pôr e tirar bloqueador do cartão              | `PUT` e `DELETE {ws}/cards/{cardId}/blockers/{blockerId}`              |
| Converter o item do checklist em cartão filho | `POST {ws}/cards/{cardId}/checklist/{itemId}/convert`                  |
| Relacionar e desfazer a relação do cartão     | `PUT` e `DELETE {ws}/cards/{cardId}/relations/{relatedCardId}`         |

O painel deixa de gravar a configuração inteira: o diálogo de configuração do quadro manda um comando por parte mudada e mostra quais partes não foram salvas.

### Transação com mais de um agregado

A regra continua sendo um agregado por transação. As exceções são estas, e só estas:

| Comando                                       | Agregados na mesma transação                                                                                                                                                        |
| --------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Criar cartão                                  | cartão, quadro (número seguinte e contagem) e coluna (fim e ocupação); o cartão que nasce filho, também o pai (contagem dos filhos por coluna)                                      |
| Mover cartão                                  | cartão e colunas de origem e de destino (ocupação e limite); o cartão com pai que muda de coluna, também o pai (contagem dos filhos por coluna)                                     |
| Mover cartão sem posição livre                | também até 20 cartões vizinhos, reposicionados com revisão nova                                                                                                                     |
| Arquivar e restaurar cartão                   | o cartão e os descendentes que vão junto (até 20 cartões), as colunas deles (ocupação) e o pai do cartão (contagem dos filhos por coluna)                                           |
| Trocar ou tirar o tipo do cartão              | cartão e tipos de origem e de destino (contagem de cartões do tipo)                                                                                                                 |
| Copiar cartão com descendentes                | as cópias (até 10 cartões), o quadro (números e contagem), as colunas (ocupação), o pai do cartão copiado (contagem dos filhos) e os tipos das cópias (contagem de cartões do tipo) |
| Converter o item do checklist em cartão filho | cartão novo, pai (checklist e contagem dos filhos), quadro e coluna, como na criação                                                                                                |
| Pôr, trocar ou tirar o pai do cartão          | cartão e os pais de antes e de depois (contagem dos filhos por coluna)                                                                                                              |
| Ligar e desligar uma relação                  | os dois cartões, as pontas da relação, de quadros diferentes do workspace ([ADR 0038](./0038-relacao-entre-cartoes-nas-duas-pontas-numa-transacao.md))                              |
| Excluir quadro sem cartões                    | quadro e colunas                                                                                                                                                                    |

Condições: tudo na tabela do `board`; cada agregado gravado com a própria condição (revisão ou contador); no máximo 100 ações por transação (limite do DynamoDB). Em disputa, o caso de uso tenta até 3 vezes antes de responder `409 conflict`. Arquivar e restaurar levam até 20 cartões, e copiar, até 10, contando com o escolhido, para o pior caso caber nas 100 ações (82 para arquivar, 85 para restaurar e 83 para copiar); a árvore maior responde `409 conflict`. Itens técnicos que entram na transação (idempotência, outbox, histórico, guarda do nome do quadro, índice dos filhos) não contam como agregado, nem os bloqueadores que a barreira da coluna de conclusão só confere, com um `ConditionCheck` da revisão lida, sem gravá-los. Quando outro agregado da transação também tem fatos (o pai na conversão do item do checklist, a outra ponta da relação), cada fato leva no envelope a revisão nova do próprio agregado. Caso novo só entra nesta lista por atualização deste ADR.

### Fatos e eventos

- Cada comando produz **fatos de domínio internos**, no passado, como `record` de dados simples no núcleo, com `workspaceId`, o id do agregado, o autor (`actor`: a pessoa, ou `system` quando quem age é uma política) e o instante (`occurredAt`, ISO-8601, do `Clock`). Em geral, um fato por comando; mover para coluna acima do limite flexível produz também o fato do limite excedido, e criar o cartão como filho, o fato do pai (`CardParentChanged`). Arquivar, restaurar e copiar mudam vários cartões, e cada um tem o próprio fato (`CardArchived` e `CardRestored`; na cópia, `CardCreated` e `CardCopied`); restaurar o cartão cujo pai está arquivado produz também o fato do pai, que o solta. A contagem dos filhos que muda no pai não é fato dele.
- Todo fato vai para a outbox na mesma transação, com o envelope do ADR 0032 e `type` no formato `<agregado>.<fato>.v<n>` (ex.: `column.locked.v1`).
- Só vira **evento de integração**, com esquema em `packages/contracts` ([ADR 0031](./0031-contratos-entre-linguagens.md)) e publicado no barramento, o fato que tem consumidor conhecido fora do `board`. De início, `card.created.v1` e `card.moved.v1`, que o `run` consome para iniciar a execução (ADR 0030). Os dois levam o autor, para o consumidor saber se o movimento foi de uma pessoa ou de uma política. Os outros fatos ficam na outbox até o TTL e servem às políticas do próprio `board`. Promover um fato a evento é um acréscimo.

Catálogo inicial dos fatos internos (cresce com os comandos, sempre nessa forma):

| Agregado       | Fatos                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                    |
| -------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| Quadro         | `BoardCreated`, `BoardRenamed`, `CodePrefixChanged`, `DoneColumnChosen`, `DoneColumnCleared`, `BoardRuleEnabled`, `BoardRuleDisabled`, `BoardLabelAdded`, `BoardLabelRenamed`, `BoardLabelRecolored`, `BoardLabelRemoved`, `BoardDeleted`                                                                                                                                                                                                                                                                                |
| Tipo de cartão | `CardTypeAdded`, `CardTypeRenamed`, `CardTypeRecolored`, `CardTypeFieldsDefined`, `CardTypeRemoved`                                                                                                                                                                                                                                                                                                                                                                                                                      |
| Coluna         | `ColumnAdded`, `ColumnRenamed`, `ColumnRepositioned`, `WipLimitSet`, `WipLimitRemoved`, `ColumnHidden`, `ColumnShown`, `ColumnLocked`, `ColumnUnlocked`, `ColumnRemoved`                                                                                                                                                                                                                                                                                                                                                 |
| Cartão         | `CardCreated`, `CardMoved`, `WipLimitExceeded`, `CardRetitled`, `CardDescriptionChanged`, `CardParentChanged`, `CardLabelsChanged`, `CardDueChanged`, `CardDueCleared`, `CardDueCompleted`, `CardDueReopened`, `CardChecklistChanged`, `ChecklistItemConverted`, `CardArchived`, `CardRestored`, `CardCopied`, `CardAssigned`, `CardUnassigned`, `CardTypeChanged`, `CardTypeCleared`, `CardFieldsChanged`, `AttachmentAdded`, `AttachmentRemoved`, `BlockerAdded`, `BlockerRemoved`, `RelationAdded`, `RelationRemoved` |
| Comentário     | `CommentAdded`, `CommentRemoved`                                                                                                                                                                                                                                                                                                                                                                                                                                                                                         |

Os fatos de processo que o histórico do painel também mostra (processo iniciado, etapa, concluído, cancelado) são do `run`, e não do `board`.

### Regras do quadro

- **Barreiras** são conferidas no comando de mover, ao entrar na coluna de conclusão vindo de outra coluna, e recusam com `409 card_blocked`, nesta ordem: o pai espera os filhos, pela contagem dos filhos diretos por coluna que fica no próprio pai (os concluídos são os da coluna de conclusão do momento, que pode mudar), e o cartão espera os bloqueios, pelos bloqueadores lidos pela chave, com leitura forte, e conferidos de novo na transação do movimento. O filho arquivado sai da contagem, e o bloqueador arquivado não segura o cartão, como no painel, que só conta os cartões das colunas. Nenhuma das duas lê índice.
- **A herança do filho** é aplicada no comando que cria o filho, inclusive na conversão do item do checklist: com a regra ligada, ele nasce com o responsável e as etiquetas do pai que o catálogo do quadro ainda tem.
- **Reações** são políticas assíncronas: leem o fato da outbox pelo DynamoDB Streams da tabela e emitem um comando, com `actor` igual a `system`, o mesmo `correlationId` e o `eventId` do fato como `causationId`. O consumidor é a aplicação Quarkus separada de gatilhos não HTTP do [ADR 0008](./0008-adapters-de-runtime.md), o `board-consumer`, que usa os mesmos adaptadores da tabela que a API (lib `board-persistence`); o publicador do ADR 0032 entra nela quando o barramento existir. A primeira política é "o pai acompanha os filhos": quando o último filho chega à coluna de conclusão, ou o último filho pendente é arquivado, ela move o pai para o fim da coluna de conclusão. Ela reage ao `card.moved.v1` do cartão que mudou de coluna e ao `card.archived.v1` do cartão escolhido para arquivar (o descendente arquivado junto não, porque o pai dele foi junto), lê o filho e o pai pela chave e confere "todos os filhos concluídos" na contagem por coluna do pai, com pelo menos um filho. O comando emitido por uma política passa pelas mesmas barreiras e limites que o de uma pessoa, sem a consulta ao `access`, porque quem age é o sistema; a recusa de uma barreira, de um limite ou da coluna travada encerra a reação sem movimento, como no painel, e só a disputa que passa das tentativas e a falha do DynamoDB fazem o registro ser entregue de novo. A chave de idempotência do comando é o `eventId` do fato: o mesmo fato entregue de novo encontra o pai já na conclusão ou esbarra no recibo da chave, e o pai não é movido duas vezes. O movimento do pai gera o próprio fato, e a reação sobe a hierarquia um nível por vez.
- "O cartão espera o processo" e "o fim do processo move o cartão" continuam aplicadas pelo motor do painel enquanto a execução roda no navegador. Elas passam ao `board` junto com a execução: a barreira no comando de mover e a reação como política que consome o fim da execução.

### Histórico

O histórico do cartão é uma **projeção síncrona** dos fatos do cartão: na mesma transação da mudança e da outbox, o adaptador grava, a partir de cada fato, um item de histórico permanente na partição do cartão, com autor, instante, o que mudou e a correlação. O comando de uma política grava o próprio item da mesma forma. Fatos de quadro, de coluna, de tipo de cartão e de comentário não têm histórico nesta decisão: o comentário é um agregado próprio, já registrado com autor e instante, e o histórico do painel não o mostra.

Alternativas que ficaram de fora:

- **Tudo por comando, sem `PATCH`**: mais rotas, e editar título e descrição juntos pediria um comando genérico, que volta a ser um saco de campos.
- **`PATCH` com fatos derivados da comparação**: a API continuaria sem intenção, e um pedido mudaria várias políticas de uma vez.
- **Consistência eventual entre agregados** (contadores e número do cartão por política): o WIP deixaria de ser garantido na hora, e o número do cartão poderia se repetir.
- **Colunas dentro do agregado Quadro**: todo movimento gravaria o mesmo item, serializando os movimentos do quadro, e a exceção continuaria (cartão e quadro).
- **Todo fato como evento de integração**: cerca de 40 esquemas para versionar desde já, congelando o modelo interno.
- **Eventos de estado** (`card.changed.v1` com o cartão inteiro): o consumidor teria de comparar o antes e o depois para saber o que aconteceu.
- **Reações no mesmo comando**: a lista de exceções cresceria (o pai e as colunas dele), e a falha da reação bloquearia o comando da pessoa.
- **Reações só como automações**: "o pai acompanha os filhos" sumiria do painel até as automações existirem.
- **Histórico assíncrono pelo consumidor do stream**: o histórico chegaria cerca de 1 s depois (medido no Floci, ADR 0032), e a tela recarregada logo após o comando poderia não mostrá-lo.
- **Registro permanente de fatos na outbox**: misturaria publicação com histórico e mudaria o TTL e a varredura de pendentes da outbox.

## Consequências

- **Ganhos**: a intenção fica no contrato e no código; cada mudança tem autor, instante e fato, na mesma transação, sem perda entre gravar e publicar; o `run` e as políticas reagem ao que aconteceu, e não a uma comparação de estados; o histórico está certo assim que o comando responde; o contrato público fica com dois eventos.
- **Custos e riscos**: mais rotas e um caso de uso por intenção; o painel trata o sucesso parcial da configuração; a exceção da transação pede disciplina para a lista não crescer sem critério; os itens da coluna e do quadro são disputados (tentativas e `409`), e o item do pai também, pelos filhos que mudam de coluna e pelas edições dele, o que troca a revisão do pai e faz o `PATCH` dele com a revisão anterior responder `412`; o fato é gravado duas vezes (outbox, com TTL, e histórico permanente); o consumidor do stream do `board` passa a existir antes do barramento, e uma segunda política que reaja ao mesmo fato vai precisar de chave própria (o recibo é por autor e chave, e a do sistema é o `eventId`); reações em cadeia (o pai do pai) seguem a profundidade da hierarquia, e um limite explícito de profundidade fica para quando as reações configuráveis existirem.
- **Disputa medida** (Floci 2.6.0, `pnpm nx flociTest board`, dez rodadas por cenário, com a aplicação no runtime container): dois movimentos simultâneos pela última vaga de uma coluna de limite rígido cancelam a transação de um deles em toda rodada, com as duas colunas recusando a condição da revisão, e o perdedor recebe `409 column_wip_limit` na segunda tentativa; dois pedidos simultâneos com a mesma `Idempotency-Key` gravam uma vez, e o outro, cancelado também pela condição do recibo, responde com o resultado do primeiro; quatro movimentos simultâneos da mesma coluna para outra gastam 9 transações e deixam um dos quatro com `409 conflict` depois das 3 tentativas (30 de 40 movidos). Uma pausa crescente e sorteada entre as tentativas (backoff com jitter, de 50 a 400 ms) não reduziu as recusas no Floci (32 e 30 de 40), e a latência lá variou mais com a carga da máquina do que com a pausa (p50 das corridas de dois pedidos entre 160 e 430 ms); as tentativas seguem sem pausa. O gatilho abaixo não disparou: com pessoas operando o quadro, a recusa pede quatro movimentos na mesma coluna na mesma fração de segundo. Ele volta a ser avaliado com a latência e o tráfego medidos fora do Floci, ou quando políticas e automações moverem cartões em lote, e a pausa sorteada é a primeira alternativa a medir de novo. O Floci recusa a transação perdedora com `ConditionalCheckFailed` em cada item cuja condição falhou; o DynamoDB da AWS também cancela com `TransactionConflict` quando a outra transação ainda está em curso, e o serviço trata esse motivo como a revisão velha (o comando lê de novo e tenta outra vez), sem medida, porque o Floci não o produz.
- **Gatilho de revisão**: disputa medida nos itens da coluna ou do quadro que torne as tentativas frequentes; um consumidor fora do `board` que precise de um fato interno (promover a evento); a necessidade de refazer o histórico a partir dos fatos; reações configuráveis por quem usa o quadro, que tomam o lugar das reações fixas.
