# Retorno: segunda rodada de "explicar" (31/12/2026)

Pedido: [implementar-374.md](../pedidos/implementar-374.md).

Segunda rodada de "explicar" (entrada 168): os quatro achados da revisão estão corrigidos, com teste para cada um. Nada em Java foi compilado nem rodado. Os testes foram escritos antes do código de produção, mas não vi nenhum falhar; as falhas descritas são previsão por leitura.

1. Ordem das fontes sem resposta: teste novo em PathExplanationTest, com as fontes chegando na ordem contrária. O `.sorted()` já existia.
2. Cancelamento: a consulta cortada pelo prazo passa a gravar em `info` a linha `Source query cut service=<dono> reason=cancelled`, e não mais um aviso de falha. O README ganhou a linha própria.
3. Resposta que não se entende: a leitura (`runOf`, `factOf`, `taskOf`, `graphOf` e a lista de execuções do cartão) passou para dentro da consulta observada, e agora gera a linha com o motivo.
4. Linha de falha: provada também para tarefas (por id e lista) e para a definição do processo.

A tabela de códigos do `desenho-ajuda-e-piloto.md` diz agora uma `source_unavailable` por fonte. Grafana e teste do `observability-stack` ficaram sem mudança.

Pendências para quem orquestra: `spotlessApply`, os testes Java pelo Gradle, `pnpm format:check` e levar as decisões ao relatório. A worktree fica em a worktree da entrega.

## Arquivos

- apps/backend/assistance/src/main/java/dev/processplatform/assistance/adapters/out/rest/ExplanationQueries.java
- apps/backend/assistance/src/main/java/dev/processplatform/assistance/adapters/out/rest/ExplainedRunsAdapter.java
- apps/backend/assistance/src/main/java/dev/processplatform/assistance/adapters/out/rest/ExplainedTasksAdapter.java
- apps/backend/assistance/src/main/java/dev/processplatform/assistance/adapters/out/rest/ExplainedVersionsAdapter.java
- apps/backend/assistance/core/src/test/java/dev/processplatform/assistance/core/domain/model/PathExplanationTest.java
- apps/backend/assistance/src/test/java/dev/processplatform/assistance/adapters/in/rest/ExplanationOwnersTestBase.java
- apps/backend/assistance/src/test/java/dev/processplatform/assistance/adapters/in/rest/ExplainedRunsClientTest.java
- apps/backend/assistance/src/test/java/dev/processplatform/assistance/adapters/in/rest/TaskClientTest.java
- apps/backend/assistance/src/test/java/dev/processplatform/assistance/adapters/in/rest/ProcessVersionClientTest.java
- apps/backend/assistance/README.md
- plans/backend/GH-275-levantamento/desenho-ajuda-e-piloto.md

## Testes

- `apps/backend/assistance/core/src/test/java/dev/processplatform/assistance/core/domain/model/PathExplanationTest.java`: listsTheSilentSourcesInTheSameOrderWhateverFailedFirst. Não rodado. As limitações saem na ordem execução, definição e tarefas com a chegada invertida. É guarda: só falharia sem o .sorted().
- `apps/backend/assistance/src/test/java/dev/processplatform/assistance/adapters/in/rest/ExplainedRunsClientTest.java`: writesNoFailureForTheTimelineCutAfterItsFirstPage. Não rodado. A linha do tempo cortada depois da primeira página não grava linha de falha, grava uma linha 'cut' e não gera source_unavailable. Falha prevista antes: havia a linha 'Source query failed ... reason=cancelled'.
- `apps/backend/assistance/src/test/java/dev/processplatform/assistance/adapters/in/rest/ExplainedRunsClientTest.java`: writesWhyTheViewOfTheRunCouldNotBeUnderstood. Não rodado. closedAt inválido grava reason=DateTimeParseException. Falha prevista antes: nenhuma linha.
- `apps/backend/assistance/src/test/java/dev/processplatform/assistance/adapters/in/rest/ExplainedRunsClientTest.java`: writesWhyTheTimelineCouldNotBeUnderstood. Não rodado. occurredAt inválido grava reason=DateTimeParseException. Falha prevista antes: nenhuma linha.
- `apps/backend/assistance/src/test/java/dev/processplatform/assistance/adapters/in/rest/ExplainedRunsClientTest.java`: writesWhyTheRunsOfTheCardCouldNotBeUnderstood. Não rodado. A lista de execuções sem itens ({}) grava a linha do run. Falha prevista antes: nenhuma linha.
- `apps/backend/assistance/src/test/java/dev/processplatform/assistance/adapters/in/rest/TaskClientTest.java`: writesWhyTheTaskWasNotRead. Não rodado. A tarefa por id grava service=task na recusa 500 (guarda) e na resposta {} (falha prevista antes: nenhuma linha).
- `apps/backend/assistance/src/test/java/dev/processplatform/assistance/adapters/in/rest/TaskClientTest.java`: writesWhyTheOpenTasksWereNotRead. Não rodado. A lista de tarefas grava service=task na recusa 500 (guarda) e no item vazio (falha prevista antes: nenhuma linha).
- `apps/backend/assistance/src/test/java/dev/processplatform/assistance/adapters/in/rest/ProcessVersionClientTest.java`: writesWhyTheVersionWasNotRead. Não rodado. A definição grava service=process na recusa 500 (guarda) e no documento ilegível (falha prevista antes: nenhuma linha).

## Decisões

- Como tratar o cancelamento sem avisar falha numa fonte lida em parte? Opções: 1: todo cancelamento em info, com mensagem própria 'Source query cut'. 2: aviso só quando não há cursor (nada lido antes), com o adaptador adivinhando o que o núcleo considera parcial. 3: manter o aviso e só explicar no README. Escolhida: 1 Por quê: O adaptador não sabe se o núcleo considerou a leitura parcial: a primeira página pode vir vazia com cursor. O cancelamento é corte por prazo, e a fonte sem leitura continua visível em unavailable na linha path_explained. É uma das saídas que a própria revisão sugeriu. O custo é que uma fonte sem nenhuma leitura, cortada pelo prazo do pedido, também fica em info.
- A lista de execuções do cartão entra na correção do achado 3? A revisão citou só graphOf, runOf, factOf e taskOf. Opções: 1: incluir, lendo a lista dentro da consulta (runIdsOf). 2: deixar de fora e relatar. Escolhida: 1 Por quê: É o mesmo defeito: com a resposta {}, a falha acontecia depois do observador e não gerava a linha que o README promete. Reaproveita PathExplanationPage.
- A linha nova vai para o painel do Grafana e para a lista do teste do observability-stack, como pede o AGENTS.md do assistance para sinal novo? Opções: 1: não incluir. 2: criar um painel de log e a entrada no teste. Escolhida: 1 Por quê: A lista do teste é de medidas e campos usados em painel, e path_explained, 'Path explanation unavailable' e 'Spend not read' têm zero ocorrências no painel e no teste. A leitura literal de 'sinal novo' apontaria para a opção 2; quem orquestra pode inverter.
- Onde fica o auxiliar que confere a linha do motivo nos testes? Opções: 1: um só em ExplanationOwnersTestBase (assertOneSourceLine). 2: um em cada uma das três classes de teste. Escolhida: 1 Por quê: Evita três cópias quase iguais, por causa da meta de duplicação do Sonar.

## Não testado

- Todo o Java: não rodado e não compilado (core, adaptadores e testes).
- writesNoFailureForTheTimelineCutAfterItsFirstPage depende de tempo real, com cerca de 1 s de margem de cada lado (página 1 em 2 s, corte da linha do tempo em 4 s, prazo por chamada em 5 s); o teste leva cerca de 4 s.
- A contagem de exatamente uma linha 'cut' supõe que o Mutiny não avise o cancelamento à página já entregue.
- Mudança de comportamento não coberta por teste: uma lista de execuções com runId nulo fora da última posição agora falha; antes só a última importava.
- As tabelas do README e do desenho foram alinhadas por script; o Biome não foi rodado.
- Os arquivos Java não passaram pelo spotlessApply.

## Revisão

Aprovado: nenhum defeito com cenário concreto. Tudo foi julgado só por leitura; nada foi compilado nem rodado, e o Spotless não foi conferido.

Os quatro achados anteriores estão resolvidos:

1. Ordem das fontes: o teste entrega TASKS, DEFINITION e EXECUTION e espera a ordem inversa. Ele só falharia sem o `.sorted()`, que já existia, portanto é uma guarda.
2. `cancelled`: passa a gravar só `Source query cut` em info. O achado original era sobre o warn no cancelamento (`retornos/implementar-explicar.md:86`).
3. Resposta que não se entende: `runIdsOf`, `runOf`, `factsOf`, `taskOf`, `pageOf` e `graphOf` rodam dentro de `askSource`. As metades novas dos testes falhariam sem isso, porque nenhuma linha seria gravada.
4. Tarefas (por id e lista) e definição têm teste da linha de falha.

Compilação (assinaturas, imports, tipos): não vi incompatibilidade. `ask` não mudou para os três chamadores que seguem usando, o construtor de 3 argumentos de `Limitation` cobre os usos antigos, e os records de `TaskClient` e `RunClient` batem.

Duas suposições foram conferidas nas fontes das bibliotecas:

- Sai exatamente uma linha `cut` no teste da linha do tempo. No Mutiny 3.3.0, o cancelamento do `flatMap` não alcança o callback da página já entregue.
- Corpo que não é JSON chega com status 200 (`ClientJacksonMessageBodyReader`, quarkus-rest-client-jackson 3.40.1.2) e sai como `unreadable_body`.

Logs: levam só o dono, o motivo (tipo da falha ou status) e códigos. Não há conteúdo do cartão nem mensagem de erro do dono.

README e tabela do desenho conferem com o código. O `observability-stack` não mudou.

Decisões já declaradas pelo autor, para quem orquestra:

- Todo corte por prazo sai em info, inclusive o de fonte sem nenhuma leitura, por exemplo a visão da execução cortada pelo prazo total de 8 s. Ela ainda aparece em `unavailable` na linha `path_explained`.
- O painel do Grafana e a lista do teste ficaram sem a linha nova. Nenhum dos painéis de log do quadro que listei filtra linha de falha da API; a leitura literal do `AGENTS.md` do `assistance` fica a seu critério.
- `runId` nulo em qualquer posição da lista agora falha.
- O teste da linha do tempo depende de tempo real, com cerca de 1 s de margem.

Nuance, sem ser defeito: se a primeira página vier rápido e a segunda estourar os 3 s por chamada antes do prazo da linha do tempo, isso é falha, e não corte. Sai warn `reason=TimeoutException`, e a execução entra em `unavailable` mesmo com fatos já lidos.
