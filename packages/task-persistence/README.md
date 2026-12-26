# task-persistence

Os adaptadores da tabela do serviço `task` no DynamoDB, no pacote `dev.processplatform.task.persistence`: a implementação da porta de dados do `task-core` (`Tasks`, as tarefas humanas, em `DynamoTasks`), o ponto único que completa a transação de cada gravação (`CommandRecords`: o recibo da chave do contexto, que serve à `Idempotency-Key` da API e ao `eventId` da mensagem consumida, e a outbox, ADR 0032), a leitura do recibo (`DynamoReceipts`, a porta `Receipts` da lib) e os itens da tabela (`TaskItem`, com o formulário e a decisão em JSON em `TaskParts`, `CandidateItem`, o lugar da tarefa na caixa de cada candidato, `ReceiptItem` e `OutboxItem`, com o corpo de cada tipo em `EventBodies`). O desenho da tabela está na seção "Dados" do [README do `task`](../../apps/backend/task/README.md#dados).

A lib existe porque mais de uma aplicação do serviço grava a mesma tabela pelos mesmos adaptadores ([ADR 0040](../../docs/adr/0040-topologia-de-mensagens-da-execucao.md)). Ela é do `task` (tag `scope:task`): nenhum outro serviço a usa, porque a tabela é só dele ([ADR 0030](../../docs/adr/0030-fronteira-dos-servicos-de-quadros-e-processos.md)).

O build é o Gradle multi-projeto da raiz, sempre pelo wrapper `./gradlew`, e a lib não é publicada nem versionada pelo `nx release` ([ADR 0034](../../docs/adr/0034-lib-java-do-corpo-de-erro-http.md)).

## Uso

No `build.gradle` da aplicação:

```groovy
dependencies {
  implementation project(':task-persistence')
  implementation 'software.amazon.awssdk:netty-nio-client'
}
```

Os adaptadores são beans de CDI (`META-INF/beans.xml`), e a raiz de composição da aplicação produz o `TableName`, com o nome da tabela lido da própria configuração (o SSM `task/table/name`), e o `Clock`. O cliente HTTP do SDK e os prazos do DynamoDB (`quarkus.dynamodb.*`) ficam com cada aplicação.

## Gravação

- `create` grava a tarefa com a condição de não existir e, na mesma transação, o item que a põe na partição da execução; `save` grava a tarefa com a condição de a revisão gravada ainda ser a lida. As duas gravam também um `CandidateItem` por candidato além do primeiro (até 19); quando a mudança troca os candidatos (`task.assigned.v1` e `task.inherited.v1`), o `save` lê antes os lugares gravados, com leitura forte, e apaga na mesma transação os que a tarefa deixou. As duas devolvem a tarefa com a revisão nova, e a recusa é `conflict`, que o caso de uso do núcleo relê e tenta de novo.
- O `create` grava também, na mesma transação e só quando há, os dados do processo que a tarefa mostra (`ProcessDataItem`), em `DATA`, na partição da tarefa e sem chave de índice; nenhuma outra gravação os toca, e só o `processData` os lê, com leitura forte. Eles ocupam até 100 KB, por isso ficam fora do item da tarefa, que os índices projetam inteiro e o recibo copia.
- `ofRun` lê a partição da execução com leitura forte e depois cada tarefa, uma de cada vez.
- `list` lê uma página do índice `gsi1` (as tarefas do workspace) ou, com o quadro, do `gsi2` (as do quadro), com o estado pedido como começo da chave de ordenação (`<estado>#`); os dois índices projetam o item inteiro, então a página não relê cada tarefa. O cursor (`TaskListing`) é a chave da última tarefa lida em Base64 URL, e o de outra lista (outro workspace, quadro ou estado) é recusado com `invalid_input`. A lista é eventual, como todo índice secundário.
- `assigned` lê a caixa de quem pede no índice `gsi4`, uma partição por chave de responsável (`WS#<ws>#ASSIGNEE#<PERSON#id|ROLE#id|GROUP#id|POSITION#id|UNIT#id|ANYONE>`), até quatro consultas de cada vez, e junta as páginas na ordem do índice (`TaskInbox`), sem passar da menor chave em que alguma consulta parou antes do fim e sem repetir a tarefa que está em mais de uma partição. O cursor guarda a posição de cada partição; a que entra numa página seguinte (o papel ou o agrupamento ganho) começa do início, e a que sai é esquecida. A tarefa que veio só pelo `CandidateItem`, que não leva a cópia dela, é lida depois com leitura forte, até quatro de cada vez, e fica de fora se já não está naquele estado ou com aquele candidato (o índice é eventual); por isso a página pode vir com menos tarefas e ter a seguinte.
- O item guarda a chave do primeiro candidato, que é a do `gsi4` (`assigneeKey`), as de todos quando são vários (`candidateKeys`, ausente na tarefa de um candidato só e na gravada antes dela), quem assumiu (`claimedBy` e `claimedAt`) e o prazo (`dueAt`), estes três só quando há; o item gravado antes do responsável lê como a tarefa de qualquer membro, sem quem a assumiu e sem prazo, e só entra no `gsi4` na próxima gravação. A prioridade (`priority`, de 0 a 10) vai sempre; o item gravado antes dela, inclusive a imagem guardada num recibo, lê com a padrão, 5.
- Na mesma `TransactWriteItems` vão o recibo da chave do contexto, por autor, chave e tarefa (uma mensagem da execução muda todas as tarefas dela, cada uma na sua gravação), e um evento de outbox por fato, com `eventId` determinístico (UUID por nome do serviço, workspace, tarefa, revisão gravada e posição do fato) e a condição de não existir.
- O item da outbox, os atributos do recibo e as ações da transação com condição vêm da lib [`outbox`](../outbox/README.md), a mesma forma nas tabelas do `board`, do `run` e do `task`. A mensagem que espera publicação (o tipo com esquema em `packages/contracts`) leva as chaves do índice `gsi3`, que o publicador tira ao marcar o envio; os fatos internos ficam só na outbox.
- A condição do recibo que falha é a repetição: com o mesmo hash do pedido, a gravação devolve a tarefa como a primeira a gravou, sem efeito novo; com outro hash, `idempotency_key_reused`.
- O corpo da outbox segue o esquema do tipo em `packages/contracts` (o `task.decided.v1` sem as saídas, os valores, a nota e a exceção quando vazios, e com `interrupting` só na exceção acionada); os fatos que ficam na tarefa levam os próprios campos e o `taskId`. O `task.opened.v1` leva em `candidateCount` quantos candidatos a tarefa tem ao abrir (0 só na de ninguém). O `task.assigned.v1` e o `task.inherited.v1` levam as chaves dos candidatos em `candidates`; os gravados antes dos vários candidatos têm `assignee`, com a única chave, e são devolvidos como foram gravados.
- Os arquivos dos formulários (`DynamoTaskFiles`, porta `TaskFiles`) ficam na partição da tarefa, em `FILE#<fileId>`, com o contador em `FILES` e expiração de 7 dias; o registro e o contador são gravados numa transação, com o teto de 50 por tarefa ([ADR 0053](../../docs/adr/0053-arquivos-do-formulario-no-s3.md)).

## Comandos

```bash
pnpm nx test task-persistence
pnpm nx spotlessCheck task-persistence
./gradlew -Pcoverage :task-persistence:test :task-persistence:jacocoTestCoverageVerification
```

Os testes simulam o cliente do DynamoDB (`MockedDynamo`).
