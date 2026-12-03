# ADR 0032: Outbox, eventos e idempotência

- **Status**: Aceito
- **Data**: 2026-12-03

## Contexto

Os serviços de quadros e processos são separados e se operam só por mensagem ([ADR 0024](./0024-consulta-entre-servicos-e-operacoes-por-mensagem.md), [ADR 0030](./0030-fronteira-dos-servicos-de-quadros-e-processos.md)): o movimento de um cartão inicia uma execução, a execução cria tarefas, a decisão de uma tarefa volta para a execução. Duas falhas precisam de resposta: gravar a mudança e perder o evento (ou publicar o evento de uma mudança que não foi gravada), e processar duas vezes o mesmo comando ou a mesma mensagem, porque o cliente repete o pedido e a fila entrega de novo.

Os dados de cada serviço ficam no DynamoDB, com chave começando pelo workspace. No Floci 2.6.0 foram conferidos: `TransactWriteItems` que falha inteira por condição, DynamoDB Streams entregando o registro com as duas imagens a uma Lambda em cerca de 1 s, regra do EventBridge entregando só o tipo certo numa fila SQS, e TTL.

## Decisão

- **Outbox na mesma transação**: toda mudança que gera evento grava, na mesma `TransactWriteItems`, o item da mudança e um item de outbox com o evento. Nenhum serviço publica direto da regra de negócio.
- **Publicação**: um publicador ligado ao DynamoDB Streams da tabela de cada serviço lê os itens de outbox e os publica no barramento de eventos de domínio (EventBridge, Terraform L2); regras do barramento entregam cada tipo nas filas SQS dos consumidores, com DLQ. Uma varredura periódica republica o outbox que ficou pendente além do prazo, para cobrir falha do publicador.
- **Envelope do evento**: `eventId` (único), `type` com a versão do esquema (`<nome>.v<n>`, [ADR 0031](./0031-contratos-entre-linguagens.md)), `workspaceId`, `aggregateId`, `aggregateVersion`, `correlationId`, `causationId`, `origin` (serviço que publicou) e o instante, mais o corpo validado pelo esquema.
- **Consumo sem efeito duplicado**: o consumidor registra o `eventId` processado na mesma transação do efeito, com TTL; um `eventId` já registrado é descartado sem efeito. A ordem por agregado é conferida pelo `aggregateVersion`.
- **Comandos idempotentes (`Idempotency-Key`)**: implementação própria, num ponto só do adaptador de persistência. A chave, o hash do corpo e o recibo da resposta são gravados na mesma `TransactWriteItems` da mudança, com TTL. Repetição com o mesmo corpo devolve o recibo; com corpo diferente, `409 idempotency_key_reused`.
- **Motor**: o início de execução usa a chave de idempotência como identificador do workflow no Temporal, que recusa o segundo início ([ADR 0029](./0029-motor-de-execucao-temporal-auto-hospedado.md)); retornos e sinais repetidos levam o mesmo identificador de update, que o Temporal deduplica.

Alternativa que ficou de fora: o módulo de idempotência do Powertools for AWS Lambda (Java), que grava a chave fora da transação da mudança (uma falha entre as duas gravações quebra a garantia) e prende a regra ao handler Lambda, o que não serve aos workers em container.

## Consequências

- **Ganhos**: nenhum evento sem mudança nem mudança sem evento; repetição de comando ou de mensagem sem efeito duplicado; o mesmo envelope em Java e Go.
- **Custos e riscos**: cada serviço mantém outbox, publicador e varredura; o consumo é eventual, e a tela mostra o estado intermediário (por exemplo, o início pendente no cartão); a TTL do DynamoDB não tem hora exata para apagar (na AWS, até alguns dias), então nada depende dela para correção, só para limpeza.
- **Gatilho de revisão**: volume de eventos ou latência que o caminho Streams, EventBridge e SQS não sustente, ou necessidade de ordem global entre agregados.
