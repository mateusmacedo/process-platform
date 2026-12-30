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
- **A entrega**: uma regra do barramento de domínio para o tipo `workspace.deleted.v1`, com destino na fila de entrada de cada aplicação que faz algo sozinha pelo workspace: `run-inbox`, `board-inbox` e `integration-inbox`. São as filas que elas já leem e roteiam por tipo, e não filas novas (ADR 0040: uma fila de entrada por aplicação consumidora). Barramento, regra, fila e tabela são do Terraform em L2; as funções e a fila de falhas do gatilho são do `serverless.yml` do `access-consumer` ([ADR 0004](./0004-serverless-e-terraform.md)).
- **Quem consome**: só o serviço que age pelo workspace sem o pedido de uma pessoa.
  - O `run` cancela as execuções abertas, e o cancelamento não volta atrás. A rota `WorkspaceDeletedRoute` do worker chama o `CancelWorkspaceRuns` do `run-core`, que põe as execuções ativas e pausadas em cancelamento em nome do sistema, sem passar pelo `Grants`, e o pedido segue ao motor pelo mesmo caminho do cancelamento da API. Retira também as assinaturas de início e leva a migração em aberto a um estado final.
  - O `board` desliga as automações agendadas.
  - O `integration` desliga as integrações de entrada e os webhooks e apaga no provedor de identidade a credencial de máquina de cada integração. A credencial só conta como apagada quando o provedor confirma que o pool existe e o client não.
  - `process` e `task` não consomem: não têm efeito sem pessoa, e a consulta ao `access` já fecha os dados deles.
- **A marca de encerramento**: ao consumir o evento, cada um dos três grava na própria tabela, antes de qualquer outro passo, que o workspace foi encerrado. A marca torna o evento repetível e resolve a ordem trocada: a mensagem que chega depois dela é recusada. Criar, alterar ou religar integração, webhook ou automação, e criar execução (à mão, filha, por assinatura ou por migração) ou card, exige, na mesma transação, que ela não exista. Por isso o pedido em voo na hora da exclusão ou entra antes da marca, e o encerramento o encontra, ou é recusado. A gravação que disputa a marca no mesmo instante é tentada até três vezes.
- **A conferência no momento do efeito**: entre a exclusão e o consumo do evento, quem está para agir pelo workspace pergunta ao `access`, com a credencial de máquina do próprio serviço ([ADR 0033](./0033-isolamento-por-workspace-e-autorizacao-nos-servicos.md)), em `GET /workspaces/{id}/status`: `204` para o ativo, e `404` com o código `not_found` para o excluído. Sem resposta, o efeito não acontece e é tentado de novo. Não há cache entre rodadas, porque ele reabriria o intervalo; dentro de uma varredura agendada, a pergunta é feita uma vez por workspace, para o `access` lento não consumir o tempo dela. Vale para a entrada externa, o envio de webhook, a agenda, o cartão por integração ou evento, a fila de vagas no reconciliador e o início de execução.
- **O que ainda pode acontecer no intervalo**, aceito pelo mantenedor em 30/12/2026: a execução já aberta segue chamando atividades e abrindo tarefas até o cancelamento chegar a ela, e a automação por fato e a fila de vagas, no caminho do stream, conferem só a marca local.
- **A esteira cobra**: o `node tools/ai/check-workspace-deletion.mjs` reprova o serviço que tem efeito próprio e não consome o evento.

Alternativas que ficaram de fora:

- Um consumidor em cada um dos quatro serviços, arquivando os dados do workspace: quatro filas, regras e deduplicações para um arquivamento que não muda nada que se veja, porque a consulta já fecha o workspace.
- Só permitir excluir o workspace vazio: consulta em ciclo do `access` aos quatro serviços, contra o ADR 0024.
- Exclusão lógica sem evento: as execuções abertas seguiriam criando tarefas e chamando conectores num workspace excluído.
- Uma fila própria para o evento no `run`: o worker já roteia a `run-inbox` por tipo, e a fila por tipo é gatilho de revisão do ADR 0040, só quando um tipo pedir concorrência ou retenção próprias.
- Publicar direto do `access`, sem outbox: perde a garantia do ADR 0032 de que a exclusão e o evento saem juntos.

## Consequências

- **Ganhos**: a exclusão vale na hora em todos os serviços (pela consulta) e para o que roda sem pessoa (pela conferência no momento do efeito e pelo evento); o `access` usa o mesmo caminho de publicação dos outros serviços, e o evento já existe para quem precisar dele depois.
- **Custos e riscos**: uma aplicação a mais (`access-consumer`) e o stream na tabela do `access`; os dados do workspace excluído ficam guardados sem prazo, e o `GET /me` continua lendo os vínculos dos workspaces excluídos para descartá-los; o cancelamento das execuções não se desfaz, e a tela avisa antes de excluir. Enquanto um consumidor não tiver a rota do tipo, a mensagem volta à fila dele e acaba na DLQ: o consumidor sobe antes da regra. Cada efeito sem pessoa ganha uma consulta ao `access`, e o `access` fora do ar o adia.
- **Gatilho de revisão**: uma política de retenção que peça o expurgo dos dados do workspace excluído; uma necessidade de parar também a atividade já em andamento; ou o pedido de restaurar um workspace excluído.
