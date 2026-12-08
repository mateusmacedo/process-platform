# ADR 0038: Relação entre cartões gravada nas duas pontas numa transação

- **Status**: Aceito
- **Data**: 2026-12-06

## Contexto

O [ADR 0020](./0020-relacao-entre-cards-de-quadros-diferentes.md) pôs a relação entre cartões de quadros diferentes nos dois cartões, mas o painel grava um documento de quadro por chamada: a outra ponta é gravada primeiro, a do quadro aberto depois, e uma falha no meio deixa a relação de um lado só. Cada ponta guarda uma cópia do código, do título e do nome do quadro da outra, que fica velha quando o cartão relacionado muda. O gatilho de revisão do ADR 0020 era um backend que grave os dois quadros numa transação.

O serviço `board` grava cada cartão no próprio item, na tabela do serviço, e o [ADR 0037](./0037-modelo-de-dominio-do-board.md) já lista "ligar e desligar uma relação" entre as transações com mais de um agregado, com o recibo da chave de idempotência, a outbox e o histórico pelo mesmo ponto das outras escritas. A regra que o painel aplicava (`relations.ts`, com a gravação da outra ponta pelo navegador, que saiu) é uma só relação, simétrica e sem tipo, entre cartões de quadros diferentes do mesmo workspace; repetir a relação não muda nada, e desfazer a que não existe também não; a cópia do cartão não leva as relações, e arquivar não as tira.

## Decisão

- **As duas pontas, numa transação**: a relação fica na lista `relations` de cada cartão (atributo `relatedTo` do item `CARD`), sem item próprio. Relacionar e desfazer são comandos sobre o cartão da rota, `PUT` e `DELETE /v1/workspaces/{workspaceId}/cards/{cardId}/relations/{relatedCardId}`, e gravam numa `TransactWriteItems` os dois cartões inteiros, cada um com a condição da revisão lida, com o fato de cada ponta (`card.relation-added.v1` ou `card.relation-removed.v1`), o histórico dos dois cartões, o recibo e a outbox. Cada fato leva no envelope a revisão nova do próprio cartão. São 7 ações, abaixo das 100 do DynamoDB.
- **Comando de política** (ADR 0037): `Idempotency-Key` obrigatória, `If-Match` opcional e conferido contra o cartão da rota, até 3 tentativas quando uma das pontas muda entre a leitura e a escrita. Repetir a relação ou desfazer a que não existe responde `200` sem gravar.
- **Regras**, no `RelationChange` do núcleo (`relateTo` e `unrelateFrom`, aplicadas a cada ponta, um cartão do agregado `Card`): a outra ponta é um cartão de outro quadro do mesmo workspace; o próprio cartão, o do mesmo quadro e o que não existe respondem `400`. O cartão arquivado não ganha relação (`409`, em qualquer das pontas), e cada cartão tem até 50 relações (`409` no seguinte, com o título do cartão cheio). Desfazer vale também com a outra ponta arquivada, que perde a relação junto, com o fato no histórico dela; o comando sobre o cartão arquivado da rota responde `409`, como todo comando dele.
- **Workspace**: a chave de todo item começa pelo workspace da rota ([ADR 0033](./0033-isolamento-por-workspace-e-autorizacao-nos-servicos.md)), e o cartão de outro workspace é lido como inexistente: a relação entre workspaces não existe, e o pedido responde `400`, sem revelar o cartão.
- **Permissão**: `boards:update` no workspace, que vale para todos os quadros dele (`WorkspaceGrants`); a checagem única cobre as duas pontas.
- **Leitura**: a resposta do cartão traz `relatedCardIds`, os ids da outra ponta, na ordem em que entraram. `GET .../cards/{cardId}/relations` (`boards:read`) devolve cada outra ponta como está agora: o código pelo prefixo atual do quadro dela, o título, o quadro, com o nome, e se está arquivada. A relação não guarda cópias; o fato guarda o código, o título e o quadro do momento, para o histórico.
- **Arquivar, restaurar, copiar e excluir**: arquivar e restaurar mantêm as relações nas duas pontas; a cópia nasce sem relações; o quadro só é excluído sem cartões, e por isso nenhuma relação aponta para um cartão excluído.
- **Sem tipo de relação**: uma relação só, simétrica, como no painel. Um tipo entra como acréscimo, num campo opcional, quando houver um caso que o peça.

Alternativas que ficaram de fora:

- **Itens `RELATION#` na partição de cada cartão, com a contagem no cartão**: guardariam dados por relação, mas a leitura do cartão pediria uma consulta a mais, e a transação, dois itens a mais, sem dado por relação que alguém precise hoje.
- **Cópia do código, do título e do nome do quadro na relação**, como no ADR 0020: a tela leria sem ir à outra ponta, mas mostraria dados velhos.
- **O painel lendo cada cartão da outra ponta**: um pedido por relação, cada um com a consulta de permissão ao `access`.
- **Recusar desfazer a relação com um cartão arquivado**: manteria o arquivado intocado, mas obrigaria a restaurá-lo só para desfazer a relação.

## Consequências

- **Ganhos**: a relação existe nas duas pontas ou em nenhuma; o histórico dos dois cartões a registra; a tela mostra a outra ponta como ela está.
- **Custos e riscos**: relacionar muda a revisão das duas pontas, e o `PATCH` da outra ponta com a revisão anterior responde `412`; a lista das relações lê até 50 cartões e os quadros deles, quatro leituras por vez; a relação com um cartão arquivado continua até alguém desfazê-la.
- **Gatilho de revisão**: tipos de relação (bloqueio entre quadros, por exemplo); exclusão de cartão, que passaria a tirar as pontas nos cartões relacionados; permissão por quadro, que exigiria conferir as duas pontas; ou a leitura da lista pesar na latência medida.
