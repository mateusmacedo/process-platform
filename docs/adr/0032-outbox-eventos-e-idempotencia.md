# ADR 0032: Outbox, eventos e idempotência

- **Status**: Aceito
- **Data**: 2026-12-03

## Contexto

Os serviços de quadros e processos são separados e se operam só por mensagem ([ADR 0024](./0024-consulta-entre-servicos-e-operacoes-por-mensagem.md), [ADR 0030](./0030-fronteira-dos-servicos-de-quadros-e-processos.md)): o movimento de um cartão inicia uma execução, a execução cria tarefas, a decisão de uma tarefa volta para a execução. Duas falhas precisam de resposta: gravar a mudança e perder o evento (ou publicar o evento de uma mudança que não foi gravada), e processar duas vezes o mesmo comando ou a mesma mensagem, porque o cliente repete o pedido e a fila entrega de novo.

Os dados de cada serviço ficam no DynamoDB, com chave começando pelo workspace. No Floci 2.6.0 foram conferidos: `TransactWriteItems` que falha inteira por condição, DynamoDB Streams entregando o registro com as duas imagens a uma Lambda em cerca de 1 s, regra do EventBridge entregando só o tipo certo numa fila SQS, e TTL.

O Postgres que entrou com o motor ([ADR 0029](./0029-motor-de-execucao-temporal-auto-hospedado.md)) é do Temporal e faz parte da exceção dele ao guardrail serverless; ele não muda o banco dos serviços. Pelo [ADR 0025](./0025-serverless-como-guardrail-e-excecoes-por-ganho-demonstrado.md), banco relacional para dados de domínio seria uma exceção nova, com os seis itens e ganho demonstrado.

## Decisão

- **Outbox na mesma transação**: toda mudança que gera evento grava, na mesma `TransactWriteItems`, o item da mudança e um item de outbox com o evento. Nenhum serviço publica direto da regra de negócio.
- **Publicação**: um publicador ligado ao DynamoDB Streams da tabela de cada serviço lê os itens de outbox e os publica no barramento de eventos de domínio (EventBridge, Terraform L2); regras do barramento entregam cada tipo nas filas SQS dos consumidores, com DLQ. Uma varredura periódica republica o outbox que ficou pendente além do prazo, para cobrir falha do publicador. A forma do item, o publicador e a varredura moram na lib `outbox` (`packages/outbox`), usada pelas libs de persistência e pelas aplicações de gatilhos não HTTP de cada serviço: o item pendente leva as chaves de um índice esparso (`gsi3`, com a partição por workspace), que a varredura lê inteiro e filtra pelo prazo; o publicador tira essas chaves ao publicar; o corpo que o esquema recusa não é publicado e fica marcado como recusado (`rejectedAt` e `rejection`), porque nova tentativa não o corrige; o `Source` do `PutEvents` é `dev.processplatform.<origin>`.
- **Envelope do evento**: `eventId` (único), `type` com a versão do esquema (`<nome>.v<n>`, [ADR 0031](./0031-contratos-entre-linguagens.md)), `workspaceId`, `aggregateId`, `aggregateVersion`, `actor` (quem fez a mudança: a pessoa ou `system`, quando foi uma política), `correlationId`, `causationId`, `origin` (serviço que publicou) e o instante (`occurredAt`), mais o corpo (`body`) validado pelo esquema. Na outbox, o corpo vai como o texto JSON do fato; na mensagem publicada, como objeto.
- **Adendo de 17/12/2026 (ADR 0047)**: o envelope ganha dois campos opcionais, sem mudar a versão do esquema: `chainDepth`, inteiro maior ou igual a 0 (ausente vale 0), com a profundidade da cadeia de automações; e `automationId`, texto não vazio, só quando uma automação causou o fato. Uma pessoa causa profundidade 0 e nenhuma automação; um efeito de automação grava a origem mais 1 e a automação que o causou. Todo fato que a execução emite leva a cadeia que ela guarda desde o início, mesmo depois de um comando de pessoa. A mudança é compatível: o consumidor ignora o campo que não conhece.
- **Adendo de 19/12/2026 (ADR 0049)**: o `causationId` não pode ser vazio, porque o publicador recusa o item. Para o comando que nasce do pedido de uma pessoa, sem evento que o cause (como `run.migrate-requested.v1` e `run.analysis-requested.v1`), a causa é a chave de idempotência do pedido (`Idempotency-Key`); para o passo de um fluxo conduzido pelo próprio serviço, é a chave de idempotência do passo (`migration:<plano>:<execução>:<operação>`).
- **Adendo de 23/12/2026 (ADR 0055)**: o envelope ganha o campo opcional `traceparent`, o contexto W3C do trace que gravou o fato, sem mudar a versão do esquema. O item da outbox o guarda, o publicador o repassa sem trocar, e o consumidor o ignora quando não o conhece ou não o lê. O `integration.webhook-event.v1` não o tem.
- **Consumo sem efeito duplicado**: o consumidor registra o `eventId` processado na mesma transação do efeito, com TTL; um `eventId` já registrado é descartado sem efeito. A ordem por agregado é conferida pelo `aggregateVersion`.
- **Comandos idempotentes (`Idempotency-Key`)**: implementação própria, num ponto só do adaptador de persistência. A chave, o hash do corpo e o recibo da resposta são gravados na mesma `TransactWriteItems` da mudança, com TTL. Repetição com o mesmo corpo devolve o recibo; com corpo diferente, `409 idempotency_key_reused`.
- **Motor**: o início de execução usa a chave de idempotência como identificador do workflow no Temporal, que recusa o segundo início ([ADR 0029](./0029-motor-de-execucao-temporal-auto-hospedado.md)); retornos e sinais repetidos levam o mesmo identificador de update, que o Temporal deduplica.

Alternativas que ficaram de fora:

- O módulo de idempotência do Powertools for AWS Lambda (Java), que grava a chave fora da transação da mudança (uma falha entre as duas gravações quebra a garantia) e prende a regra ao handler Lambda, o que não serve aos workers em container.
- Postgres para os dados de domínio (Aurora Serverless v2, que pausa com 0 ACU, ou o mesmo banco do Temporal). Daria de graça o nome único (`UNIQUE`), as junções e a busca textual, mas a outbox passaria a pedir varredura da tabela ou CDC, a API em Lambda passaria a pedir RDS Proxy ou a Data API, e o primeiro pedido depois da pausa esperaria a retomada do banco. Dividir o banco do Temporal juntaria a operação do motor (atualização, backup, tamanho) aos dados dos serviços, contra a tabela por serviço do ADR 0030. A busca, os filtros entre quadros e os relatórios, onde o relacional ganha, são leituras e ficam para uma projeção de leitura, sem trocar o banco que grava.

## Consequências

- **Ganhos**: nenhum evento sem mudança nem mudança sem evento; repetição de comando ou de mensagem sem efeito duplicado; o mesmo envelope em Java e Go.
- **Custos e riscos**: cada serviço mantém outbox, publicador e varredura; o consumo é eventual, e a tela mostra o estado intermediário (por exemplo, o início pendente no cartão); a TTL do DynamoDB não tem hora exata para apagar (na AWS, até alguns dias), então nada depende dela para correção, só para limpeza.
- **Gatilho de revisão**: volume de eventos ou latência que o caminho Streams, EventBridge e SQS não sustente, ou necessidade de ordem global entre agregados. Para o banco dos serviços: busca e filtros que índice mais filtro no DynamoDB não sustentem e que uma projeção de leitura não resolva, ou a API de um serviço ir de vez para container, o que tira da Lambda o problema das conexões com um banco relacional.

## Adendo (30/12/2026): chave e recibo no `access`, pela lib `idempotency`

Este adendo estende a regra dos comandos idempotentes e não altera a decisão acima.

- O formato da chave, o hash do pedido (método, caminho e corpo) e a leitura do recibo moram na lib Java `packages/idempotency`, que os núcleos usam sem Quarkus nem SDK da AWS. A gravação do recibo continua no adaptador de persistência do serviço, com o item da lib `outbox`, na mesma `TransactWriteItems` da mudança, com validade de 24 horas.
- O `access` exige `Idempotency-Key` em toda rota que grava. A rota que só consulta o diretório é dispensada, com o motivo no contrato (`x-idempotency-exempt`).
- Sem a chave, ou com chave fora do formato, a resposta é `400 invalid_input`; chave reusada com outro pedido, `409 idempotency_key_reused`; outra tentativa da mesma chave ainda não terminada, `409 conflict`.
- A repetição com resposta só sai depois da permissão atual de quem pede.
- Limite aceito: o recibo é a única memória da tentativa. Se a concessão da administração cai antes dele, outra pessoa retira a administração e a primeira repete a chave, a repetição concede de novo: sem recibo, ela é um pedido novo de quem tem permissão, e o servidor não tem como saber a ordem das intenções.
- Limite aceito: a criação de pessoa que valeu no provedor e caiu antes do registro, seguida do primeiro acesso da pessoa e da repetição, responde `409`. A pessoa existe e nada se duplica.
- A checagem `tools/ai/check-idempotency.mjs` reprova, no `pnpm lint` e no CI, rota de gravação sem a chave obrigatória e sem o motivo da dispensa. A rota que ainda não cumpre só passa se for nomeada na lista `PENDING` dela, hoje vazia; a entrada que passa a cumprir também reprova.
- O `process` também usa a lib, e o `run` e o `task` a usam nas gravações do adendo seguinte; as demais gravações mantêm o código de cada serviço.

## Adendo (30/12/2026): chave nas gravações do `process`, do `run` e do `task`

Este adendo estende a regra dos comandos idempotentes e não altera a decisão acima.

- **`process`**: toda rota que grava exige `Idempotency-Key`, inclusive as da volta a uma revisão e dos conjuntos de exemplo ([ADR 0039](./0039-modelagem-simulacao-e-publicacao-de-processos.md)). Ficam dispensadas, com `x-idempotency-exempt`, a validação, a simulação, a leitura de contrato e a conversão de schema, que não gravam. A ordem no caso de uso é permissão, recibo e só então o alvo e a precondição, para a repetição de um pedido que deu certo não receber `412` nem `404`.
- **Recibo do `process`**: `requestHash` continua com o resumo de método e caminho, que o código anterior lê, e `bodyHash` leva o de método, caminho e corpo; o recibo sem `bodyHash` é comparado pelo primeiro. `kind` diz o tipo da resposta guardada. Assim a implantação e a volta não transformam uma repetição em `409`.
- **Disputa no `process`**: sem reserva. Uma das transações ganha, e quem perde relê o recibo. Sem recibo ainda, a disputa nos itens do agregado sai como `412 precondition_failed` no pedido com `If-Match` e como `409 conflict` no pedido sem ele, que não tem o que recarregar; a disputa no próprio recibo sai como `409 conflict`. O documento do rascunho que sobra no S3 de uma transação recusada é apagado; a falha da limpeza vira `WARN`.
- **`If-Match` fora do resumo**: a mesma chave com o mesmo corpo e um `If-Match` novo recebe a resposta guardada, sem gravar. É o limite aceito: quando a resposta de uma gravação se perde, a pessoa recarrega, a revisão já é a nova, e a mesma intenção com a mesma chave precisa receber o próprio resultado, e não `409 idempotency_key_reused`.
- **`run`**: criar plano de migração, trocar o mapa de nós e cancelar lote passam a exigir a chave, com o recibo na mesma transação da mudança.
- **`task`**: a conferência de campo, que chama um serviço de fora, exige a chave, com 22 a 128 caracteres, porque o resumo guardado só protege o valor se a chave não puder ser tentada. Ela reserva a chave por 30 segundos antes da chamada e guarda o veredito por 24 horas; sem veredito (`unavailable` ou falha), a chave é solta. Outra tentativa enquanto a primeira roda recebe `409 conflict`. Se a reserva vence e outra tentativa grava primeiro, quem já tem o veredito o devolve, e vale o recibo do outro. Se guardar o veredito ou soltar a chave falha, o veredito é devolvido assim mesmo, a reserva vence sozinha, e a falha vira `WARN` e a medida `UnkeptFieldVerdicts`.
- **Valor digitado fora do recibo**: o recibo da conferência não guarda o valor, e o resumo do pedido é um HMAC com a própria chave de repetição, guardado sob o SHA-256 dela (`ConcealedRequest`, na lib), porque o SHA-256 comum de um valor curto, como um CPF, sai por tentativa.
- A repetição respondida pelo recibo conta na medida `ReplayedRequests`, por serviço e operação.

## Adendo (31/12/2026): revisão exigida nas gravações do `access`

Este adendo estende a regra dos comandos idempotentes e não altera a decisão acima.

- Toda rota do `access` que altera ou remove um registro de um espaço exige `If-Match` com a revisão lida: sem ele, `428 precondition_required`; revisão velha, ou disputa no próprio registro, `412 precondition_failed`. Os `409` de regra não mudam.
- A ordem continua permissão, recibo e só então registro e revisão. O `If-Match` fica fora do resumo do pedido, e a resposta guardada leva a revisão já gravada: repetir a mesma chave não dá `412`.
- A revisão esperada é conferida no registro lido pelo próprio comando, e a gravação é condicionada à versão dele, sem segunda leitura.
- **Papel atribuído durante a exclusão**: a atribuição grava, na mesma transação do vínculo, uma marca no item do papel, sem mudar a revisão dele, e a exclusão é condicionada à versão e à marca lidas. A atribuição de um papel já excluído falha, e a exclusão de um papel atribuído responde `409 role_in_use`.
- Dispensadas, com `x-revision-exempt` no contrato: `PUT` e `DELETE /platform-admins/{personId}` e `PUT /me/recent-workspaces/{id}`.
- Limite aceito: a leitura do espaço, do papel e do grupo é eventualmente consistente, e um comando logo depois de uma gravação pode responder `412` sem outra edição; repetir a leitura resolve.
