# Retorno: escrita de "explicar" (31/12/2026)

Pedido: [implementar-374.md](../pedidos/implementar-374.md).

Parte "explicar" (entrada 162) escrita até o fim. Cada fonte sem resposta agora gera a sua própria limitação `source_unavailable`, com o campo opcional `source` e o texto "A leitura da execução / da definição do processo / das tarefas não se completou.". O painel deixa de dizer "Este cartão ainda não tem execução." quando a fonte é a execução. A linha `path_explained` ganhou `unavailable=[...]`, e uma linha nova, `Source query failed service=... reason=...`, registra o motivo da falha. No painel, os dois testes novos falharam antes e passam depois (spec da tela 20/20, spec do leitor 29/29). Nada em Java foi compilado nem rodado. No Java escrevi o código de produção antes dos testes, então ali o "teste primeiro" não foi cumprido. Formatei os meus arquivos TS e o README com `biome check --write` pelo `heavy-run`. Caminhos abaixo relativos a a worktree da entrega.

## Arquivos

- apps/backend/assistance/core/src/main/java/dev/processplatform/assistance/core/domain/model/PathExplanation.java
- apps/backend/assistance/core/src/main/java/dev/processplatform/assistance/core/domain/model/PathExplanationWriter.java
- apps/backend/assistance/core/src/test/java/dev/processplatform/assistance/core/application/service/ExplainPathTest.java
- apps/backend/assistance/core/src/testFixtures/java/dev/processplatform/assistance/core/application/service/FakeExplainedRuns.java
- apps/backend/assistance/src/main/java/dev/processplatform/assistance/adapters/in/rest/PathExplanationLog.java
- apps/backend/assistance/src/main/java/dev/processplatform/assistance/adapters/in/rest/PathExplanationResponse.java
- apps/backend/assistance/src/main/java/dev/processplatform/assistance/adapters/out/rest/ExplanationQueries.java
- apps/backend/assistance/src/main/java/dev/processplatform/assistance/adapters/out/rest/ExplainedRunsAdapter.java
- apps/backend/assistance/src/main/java/dev/processplatform/assistance/adapters/out/rest/ExplainedTasksAdapter.java
- apps/backend/assistance/src/main/java/dev/processplatform/assistance/adapters/out/rest/ExplainedVersionsAdapter.java
- apps/backend/assistance/src/test/java/dev/processplatform/assistance/adapters/in/rest/PathExplanationResourceTest.java
- apps/backend/assistance/src/test/java/dev/processplatform/assistance/adapters/in/rest/ExplainedRunsClientTest.java
- apps/backend/assistance/openapi/openapi.yaml
- apps/backend/assistance/README.md
- apps/frontend/backoffice/src/shared/api/explanation-contract.ts
- apps/frontend/backoffice/src/shared/api/explanation-readers.ts
- apps/frontend/backoffice/src/shared/api/explanation-readers.spec.ts
- apps/frontend/backoffice/src/app/(painel)/quadro/details/path-explanation-result.tsx
- apps/frontend/backoffice/src/app/(painel)/quadro/details/path-explanation.spec.tsx

## Testes

- `apps/frontend/backoffice/src/shared/api/explanation-readers.spec.ts`: guarda a fonte que não respondeu. Antes: Visto falhar: expected undefined to be 'execution'. Depois: Passa (arquivo com 29/29, rodado de novo depois da formatação).
- `apps/frontend/backoffice/src/shared/api/explanation-readers.spec.ts`: ignora a fonte que não conhece. Antes: Não falhava: é guarda. Depois: Passa.
- `apps/frontend/backoffice/src/app/(painel)/quadro/details/path-explanation.spec.tsx`: com a fonte execution sem resposta e sem execução. Antes: Visto falhar: expected true to be false (a frase de cartão sem execução aparecia). Depois: Passa (arquivo com 20/20, rodado depois da formatação).
- `apps/frontend/backoffice/src/app/(painel)/quadro/details/path-explanation.spec.tsx`: com a fonte tasks sem resposta e sem execução. Antes: Não falhava: é guarda contra esconder a frase com qualquer source_unavailable. Depois: Passa.
- `apps/backend/assistance/core/src/test/java/dev/processplatform/assistance/core/application/service/ExplainPathTest.java`: tellsARunThatDidNotAnswerFromOneThatMayNotBeRead (asserções novas). Antes: Não rodado. Previsto por leitura: não compilaria sem Limitation.source()/text(). Depois: Não rodado.
- `apps/backend/assistance/core/src/test/java/dev/processplatform/assistance/core/application/service/ExplainPathTest.java`: doesNotDenyTheRunItReadWhenOnlyTheTimelineFails. Antes: Não rodado. Previsto: o texto era "Uma das fontes não respondeu.". Depois: Não rodado.
- `apps/backend/assistance/core/src/test/java/dev/processplatform/assistance/core/application/service/ExplainPathTest.java`: namesEachSourceThatDidNotAnswerInTheSameOrder. Antes: Não rodado. Previsto: havia uma só limitação, sem fonte. Depois: Não rodado.
- `apps/backend/assistance/src/test/java/dev/processplatform/assistance/adapters/in/rest/PathExplanationResourceTest.java`: answersWithoutTheRunWhenItDoesNotAnswer (asserções de source e text). Antes: Não rodado. Previsto: não havia o campo source. Depois: Não rodado.
- `apps/backend/assistance/src/test/java/dev/processplatform/assistance/adapters/in/rest/PathExplanationResourceTest.java`: namesTheSilentSourceInTheLine. Antes: Não rodado. Previsto: a linha não tinha unavailable=. Depois: Não rodado.
- `apps/backend/assistance/src/test/java/dev/processplatform/assistance/adapters/in/rest/PathExplanationResourceTest.java`: assertOutcome (usado pelos testes de recusa e de indisponível). Antes: Teste existente alterado: com contains(outcome), o texto "unavailable=[...]" presente em toda linha faria o caso 'unavailable' passar com qualquer desfecho. Agora exige outcome=<desfecho>. Depois: Não rodado.
- `apps/backend/assistance/src/test/java/dev/processplatform/assistance/adapters/in/rest/ExplainedRunsClientTest.java`: writesWhyTheRunWasNotRead (403, 404, 500). Antes: Não rodado. Previsto: a linha não existia. Depois: Não rodado.
- `apps/backend/assistance/src/test/java/dev/processplatform/assistance/adapters/in/rest/ExplainedRunsClientTest.java`: writesThatTheAnswerOfTheRunCouldNotBeRead. Antes: Não rodado. Previsto: a linha não existia. Depois: Não rodado.
- `apps/backend/assistance/src/test/java/dev/processplatform/assistance/adapters/in/rest/ExplainedRunsClientTest.java`: treatsAnEleventhPageAsNoAnswer (asserção de reason=too_many_runs). Antes: Não rodado. Previsto: a linha não existia. Depois: Não rodado.

## Decisões

- Onde registrar o motivo da falha de cada fonte? Opções: 1) No adaptador, com um método askSource em ExplanationQueries: ganha o status HTTP e o corte pelo prazo do núcleo, mudando só o adaptador; perde as falhas de mapeamento depois da resposta. 2) O núcleo guarda o motivo e a linha path_explained o imprime: ganha uma linha só; perde porque muda PathExplanationSources e PathExplanation, e o status não chega ao núcleo. 3) Logar dentro de ask para todos: perde porque o board sairia duas vezes (o ErrorMapper já registra) e "Ajudar a preencher" seria afetado. Escolhida: 1 Por quê: Mudança menor. Só o tipo da falha sai no log, nunca a mensagem, como pede o AGENTS.md do assistance. board e "Ajudar a preencher" continuam em ask.
- Em que nível sai a linha de falha da fonte? Opções: 1) Tudo em warn. 2) 403 e 404 em info e o resto em warn. Escolhida: 2 Por quê: Recusa e recurso inexistente são respostas esperadas do dono; o 404 de tarefa é ignorado na tela, mas fica visível no log.
- Que motivo registrar quando o corpo não é JSON? Opções: 1) status_200, que é o que o cliente entrega. 2) unreadable_body para qualquer status abaixo de 400. Escolhida: 2 Por quê: O código-fonte de ClientJacksonMessageBodyReader (quarkus-rest-client-jackson 3.40.1.2) lança ClientWebApplicationException com status 200 em JsonParseException; status_200 como falha confundiria quem lê.
- Registrar o corte pelo prazo do pedido (cancelled)? Opções: 1) Registrar pelo onCancellation. 2) Não registrar. Escolhida: 1 Por quê: O orçamento do núcleo cancela a chamada sem passar pelo onFailure. A linha também sai quando a linha do tempo é cortada com fatos já lidos (truncamento, não falha total) e, em tese, quando o cliente desiste do pedido.
- Mais de 10 páginas de execuções no cartão Opções: 1) Registrar reason=too_many_runs em ExplainedRunsAdapter. 2) Deixar sem registro. Escolhida: 1 Por quê: É uma decisão do código, tomada depois de a consulta responder, que askSource não vê.
- Onde fica o texto de cada fonte? Opções: 1) No enum Source, com Limitation.text() escolhendo entre o texto da fonte e o do código. 2) Três códigos novos, como execution_unavailable. Escolhida: 1 Por quê: Segue a decisão 162 e o pedido (opção A). Os textos valem também para leitura parcial, e o código source_unavailable não muda.

## Não testado

- Compilação e testes Java (core, testFixtures e src): nada rodado. Spotless também não; há linhas novas acima de 80 colunas para o spotlessApply ajustar.
- Typecheck do painel (tsc).
- openapi.yaml escrito à mão (source depois de reference): falta regravar pelo build e comparar.
- reason=cancelled e reason=TimeoutException (prazo por chamada) não têm teste.
- Falha de mapeamento depois da resposta do dono (por exemplo, corpo "{}" ou data inválida) continua sem linha de motivo; a limitação sai, e isso já era assim antes.
- E2E não rodado. O simulado de process-card-explanation não precisou mudar, porque o campo é opcional.
- Conferência pela tela no Floci; exige reimplantar o assistance e o painel.

## Bloqueios

- Fora da minha lista, não editado: a tabela de códigos em plans/backend/GH-275-levantamento/desenho-ajuda-e-piloto.md (por volta da linha 155) deve dizer que há uma limitação source_unavailable por fonte.
- Fora da minha lista: se a regra de sinal novo do AGENTS.md do assistance valer para linha de log, falta grafana-dashboard-assistance.json e a lista do teste do observability-stack. Não criei medida nova, mas PathExplanationLimitations com code=source_unavailable passa a contar por fonte.
- No git status há mudanças que não são minhas (use-preview-camera.spec.ts e arquivos em plans/); não toquei nelas.

## Revisão

Revisão só por leitura: nada de Java foi compilado nem rodado, por mim ou por quem escreveu. Não achei defeito alto nem médio; os quatro achados são baixos (lacunas de teste e de log).

Conferido:

- Contrato: os valores execution, definition e tasks são os mesmos no enum do núcleo, no LimitationView, no openapi.yaml e no painel. O simulado do e2e não envia source, que é opcional, e não precisava mudar.
- Compatibilidade: resposta antiga sem source é lida como undefined e a tela se comporta como antes. Painel novo com serviço antigo mantém a frase dupla até o serviço ser reimplantado.
- Tela: com serviço e painel novos, não consegui montar contradição em leitura parcial. Todo caminho sem execução lida põe execution em unreadable ou unavailable, e a frase "Este cartão ainda não tem execução." é suprimida.
- Ordem: as limitações por fonte saem na ordem do enum, e unavailable=[...] deriva delas. A ordem de unreadable depende da chegada das respostas, mas isso já era assim.
- Log: só o nome do serviço, o tipo da falha ou o status, sem conteúdo do cartão. O caminho de view é guardado por explainedWithoutLeaking.
- Testes: os novos que dependem da correção falhariam sem ela, por leitura, exceto a garantia de ordem (achado 1). Os de guarda estão identificados como guarda.
- Rules: não vi violação. Não há medida nova, e as linhas de log existentes também não têm painel.

Pendências para quem orquestra: regravar o openapi.yaml pelo build e comparar; rodar o spotlessApply; atualizar a linha de source_unavailable em plans/backend/GH-275-levantamento/desenho-ajuda-e-piloto.md:155 (uma limitação por fonte, ponto levantado também pelo conferente do desenho).

- baixo: `apps/backend/assistance/core/src/test/java/dev/processplatform/assistance/core/application/service/ExplainPathTest.java:276`. O teste namesEachSourceThatDidNotAnswerInTheSameOrder não prova a ordem estável. Os dublês falham de forma síncrona e a leitura assina linha do tempo antes da definição, então EXECUTION já é inserida antes de DEFINITION. Cenário: Removendo o .sorted() de PathExplanationWriter.java:378, o teste continua verde. Nenhum outro teste monta PathExplanationSources com fontes fora da ordem do enum (os que constroem o registro passam List.of()). Em produção as chamadas são assíncronas: se a definição falhar antes da linha do tempo, a ordem das limitações e de unavailable=[...] passaria a variar sem nenhum teste acusar. Correção: Em PathExplanationTest, montar PathExplanationSources com unavailable = List.of(TASKS, DEFINITION, EXECUTION) e exigir as limitações na ordem EXECUTION, DEFINITION, TASKS.
- baixo: `apps/backend/assistance/src/main/java/dev/processplatform/assistance/adapters/out/rest/ExplanationQueries.java:49`. O onCancellation registra em warn "Source query failed ... reason=cancelled" também quando a fonte foi lida em parte e o núcleo não a considera sem resposta. O README diz que a linha indica uma fonte não lida. Cenário: A primeira página da linha do tempo responde e a segunda passa do prazo reservado (PathExplanationReading.java:144-150 corta a chamada e, com fatos já lidos, não põe a fonte em unavailable). O operador vê um warn "Source query failed service=run reason=cancelled", enquanto path_explained do mesmo pedido sai com unavailable=[] e a tela mostra só a linha do tempo incompleta. Nenhum teste cobre reason=cancelled. Correção: Registrar o cancelamento em info, com mensagem que não afirme falha, ou deixar explícito no README que cancelled também marca o corte de uma leitura parcial. Cobrir o caso com um teste.
- baixo: `apps/backend/assistance/src/main/java/dev/processplatform/assistance/adapters/out/rest/ExplainedVersionsAdapter.java:35`. O mapeamento da resposta (graphOf) roda depois do askSource, então a falha dele não gera a linha com o motivo. O mesmo vale para runOf (ExplainedRunsAdapter.java:85), factOf e taskOf. O autor declarou isso em notTested. Cenário: Uma versão publicada tem documento ilegível (InvalidDocument), ou a execução vem com closedAt inválido. A tela mostra "A leitura da definição do processo não se completou." (ou a da execução) e path_explained registra unavailable=[...], mas nenhuma linha diz o motivo, e o README promete essa linha para fonte não lida. Correção: Levar o map para dentro da consulta, antes dos observadores: askSource(SERVICE, caller -> client.version(...).map(ExplainedVersionsAdapter::graphOf)), e o mesmo nos outros adaptadores. O motivo sai como o tipo da exceção, sem a mensagem.
- baixo: `apps/backend/assistance/src/main/java/dev/processplatform/assistance/adapters/out/rest/ExplainedTasksAdapter.java:36`. Só a fonte run tem teste da linha "Source query failed". A troca de ask por askSource em tarefas e na definição do processo não é provada por nenhum teste. Cenário: Voltando ExplainedTasksAdapter (linhas 36 e 45) ou ExplainedVersionsAdapter (linha 33) para queries.ask, todos os testes continuam como estão, e a falha do task ou do process volta a não registrar o motivo. Correção: Acrescentar em TaskClientTest e ProcessVersionClientTest um caso de recusa do dono que exija a linha com service=task e service=process.
