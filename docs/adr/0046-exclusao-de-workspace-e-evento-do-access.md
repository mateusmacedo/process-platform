# ADR 0046: Exclusão de workspace e o evento do `access`

- **Status**: Aceito
- **Data**: 2026-12-17

## Contexto

O painel ganhou a exclusão de workspace (`DELETE /workspaces/{id}` do `access`, com a permissão `workspace:manage`). Um workspace pode ter dados nos quatro serviços de quadros e processos (`board`, `process`, `run` e `task`, [ADR 0030](./0030-fronteira-dos-servicos-de-quadros-e-processos.md)), e cada um deles consulta o `access` a cada comando pela porta `Grants` ([ADR 0033](./0033-isolamento-por-workspace-e-autorizacao-nos-servicos.md)): um workspace que o `access` dá como inexistente fica fechado nos quatro na hora, sem consumidor nenhum.

O que a consulta não fecha é o que roda sem pessoa: a execução aberta continua no motor, com temporizadores, tarefas que nascem e conectores que chamam sistemas de fora. Parar a execução é uma operação no `run`, e operação entre serviços só vai por mensagem, gravada na mesma transação da mudança ([ADR 0024](./0024-consulta-entre-servicos-e-operacoes-por-mensagem.md), [ADR 0032](./0032-outbox-eventos-e-idempotencia.md)). Até aqui, o `access` não publicava nada: não tinha outbox, stream nem publicador.

Excluir só o workspace vazio exigiria o `access` consultar os quatro serviços, que já o consultam, e o ADR 0024 proíbe consulta em ciclo.

## Decisão

- **Exclusão lógica no `access`**: o item do workspace ganha `deleted` e sai do índice das listas; o repositório trata o workspace excluído como inexistente em todas as leituras. Papéis, membros e agrupamentos do diretório ficam intactos, e os dados dos quatro serviços ficam retidos, sem expurgo, fechados pela consulta ao `access`.
- **O `access` publica pela outbox**: a exclusão grava, na mesma `TransactWriteItems`, o workspace marcado (com a conferência de versão do cliente do DynamoDB, que transforma a leitura velha em `409`) e o item de outbox do evento `workspace.deleted.v1`, na forma da lib `outbox`. O núcleo conhece só o fato (`WorkspaceDeleted`: o workspace, a pessoa que excluiu, o instante e o pedido); o tipo, o `eventId` e o envelope ficam no adaptador de persistência.
- **O evento**: `workspace.deleted.v1`, com esquema em `packages/contracts` ([ADR 0031](./0031-contratos-entre-linguagens.md)) e o envelope do ADR 0032. `aggregateId` e `workspaceId` são o workspace, `aggregateVersion` é a versão dele depois da exclusão, `actor` é o ID interno da pessoa, `origin` é `access`, e a correlação e a causa são o `requestId` do pedido de exclusão, porque a rota não usa `Idempotency-Key`. O corpo leva `workspaceId` e `deletedBy`.
- **O publicador**: a aplicação de gatilhos não HTTP `access-consumer` (`apps/backend/access/consumer`, gerada pelo `service-java --type=dynamodb-stream`), com as funções `publisher` e `sweep` da lib `outbox`, como as do `board`, do `run` e do `task` ([ADR 0040](./0040-topologia-de-mensagens-da-execucao.md)). A tabela do `access` ganha stream, o índice esparso `gsi3` da outbox pendente e a TTL em `expiresAt`; o ARN do stream sai no SSM em `access/table/stream-arn`.
- **A entrega**: uma regra do barramento de domínio para o tipo `workspace.deleted.v1`, com destino na `run-inbox`, a fila de entrada que o worker do `run` já lê e roteia por tipo, e não numa fila nova (ADR 0040: uma fila de entrada por aplicação consumidora). Barramento, regra, fila e tabela são do Terraform em L2; as funções e a fila de falhas do gatilho são do `serverless.yml` do `access-consumer` ([ADR 0004](./0004-serverless-e-terraform.md)).
- **O consumo**: só o `run` consome. Ele cancela as execuções abertas do workspace, e o cancelamento não volta atrás. A rota `WorkspaceDeletedRoute` do worker chama o `CancelWorkspaceRuns` do `run-core`, que põe as execuções ativas e pausadas em cancelamento em nome do sistema, sem passar pelo `Grants`, e o pedido segue ao motor pelo mesmo caminho do cancelamento da API. `board`, `process` e `task` não consomem, porque a consulta ao `access` já fecha os dados deles.

Alternativas que ficaram de fora:

- Um consumidor em cada um dos quatro serviços, arquivando os dados do workspace: quatro filas, regras e deduplicações para um arquivamento que não muda nada que se veja, porque a consulta já fecha o workspace.
- Só permitir excluir o workspace vazio: consulta em ciclo do `access` aos quatro serviços, contra o ADR 0024.
- Exclusão lógica sem evento: as execuções abertas seguiriam criando tarefas e chamando conectores num workspace excluído.
- Uma fila própria para o evento no `run`: o worker já roteia a `run-inbox` por tipo, e a fila por tipo é gatilho de revisão do ADR 0040, só quando um tipo pedir concorrência ou retenção próprias.
- Publicar direto do `access`, sem outbox: perde a garantia do ADR 0032 de que a exclusão e o evento saem juntos.

## Consequências

- **Ganhos**: a exclusão vale na hora em todos os serviços (pela consulta) e para o que roda sem pessoa (pelo evento), com um consumidor só; o `access` usa o mesmo caminho de publicação dos outros serviços, e o evento já existe para quem precisar dele depois.
- **Custos e riscos**: uma aplicação a mais (`access-consumer`) e o stream na tabela do `access`; os dados do workspace excluído ficam guardados sem prazo, e o `GET /me` continua lendo os vínculos dos workspaces excluídos para descartá-los; o cancelamento das execuções não se desfaz, e a tela avisa antes de excluir. Enquanto o worker do `run` não tiver a rota do tipo, a mensagem que chega à `run-inbox` volta à fila e acaba na DLQ: a regra e a rota entram juntas.
- **Gatilho de revisão**: uma política de retenção que peça o expurgo dos dados do workspace excluído; um serviço que ganhe efeito autônomo por workspace (como as automações do `board`), que passa a consumir o mesmo evento; ou o pedido de restaurar um workspace excluído.
