# board

Serviço de quadros, colunas, cartões, tipos de cartão, movimentos com revisão, limites de WIP e os vínculos entre coluna e processo ([ADR 0030](../../../docs/adr/0030-fronteira-dos-servicos-de-quadros-e-processos.md)), em Java 21 com Quarkus, acionado pelo API Gateway (HTTP API). O build é o Gradle multi-projeto da raiz do repositório, sempre pelo wrapper `./gradlew`.

Hoje o serviço cuida dos quadros (criar, listar, ver, configurar e excluir), das colunas (acrescentar, configurar e remover) e dos cartões (criar, ver, editar o título e a descrição e listar por coluna, com busca); movimentos e o resto do cartão nascem nas entregas que os usam.

## Rotas

| Rota                                                                                     | Permissão       | O que faz                                                                                                                                                            |
| ---------------------------------------------------------------------------------------- | --------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `GET /health`                                                                            | -               | Health, sem token                                                                                                                                                    |
| `GET /v1/workspaces/{workspaceId}/boards`                                                | `boards:read`   | Página dos quadros por nome (`items` e `nextCursor`, de 20 em 20; `?cursor=` pede a seguinte)                                                                        |
| `POST /v1/workspaces/{workspaceId}/boards`                                               | `boards:create` | Cria o quadro (`name` e, opcional, `codePrefix`; sem ele, `QD`); `201` com a revisão no `ETag`                                                                       |
| `GET /v1/workspaces/{workspaceId}/boards/{boardId}`                                      | `boards:read`   | O quadro com as colunas, na ordem da tela, com a revisão no `ETag`                                                                                                   |
| `PATCH /v1/workspaces/{workspaceId}/boards/{boardId}`                                    | `boards:update` | Muda o texto do quadro, `name` ou `codePrefix`, com `If-Match`                                                                                                       |
| `DELETE /v1/workspaces/{workspaceId}/boards/{boardId}`                                   | `boards:delete` | Exclui o quadro sem cartões, com `If-Match`; `204`                                                                                                                   |
| `PUT /v1/workspaces/{workspaceId}/boards/{boardId}/done-column`                          | `boards:update` | Escolhe a coluna de conclusão (`columnId`); a coluna com limite é recusada (`409 conflict`)                                                                          |
| `DELETE /v1/workspaces/{workspaceId}/boards/{boardId}/done-column`                       | `boards:update` | Deixa o quadro sem coluna de conclusão                                                                                                                               |
| `PUT /v1/workspaces/{workspaceId}/boards/{boardId}/rules/{rule}`                         | `boards:update` | Liga a regra, pelo nome do painel; nome desconhecido responde `400`                                                                                                  |
| `DELETE /v1/workspaces/{workspaceId}/boards/{boardId}/rules/{rule}`                      | `boards:update` | Desliga a regra                                                                                                                                                      |
| `POST /v1/workspaces/{workspaceId}/boards/{boardId}/columns`                             | `boards:update` | Acrescenta a coluna no fim do quadro (`name`); `201` com a revisão da coluna no `ETag`                                                                               |
| `PATCH /v1/workspaces/{workspaceId}/boards/{boardId}/columns/{columnId}`                 | `boards:update` | Muda o `name` da coluna, com `If-Match` da coluna                                                                                                                    |
| `DELETE /v1/workspaces/{workspaceId}/boards/{boardId}/columns/{columnId}`                | `boards:update` | Remove a coluna sem cartões, com `If-Match` da coluna; `204`                                                                                                         |
| `POST /v1/workspaces/{workspaceId}/boards/{boardId}/columns/{columnId}/moves`            | `boards:update` | Muda a coluna de lugar (`index`, contado sem ela)                                                                                                                    |
| `PUT /v1/workspaces/{workspaceId}/boards/{boardId}/columns/{columnId}/wip-limit`         | `boards:update` | Põe o limite de cartões (`limit` e `strict`)                                                                                                                         |
| `DELETE /v1/workspaces/{workspaceId}/boards/{boardId}/columns/{columnId}/wip-limit`      | `boards:update` | Tira o limite de cartões                                                                                                                                             |
| `POST /v1/workspaces/{workspaceId}/boards/{boardId}/columns/{columnId}/lock` e `/unlock` | `boards:update` | Trava e destrava a coluna                                                                                                                                            |
| `POST /v1/workspaces/{workspaceId}/boards/{boardId}/columns/{columnId}/hide` e `/show`   | `boards:update` | Oculta a coluna e a mostra de novo                                                                                                                                   |
| `GET /v1/workspaces/{workspaceId}/boards/{boardId}/cards`                                | `boards:read`   | Página dos cartões de uma coluna (`columnId`, obrigatório), na ordem dela, de 20 em 20 (`items` e `nextCursor`); `query` filtra pelas palavras do título e do código |
| `POST /v1/workspaces/{workspaceId}/boards/{boardId}/cards`                               | `boards:update` | Cria o cartão no fim da coluna (`columnId`, `title` e, opcional, `description`), com o número seguinte do quadro; `201` com a revisão no `ETag`                      |
| `GET /v1/workspaces/{workspaceId}/cards/{cardId}`                                        | `boards:read`   | O cartão, com o código (`QD-12`) pelo prefixo atual do quadro e a revisão no `ETag`                                                                                  |
| `PATCH /v1/workspaces/{workspaceId}/cards/{cardId}`                                      | `boards:update` | Muda `title` ou `description` (`null` tira a descrição), com `If-Match` do cartão                                                                                    |
| `POST /v1/workspaces/{workspaceId}/cards/{cardId}/moves`                                 | `boards:update` | Move o cartão para a coluna `columnId`, logo antes do cartão `beforeCardId` dela ou, sem ele, no fim; `If-Match` opcional; `200` com o cartão e a revisão no `ETag`  |

Toda rota `/v1` exige o access token (`Bearer`), validado pelo `quarkus-oidc` com o emissor, as chaves e os claims exigidos lidos da configuração ([ADR 0033](../../../docs/adr/0033-isolamento-por-workspace-e-autorizacao-nos-servicos.md)); sem ele, `401`.

- **Permissão**: a cada pedido, o serviço consulta o `GET /me` do `access` com o `Bearer` da pessoa (prazo de 1 s para conectar e 2 s para responder, resposta guardada só durante o pedido) e confere a permissão do workspace da rota antes de tocar no dado. Quem não participa do workspace não tem permissão nenhuma: `403`. Se o `access` não responde, `500`, sem efeito.
- **Workspace**: o quadro de outro workspace responde `404`, sem revelar que existe.
- **Revisão**: o `ETag` leva a revisão do quadro (`"3"`); `PATCH` e `DELETE` exigem o `If-Match` com ela (sem ele, `400`), e a revisão velha responde `412`. Nas rotas de comando de política (coluna de conclusão, regras, lugar, limite, trava e visibilidade) o `If-Match` é opcional: quando vem, é conferido; sem ele, o comando vale sobre o estado atual, e o serviço tenta de novo até 3 vezes se outro pedido gravar antes. Comando sem efeito (travar a coluna já travada) responde `200` sem gravar. O corpo traz a mesma revisão em `revision`.
- **Idempotência** ([ADR 0032](../../../docs/adr/0032-outbox-eventos-e-idempotencia.md)): todo pedido de escrita exige `Idempotency-Key`, de 1 a 128 caracteres ASCII visíveis (sem ela, `400`). A chave vale por pessoa e workspace por 24 horas: o mesmo pedido (método, caminho e corpo) com a mesma chave recebe de novo a resposta do primeiro, sem gravar nada; outro pedido com a mesma chave responde `409 idempotency_key_reused`.
- **Fatos** ([ADR 0037](../../../docs/adr/0037-modelo-de-dominio-do-board.md)): cada comando que muda algo grava, na mesma transação, um evento de outbox por fato (como `column.locked.v1`), com o autor, o instante e o `requestId` como correlação, e, para o fato de cartão, um item no histórico do cartão.
- **Nome**: único no workspace, sem contar espaços nas pontas, maiúsculas e acentos, como o painel compara; até 80 caracteres. O repetido responde `409 conflict`.
- **Campo ausente**: no `PATCH`, o campo ausente fica como está; regras, coluna de conclusão, lugar, limite, trava e visibilidade mudam só pelas rotas de comando, e o `PATCH` ignora esses campos.
- **Colunas**: cada coluna tem a própria revisão (`ETag` e `If-Match` nos comandos dela). A coluna com cartões não sai (`409 column_has_cards`), e o limite abaixo dos cartões que ela já tem é recusado (`409 column_wip_below_occupancy`). Respondem `409 conflict`: ocultar a última coluna visível, remover a última coluna do quadro, remover a coluna de conclusão e pôr limite nela (a coluna de conclusão nunca usa limite). A coluna de conclusão precisa ser do quadro; outra responde `400`.
- **Cartões**: o título tem até 200 caracteres, e a descrição, até 10.000. A coluna travada recusa o cartão novo (`409 column_locked`), e a de limite rígido cheia também (`409 column_wip_limit`); a de limite flexível aceita. Se outro pedido muda o quadro ou a coluna durante a criação, o serviço lê de novo e tenta outra vez, até 3 vezes, e depois responde `409 conflict`. A coluna precisa ser do quadro (outra responde `400`); na lista, a coluna que não é do quadro dá a página vazia.
- **Movimento**: a coluna travada recusa o cartão que entra, que sai ou que muda de lugar nela (`409 column_locked`). Noutra coluna, a de limite rígido cheia recusa (`409 column_wip_limit`, com a coluna, a ocupação e o limite na mensagem), e a de limite flexível aceita, com o fato do limite excedido. O cartão de referência precisa estar na coluna de destino, e a coluna, ser do quadro do cartão (senão, `400`). O cartão que já está no lugar pedido fica como está, sem gravação. Se outro pedido muda o cartão, as colunas ou os vizinhos durante o movimento, o serviço lê de novo e tenta outra vez, até 3 vezes, e depois responde `409 conflict`; a revisão do `If-Match` que não bate responde `412`. As barreiras de conclusão (`doneWaitsBlockers` e `parentWaitsChildren`) ainda não valem.
- **Busca**: cada palavra de `query` precisa estar no título ou no código, sem contar acentos e maiúsculas, como na busca do painel; até 200 caracteres. A busca lê no máximo 10 páginas da coluna por pedido, e por isso a página pode vir incompleta, ou vazia, e ainda ter `nextCursor`.
- **Regras**: os nomes do painel: `parentWaitsChildren`, `parentFollowsChildren`, `doneWaitsProcess`, `processEndMovesCard`, `doneWaitsBlockers` e `childInherits`.

## Erros

O corpo comum dos serviços (`AGENTS.md` de `apps/backend`), `{"error":{"code","message","requestId"}}` com `fields` só em `invalid_input`, é escrito pela lib [`rest-errors`](../../../packages/rest-errors/README.md) ([ADR 0034](../../../docs/adr/0034-lib-java-do-corpo-de-erro-http.md)). O `ErrorMapper` do serviço só traduz os `code` do núcleo (`BoardError`): `invalid_input` (400), `forbidden` (403), `not_found` (404), `precondition_failed` (412, revisão velha no `If-Match`) e, com 409, `conflict`, `column_wip_limit`, `column_locked`, `column_has_cards`, `column_wip_below_occupancy`, `board_has_cards` e `idempotency_key_reused`. O `column_wip_limit` leva em `details()` a coluna, a ocupação e o limite. A entrada inválida e a falha inesperada ficam com a lib; a falha inesperada vira `internal` (500) e vai para o log uma vez. O `401` vem do `quarkus-oidc`, sem corpo, como no `access`.

## Contrato

O OpenAPI é gerado das rotas e versionado em `openapi/openapi.yaml` ([ADR 0031](../../../docs/adr/0031-contratos-entre-linguagens.md)); o `openapi.json` sai junto e fica fora do git. Só o build grava o contrato (`pnpm nx build board`); os testes não gravam, porque o gerariam com o emissor de teste.

## Configuração

| Variável              | Para quê                                         |
| --------------------- | ------------------------------------------------ |
| `BOARD_OIDC_URL`      | Endereço pelo qual o serviço alcança o emissor   |
| `BOARD_JWT_ISSUER`    | Emissor esperado no `iss` do token               |
| `BOARD_JWT_CLIENT_ID` | `client_id` exigido no token                     |
| `BOARD_TABLE_NAME`    | Tabela do serviço (SSM `board/table/name`)       |
| `BOARD_ACCESS_URL`    | Endereço do `access` (SSM `access/api/base-url`) |
| `AWS_ENDPOINT_URL`    | Endpoint do Floci; sem valor na AWS              |
| `LOG_LEVEL`           | Nível do log (padrão `INFO`)                     |

O `serverless.yml` lê os valores do SSM; no Floci, o endereço do `access` é montado com o id da API dele e o nome que o DNS do Floci resolve, e por isso o `access` é implantado antes do `board`. A role da função tem `GetItem`, `PutItem`, `UpdateItem`, `DeleteItem` e `Query` na tabela e nos índices.

## Estrutura

São dois projetos Gradle, que viram dois projetos do Nx, com os pacotes da rule `services-java` de `apps/backend`:

- `board-core` (`core/`): o domínio e os casos de uso, sem Quarkus no classpath. O erro do serviço, `BoardError`, com `code` estável, fica na raiz do núcleo; as camadas `domain/model`, `domain/port/out` e `application/service` ficam direto no pacote do núcleo (`dev.playground.board.core`). O `domain/model` tem o quadro (`Board`, com `BoardRules` e `CodePrefix`), a coluna (`Column`, agregado próprio com `WipLimit` rígido ou flexível, oculta, travada, a ocupação e o fim dos cartões), o cartão (`Card`) e a busca de cartões (`CardSearch`), o tipo de cartão (`CardType`), a `Revision` conferida contra o `If-Match` e as permissões da pessoa no workspace (`WorkspaceGrants`). A posição do cartão é o value object `Position`, por índice fracionário, que porta o algoritmo de referência [rocicorp/fractional-indexing](https://github.com/rocicorp/fractional-indexing) (CC0) sem dependência nova. O `domain/port/out` tem as portas `Boards`, `Columns`, `Cards` e `Grants`, em `Uni` do Mutiny ([ADR 0022](../../../docs/adr/0022-mutiny-no-nucleo-dos-servicos-java.md)). Os fatos de domínio (`DomainFact`, com `BoardFact`, `ColumnFact` e `CardFact`) levam a ocorrência (`Occurrence`: workspace, agregado, autor e instante), e os agregados devolvem o estado novo com os fatos em `Change`; o comando leva o autor e a chave em `CommandContext` ([ADR 0037](../../../docs/adr/0037-modelo-de-dominio-do-board.md)). O `application/service` tem um caso de uso por intenção: dos quadros (`CreateBoard`, `ListBoards`, `ViewBoard`, `EditBoard`, `ChooseDoneColumn`, `ClearDoneColumn`, `EnableBoardRule`, `DisableBoardRule` e `DeleteBoard`), das colunas (`AddColumn`, `EditColumn`, `RepositionColumn`, `SetWipLimit`, `RemoveWipLimit`, `LockColumn`, `UnlockColumn`, `HideColumn`, `ShowColumn` e `RemoveColumn`) e dos cartões (`CreateCard`, `EditCard`, `MoveCard`, `ViewCard` e `ListCards`, que devolvem o cartão com o código em `CardView`); as regras que olham mais de uma coluna ficam em `BoardColumns`, e as do movimento, em `CardMove` (o cartão, as colunas e os vizinhos de um movimento) e `Slot` (onde o cartão entra, com a redistribuição dos vizinhos quando não há chave livre), no `domain/model`.
- `board` (`src/`): a aplicação Quarkus. As rotas, a tradução de erro e o `Commands`, que confere o recibo da chave de idempotência antes do caso de uso, ficam em `adapters/in/rest`; os adaptadores do DynamoDB (`DynamoBoards`, `DynamoColumns`, `DynamoCards`, `DynamoReceipts` e os itens da tabela) e o `CommandRecords`, o ponto único que junta recibo, outbox e histórico à transação de cada comando, em `adapters/out/persistence`; a consulta ao `access` (`AccessClient`, do REST Client do Quarkus, e `AccessGrants`, a porta `Grants`), em `adapters/out/rest`; a configuração e a raiz de composição (`UseCases`), em `config`.

Os logs saem em JSON no stdout, com o nível de `LOG_LEVEL`.

## Dados

Desenho da tabela do serviço. Ela é criada pelo Terraform na camada de dados (`infra-local-data`), e o serviço a lê pelo SSM (`board/table/name`, `board/table/arn` e `board/table/stream-arn`). Hoje o serviço grava o quadro, o nome reservado, as colunas, os cartões, o recibo de idempotência, a outbox e o histórico do cartão; os demais itens chegam com as capacidades que os usam. Toda chave começa pelo workspace ([ADR 0033](../../../docs/adr/0033-isolamento-por-workspace-e-autorizacao-nos-servicos.md)); `<ws>` é o id dele.

| Item             | `pk`                                  | `sk`                             | `gsi1pk`                                    | `gsi1sk`             | `gsi2pk`         | `gsi2sk`           |
| ---------------- | ------------------------------------- | -------------------------------- | ------------------------------------------- | -------------------- | ---------------- | ------------------ |
| Quadro           | `WS#<ws>#BOARD#<id>`                  | `BOARD`                          |                                             |                      | `WS#<ws>#BOARDS` | `NAME#<nome>#<id>` |
| Nome do quadro   | `WS#<ws>#BOARDNAME#<nome>`            | `NAME`                           |                                             |                      |                  |                    |
| Coluna           | `WS#<ws>#BOARD#<id>`                  | `COLUMN#<columnId>`              |                                             |                      |                  |                    |
| Tipo de cartão   | `WS#<ws>#BOARD#<id>`                  | `TYPE#<typeId>`                  |                                             |                      |                  |                    |
| Cartão           | `WS#<ws>#CARD#<id>`                   | `CARD`                           | `WS#<ws>#BOARD#<boardId>#COLUMN#<columnId>` | `<posição>#<id>`     |                  |                    |
| Cartão arquivado | `WS#<ws>#CARD#<id>`                   | `CARD`                           | `WS#<ws>#BOARD#<boardId>#ARCHIVE`           | `<arquivadoEm>#<id>` |                  |                    |
| Filho            | `WS#<ws>#CARD#<paiId>`                | `CHILD#<id>`                     |                                             |                      |                  |                    |
| Relação          | `WS#<ws>#CARD#<id>`                   | `RELATION#<outroCardId>`         |                                             |                      |                  |                    |
| Comentário       | `WS#<ws>#CARD#<id>`                   | `COMMENT#<criadoEm>#<commentId>` |                                             |                      |                  |                    |
| Anexo            | `WS#<ws>#CARD#<id>`                   | `ATTACHMENT#<attachmentId>`      |                                             |                      |                  |                    |
| Atividade        | `WS#<ws>#CARD#<id>`                   | `ACTIVITY#<instante>#<eventId>`  |                                             |                      |                  |                    |
| Idempotência     | `WS#<ws>#IDEMPOTENCY#<autor>#<chave>` | `RECEIPT`                        |                                             |                      |                  |                    |
| Outbox           | `WS#<ws>#OUTBOX#<eventId>`            | `EVENT`                          |                                             |                      |                  |                    |

- **Partição do quadro**: o quadro, as colunas e os tipos de cartão ficam juntos, e a leitura de um quadro é uma `Query` só. O item `BOARD` guarda nome, prefixo do código, regras, etiquetas, `nextNumber`, `cardCount`, `revision` e o campo de transição `legacyBindings`. A coluna guarda nome, ordem, limite de WIP e se ele é rígido, se está oculta ou travada, `occupancy` e `revision`. O tipo guarda nome, cor e os campos, no recorte de JSON Schema do [ADR 0035](../../../docs/adr/0035-campos-por-tipo-de-cartao-como-recorte-de-json-schema.md).
- **Partição do cartão**: cada cartão tem a sua, e o que cresce sem limite (filhos, relações, comentários, anexos e atividade) fica em itens separados. O item `CARD` guarda `boardId`, coluna, posição, título, descrição, tipo e valores dos campos, etiquetas, prazo, checklist, responsável (ID interno da pessoa), pai, `blockedBy`, os contadores `children` e `childrenDone`, `revision` e os campos de transição `legacyProcess` e `legacyStepOf`, estes com teto de tamanho, para o item ficar longe dos 400 KB do DynamoDB. O conteúdo do anexo fica no S3 ([ADR 0036](../../../docs/adr/0036-anexos-do-cartao-no-s3-pelo-bff.md)); o item `ATTACHMENT` guarda nome, tipo, tamanho e a chave no bucket.
- **`gsi1`**: os cartões de uma coluna, em ordem de posição, com o id desempatando. A posição é uma chave de índice fracionário, que ordena como texto. O arquivo é outra entrada do mesmo índice, em ordem de arquivamento, e o cartão arquivado guarda a coluna de onde saiu, para voltar a ela. O `cursor` da lista é o `gsi1sk` do último cartão. A busca (`query=`) filtra pelo texto normalizado do título e do código na mesma consulta, página por página, até completar a resposta ou somar 10 leituras, como a busca de pessoas do `access`.
- **`gsi2`**: os quadros do workspace, pelo nome comparável (sem espaços nas pontas, sem acentos e em minúsculas), com o id desempatando, como o `gsi1` do `access`.
- **Nome do quadro**: o item `NAME` guarda o id do quadro que reservou o nome comparável, e é o que garante o nome único, porque o índice só se atualiza depois da escrita. Criar grava o quadro e o nome numa transação, cada um com a condição de ainda não existir; renomear atualiza o quadro, com a condição da revisão, apaga o nome antigo e grava o novo, na mesma transação; excluir apaga o quadro, o nome e o que está na partição dele. O motivo do cancelamento diz qual condição falhou: a do quadro vira `412`, a do nome, `409 conflict`.
- **Configuração do quadro**: a gravação atualiza só os atributos de configuração (nome, prefixo, regras, coluna de conclusão e o `gsi2sk`), com a expressão montada pelo serviço (`SET` e, quando o quadro fica sem coluna de conclusão, `REMOVE`), e não reescreve o item: `nextNumber` e `cardCount` mudam só na transação que cria ou remove cartões.
- **Coluna**: a ordem é a `position`, uma chave de índice fracionário como a do cartão; mudar uma coluna de lugar grava só ela. A coluna é gravada inteira, com a condição da revisão lida, sem perder a ocupação, porque o movimento de cartões também troca a revisão da coluna. A remoção tem a condição da revisão e de `occupancy` zero. Sem limite, `wipMax` e `wipStrict` ficam fora do item. A coluna guarda também `cardsEnd`, a maior posição que já deu a um cartão no fim dela: o cartão novo entra depois dela, mesmo que o último já tenha saído, e dois cartões nunca recebem a mesma posição, sem depender do índice, que só se atualiza depois da escrita.
- Os índices são atualizados logo depois da escrita, e não junto dela: um cartão recém-movido pode levar um instante para aparecer na coluna nova. Nenhuma recusa (WIP, revisão, regras) lê índice; todas leem itens pela chave, com leitura forte.
- **Movimento**: uma `TransactWriteItems` grava, pelo mesmo ponto das outras escritas (recibo, outbox e histórico), o cartão inteiro, com a condição da revisão lida; as colunas que mudaram, inteiras e com a condição da revisão lida (noutra coluna, a de origem com `occupancy` menos 1 e a de destino com `occupancy` mais 1; na mesma coluna, só quando o cartão vai para o fim e o `cardsEnd` avança); e, quando não há chave livre entre dois cartões, até 20 vizinhos reposicionados com o `Position.spread`, cada um inteiro e com a condição da revisão lida ([ADR 0037](../../../docs/adr/0037-modelo-de-dominio-do-board.md)). O limite da coluna é conferido no núcleo sobre a coluna lida, e a condição da revisão dela garante que nenhum outro movimento entrou no meio. A posição sai do cartão de referência e do anterior a ele, lidos do `gsi1`; sem referência, vem depois do `cardsEnd` da coluna. A regra `parentFollowsChildren` não entra nessa transação: é uma política que lê o fato do movimento e move o pai depois, num comando próprio. O limite é de 100 ações e 4 MB por transação.
- **Criar cartão**: o número do código (`QD-12`) é o `nextNumber` do quadro, gravado na mesma transação com a condição de que ainda tenha o valor lido; na disputa, a transação falha, e o caso de uso lê de novo e tenta outra vez, até 3 vezes. A mesma transação soma 1 em `cardCount` (com `ADD`, sem tocar na revisão nem na configuração do quadro), grava a coluna inteira com a condição da revisão lida (mais 1 em `occupancy`, o `cardsEnd` novo e a revisão seguinte) e, quando há pai, em `children` do pai, e grava o item `CHILD#`.
- **Contadores**: `occupancy` (cartões não arquivados da coluna) e `cardCount` (todos os cartões do quadro, inclusive os arquivados) sustentam `column_has_cards`, `column_wip_below_occupancy` e `board_has_cards` sem contar cartões. `children` e `childrenDone` sustentam a regra `parentWaitsChildren` e o progresso dos filhos na tela.
- **Relação** ([ADR 0020](../../../docs/adr/0020-relacao-entre-cards-de-quadros-diferentes.md)): os dois itens `RELATION#`, um em cada ponta, entram na mesma transação.
- **Revisão**: quadro, coluna e cartão têm `revision`, que vira o `ETag` e é conferida pela condição da gravação; a gravação sobre revisão velha responde `412`.
- **Idempotência** ([ADR 0032](../../../docs/adr/0032-outbox-eventos-e-idempotencia.md)): a chave vale por autor, a pessoa (o ID interno, da porta `Grants`) ou `system` no comando de uma política, para o recibo de uma pessoa nunca voltar para outra. O item `RECEIPT` guarda o hash do pedido (SHA-256 do método, do caminho e do corpo), o desfecho (`CREATED`, `CHANGED` ou `DELETED`) e a imagem do item que o comando gravou, sem ela quando o comando apagou o recurso; entra na transação da mudança, depois dos itens do agregado, com a condição de ainda não existir ou já ter expirado, e expira em 24 horas. Antes do caso de uso, o recurso lê o recibo: com o mesmo hash, desenha de novo a resposta a partir da imagem (o código do cartão pelo prefixo atual do quadro), sem gravar; com outro hash, `409 idempotency_key_reused`. Se dois pedidos com a mesma chave chegam juntos, o que perde a transação pela condição do recibo lê o recibo do que ganhou e responde do mesmo jeito.
- **Outbox** ([ADR 0032](../../../docs/adr/0032-outbox-eventos-e-idempotencia.md), [ADR 0037](../../../docs/adr/0037-modelo-de-dominio-do-board.md)): cada fato do comando vira um item `EVENT`, na partição própria do evento, fora da do agregado, que a exclusão do quadro apaga inteira. Ele leva o envelope (`eventId`, `type` como `card.created.v1`, `workspaceId`, `aggregateId`, `aggregateVersion` com a revisão nova, `correlationId` com o `requestId`, `causationId` com a chave de idempotência, `origin` igual a `board` e `occurredAt`) e o corpo com os campos do fato em JSON, entra na transação da mudança e expira em 7 dias. O publicador lê o stream da tabela (`NEW_AND_OLD_IMAGES`) e chega com o primeiro consumidor dos eventos do `board`, junto com a varredura de pendentes e o índice dela.
- **Histórico** ([ADR 0037](../../../docs/adr/0037-modelo-de-dominio-do-board.md)): cada fato de cartão grava também um item `ACTIVITY#<instante>#<eventId>` na partição do cartão, na mesma transação, com o autor, o instante, o `type`, o corpo do fato e o `correlationId`, sem expiração. O instante vai com largura fixa (nove casas de fração), para a chave ordenar como texto na ordem do tempo.
- **Expiração**: o TTL do DynamoDB lê `expiresAt`, em segundos desde 1970 (Unix epoch). Só a idempotência e a outbox o usam.

## Adapter de runtime

O runtime é escolhido no build, com `-Pruntime=`:

| Valor             | Artefato                            |
| ----------------- | ----------------------------------- |
| `lambda` (padrão) | `build/function.zip`                |
| `container`       | `build/quarkus-app/quarkus-run.jar` |

```bash
./gradlew :board:quarkusBuild -Pruntime=container
PORT=8080 java -jar apps/backend/board/build/quarkus-app/quarkus-run.jar
curl -i localhost:8080/health
```

## Comandos

```bash
pnpm nx run-many -t test -p board board-core
pnpm nx run-many -t spotlessCheck -p board board-core
pnpm nx build board     # zip JVM, para o Floci
pnpm nx deploy board    # deploy no Floci
pnpm nx smoke board     # health, 401 sem token e 200 com token de verdade, no Floci
```

O `build` usa a configuration `floci` (JVM, `java21`) por padrão e o build nativo nos stages `dev`, `homolog` e `prod`.

## Dependências

Cada projeto tem o próprio lock (`gradle.lockfile`), e o modo container tem o `gradle-container.lockfile`. Depois de mudar uma dependência:

```bash
./gradlew :board:resolveAndLockAll :board-core:resolveAndLockAll --write-locks
./gradlew -Pruntime=container :board:resolveAndLockAll --write-locks
```
