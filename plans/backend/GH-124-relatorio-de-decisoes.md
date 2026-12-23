# GH-124: relatório de decisões

## Decidido antes da escrita

Decisões de partida da issue #124, com o desenho do tema como fonte das alternativas:

### Onde fica o código de mensagem

- **Opções**: 1) em `packages/outbox`, só com a `opentelemetry-api`; 2) numa lib nova.
- **Escolhida**: 1. O SDK e o exportador vêm da `tracing`, em cada consumidor.
- **Por quê**: os produtores e os consumidores já dependem da `outbox`, e o SDK fica fora das APIs que não usam a lib `tracing`.

### Forma do campo no envelope

- **Opções**: 1) `traceparent` com `pattern`; 2) `string` sem `pattern`.
- **Escolhida**: 2, opcional nos 20 esquemas de evento, fora do `integration.webhook-event.v1`.
- **Por quê**: o publicador rejeita de vez o evento que o esquema recusa, e um `traceparent` ruim não pode perder um fato de negócio. O evento do webhook vai para terceiros.

### Descarga do lote na Lambda

- **Opções**: 1) nenhuma descarga por invocação, como no ADR 0052; 2) `forceFlush` no fim do `handleRequest`.
- **Escolhida**: 1.
- **Por quê**: não soma prazo à mensagem com o Collector parado. Numa conta real perde span, ponto já registrado no ADR 0052.

### Ligação entre produtor e consumidor

- **Opções**: 1) o consumidor como filho do produtor; 2) um trace próprio com link, sem atributo no link.
- **Escolhida**: 2. A volta se faz pela consulta `{ link:traceID = "<id>" }`, escrita no guia.
- **Por quê**: as cadeias são longas, e o reprocessamento repetiria o pai (issue #124).

### `InboxPoller` do `run-worker`

- **Opções**: 1) instrumentar agora; 2) deixar para a #125.
- **Escolhida**: 2.
- **Por quê**: evita duas imagens e dois `promote`. Até lá o worker grava eventos sem `traceparent`.

### Origem na fila interna de entregas

- **Opções**: 1) `traceparent` no JSON de `DeliveryMessages`; 2) sem link.
- **Escolhida**: 1. O webhook para terceiros sai sem span e sem cabeçalho.
- **Por quê**: a entrega fica ligada à origem sem mudar o item da entrega.

### Número do ADR

- **Opções**: 1) 0053, se livre; 2) 0055.
- **Escolhida**: 2.
- **Por quê**: o 0053 e o 0054 são de outra sessão.

## Escolhidas pelo caminho recomendado

### Linha de base do pacote dos consumidores

- **Opções**: 1) construir os 5 consumidores antes de mexer nos `build.gradle`; 2) comparar depois com um pacote construído noutra worktree.
- **Escolhida**: 1.
- **Por quê**: nenhuma worktree tinha `function.zip` construído, e construir em worktree alheia mexeria no trabalho de outro agente.

### Exemplos dos contratos

- **Opções**: 1) um exemplo válido com o campo em cada um dos 20 esquemas, mais um inválido; 2) um exemplo só, num esquema.
- **Escolhida**: 1. Cada esquema ganha `valid/with-traceparent.json`; o inválido (campo que não é texto) fica no `card.moved.v1`.
- **Por quê**: o desenho pede exemplos com e sem o campo, e os exemplos antigos já cobrem o caso sem ele. O inválido repetido 20 vezes não testaria nada novo, porque o envelope é conferido igual entre os esquemas.

### Troca de abordagem na linha de base do pacote

- **Opções**: 1) manter a construção dos 5 consumidores antes das mudanças; 2) cancelar e tirar o efeito do pacote final, pelas entradas que a extensão acrescentou (`unzip -v`) e pelo diff dos locks.
- **Escolhida**: 2.
- **Por quê**: a construção ficou atrás de seis validações na trava, e editar a `outbox` durante a espera contaminaria a base. As entradas novas do zip dão o mesmo número sem uma vaga a mais na fila.

### O que o span leva

- **Opções**: 1) só o nome, o tipo do span, o link, o status e o `error.type`; 2) também os atributos `messaging.*` que o Collector deixa passar.
- **Escolhida**: 1.
- **Por quê**: o desenho só pede o `error.type`; o nome já diz a operação e o tipo, e nenhum atributo a mais precisa ser limpo depois.

### Nome do span

- **Opções**: 1) o tipo que chegou na mensagem; 2) o tipo só quando há esquema dele em `contracts`, senão `unknown`.
- **Escolhida**: 2 (`ContractSchemas.exists`).
- **Por quê**: o nome sai de lista fechada, e não do conteúdo recebido.

### Evento recusado pelo esquema

- **Opções**: 1) span `publish` sem erro; 2) span com erro e `error.type=rejected_event`.
- **Escolhida**: 2.
- **Por quê**: o fato não foi publicado e não será tentado de novo; é uma falha permanente que interessa achar no trace.

### Origem da entrega na fila interna

- **Opções**: 1) o `traceparent` do span em andamento no momento do envio (o `process` da fila de entrada ou da tentativa anterior); 2) o da pessoa, levado do evento até o adaptador pelo domínio.
- **Escolhida**: 1.
- **Por quê**: o adaptador só vê o contexto em andamento, e a opção 2 poria o trace no domínio. Do pedido da pessoa chega-se à entrega em dois saltos de link.

### `Vertx` do `integration-consumer`

- **Opções**: 1) manter o produtor próprio e evitar o conflito de bean; 2) tirar o produtor, usar o `Vertx` do Quarkus e desligar a política de tracing no sender (entregue pela #123).
- **Escolhida**: 2.
- **Por quê**: é o desenho; com a extensão há um bean `Vertx` do Quarkus. O `UseCasesTest` passa a criar o `Vertx` dele, porque o método que ele chamava saiu do código de produção.

### Teste da propagação assíncrona

- **Opções**: 1) montar o fluxo inteiro da automação contra um DynamoDB falso; 2) o gravador real do `board` (`DynamoBoards.create`) encadeado depois de uma leitura no cliente netty real, contra um servidor local.
- **Escolhida**: 2, no `board-consumer`, com a conferência de que a gravação roda noutra thread e de que a seguinte, sem span, sai sem `traceparent`.
- **Por quê**: reproduz o padrão dos casos de uso (ler e gravar na mesma cadeia) sem precisar montar cartão, coluna e automação. Os produtores do `run`, do `task`, do `integration` e do `access` usam o mesmo `OutboxItem.of` e o mesmo mecanismo, e não ganharam teste próprio.

### Gravação dos locks em invocação própria

- **Opções**: 1) gravar os locks na mesma chamada dos testes; 2) uma chamada só para os `resolveAndLockAll`, antes dos testes.
- **Escolhida**: 2.
- **Por quê**: o Gradle só grava o lock quando a invocação termina com sucesso; três rodadas com um teste vermelho não gravaram nenhum.

### Contexto de trace preso na thread do cliente AWS

- **Passo**: 2 e 4, teste de propagação (`124-val6`).
- **Questão**: a escrita feita sem span, depois de uma escrita com span, saiu com o `traceparent` do span já encerrado; a thread de retorno do `DynamoDbAsyncClient` (`executor-thread-1`) guarda o contexto. A thread do teste está limpa.
- **Opções**: 1) enfraquecer o teste ou forçar o contexto raiz nele, e o vazamento ficaria no produto; 2) levar o caso ao líder com a evidência, manter o teste vermelho e sondar a segunda escrita com outro span.
- **Escolhida**: 2.
- **Por quê**: o briefing manda reportar, e não contornar; o vazamento pode ligar o item da outbox de uma mensagem ao trace de outra.

### Correção do contexto herdado pela gravação sem span

- **Origem**: decisão de quem orquestra, com a causa lida no bytecode de `OpenTelemetryMpContextPropagationProvider` e `QuarkusContextStorage` (`quarkus-opentelemetry` 3.40.1.2): o `begin()` só anexa quando há contexto capturado, e o `endContext()` não desfaz o contexto de um span já encerrado.
- **Opções**: 1) `MessageSpan.none()` anexa `Context.root()` e o devolve no `close()`; corrige na captura, também com trabalho concorrente, mas quem grava sem passar por `MessageSpan` continua exposto. 2) `TraceParent.current()` ignorar o span encerrado; um ponto só, mas não pega o span de outro trabalho ainda em andamento na mesma thread. 3) trocar o provedor de propagação do Quarkus; código próprio no lugar do da biblioteca.
- **Escolhida**: 1.
- **Por quê**: age onde o defeito nasce. Os consumidores com span em toda mensagem não são afetados, e cada varredura é uma função própria, sem caminho com span no mesmo processo (`serverless.yml`).

### Teste da gravação sem span

- **Opções**: 1) manter a gravação sem nenhum `MessageSpan`; 2) passar por `MessageSpan.none()`, como o `StreamBatch`.
- **Escolhida**: 2, com uma terceira gravação, noutro span, que leva o `traceparent` dela.
- **Por quê**: em produção a gravação sem span sempre passa pelo `none()`; o caso antigo não existe no produto. O texto de diagnóstico saiu do teste.

### Sonda `124-val7` cancelada

- **Opções**: 1) rodar a sonda na fila; 2) cancelar.
- **Escolhida**: 2, por quem orquestra, antes de rodar.
- **Por quê**: ela mediria o que o bytecode já mostra.

### Flags do `traceparent` na conferência

- **Opções**: 1) esperar o valor com final `-01`; 2) conferir só o prefixo com o `traceId` e o `spanId`.
- **Escolhida**: 2.
- **Por quê**: o SDK emite as flags `03` (amostrado e id aleatório), visto na rodada `124-val4`; a documentação e a issue #125 não devem supor `-01`.

### Locks gravados fora dos consumidores

- **Opções**: 1) gravar só os dos consumidores; 2) gravar também os das libs de persistência, da `outbox` e do `run/worker`, e deixar os das APIs.
- **Escolhida**: 2.
- **Por quê**: esses projetos resolvem a `outbox` e a resolução estrita falharia; os das APIs são regenerados depois do merge da #123, como o líder pediu. A #125 também mexe no lock do `run/worker`.

### Conferência no Floci (23/12/2026, 16:20)

Com o código da `main` (`a02ddeb1d`) e pelos roteiros `smoke` do `board` e `smoke:activities` do `run-worker`:

- **Da origem ao consumidor**: a consulta `{ link:traceID = "<trace do POST .../moves>" }` devolveu cinco traces: `publish card.moved.v1`, `publish run.start-requested.v1` e `process card.moved.v1` do `board-consumer`, `process card.moved.v1` do `integration-consumer` e `process run.start-requested.v1` do `run-worker`.
- **Com uma automação de verdade**: mover o cartão filho leva ao `process card.moved.v1` do `board-consumer` que moveu o pai, e as mensagens do movimento do pai apontam para esse consumidor.
- **Fim da execução**: o `run.closed.v1` é processado por `board-consumer`, `integration-consumer` e `task-consumer`, com link para o trace da execução.
- **Dados**: nenhum id, e-mail ou token nos atributos, nos eventos nem nos nomes dos spans dos dez serviços que gravaram traces na janela do `smoke:activities`, nem dos quatro (`access`, `board`, `board-consumer` e `integration-consumer`) da janela do `smoke` do `board`.
- **Limite**: os roteiros chamam as APIs direto, sem passar pelo BFF nem pelo painel, e `task`, `integration` e `access-consumer` não gravaram trace nessas janelas.
- **Correção no conferidor, e não no código**: ele esperava um consumidor no meio do caminho entre o cartão e a execução. O link aponta para o trace que originou o fato, como decide o ADR 0055, e a lista de links confirmou.
