# run-persistence

Os adaptadores da tabela do serviço `run` no DynamoDB, no pacote `dev.processplatform.run.persistence`: a implementação das portas de dados do `run-core` (`Runs`, a projeção das execuções, em `DynamoRuns`, e `RunTimeline`, a linha do tempo, em `DynamoRunTimeline`), o ponto único que completa a transação de cada gravação (`CommandRecords`: o recibo da chave do contexto, que serve à `Idempotency-Key` da API e ao `eventId` da mensagem consumida, e a outbox, ADR 0032 e ADR 0040), a leitura do recibo (`DynamoReceipts`, a porta `Receipts` da lib) e os itens da tabela (`RunItem`, com as partes em JSON em `RunParts`, `ReceiptItem` e `OutboxItem`, com o corpo de cada tipo em `EventBodies` e, o dos fatos de mensagem, em `MessageBodies`). O desenho da tabela está na seção "Dados" do [README do `run`](../../apps/backend/run/README.md#dados).

A lib existe porque mais de uma aplicação do serviço grava a mesma tabela pelos mesmos adaptadores ([ADR 0040](../../docs/adr/0040-topologia-de-mensagens-da-execucao.md)). Ela é do `run` (tag `scope:run`): nenhum outro serviço a usa, porque a tabela é só dele ([ADR 0030](../../docs/adr/0030-fronteira-dos-servicos-de-quadros-e-processos.md)).

O build é o Gradle multi-projeto da raiz, sempre pelo wrapper `./gradlew`, e a lib não é publicada nem versionada pelo `nx release` ([ADR 0034](../../docs/adr/0034-lib-java-do-corpo-de-erro-http.md)).

## Uso

No `build.gradle` da aplicação:

```groovy
dependencies {
  implementation project(':run-persistence')
  implementation 'software.amazon.awssdk:netty-nio-client'
}
```

Os adaptadores são beans de CDI (`META-INF/beans.xml`), e a raiz de composição da aplicação produz o `TableName`, com o nome da tabela lido da própria configuração (o SSM `run/table/name`), e o `Clock`. O cliente HTTP do SDK e os prazos do DynamoDB (`quarkus.dynamodb.*`) ficam com cada aplicação.

## Gravação

- `create` grava a execução com a condição de não existir; `save`, com a condição de a revisão gravada ainda ser a lida. As duas devolvem a execução com a revisão nova, e a recusa é `conflict`, que o caso de uso do núcleo relê e tenta de novo.
- Na mesma `TransactWriteItems` vão o recibo da chave do contexto, por autor, chave e execução, e um evento de outbox por fato, com `eventId` determinístico (UUID por nome do serviço, workspace, execução, revisão gravada e posição do fato) e a condição de não existir.
- O item da outbox, os atributos do recibo e as ações da transação com condição vêm da lib [`outbox`](../outbox/README.md), a mesma forma nas tabelas do `board`, do `run` e do `task`. A mensagem que espera publicação (o tipo com esquema em `packages/contracts`) leva as chaves do índice `gsi3`, que o publicador tira ao marcar o envio; os fatos internos ficam só na outbox. Os comandos internos da API para o worker (a lista `InternalCommands` do `run-core`) também ficam pendentes, porque vão pelo barramento sem esquema (ADR 0040).
- A condição do recibo que falha é a repetição: com o mesmo hash do pedido, a gravação devolve a execução como a primeira a gravou, sem efeito novo; com outro hash, `idempotency_key_reused`. Por isso, a mesma mensagem que leva a duas mudanças diferentes na mesma execução, com o mesmo autor, usa chaves diferentes.
- As inscrições de sinal e as esperas de mensagem da execução vão na mesma transação, só a diferença desde a leitura (`SignalSubscriptionItems` e `MessageSubscriptionItems`). A espera leva o que exige das chaves de correlação, com o dono de cada valor, e é regravada quando ele muda; a forma gravada das chaves está em `CorrelationEntries`.
- O corpo da outbox segue o esquema do tipo em `packages/contracts` (com o `runId`, o formulário achatado no `task.dispatched.v1`, com a `key` e a `visibleWhen` dos campos só quando o formulário tem regra de exibição, os subcampos do grupo em `fields`, o que o campo de arquivo aceita em `file`, o que a pessoa lê na tarefa além do formulário (`TaskBriefingBodies`), e sem os opcionais vazios); os fatos que ficam na execução levam os próprios campos.
- Depois dos eventos da outbox vem, por fato, o registro da linha do tempo, na partição da execução (`TIMELINE#<revisão>#<posição>`), com o mesmo `eventId`, o tipo, o autor, o instante, a correlação, a causa e o corpo (o do `task.dispatched.v1`, sem os dados do processo, as instruções e o resultado esperado, que ficam com a tarefa); ele não expira. A `TransactWriteItems` aceita 100 ações: o `run-worker` manda no máximo 30 fatos por gravação, e os itens derivados que não cabem, como os incidentes de um encerramento, são gravados antes, em transações próprias (`FittedWrites`).

## Leitura

- `DynamoRuns.find` lê a execução com leitura forte; `list` lê uma página pelo `gsi1` (as execuções do workspace, com o ciclo de vida no começo da chave de ordenação) ou pelo `gsi2` (as do cartão), com o cursor opaco que só vale para a mesma lista (`RunListing`). A lista é eventual.
- `DynamoRunTimeline` (a porta `RunTimeline`) lê a linha do tempo da partição da execução, do registro mais recente ao mais antigo, com leitura forte e cursor opaco.
- `DynamoSignalSubscribers` e `DynamoMessageWaits` leem, até a última página, quem escuta um sinal e quem espera uma mensagem.
- `DynamoMessageDestinations` guarda as esperas escolhidas para cada mensagem entregue pelo nome, as que faltam (`pendingWaits`) e as que já a receberam (`receivedWaits`): só a primeira escolha vale, a mensagem que volta da fila vai só a quem falta, a escolha que todas recusaram é desfeita, e o item vence pelo TTL em 30 dias. O item é regravado inteiro, com a condição de não ter mudado desde a leitura, e as esperas de uma mensagem cabem juntas no teto de 400 KB dele.
- `DynamoRetainedMessages` guarda a mensagem que ninguém esperou, um item por mensagem. A lista das vencidas sai do `gsi4`, na partição global `MESSAGES#RETAINED`, até 200 por leitura; quem apaga cada uma é quem a registra, e o TTL só age 7 dias depois do vencimento.

## Comandos

```bash
pnpm nx test run-persistence
pnpm nx spotlessCheck run-persistence
./gradlew -Pcoverage :run-persistence:test :run-persistence:jacocoTestCoverageVerification
```

Os testes simulam o cliente do DynamoDB (`MockedDynamo`).
