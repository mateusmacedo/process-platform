# Entrega 03: relatório de decisões

Relatório aberto em 09/12/2026, no início da entrega 03 (issue #6), antes da primeira escolha, no formato do [relatório da entrega 01](./01-relatorio-de-decisoes.md) (rule `decision-report`). O mantenedor pediu que as decisões que bloqueiam a entrega (o realinhamento do plano ao Temporal, a P07 e a P09) sejam trazidas uma por vez, com a recomendação. Cada escolha, do mantenedor ou do assistente, entra aqui no momento em que acontece, com as opções, a escolhida, o porquê e a fonte. O progresso de cada passo continua no "Registro" de [03-execucao-e-vinculo.md](./03-execucao-e-vinculo.md).

## Decididas pelo mantenedor nesta entrega

Cada entrada é gravada com as opções e a recomendação **antes** de a pergunta ir ao mantenedor, e completada com a resposta dele.

| Passo | Questão                                          | Escolha (todas pela recomendação)                                                                     |
| ----- | ------------------------------------------------ | ----------------------------------------------------------------------------------------------------- |
| 03.1  | Realinhamento ao Temporal: quem fala com o motor | API do `run` em Lambda, com os comandos por fila ao worker em container, o único que fala com o motor |
| 03.1  | P07: escopo de execução                          | Paridade com os 18 tipos de nó, com a semântica atual e a pausa que bloqueia decisões                 |
| 03.1  | P09: onde a CEL é avaliada                       | Dentro do workflow, pela porta `ExpressionEngine`, com o `CelExpressionEngine` compartilhado          |
| Todos | Modo da entrega                                  | Seguir até o fim pelo caminho recomendado, com cada escolha registrada aqui na hora                   |

### Modo da entrega (10/12/2026): seguir até o fim pelo caminho recomendado

- **Decisão do mantenedor**: "seguir até finalizar a entrega adotando os caminhos recomendados registrando tudo como manda a regra do projeto".
- **Como será feito**: daqui em diante, o assistente escolhe no lugar do mantenedor, sempre pela recomendação, e cada escolha entra na seção "Escolhidas pelo assistente" no momento em que acontece, antes da ação que depende dela, com as opções, a escolhida, o porquê e a fonte (rule `decision-report`). Quando o plano ou o índice já trazem uma recomendação escrita, a entrada a cita; quando não trazem, a entrada diz que a recomendação é do assistente, formada na hora. Commit, push e PR continuam dependendo do pedido explícito do mantenedor (`AGENTS.md` da raiz, seção "Git"), porque a instrução fala das escolhas da entrega e não autoriza gravar no repositório remoto.
- **Fonte**: mensagem do mantenedor de 10/12/2026, 13:18.
- **Registro**: no momento da decisão, antes do passo seguinte.

### 03.1: realinhamento do plano ao Temporal, quem fala com o motor

- **Questão**: o plano foi escrito para o Step Functions e para um serviço só (`workflow`). O ADR 0029 deixou para a entrega de execução "quais APIs HTTP continuam em Lambda"; o worker do interpretador já é container (ADR 0029, P12). Falta decidir se a API do `run` fala com o Temporal e onde ela roda.
- **O que muda no plano em qualquer opção** (aplicação direta dos ADRs, sem escolha): o `workflow` vira `board` (vínculo, reserva do `runId`, marcos, colunas protegidas, arquivamento), `run` (execução e worker) e `task` (tarefa humana mínima), pelo ADR 0030; o `StartExecution` pelo ARN vira o início do workflow interpretador com `workflowId` igual ao `runId`, que o Temporal recusa repetir (ADR 0032), com a versão do grafo na entrada (ADR 0029); o token e o `SendTaskSuccess` viram mensagem `task` para `run` e update no workflow com o identificador da decisão, deduplicado pelo Temporal (ADR 0032), e a tarefa deixa de guardar token; o marco vira pedido ao `board` por mensagem, e o workflow segue quando o `board` confirma (ADR 0024); a pausa é por sinal (a nativa é experimental, ADR 0029); o reconciliador confere o registro do `run` contra a visibilidade do Temporal; o grafo e o interpretador saem do `process-core` para uma lib em `packages/`, com o teste de equivalência no `TestWorkflowEnvironment` (ADR 0039); o servidor local do Temporal entra em container ao lado do Floci (ADR 0029); saem as permissões `states:*` e a role das máquinas; os alvos de validação passam a `board`, `run`, `task` e os `-core`.
- **Opções**:
  1. API do `run` em Lambda e worker em container; só o worker fala com o Temporal. A API grava o comando (iniciar, cancelar, pausar, retomar) e lê a execução numa projeção no DynamoDB; o worker consome a fila de comandos e as mensagens do `task` e do `board` e move o workflow. Ganha: a API continua no padrão serverless (ADR 0025); o SDK fica só no worker, em JVM (o build nativo com o SDK não foi provado no 00.8f); o mesmo padrão de mensagem com deduplicação dos ADRs 0024 e 0032; as rotas de comando do plano já respondem `202`. Perde: um salto a mais (fila) entre o pedido e o motor, e a projeção da execução precisa ser mantida pelas atividades do workflow. Risco: o efeito do comando aparece com atraso (o cartão mostra "pendente") e a projeção pode divergir do motor, o que o reconciliador do 03.20 corrige. Voltar atrás: trocar o consumidor da fila por chamada direta muda só o adaptador; a porta `ExecutionEngine` fica igual.
  2. API e worker do `run` na mesma aplicação em container, sempre ligada. Ganha: chamada direta ao Temporal, com o efeito confirmado na resposta; um artefato só, sem fila de comandos do `run`. Perde: a API do `run` sai do padrão serverless, uma exceção nova pelo ADR 0025, com os seis itens; o `run` vira o único serviço com API em container. Risco: o custo a mais é pequeno, porque o worker já fica ligado, mas abre precedente, e cada deploy da API reinicia o worker. Voltar atrás: separar depois é criar a aplicação Lambda sobre o mesmo `run-core` (P12).
  3. API do `run` em Lambda chamando o Temporal direto, por gRPC. Ganha: efeito síncrono sem container de API e sem fila de comandos. Perde: o SDK entra na Lambda, com conexão gRPC a cada partida a frio, e a Lambda precisa alcançar o servidor (na AWS, dentro da VPC). Risco: build nativo com o SDK não provado, descoberto tarde, e latência de partida a frio. Voltar atrás: levar as chamadas para o worker (opção 1) muda só o adaptador.
- **Recomendação** (registrada antes da pergunta, 09/12/2026, 22:06): opção 1. Mantém a API no guardrail sem exceção nova, deixa o SDK onde ele já precisa estar (o worker) e segue o padrão de mensagem que o `board` já usa desde a 01.
- **Depois desta**: a P07 e a P09, e um ponto que o ADR 0029 também deixou para esta entrega: SDK puro do Temporal no Quarkus 3.40.1.2 ou subida para o Quarkus 4, que a `quarkus-temporal` exige.
- **Fonte**: ADR 0029 ("Onde mora", "Consequências"), ADR 0030, ADR 0032 ("Motor"), ADR 0039, ADR 0024; Registro do 00.8f em `00-fundacao.md` (o que não foi provado); P12 no índice dos planos; rotas do plano 03.
- **Estado**: apresentada ao mantenedor em 09/12/2026, 22:06.
- **Escolhida pelo mantenedor**: 1, a recomendada ("API Lambda, fila ao worker"), respondida pelo menu da sessão e registrada em 10/12/2026, 12:56.
- **Consequência no plano**: o realinhamento do 03.9 ao 03.20 e da seção de infra segue a opção 1 e a lista "O que muda no plano em qualquer opção" acima; o texto do plano muda depois da P07 e da P09, que também mexem nesses passos.

### 03.1: P07, escopo de execução da entrega

- **Questão**: o workflow do `run` executa os 18 tipos de nó do catálogo (paridade com o motor do painel) ou só o subconjunto da entrega 1 da proposta.
- **Fatos conferidos**: o catálogo do `process` tem os 18 tipos (`NodeKind.java`), e a 02 já publica versões com qualquer um deles; o interpretador do `process-core` (`RunCompiler`, `RunStep`, `RunFlow`) já percorre os 18 na simulação, inclusive o subprocesso embutido, e vai para a lib compartilhada com o `run` (ADR 0039); a pausa não está no interpretador, é regra da execução; o motor do navegador continua no painel (`shared/process/engine*.ts`, `board-run*.ts`), e o índice diz que "uma execução roda inteira num motor ou no outro".
- **Opções**:
  1. Paridade com os 18 tipos e a semântica de hoje: atividade automática, mensagem, temporizador e espera por evento concluídos por uma pessoa (pela tarefa); subprocesso como cópia congelada embutida; pausa que bloqueia decisões. Ganha: o motor do navegador sai inteiro nesta entrega (D2, ADR 0028), ninguém perde tipo de nó, e o grosso da semântica já existe no interpretador da 02. Perde: entrega maior (32 passos) e a semântica provisória (temporizador e atividade concluídos por pessoa) segue até a 06 e a 07. Risco: estourar a janela da 03 (10/12 a 12/12); a saída já prevista no plano é separar "vínculo e início" de "tarefa, marcos e encerramento". Voltar atrás: a publicação pode passar a recusar um tipo sem mexer nas execuções.
  2. Só o subconjunto da entrega 1 da proposta, com a publicação recusando os demais tipos até a 05 e a 06. Ganha: entrega menor, com menos pontos de espera no workflow. Perde: versões publicadas na 02 com os outros tipos deixam de poder executar, ou o motor do navegador fica para elas, contra a D2. Risco: dois motores convivendo ou perda de função para quem já usa esses tipos, e os e2e desses fluxos sem destino. Voltar atrás: acrescentar os tipos na 05 e na 06.
- **Recomendação** (registrada antes da pergunta, 10/12/2026, 12:57): opção 1, a mesma do índice e do plano (P07). Com o interpretador compartilhado, a paridade custa sobretudo os pontos de espera do workflow, e só ela permite tirar o motor do navegador nesta entrega.
- **Fonte**: P07 no índice dos planos e no plano 03; `NodeKind.java` e as classes `Run*` do `process-core`; ADR 0039; ADR 0028; `ls apps/frontend/backoffice/src/shared/process/`.
- **Estado**: apresentada ao mantenedor em 10/12/2026, 12:57.
- **Escolhida pelo mantenedor**: 1, a recomendada ("Paridade com os 18 tipos"), respondida pelo menu da sessão e registrada em 10/12/2026, 13:13.

### 03.1: P09, onde a CEL é avaliada na execução

- **Questão**: com o Temporal (P48), a Lambda avaliadora pensada para o Step Functions não tem mais função; falta decidir se a CEL roda dentro do código do workflow ou numa atividade local do worker.
- **Fatos conferidos**: a porta `ExpressionEngine` do `process-core` é documentada como determinística, sem I/O e sem relógio; o adaptador `CelExpressionEngine` (102 linhas, `dev.cel:cel` 0.13.1) mora na aplicação `process`, com testes de conformidade; o interpretador chama a porta de forma síncrona (ADR 0039); o código do interpretador já é versionado pelo Worker Versioning (ADR 0029), e o 00.8f fez replay de 19 históricos sem falha.
- **Opções**:
  1. CEL dentro do workflow, pela porta `ExpressionEngine`, com o mesmo `CelExpressionEngine` passando a ser compartilhado pelo `process` e pelo `run` (a forma entra na extração da lib, ADR 0039). Ganha: uma implementação só para simulação e execução, com os mesmos testes de conformidade, sem evento a mais no histórico por expressão e sem Lambda. Perde: a versão da biblioteca CEL passa a fazer parte do determinismo do workflow; trocar o `dev.cel` ou o adaptador exige versão nova do worker. Risco: erro de determinismo no replay de execuções abertas se a biblioteca mudar sem versão nova, o que o teste de replay de históricos gravados pega antes do deploy. Voltar atrás: a implementação da porta no workflow passa a chamar uma atividade local, sem mexer no interpretador.
  2. CEL numa atividade local do worker, com o mesmo adaptador e o resultado gravado no histórico. Ganha: o resultado de cada expressão fica no histórico, e trocar a biblioteca não quebra o replay das execuções abertas. Perde: um marcador no histórico por expressão avaliada (condições, valores iniciais, entradas e saídas de subprocesso), o que aproxima do limite de histórico e pede `continue-as-new` mais cedo, e um pouco de latência por transição. Risco: históricos grandes em processos com muitas decisões ou laços. Voltar atrás: a porta volta a chamar o adaptador direto, sem mexer no interpretador.
- **Recomendação** (registrada antes da pergunta, 10/12/2026, 13:13): opção 1, a mesma do índice ("com motor com servidor, CEL no processo do motor") e do plano ("pela porta `ExpressionEngine`, e a Lambda avaliadora deixa de existir"). A biblioteca CEL entra na mesma regra de versão que o resto do interpretador já segue.
- **Fonte**: P09 no índice dos planos e no plano 03; `ExpressionEngine.java` (`process-core`); `CelExpressionEngine.java` e `build.gradle` do `process`; ADR 0029 e ADR 0039; Registro do 00.8f em `00-fundacao.md`.
- **Estado**: apresentada ao mantenedor em 10/12/2026, 13:13.
- **Escolhida pelo mantenedor**: 1, a recomendada ("Dentro do workflow"), respondida pelo menu da sessão e registrada em 10/12/2026, 13:17.

## Escolhidas pelo assistente

Cada entrada traz o passo, a questão, as opções com o que cada uma ganha e perde, a escolhida, o porquê e a fonte.

### Início (09/12/2026): nome da branch da entrega

- **Opções**: 1) `feat/GH-6-execution-and-binding`: repete o título da issue e da milestone ("Execução e vínculo"), como `feat/GH-4-board-and-cards` e `feat/GH-5-process-modeling` fizeram nas entregas 01 e 02; perde nada. 2) `feat/GH-6-process-runs`: mais curto; perde o vínculo, que é metade do escopo.
- **Escolhida**: 1.
- **Por quê**: segue o padrão `tipo/GH-<n>-descricao-curta` do `AGENTS.md` da raiz (seção "Git") e o costume das duas entregas anteriores.
- **Fonte**: `gh issue view 6` (título e milestone "03 Execução e vínculo"); nomes das branches das entregas 01 e 02 no "Registro" do índice dos planos.
- **Registro**: no momento da escolha, antes de criar a branch.

### 03.1: integração do SDK do Temporal com o Quarkus

- **Questão**: o ADR 0029 deixou para a entrega que liga o motor a escolha entre o SDK puro do Temporal no Quarkus 3.40.1.2 do repositório e a subida para o Quarkus 4, que a `quarkus-temporal` 4.x exige. A pesquisa achou uma terceira via: a linha 1.0.x da extensão, que ainda mira o Quarkus 3.
- **Evidência** (conferida em 10/12/2026, 13:19): Maven Central: `io.temporal:temporal-sdk` 1.42.0 (08/12/2026; a 1.41.1 foi a da prova 00.8f), Apache-2.0, mantido pela Temporal Technologies; `io.quarkiverse.temporal:quarkus-temporal` 4.0.1 (27/11/2026, Quarkus 4) e 1.0.2 (20/11/2026, feita para o Quarkus 3.33.4 com o SDK 1.40.0); `quarkus-bom` mais novo 4.0.2. GitHub `quarkiverse/quarkus-temporal`: 35 estrelas, a `main` já está no Quarkus 4 e a 1.0.2 saiu da `main` no mesmo dia da 4.0.0, sem branch de manutenção para o Quarkus 3 (só `3.15-LTS`). Versões no BOM: o Quarkus 3.40.1.2 fixa `protobuf-java` 4.35.0 e gRPC 1.81.0; o 3.33.4, 4.33.2 e 1.81.0; o SDK 1.42.0 é compilado com protobuf 3.25.8. A extensão 1.0.2 roda o SDK sobre o protobuf 4.33.2 do BOM do 3.33.4, o que indica que o SDK aceita o runtime 4.x.
- **Opções**:
  1. SDK puro 1.42.0 (com o `temporal-testing` da mesma versão) no Quarkus 3.40.1.2, só no worker do `run`, atrás da porta `ExecutionEngine`; a cola (produtores CDI do cliente e da fábrica de workers, partida e parada com a aplicação, configuração) é nossa, no adaptador. Ganha: nenhuma subida de framework nem extensão comunitária; o SDK fica restrito ao adaptador (ADR 0029). Perde: escrever a cola, pequena. Risco: conflito de protobuf com o 4.35.0, conferido por um spike de carga, como o 02.3 fez com o `dev.cel`; se falhar, volta-se à 1.41.1 provada e, depois, à opção 3.
  2. `quarkus-temporal` 1.0.2 no Quarkus 3.40.1.2. Ganha: a cola pronta. Perde: extensão feita para outra versão menor do Quarkus (as extensões dependem de APIs internas de build), numa linha sem manutenção prevista, com o SDK 1.40.0. Risco: quebra no build ou na próxima subida do Quarkus 3, sem correção da extensão.
  3. Subir o repositório para o Quarkus 4 e usar a `quarkus-temporal` 4.0.1, provada no 00.8f. Ganha: a linha principal da extensão. Perde: subida de versão maior em todos os serviços Java (`access`, `board`, `process`, `run`, `task`) dentro da janela da 03; compatibilidade do `dev.cel` 0.13.1 com o protobuf do Quarkus 4 não conferida. Risco: estourar o cronograma com a migração.
- **Escolhida**: 1, com o SDK 1.42.0, condicionada ao spike de carga.
- **Por quê**: recomendação do assistente, formada na hora (o ADR 0029 lista as alternativas sem recomendar). A rule global de reuso manda usar a biblioteca e escrever só a cola; a cola aqui é pequena e fica no adaptador, enquanto a extensão traria acoplamento a uma versão do Quarkus que o repositório não usa, e a opção 3 é uma migração de framework fora do escopo da entrega.
- **Fonte**: `maven-metadata.xml` e POMs no Maven Central (`temporal-sdk`, `temporal-serviceclient`, `quarkus-temporal`, `quarkus-temporal-parent`, `quarkus-bom` 3.33.4 e 3.40.1.2); `gh api repos/quarkiverse/quarkus-temporal` (branches e releases); `gradle.properties` (Quarkus 3.40.1.2); `apps/backend/process/gradle.lockfile` (protobuf 4.35.0); ADR 0029; Registro do 00.8f.
- **Registro**: no momento da escolha, antes do spike e antes de mexer no plano.
- **Resultado do spike** (10/12/2026, 13:24): projeto descartável em `/tmp/claude-1000/s/543096109970/scratchpad/temporal-spike` (fora do repositório), com `enforcedPlatform` do `quarkus-bom` 3.40.1.2, `temporal-sdk` e `temporal-testing` 1.42.0, Java 21. O classpath resolveu `protobuf-java` e `protobuf-java-util` 4.35.0, `grpc-netty-shaded` 1.81.0 e `guava` 33.6.0-jre, os do BOM. Um workflow no `TestWorkflowEnvironment` começou com `workflowId` fixo, recebeu sinal (pausa) e update (decisão, com resposta), esperou 1 h com o tempo saltado e devolveu o resultado: 1 teste, 0 falhas, runtime do protobuf 4.35. Rodado por `heavy-run` com `./gradlew --no-daemon`. A condição da escolha está cumprida; o que o spike não cobre (Quarkus em execução, servidor real, build nativo) fica para o worker de verdade.

### 03.1: escolhas do realinhamento, do retorno do agente de arquitetura

Origem: retorno do agente `architecture` (somente leitura), lido em 10/12/2026, 13:36; proposta completa em `/tmp/claude-1000/s/543096109970/scratchpad/03-realinhamento-proposta.md`. Cada escolha abaixo foi adotada pelo orquestrador pelo caminho recomendado, no momento da leitura e antes de qualquer mudança no plano (registro às 13:39). O campo "Origem da recomendação" diz se a recomendação já estava escrita num ADR, no plano ou no índice, ou se é do agente.

#### E1: Meio das mensagens entre aplicações

- **Opções**: (1) outbox, Streams, publicador Lambda, EventBridge, regra e SQS do consumidor: ganha a garantia de mudança e mensagem juntas e um código só; perde cerca de 1 s por salto. (2) Fila direta, com o publicador fazendo `SendMessage` na fila do destinatário: ganha um recurso a menos; perde o roteamento por tipo e acopla o produtor à fila de cada consumidor. (3) Publicação direta pela atividade do Temporal (o histórico faz o papel da outbox): ganha latência e dispensa o publicador para o que o worker produz; perde a regra do ADR 0032 ("nenhum serviço publica direto da regra de negócio"), cria um segundo caminho de publicação no `run` (a API continua precisando da outbox) e a projeção e a mensagem passam a ser duas gravações.
- **Escolhida**: 1, também para o worker.
- **Por quê**: o que a opção escolhida ganha e as outras perdem, na comparação das opções acima, com a fonte abaixo.
- **Fonte**: ADR 0032, "Decisão", itens "Outbox na mesma transação" e "Publicação".
- **Origem da recomendação**: escrita no ADR 0032; aplicá-la à atividade do worker é minha.

#### E2: Comandos internos do `run` (API para o worker)

- **Opções**: (1) pelo mesmo barramento, com regra para a `run-inbox`: ganha um caminho só no publicador; perde um salto e põe mensagens internas no barramento comum. (2) O publicador do `run` manda direto para a `run-inbox`: ganha um salto; perde a uniformidade (dois destinos no publicador). (3) O worker lê os pedidos da tabela: contraria a decisão do mantenedor ("o worker consome a fila de comandos").
- **Escolhida**: 1, sem esquema em `contracts` (mensagem interna, ADR 0031 e ADR 0037).
- **Por quê**: o que a opção escolhida ganha e as outras perdem, na comparação das opções acima, com a fonte abaixo.
- **Fonte**: relatório da 03, "03.1: realinhamento", opção 1.
- **Origem da recomendação**: minha.

#### E3: Granularidade das filas

- **Opções**: (1) uma fila de entrada por aplicação consumidora (`run-inbox`, `task-inbox`, `board-inbox`): ganha um laço de long-polling só no worker e menos recursos; perde a triagem da DLQ por tipo. (2) Uma fila por tipo: ganha isolamento e concorrência por tipo; perde (o worker teria quatro filas e quatro laços). (3) Os nomes do plano (`run-commands`, `task-dispatch`, `milestone-commands`): já são quase por consumidor, mas o nome não cabe no que a fila recebe (a `run-commands` recebe eventos do `task` e do `board`).
- **Escolhida**: 1, com o nome `<serviço>-inbox`.
- **Por quê**: o que a opção escolhida ganha e as outras perdem, na comparação das opções acima, com a fonte abaixo.
- **Fonte**: plano 03, "Infra"; ADR 0032 ("filas SQS dos consumidores, com DLQ").
- **Origem da recomendação**: minha (o plano tinha a ideia, não o nome).

#### E4: Quem inicia a execução

- **Opções**: (1) o `board` grava `run.start-requested.v1` na transação do movimento, com a reserva e a versão do vínculo: ganha o `409` síncrono e o vínculo só no dono; perde nada que a 03 use. (2) O `run` consome `card.moved.v1` e decide: precisaria ler o vínculo no `board` (o `board` já consulta o `run` pelo ADR 0030, ciclo proibido pelo ADR 0024) e não teria como recusar a segunda execução de forma síncrona.
- **Escolhida**: 1.
- **Por quê**: o que a opção escolhida ganha e as outras perdem, na comparação das opções acima, com a fonte abaixo.
- **Fonte**: plano 03, passo 03.8; ADR 0030 ("É dono de", linha do `board`).
- **Origem da recomendação**: escrita no plano; contradiz ADR 0030, ADR 0037 e o README do `contracts` (C1).

#### E5: Onde mora o início manual

- **Opções**: (1) `POST .../cards/{cardId}/runs` no `board`, com a mesma reserva: ganha o `409 card_has_active_run` síncrono e um só lugar para a regra de uma execução por cartão. (2) Na API do `run`, como o texto da decisão do mantenedor lista ("iniciar"): o `run` teria de pedir a reserva ao `board` por mensagem, e o `409` passaria a ser assíncrono.
- **Escolhida**: 1; cancelar, pausar e retomar continuam na API do `run`.
- **Fonte**: plano 03, 03.8 e tabela de rotas; relatório da 03, opção 1 do realinhamento.
- **Origem da recomendação**: minha, e toca o texto de uma decisão do mantenedor (C2): convém confirmar com ele.
- **Resolução do orquestrador**: adotada a opção 1. É uma divergência aceita do texto da decisão do mantenedor de 09/12/2026, que lista "iniciar" entre os comandos da API do `run`: a reserva do `runId` e a regra de uma execução por cartão moram no `board` (ADR 0030, plano 03.8), e só lá o `409 card_has_active_run` continua síncrono. Cancelar, pausar e retomar seguem na API do `run`, como o mantenedor decidiu. Fica destacada para o mantenedor no fechamento da entrega.

#### E6: Nomes das mensagens

- **Opções**: (1) ajustar ao formato aceito pelo `contracts` (`run.start-requested.v1`, `card.milestone-requested.v1`), com fatos no particípio e o primeiro segmento no agregado afetado, como o `task.dispatched.v1` do plano: ganha passar no `validate` sem mudar a ferramenta. (2) Mudar o regex para aceitar `StartProcessRun.v1`: perde a forma única de nomes.
- **Escolhida**: 1.
- **Por quê**: o que a opção escolhida ganha e as outras perdem, na comparação das opções acima, com a fonte abaixo.
- **Fonte**: `packages/contracts/src/check-contracts.ts:30`; ADR 0037 ("type no formato `<agregado>.<fato>.v<n>`").
- **Origem da recomendação**: minha.

#### E7: Como o `task` sabe que a execução está pausada

- **Opções**: (1) espelho por eventos (`run.paused.v1`, `run.resumed.v1`), com o workflow como guarda final e `run.decision-rejected.v1` para a corrida: ganha nenhuma dependência síncrona do `task` no `run`; perde o atraso de cerca de 1 a 3 s, coberto pela guarda. (2) O `task` consulta o `run` na decisão: ganha o estado mais fresco; perde porque a consulta com o `Bearer` da pessoa exige `executions:read` de quem só tem `tasks:complete`, e cria dependência em tempo de execução.
- **Escolhida**: 1.
- **Por quê**: o que a opção escolhida ganha e as outras perdem, na comparação das opções acima, com a fonte abaixo.
- **Fonte**: plano 03, 03.19 (`409 run_paused`); ADR 0033 (identidade da consulta).
- **Origem da recomendação**: minha.

#### E8: Quais marcos o workflow espera

- **Opções**: (1) o `run.start-requested.v1` leva as chaves dos marcos ligados a coluna, e o workflow só pede e espera esses: ganha nenhuma ida e volta inútil. (2) O workflow pede todo marco do grafo e o `board` responde "sem coluna": ganha o `run` não saber nada do vínculo; perde um salto por marco não ligado.
- **Escolhida**: 1 (só as chaves; a coluna continua no `board`).
- **Por quê**: o que a opção escolhida ganha e as outras perdem, na comparação das opções acima, com a fonte abaixo.
- **Fonte**: `apps/frontend/backoffice/src/app/(painel)/quadro/model/milestones.ts` (marco sem coluna "não move o card"); plano 03, 03.14.
- **Origem da recomendação**: minha.

#### E9: Confirmação do marco

- **Opções**: (1) evento próprio `card.milestone-applied.v1`, com o resultado e o motivo da recusa: ganha um contrato explícito. (2) O `run` lê o `card.moved.v1` com a causação: perde a recusa e acopla o `run` aos fatos do `board`.
- **Escolhida**: 1.
- **Por quê**: o que a opção escolhida ganha e as outras perdem, na comparação das opções acima, com a fonte abaixo.
- **Fonte**: plano 03, 03.14 ("confirma depois do movimento gravado").
- **Origem da recomendação**: minha.

#### E10: Onde roda o publicador do `run`

- **Opções**: (1) Lambda no `run-consumer`, pelo Streams: ganha o padrão do ADR 0032 e da P12. (2) No worker, lendo os shards ou varrendo o índice de pendentes: ganha uma aplicação a menos; perde porque o driver de Streams em container ainda não existe (ADR 0008) e a varredura vira o caminho principal.
- **Escolhida**: 1.
- **Por quê**: o que a opção escolhida ganha e as outras perdem, na comparação das opções acima, com a fonte abaixo.
- **Fonte**: ADR 0032; ADR 0008; P12.
- **Origem da recomendação**: escrita.

#### E11: Publicador do `board` na mesma função das políticas ou em função própria

- **Opções**: (1) função `publisher` própria no `board-consumer`, com gatilho próprio no mesmo stream: ganha isolamento de falhas (política que falha não segura a publicação); perde porque dois leitores por shard é o teto recomendado pela AWS (a conferir), e um terceiro pediria outro desenho. (2) A mesma função: ganha um leitor só; perde o isolamento.
- **Escolhida**: 1.
- **Por quê**: o que a opção escolhida ganha e as outras perdem, na comparação das opções acima, com a fonte abaixo.
- **Fonte**: `apps/backend/board/consumer/README.md` ("O publicador entra aqui quando o barramento existir").
- **Origem da recomendação**: minha.

#### E12: Forma do reconciliador

- **Opções**: (1) agenda do Temporal disparando um workflow de reconciliação no worker: ganha nenhuma dependência nova e a execução única garantida pela política de sobreposição; perde porque não roda com o Temporal fora do ar (o que ele confere é o próprio Temporal). (2) `quarkus-scheduler` no worker: dependência nova a apresentar e coordenação entre réplicas por nossa conta. (3) Lambda agendada: não pode, porque só o worker fala com o Temporal.
- **Escolhida**: 1.
- **Por quê**: o que a opção escolhida ganha e as outras perdem, na comparação das opções acima, com a fonte abaixo.
- **Fonte**: ADR 0029 (agendas nativas); relatório da 03 (só o worker fala com o motor).
- **Origem da recomendação**: minha; a agenda não tem `workspaceId` (C8).

#### E13: Como o worker carrega o grafo

- **Opções**: (1) consulta ao `process` com credencial de máquina: ganha o que o ADR 0030 e o ADR 0033 já escreveram; perde o passo novo 03.10b e depende das credenciais de cliente no Cognito do Floci (sonda do 03.2b). (2) Cópia local por evento `process.version-published.v1` (gatilho do ADR 0039): ganha nenhuma consulta em tempo de execução; perde o publicador no `process` (a tabela não tem stream), o armazenamento das cópias no `run` e a carga das versões antigas. (3) O grafo dentro do comando: perde no limite de 256 KB do barramento e da fila (a conferir).
- **Escolhida**: 1, com a 2 como saída se a sonda reprovar as credenciais de cliente.
- **Por quê**: o que a opção escolhida ganha e as outras perdem, na comparação das opções acima, com a fonte abaixo.
- **Fonte**: ADR 0030 ("o run consulta o process"); ADR 0033 ("credencial do próprio serviço ... criada na entrega que primeiro precisar dela").
- **Origem da recomendação**: escrita.

#### E14: Forma da extração

- **Opções**: (1) duas libs, `process-graph` (pura) e `process-cel` (adaptador sobre `dev.cel`): ganha a lib do interpretador sem biblioteca de terceiros. (2) Uma lib só: ganha um projeto a menos; perde a pureza garantida pelo classpath.
- **Escolhida**: 1.
- **Por quê**: o que a opção escolhida ganha e as outras perdem, na comparação das opções acima, com a fonte abaixo.
- **Fonte**: ADR 0039 ("o grafo e o interpretador saem para uma lib"); P09 ("a forma entra na extração da lib").
- **Origem da recomendação**: minha (o ADR fixa a lib do interpretador; a da CEL é minha).

#### E15: Forma do worker

- **Opções**: (1) aplicação própria `run-worker`, só container: ganha o artefato da API sem o SDK e o do worker sem rota HTTP de domínio. (2) A aplicação `run` construída com `-Pruntime=container` servindo API e worker: ganha um projeto a menos; perde porque a imagem do worker exporia a API, contra a decisão de API só em Lambda.
- **Escolhida**: 1, com o tipo `worker` no gerador (precedente da P12: o tipo nasce na entrega do primeiro uso).
- **Por quê**: o que a opção escolhida ganha e as outras perdem, na comparação das opções acima, com a fonte abaixo.
- **Fonte**: P12; regra "projeto novo nasce de gerador" do `AGENTS.md` da raiz.
- **Origem da recomendação**: minha.

#### E16: Onde o worker roda no Floci

- **Opções**: (1) ECS pelo `infra-local-services`, com `docker:run` no ciclo de desenvolvimento: ganha o caminho real do ADR 0004 (regra 4) e do ADR 0008; perde a sonda no 2.6.0 e uma variante do `service-ecs` sem ALB. (2) Só `docker:run`: ganha simplicidade; perde a prova do artefato e do L4. (3) Serviço no compose do `infra/local`: perde porque backend em container é do Terraform.
- **Escolhida**: 1.
- **Por quê**: o que a opção escolhida ganha e as outras perdem, na comparação das opções acima, com a fonte abaixo.
- **Fonte**: ADR 0004; ADR 0008; ADR 0029 ("servidor ... ECS, caminho do ADR 0008").
- **Origem da recomendação**: minha.

#### E17: Banco do Temporal local

- **Opções**: (1) `server start-dev` com SQLite em volume, a imagem do 00.8f: ganha um container, partida em menos de 1 s, provado. (2) Postgres em container, como na AWS: ganha paridade de banco; perde um container e a configuração do schema. (3) RDS do Floci: perde a prova (não feita).
- **Escolhida**: 1.
- **Por quê**: o que a opção escolhida ganha e as outras perdem, na comparação das opções acima, com a fonte abaixo.
- **Fonte**: Registro do 00.8f em `plans/backend/00-fundacao.md`; ADR 0029 ("no ambiente local, o servidor do Temporal em container ao lado do Floci").
- **Origem da recomendação**: minha.

#### E18: Quem publica o SSM do Temporal local

- **Opções**: (1) o bootstrap do `infra/local`, que sobe o container: ganha o contrato junto de quem cria o recurso. (2) O Terraform `infra-local-services`: perde porque ele não cria o container local.
- **Escolhida**: 1.
- **Por quê**: o que a opção escolhida ganha e as outras perdem, na comparação das opções acima, com a fonte abaixo.
- **Fonte**: `infra/local/AGENTS.md` (o bootstrap publica pelo `ssm_publish`).
- **Origem da recomendação**: minha.

#### E19: Linha do tempo da execução

- **Opções**: (1) rota do `run` e composição no painel com o histórico do cartão: ganha o histórico do cartão continuar sendo só dos fatos do `board` (ADR 0037). (2) O `board` consome os eventos do `run` e os grava no histórico do cartão: perde um consumidor e mistura donos.
- **Escolhida**: 1.
- **Por quê**: o que a opção escolhida ganha e as outras perdem, na comparação das opções acima, com a fonte abaixo.
- **Fonte**: plano 03, 03.21; ADR 0037 ("O histórico do cartão é uma projeção síncrona dos fatos do cartão").
- **Origem da recomendação**: minha.

#### E20: O `board` consulta o `run`?

- **Opções**: (1) não na 03; o painel lê o estado da execução no `run` pelo BFF: ganha nenhuma dependência entre os dois em tempo de execução. (2) O `board` consulta o `run` ao ler o cartão (permitido pelo ADR 0030): perde latência no cartão e uma aresta de implantação.
- **Escolhida**: 1.
- **Por quê**: o que a opção escolhida ganha e as outras perdem, na comparação das opções acima, com a fonte abaixo.
- **Fonte**: ADR 0030 ("Leitura entre serviços"); rule `services-bff` (composição no BFF).
- **Origem da recomendação**: minha.

#### E21: Pacotes novos na rule `services-java`

- **Proposta**: `adapters/in/queue/` (lote de SQS na Lambda e long-polling no container), `adapters/in/engine/` (workflow e atividades, chamados pelo Temporal), `adapters/out/engine/` (o cliente do Temporal atrás da `ExecutionEngine`) e `adapters/out/events/` (o `PutEvents` do publicador).
- **Fonte**: `apps/backend/.agents/rules/services-java.md`, seção "Pacotes" ("Caso que a lista não cobre é levado ao usuário").
- **Origem da recomendação**: minha; **pede o aval do mantenedor**, porque a rule manda levar a ele.
- **Resolução do orquestrador**: adotada a proposta. A rule `services-java` manda levar ao usuário o caso que a lista de pacotes não cobre; o mantenedor delegou as escolhas desta entrega ("adotando os caminhos recomendados"), e por isso a proposta entra pela recomendação, com a rule atualizada no 03.4c citando esta entrada. Fica destacada para o mantenedor no fechamento.

#### E22: Driver de long-polling do SQS no worker

- **Opções levantadas pelo agente** (sem evidência conferida): o cliente SQS do `quarkus-amazon-services` com um laço próprio, ou um conector SQS do SmallRye Reactive Messaging, se houver um mantido para o Quarkus 3.40.
- **Origem da recomendação**: pendente; a escolha espera a evidência.
- **Resolução do orquestrador**: sem escolha agora. A escolha fica para o 03.9b, com a evidência conferida no momento (rule `process-enforcement`), e entra neste relatório antes do código do driver.

#### E23: Onde mora o smoke do percurso

- **Opções**: (1) target de smoke do percurso no projeto `run`, onde o percurso converge: ganha nenhum projeto novo. (2) Projeto L6 próprio: ganha a separação; perde um projeto.
- **Escolhida**: 1.
- **Por quê**: o que a opção escolhida ganha e as outras perdem, na comparação das opções acima, com a fonte abaixo.
- **Fonte**: plano 03, 03.23 (`pnpm nx smoke workflow`, projeto que não existe); os `scripts/smoke-local.sh` de cada serviço.
- **Origem da recomendação**: minha.

### 03.1: contradições entre fontes achadas no realinhamento e como cada uma foi resolvida

Origem: o mesmo retorno do agente `architecture` (seção "Contradições e lacunas entre fontes"). Pelo modo da entrega, cada uma seguiu a recomendação do agente; a mudança de texto nos ADRs e nas instruções acontece no passo indicado no plano, junto da mudança que a pede (rule `process-enforcement`).

- **C1, Quem consome o movimento para iniciar**: `docs/adr/0030-fronteira-dos-servicos-de-quadros-e-processos.md` ("o `run` consome o evento e inicia a execução de forma idempotente, pela chave do movimento"), `docs/adr/0037-modelo-de-dominio-do-board.md:79` ("`card.created.v1` e `card.moved.v1`, que o `run` consome para iniciar a execução"), `packages/contracts/README.md` (tabela "Mensagens", consumidor previsto `run`) e `apps/backend/board/README.md:114` dizem que o `run` inicia a partir do `card.moved.v1`. O plano 03 (03.8) diz que o `board` grava o `StartProcessRun` na outbox, com a reserva e a versão do vínculo, e o próprio ADR 0030 dá o vínculo ao `board`. Recomendação: o plano (E4); os quatro textos mudam no ADR 0040 e no mesmo PR. A "chave do movimento" do ADR 0030 e a "chave de idempotência" do ADR 0032 viram o `runId`, fixado pela transação do movimento e devolvido igual na repetição.
- **C2, "Iniciar" na API do `run`**: O relatório da 03 (decisão do mantenedor, opção 1: "A API grava o comando (iniciar, cancelar, pausar, retomar)") contra o `409 card_has_active_run` síncrono da tabela de rotas do plano e o vínculo e a reserva no `board` (ADR 0030, plano 03.8). Recomendação: E5 (início manual no `board`). Como mexe no texto de uma decisão do mantenedor, convém confirmar com ele antes do 03.8.
- **C3, Nomes dos comandos**: O plano ("Esquemas em `packages/contracts`: `StartProcessRun.v1`, `ApplyMilestone.v1`") contra `packages/contracts/src/check-contracts.ts:30`, que só aceita minúsculas com dois ou mais segmentos. Recomendação: E6.
- **C4, `origin` no `card.moved.v1`**: O plano ("`card.moved.v1` com `origin`" e "move com `origin=workflow`") contra o envelope do ADR 0032 e `packages/contracts/schemas/card.moved.v1.json:60-62`, onde `origin` é o serviço que publicou (`const: board`). Recomendação: sem campo novo; o movimento do marco é do `actor` `system`, com o `eventId` do pedido como `causationId` (como as políticas, ADR 0037), e o gatilho humano é decidido dentro do `board`.
- **C5, Camada do servidor do Temporal**: `docs/adr/0029-motor-de-execucao-temporal-auto-hospedado.md` ("servidor do Temporal em container (ECS): Terraform, L4") contra `docs/adr/0009-camadas-e-ordem-de-implantacao.md` (L4 "Proibido: depender de outro serviço de L4 (exceção: o BFF)" e "L4 serviços (em paralelo entre si)"): os workers de L4 dependem do servidor, também de L4, e precisam dele antes. Só pesa na AWS (roadmap); localmente o servidor é do `infra/local`. É o gatilho de revisão do ADR 0009; recomendação: registrar no ADR 0009 o motor como exceção de ordem dentro de L4, como o BFF, ou movê-lo para L1, na entrega que levar o Temporal à AWS.
- **C6, Filas e barramento no Terraform local**: O "Hoje" do ADR 0004 (seção 5 e "Consequências"), do ADR 0009 e da rule `process-enforcement` ("fila, tabela de exemplo e bucket compartilhados ainda vêm do seed do `infra/local`") descreve um Terraform local sem filas nem barramento, e `infra/terraform/modules` não tem módulo de SQS nem de EventBridge; o ADR 0009 põe SQS e EventBridge em L2. Não há conflito de regra, mas os textos mudam junto com o 03.3, e o suporte do Floci a esses recursos pelo Terraform não está na tabela de `infra/terraform/README.md` (sonda do 03.2b).
- **C7, Policy de recurso em L2**: O ADR 0009 ("Ciclos": "a permissão fica na role do serviço, e não em resource policy de L2") contra a entrega do EventBridge numa fila SQS, que, até onde sei, exige a policy da fila (a conferir na documentação da AWS). A policy liga dois recursos do mesmo L2, sem ciclo; recomendação: registrar a exceção no ADR 0040.
- **C8, Agenda sem workspace**: O ADR 0029 ("execuções e agendas vivem no banco do Temporal, sempre com `workspaceId`") contra a agenda do reconciliador, que é da plataforma (E12). Recomendação: registrar no ADR 0029 que agendas de sistema não levam `workspaceId` e não tocam dado de workspace sem conferir o dele em cada execução.
- **C9, Porta `ExecutionEngine` sem cancelar**: O ADR 0029 lista "iniciar, sinalizar, consultar, pausar, retomar, intervir e migrar"; o plano 03.18 precisa de cancelar. Recomendação: acrescentar no ADR 0029.
- **C10, ECS no Floci 2.6.0 e o módulo `service-ecs`**: O `AGENTS.md` da raiz ("na 2.6.0, fixada hoje, só o EKS com alvo `instance` atrás do ALB foi reconferido") e o ADR 0008 (PoC do EC2 "ainda não refeita na 2.6.0") deixam o worker sem destino de container conferido na versão fixada; e o `service-ecs` cria sempre o target group (`infra/terraform/modules/service-ecs/main.tf:109`), enquanto o registro do `services.auto.tfvars` supõe faixa de prioridade no ALB. Lacuna, não contradição: sonda no 03.2b e variante sem rota no 03.9b.
- **C11, Identidade do worker fora do plano**: O ADR 0033 prevê a credencial de máquina e a rota do `access` "na entrega que primeiro precisar dela", e o ADR 0030 prevê o `run` consultando o `process`; o plano 03 não tem passo para isso, e o Cognito local só tem o fluxo `code` (`infra/terraform/modules/cognito/main.tf:66`). Coberto pelo 03.3b e pelo 03.10b.
- **C12, Pacotes da rule `services-java`**: A lista não cobre fila, motor e barramento, e a rule manda levar o caso ao mantenedor (E21). A skill `skill-architecture-patterns` diz que "Não há consumidor de fila em Java ainda" e que o long-polling em container é roadmap; os dois textos mudam quando o `run-worker` e os consumidores existirem.
- **C13, ADR 0002 e o compose**: O `AGENTS.md` da raiz proíbe "Docker Compose paralelo para serviços AWS" e o ADR 0002 trata o Floci como o único emulador; o ADR 0029 põe o Temporal em container ao lado do Floci. Não há conflito (o Temporal não emula AWS e entra no mesmo compose), mas o ADR 0002 e o README do `infra/local` devem dizer isso, para a próxima leitura não tomar o container por violação.
- **C14, Texto do plano que ficou do Step Functions e do `workflow`**: No próprio plano 03: "Estado atual" ("os campos de transição do cartão no `workflow`"), "Backend" (portas e adaptadores do Step Functions, Lambda avaliadora, remetente de callbacks), "Infra" (role das máquinas, `states:*`, `workflow/cel-evaluator/arn`), 03.5 (`pnpm nx test workflow-core`), 03.12 (token), 03.20 (evento nativo de status), 03.23 (`pnpm nx smoke workflow`), "Validação" e os riscos de "ASL" e de "custo por transição". Tudo sai com o realinhamento.

### 03.2: escolhas do inventário, do retorno do agente de levantamento

Origem: retorno do agente de levantamento (somente leitura), lido em 10/12/2026, 13:39; inventário completo em `/tmp/claude-1000/s/543096109970/scratchpad/03-2-inventario.md`. O agente numerou as escolhas como E1 a E11; aqui viram I1 a I11, para não colidir com as do realinhamento. Todas foram adotadas pelo orquestrador no momento da leitura (registro às 13:41), antes de o inventário virar tabela no plano. As que o agente deixou "sai (?)" ou "decisão" (I5 e I6) são resolvidas nas entradas seguintes.

#### I1: Que arquivos os padrões `process-*.ts`, `step-*.ts` e `run*.ts` do plano alcançam

- **Opções**: (a) por nome em todo o repositório; (b) só nas pastas que o plano nomeia: `shared/process` e `quadro/model`
- **Escolhida**: (b)
- **Por quê**: (a) incluiria `S/api/process-*.ts` (cliente da API de processos) e o editor em `P/processos/`, que não saem. Os `.tsx` de `quadro/details/process-*.tsx` e de `processos/execucao/run-*.tsx` foram tratados como telas (`muda`)
- **Fonte**: inventário do 03.2, seção 10.

#### I2: `completion.ts`

- **Opções**: (a) sai, como o plano lista; (b) fica
- **Escolhida**: (b)
- **Por quê**: o arquivo calcula progresso de cartões filhos, não importa processo e o plano 01 o deixou no painel; 6 telas dependem dele
- **Fonte**: inventário do 03.2, seção 10.

#### I3: Arquivos fora da lista que importam o motor (`reactions.ts`, `done-guard.ts`, `board-processes.ts`, `process-changes.ts`, `transition-intents.ts`, `stored-items.ts`, `board-tasks.ts`)

- **Opções**: (a) deixar fora do inventário; (b) classificar como `sai` e destacar
- **Escolhida**: (b)
- **Por quê**: sem eles o painel não compila quando `engine.ts` sai; o inventário existe para o 03.29 não descobrir isso no meio
- **Fonte**: inventário do 03.2, seção 10.

#### I4: `board-service-content.ts`, `board-service-fake.ts`, `board-service-records.ts` e `legacy-api.ts` (fora da lista)

- **Opções**: (a) `muda`; (b) `sai`
- **Escolhida**: (b)
- **Por quê**: só existem para ler `legacyProcess`, `legacyStepOf` e `legacyBindings`, que a 03.22 retira
- **Fonte**: inventário do 03.2, seção 10.

#### I5: `plan.ts`, `run.ts`, `engine-states.ts`, `engine-places.ts`, `run-data.ts`, `run-data-view.ts`, `plan-compile.ts`, `expression.ts`, `cel-expressions.ts`

- **Opções**: (a) `sai`; (b) `fica`; (c) `sai (?)`
- **Escolhida**: (c)
- **Por quê**: o plano manda sair e eu não tenho a decisão de onde os tipos passam a morar; a ressalva `DEPENDE` diz quem os usa fora da execução
- **Fonte**: inventário do 03.2, seção 10.

#### I6: `validation-data.ts` e `field-initials.ts`

- **Opções**: (a) `sai`; (b) `fica`; (c) `decisão`
- **Escolhida**: (c)
- **Por quê**: dependem de escolha de arquitetura (onde `declaredInputs` e as constantes de raiz da expressão passam a morar); não é leitura de código
- **Fonte**: inventário do 03.2, seção 10.

#### I7: Dependentes só de `completion.ts` ou de constantes

- **Opções**: (a) listar como `muda`; (b) listar como `fica`
- **Escolhida**: (b)
- **Por quê**: nada neles muda por causa da 03
- **Fonte**: inventário do 03.2, seção 10.

#### I8: "Testes de destino" da 03.2

- **Opções**: (a) escrever os testes; (b) sugerir o passo e o tipo de teste
- **Escolhida**: (b)
- **Por quê**: o pedido é inventário só leitura; a sugestão sai da tabela de passos do plano
- **Fonte**: inventário do 03.2, seção 10.

#### I9: Alcance dos dependentes

- **Opções**: (a) só primeira ordem; (b) transitivo
- **Escolhida**: (a), mais a segunda ordem dos casos que mudam escopo (4.4 e 7.3)
- **Por quê**: o transitivo alcança quase todo o `quadro/` e esconde o que decide
- **Fonte**: inventário do 03.2, seção 10.

#### I10: Contagem de linhas

- **Opções**: (a) `wc -l`; (b) linhas lógicas
- **Escolhida**: (a)
- **Por quê**: é o que o plano e o inventário da 02 usam
- **Fonte**: inventário do 03.2, seção 10.

#### I11: Que specs "saem junto"

- **Opções**: (a) só os de mesmo nome do arquivo; (b) também as variantes do mesmo assunto (`engine-steps-*.spec.ts`, `engine-scenarios-*.spec.ts`, `plan-compile-*.spec.ts`, `board-runs-http-failures.spec.ts`) e os de dependentes que saem
- **Escolhida**: (b)
- **Por quê**: essas variantes só testam arquivos da lista; `board-runs-http-failures.spec.ts` usa o falso do `board` que também sai
- **Fonte**: inventário do 03.2, seção 10.

### 03.1: lacunas do inventário que mudam o escopo da 03

Registradas em 10/12/2026, 13:42, logo depois de ler o inventário do 03.2 (seção 2, achados 2 a 13) e antes de reescrever o plano. Pelo modo da entrega, cada uma segue o caminho recomendado; a recomendação é do orquestrador, formada na hora, salvo onde a entrada cita outra fonte.

#### L1: delegar etapa a cartão filho

- **Questão**: a delegação (uma etapa do processo do cartão dono vira um cartão filho novo; agir no filho resolve a etapa do dono e leva o filho para a coluna de conclusão) mora no motor do navegador (`quadro/model/step-delegation.ts`, `delegated-step.ts`, `step-links.ts`, `details/delegated-step-section.tsx`), e nenhuma rota nem passo de 03 a 11 a recebe.
- **Opções**: 1) trazer para o backend na 03: o `task` registra a delegação da tarefa e pede o filho ao `board` por mensagem; o `board` cria o filho ligado à tarefa e, quando a tarefa é decidida, leva o filho para a conclusão; a tela do filho decide a tarefa pela rota do `task`. Ganha: nenhuma função a menos quando o motor do navegador sai (D2) e o que o plano 01 já classificou como "transição" para esta entrega. Perde: duas mensagens e um passo a mais. 2) adiar para a 04 (caixa de tarefas e atribuição): ganha uma 03 menor; perde a função entre a 03 e a 04, contra a D2 e a rule `frontend-delivery`, e os 2 testes de e2e de delegação ficam sem destino. 3) manter no painel: impossível, porque o motor do navegador sai.
- **Escolhida**: 1, como passo novo da segunda metade (tarefa, marcos e encerramento).
- **Por quê**: a D2 manda o backend assumir a capacidade na mesma entrega em que o painel deixa de executá-la, e o plano 01 (linha 113) marcou a delegação como "transição", com "a criação do filho vira comando".
- **Fonte**: inventário do 03.2, achado 5; `plans/backend/01-quadro-e-cartoes.md`, linha 113; D2 no índice dos planos.
- **Desenho das mensagens** (escolhido em 10/12/2026, 13:50, antes do ADR 0040): opções: 1) rota `POST .../cards/{cardId}/delegations` no `board`, com o `taskId` no corpo: o `board` consulta o `task` (tarefa aberta, do mesmo cartão e não delegada), cria o filho no fim da coluna do dono ligado à tarefa (`childInherits`), na mesma transação, e recusa a coluna bloqueada na hora; o `task` não guarda a delegação; quando a tarefa é concluída ou escolhida, o `board-consumer` recebe o `task.decided.v1` (a regra do barramento ganha a `board-inbox` como segundo alvo) e leva o filho para a conclusão com `actor` `system`; o filho que sai do quadro desfaz o elo no próprio `board`. Ganha: a recusa da coluna bloqueada continua síncrona, como hoje; nenhuma mensagem nova além do segundo alvo; o dono do cartão cria o cartão. Perde: uma consulta do `board` ao `task` (leitura, sem ciclo, ADR 0024). 2) rota `POST .../tasks/{taskId}/delegations` no `task`, com `task.delegated.v1` para o `board` criar o filho e uma resposta de volta: perde a recusa síncrona da coluna bloqueada e precisa de duas mensagens novas. Escolhida: 1. Por quê: o cartão e as regras de coluna são do `board` (ADR 0030 e ADR 0037), e a consulta ao `task` é de leitura, permitida pelo ADR 0024. Consequência no plano: a rota da delegação passa ao `board`, e a mensagem `task.delegated.v1` sai da lista.
- **Permissão da rota** (escolhida ao reescrever o plano, 10/12/2026, 13:46; revista às 13:50 com a rota no `board`): a rota exige `boards:update` (cria um cartão) e, como antes, opções: 1) `tasks:complete`, a mesma de decidir: ganha nenhuma permissão nova, porque delegar entrega a decisão a outro cartão; perde a separação entre decidir e delegar. 2) permissão nova `tasks:delegate` no catálogo do `access`: ganha a separação; perde uma mudança no `access` e no papel `Administrador` sem pedido da proposta. Escolhida: 1. Fonte: catálogo de permissões citado no plano 03 (`tasks:complete`); a atribuição por papel e por pessoa, onde uma permissão própria faria sentido, é da 04.

#### L2: a visão "Etapas" do quadro

- **Questão**: `board-views.tsx` (modo `steps`) monta a lista de etapas pendentes do quadro com `pendingSteps(board)`, calculado pelo motor do navegador; o `pending-steps.ts` sai, e a visão fica sem fonte.
- **Opções**: 1) a fonte passa a ser o `task`: `GET .../tasks?boardId=&state=open`, com o cartão, a etapa, o papel e o prazo na tarefa; ganha a visão inteira sem regra no painel; perde um filtro a mais na rota de tarefas. 2) retirar a visão até a 04: perde função visível, contra a D2.
- **Escolhida**: 1, nos passos de consultas e de painel.
- **Por quê**: a tarefa já carrega cartão e etapa (03.12), e o filtro por quadro é uma consulta sobre ela; o plano 01 pôs a visão "Etapas" na mesma linha de "transição" da delegação.
- **Fonte**: inventário do 03.2, achado 6; `plans/backend/01-quadro-e-cartoes.md`, linha 113.

#### L3: acionar exceção numa etapa ativa

- **Questão**: a ação `raise` do motor do navegador (`engine-steps-raise.spec.ts`, 10 testes), que dá sentido ao tipo `exception`, não tem rota na tabela do 03.
- **Opções**: 1) a mesma rota de decisão do `task`, com a ação no corpo (`complete`, `choose` ou `raise`, mais a exceção escolhida) e um só evento `task.decided.v1` com a ação; ganha uma rota e um evento para tudo que uma pessoa faz numa etapa, como o interpretador já trata (`RunEvent.Complete`, `Choose` e `Raise`); perde o nome da rota, mais genérico. 2) rota própria `POST .../tasks/{taskId}/exceptions` e evento `task.exception-raised.v1`: ganha a intenção no caminho; perde uma rota, um esquema e uma regra de barramento a mais para o mesmo efeito.
- **Escolhida**: 1.
- **Por quê**: as três ações resolvem a mesma ativação por uma pessoa, com as mesmas barreiras (tarefa aberta, execução não pausada); o interpretador recebe as três pelo mesmo `apply`. A exceção acionada numa etapa delegada não leva o filho para a conclusão, como hoje (`resolveDelegatedStep`).
- **Fonte**: inventário do 03.2, achado 7; `Interpreter.apply` e `RunEvent` no `process-core`; `quadro/model/step-delegation.ts`, comentário de `resolveDelegatedStep`.

#### L4: o que o simulador e o diagrama usam do motor do navegador

- **Questão**: o diagrama (`viewer/process-run-viewer.tsx`, usado pela tela de execuções e pela simulação da 02) e a simulação importam tipos e funções de `plan.ts`, `run.ts`, `engine-states.ts`, `engine-places.ts`, `run-data*.ts` e `plan-compile.ts`, que o plano manda apagar.
- **Opções**: 1) decidir no 03.29, arquivo por arquivo, com a regra: sai toda lógica de execução; os tipos e as funções de desenho que a tela ainda usa passam a ser lidos do contrato da API (simulação e execução) ou ficam num módulo só de apresentação; ganha a decisão com o código à vista e o diagrama funcionando nas duas telas; perde a lista final só no 03.29. 2) decidir agora, arquivo por arquivo: perde, porque as telas de execução mudam antes (03.27 e 03.28) e a lista certa depende delas.
- **Escolhida**: 1, com a regra registrada aqui; cada arquivo entra neste relatório no 03.29.
- **Por quê**: o inventário marcou esses arquivos como "sai (?)" exatamente porque o destino dos tipos depende das telas reescritas; a regra mantém o objetivo da D2 (nenhuma execução no navegador) sem quebrar o diagrama.
- **Fonte**: inventário do 03.2, achado 3 e escolha I5.

#### L5: `@bufbuild/cel` no editor

- **Questão**: `validation-data.ts` e `field-initials.ts`, do editor, usam `cel-expressions.ts` e `expression.ts` (entradas declaradas e raízes das expressões); sem eles, o `@bufbuild/cel` e o `@bufbuild/protobuf` saem do catálogo.
- **Opções**: 1) decidir no 03.29: o que o editor ainda calcula com CEL no navegador passa a vir da validação do `process` (D1: "a validação no painel passa a chamar o backend"); o que for só leitura de texto (as raízes, as entradas declaradas) fica como função simples, sem a biblioteca; ganha a saída do `@bufbuild/cel` se nada mais precisar dele; perde a lista final só no 03.29. 2) manter o `@bufbuild/cel` no editor: perde, contra a D1.
- **Escolhida**: 1, com a regra registrada aqui.
- **Por quê**: a D1 tira do painel a avaliação das regras; a CEL do processo é avaliada no backend (P09).
- **Fonte**: inventário do 03.2, achado 4 e escolha I6; D1 no índice dos planos.

#### L6: execuções e tarefas simuladas no e2e

- **Questão**: o e2e simula no navegador só o `board` e o `process`, conferidos contra o OpenAPI de cada um; o `run` e o `task` têm uma rota cada no OpenAPI.
- **Opções**: 1) o 03.30 ganha os falsos do `run` e do `task` em `apps/frontend/backoffice-e2e/src/support`, conferidos contra o OpenAPI completo de cada um, gerado nos passos de rotas; ganha o padrão da P05 e da rule `login-required`; perde trabalho a mais no 03.30. 2) e2e contra o backend real: perde, contra a P05 (CI sem Floci).
- **Escolhida**: 1.
- **Por quê**: é a P05 (ADR 0028) e a rule `login-required` ("cada pedido e cada resposta são conferidos contra o OpenAPI do serviço dono").
- **Fonte**: inventário do 03.2, achado 11; `.agents/rules/login-required.md`; ADR 0028.

#### L7: a entrega em duas metades

- **Questão**: com o realinhamento e as lacunas acima, a entrega passa de 32 para mais de 40 passos, numa janela de 10/12 a 12/12.
- **Opções**: 1) seguir a saída que o plano já escreve: duas metades em ordem, "vínculo e início" e depois "tarefa, marcos e encerramento", cada uma com a tela dela e validada no fim; o motor do navegador só sai quando as duas estiverem prontas; uma issue (#6), e a divisão em PRs decidida no commit, pela regra de no máximo 100 commits por PR; ganha um ponto de conferência no meio sem mudar o registro no GitHub; perde nada do escopo. 2) abrir duas issues filhas e duas milestones: ganha o registro separado; perde, porque mexe no Project e no cronograma antes de haver commit, e o plano não pede isso. 3) uma entrega só, sem metades: perde o ponto de conferência numa entrega deste tamanho.
- **Escolhida**: 1.
- **Por quê**: é a recomendação escrita no plano ("Riscos": "separar 'vínculo e início' de 'tarefa, marcos e encerramento', cada metade com tela; o motor do navegador só sai quando as duas estiverem prontas") e a do agente de arquitetura (seção "Riscos"). O atraso provável em relação à janela fica no Registro e vai para o status update do Project no fechamento.
- **Fonte**: plano 03, "Riscos"; proposta de realinhamento, seção 8; rule `github-tracking` (100 commits por PR).
- **Ajuste** (10/12/2026, 13:44, ao reescrever o plano): a tela de cada metade é escrita e testada com o cliente simulado na porta quando o backend da metade fica pronto, mas a troca do painel para a API (rotas do BFF ligadas, telas lendo do backend) e a retirada do motor do navegador acontecem uma vez, depois da segunda metade. Opções: 1) troca única no fim; ganha nunca ter dois motores agindo sobre o mesmo cartão (o vínculo do navegador mora nos campos de transição, P06, e o do backend no `BoardBindingVersion`); perde a conferência pela tela da primeira metade, que fica no `flociTest` e no smoke do início. 2) trocar a tela do vínculo e do início na primeira metade, com o motor do navegador ainda ligado: perde, porque um movimento iniciaria uma execução em cada motor. Escolhida: 1. Fonte: plano 03, "Riscos" ("o motor do navegador só sai quando as duas estiverem prontas"); P06 no índice.

### 03.2b: o que entra na sonda do Floci

- **Questão**: o passo lista quatro verificações (barramento, regra, policy e redrive criados pelo Terraform; token por credenciais de cliente no Cognito; task ECS sem rota no ALB; função agendada pelo `serverless.yml`). A sonda atual (`infra/local/scripts/probe-orchestration.sh`) já cobre, pela CLI, a regra do EventBridge por `detail-type` entregando numa fila SQS e o Scheduler disparando uma Lambda; o repositório não tem serviço em container nem evento `schedule` em nenhum `serverless.yml`.
- **Opções**: 1) pôr na sonda só o que nenhum outro passo prova: a regra com `ScheduleExpression` disparando uma Lambda (o recurso que o evento `schedule` do Serverless gera) e uma task ECS sem ALB, com uma imagem que chama o Floci pela rede `process-platform-floci` e termina com código 0; o barramento, as regras, a policy e o redrive criados pelo Terraform ficam provados no "Pronto" do 03.3 (`apply` e um `PutEvents` por tipo chegando só na fila certa), e o token por credenciais de cliente no "Pronto" do 03.3b. Ganha: nenhuma verificação em dobro e nenhum Terraform dentro de uma sonda de CLI. Perde: a lacuna do Terraform aparece só no 03.3, um passo depois. 2) as quatro na sonda: ganha tudo num lugar; perde, porque repete o 03.3 e o 03.3b e põe o Terraform numa sonda que cria e apaga recursos de prefixo `probe-`.
- **Escolhida**: 1.
- **Por quê**: a sonda existe para o que o Floci executa sem teste em outro lugar (`infra/local/AGENTS.md`: "sonda do que o Floci executa"); os critérios do 03.3 e do 03.3b já exigem as outras duas provas.
- **Fonte**: `infra/local/scripts/probe-orchestration.sh` (`check_rule_filters_detail_type`, `check_schedule_fires_lambda`); `infra/terraform/envs/local/services/services.auto.tfvars` (`services = {}`); `rg schedule apps/backend/*/serverless.yml` sem resultado; plano 03, 03.3 e 03.3b.
- **Registro**: no momento da escolha, antes de mexer na sonda.

### 03.3c: forma do container local do Temporal

Registrada em 10/12/2026, 13:49, antes de editar o `infra/local`. A imagem e o modo (`server start-dev` com SQLite) vêm da E17, e o SSM pelo bootstrap, da E18; estas são as escolhas que sobram, todas do orquestrador.

- **Flags do `start-dev`**: conferidos na própria imagem (`temporal server start-dev --help`): `--namespace` cria o namespace na partida, `--search-attribute KEY=VALUE` registra o atributo, `--db-filename` guarda o banco em arquivo, `--ip` escolhe a interface. Escolhidos: namespace `${TEMPORAL_NAMESPACE:-process-platform-local}`, `--search-attribute workspaceId=Keyword` (o tipo `Keyword` filtra por igualdade, o que o reconciliador e o isolamento pedem; `Text` faria busca por palavras), `--ip 0.0.0.0` dentro do container. Fonte: saída do `--help` na imagem `temporalio/temporal:1.10.1@sha256:b228...`.
- **Onde fica o banco**: opções: 1) volume nomeado montado em `/home/temporal`, o único diretório da imagem do usuário `temporal` (uid 1000), com o arquivo `temporal.db` nele; ganha a posse certa no volume novo sem `user: root` nem `chown`; perde nada. 2) volume em `/var/lib/temporal`: o Docker o cria com dono `root`, e o processo não grava. Escolhida: 1. Fonte: `docker image inspect` (usuário `temporal`, sem `/var/lib/temporal`) e `ls -ld /home/temporal` na imagem.
- **Portas**: gRPC 7233 e a interface web 8233, publicadas só em `127.0.0.1` e configuráveis por `TEMPORAL_GRPC_PORT` e `TEMPORAL_UI_PORT` no `.env.example`, como as portas do Floci; ganha o teste e o `quarkusDev` no host falando com o servidor; as duas estavam livres (`ss -ltn`).
- **Saúde e partida**: `healthcheck` com `temporal operator cluster health` dentro do container, e o target `up` sobe o `temporal` junto com o `floci` (`--wait`), para o `status` e o `validate` o cobrirem. Opções: 1) no `up` padrão: ganha o ambiente completo num comando; perde cerca de 128 MiB a mais sempre ligados (00.8f). 2) perfil opcional do compose: ganha memória quando ninguém usa execução; perde, porque a 03 em diante precisa do motor em todo teste de integração. Escolhida: 1.
- **Endereço no SSM**: `temporal/frontend/address` = `temporal:7233`, o nome do serviço na rede `process-platform-floci`, onde o worker em container roda; o host usa `localhost:${TEMPORAL_GRPC_PORT}` por variável de ambiente, como já faz com o Floci (`localhost:4566` no host, `floci:4566` na rede). `temporal/namespace/name` = o namespace. Publicados por um seed novo, `init/floci/03-temporal.sh`, pelo `ssm_publish`.

### 03.3 a 03.4b: divisão do trabalho entre agentes

Registrada em 10/12/2026, 13:52, antes de abrir os agentes.

- **Opções**: 1) três agentes em paralelo, com listas de arquivos que não se cruzam: Terraform L2 do 03.3 (`infra/terraform/modules/sqs-queue/**`, `infra/terraform/modules/event-bus/**`, `infra/terraform/envs/local/data/**`), esquemas do 03.4 (`packages/contracts/**`) e extração das libs do 03.4b (`apps/backend/process/**`, `packages/process-graph/**`, `packages/process-cel/**`, `settings.gradle`, `gradle/verification-metadata.xml`); o orquestrador fica com o relatório, os planos, os ADRs e o 03.3b (`infra/terraform/modules/cognito/**`, `infra/terraform/modules/ecr/**`, `infra/terraform/envs/local/platform/**`); cada agente roda uma vez, no fim, só os testes do que mudou, pela trava `flock` do scratchpad e pelo `heavy-run`. Ganha: três passos independentes andando juntos, dentro do limite de 3 agentes. Perde: o orquestrador precisa conferir três retornos e registrar as escolhas de cada um antes do passo seguinte. 2) tudo em sequência pelo orquestrador: ganha um contexto só; perde horas numa janela de três dias e enche o contexto principal com a extração de 60 classes Java.
- **Escolhida**: 1.
- **Por quê**: os três passos não dependem uns dos outros (o 03.4 só escreve esquemas; o 03.3 só cria recursos; o 03.4b só move código do `process`), e a rule `agent-orchestration` permite até 3 agentes com listas exclusivas.
- **Fonte**: plano 03 (03.3, 03.4, 03.4b); `.agents/rules/agent-orchestration.md`.

### 03.3: índices das tabelas e tipo dos comandos internos

- **Índices**: opções: 1) índices genéricos `gsiN` com atributos `gsiNpk` e `gsiNsk`, como o `access` e o `board` já fazem, e o significado de cada um no README do serviço: no `board`, o `gsi3` passa a ser o de outbox pendente; no `run`, `gsi1` (execuções do workspace por estado), `gsi2` (execuções do cartão) e `gsi3` (outbox pendente); no `task`, `gsi1` (tarefas do workspace por estado), `gsi2` (tarefas do quadro por estado) e `gsi3` (outbox pendente). Ganha: o padrão de tabela única do repositório e índices que servem a outras consultas depois. Perde: o nome não diz o uso. 2) índices com nome de uso (`byCard`, `pendingOutbox`): ganha clareza no nome; perde o padrão das duas tabelas que já existem. Escolhida: 1. Fonte: `infra/terraform/envs/local/data/main.tf` (`gsi1` e `gsi2` no `access` e no `board`, com o uso no comentário e no README do serviço).
- **Tipo dos comandos internos do `run`**: opções: 1) `run.cancel-requested.v1`, `run.pause-requested.v1` e `run.resume-requested.v1`, com a versão no nome como todo `type` do envelope (ADR 0032), sem esquema no `contracts`; ganha uma regra só para o formato do `type`; perde nada. 2) sem versão, como o primeiro texto do ADR 0040: perde, porque o envelope exige `<nome>.v<n>`. Escolhida: 1, com a tabela do ADR 0040 corrigida. Fonte: ADR 0032, "Envelope do evento".

### 03.3b: cliente de máquina do `run` e repositório do worker

Registrada em 10/12/2026, 13:54, antes de editar o Terraform da plataforma.

- **Prova antes do código** (03.2b, item do Cognito): no pool local, um servidor de recursos e um client temporários (`probe-api`, `probe-machine`) com `client_credentials`; o `POST /cognito-idp/oauth2/token` do Floci devolveu `Bearer` de 3600 s com `token_use` `access`, `scope` `probe-api/read` e o `client_id` no token. Os dois foram apagados em seguida. O Floci 2.6.0 cobre o fluxo, e a lacuna C11 do realinhamento fica sem contorno.
- **Como o módulo `cognito` ganha o client de máquina**: opções: 1) duas variáveis novas e opcionais, `resource_servers` (identificador, nome e escopos) e `machine_clients` (nome e escopos), com client confidencial só de `client_credentials`, sem URL de retorno, e saídas próprias de ID e segredo; ganha o client de pessoa (`clients`, só `code`) intacto e cada tipo com as regras dele; perde duas variáveis a mais. 2) um campo de fluxo no mapa `clients`: perde, porque mistura numa variável dois clients com regras diferentes (URLs obrigatórias num, proibidas no outro). Escolhida: 1.
- **Nome do servidor de recursos e do escopo**: `process-platform-services` com o escopo `processes.read` (leitura das versões publicadas no `process`). Opções: 1) um servidor de recursos da plataforma, com um escopo por permissão de máquina; ganha um lugar para os próximos clients de máquina (os workers Go da 07); perde nada. 2) um servidor por serviço consultado (`process`): perde, porque cada consulta nova criaria um servidor. Escolhida: 1. A conferência do escopo no `process` é do 03.10b.
- **Segredo e contrato**: o segredo do client em `process-platform/local/run/cognito-client` no Secrets Manager, como o do painel, e no SSM só `run/cognito-client/id` e `run/cognito-client/secret-arn` (ADR 0004).
- **Repositório do worker**: `run-worker` entra em `container_services` do `terraform.tfvars` da plataforma, o caminho que a env já usa para criar o repositório `process-platform-<serviço>` e publicar `<serviço>/ecr-repository/{name,arn,url}`; nenhum recurso novo fora dele.
- **Fonte**: `infra/terraform/modules/cognito/main.tf` (client só com `code`), `infra/terraform/envs/local/platform/identity.tf` e `main.tf` (ECR por `container_services`, contrato L1); saída do `curl` no Floci.

### 03.3b: como validar o Terraform enquanto o Gradle está em obra

- **Questão**: a primeira rodada da validação da plataforma falhou antes do `terraform fmt`: o plugin `@nx/gradle` estourou os 120 s montando o grafo do Nx ("Gradle project graph generation timed out after 120 seconds"), com o agente do 03.4b criando as libs Java ao mesmo tempo.
- **Opções**: 1) rodar os alvos do Nx do Terraform com `NX_GRADLE_DISABLE=true`, que tira do grafo só os projetos do Gradle (a env e os módulos do Terraform não dependem deles); ganha os mesmos alvos e o mesmo `TF_DATA_DIR` do `project.json`; perde nada para esta validação. 2) aumentar `NX_GRADLE_PROJECT_GRAPH_TIMEOUT`: perde, porque o grafo do Gradle muda enquanto o agente edita, e a espera não garante nada. 3) esperar o agente do 03.4b terminar: perde tempo sem ganho para o Terraform.
- **Escolhida**: 1, só para os alvos do Terraform e do `infra/local`; os alvos de Java continuam com o grafo completo.
- **Fonte**: `/tmp/claude-1000/s/543096109970/scratchpad/03-3b-validate.log` (mensagem do Nx, que sugere a própria variável); `infra/terraform/envs/local/platform/project.json`.
- **Registro**: no momento da escolha, antes da segunda rodada.

### 03.3b: prova do token do client de máquina

- **Questão**: o "Pronto" do 03.3b pede um token do client do `run` saindo do `/oauth2/token` do Floci, mas o hook de segurança da sessão recusa ler o segredo no Secrets Manager pela CLI ("Direct secret fetching is blocked"), e o `asm-exec`, que injetaria o segredo só na execução, não está instalado.
- **Opções**: 1) conferir agora só os metadados do client (fluxo `client_credentials`, escopo `process-platform-services/processes.read`, sem URL de retorno, com segredo; o ID do SSM igual ao do client) e passar a prova do token deste client ao 03.10b, quando o worker lê o segredo pelo próprio código; o fluxo em si já foi provado no mesmo pool com o client temporário; ganha a proteção do hook intacta; perde a prova com este client um passo depois. 2) ler o segredo por outro caminho que o hook não pegue: perde, porque é contornar uma proteção de segurança. 3) instalar o `asm-exec`: perde, porque é ferramenta nova sem pedido.
- **Escolhida**: 1.
- **Fonte**: mensagem do hook; `command -v asm-exec` sem resultado; `aws cognito-idp describe-user-pool-client` (fluxo, escopo, URLs e presença do segredo, sem imprimir o segredo).
- **Registro**: 10/12/2026, 14:12, antes de marcar o passo.

### 03.4: escolhas dos esquemas, do retorno do agente de contratos

Origem: retorno do agente dos esquemas (`packages/contracts`), lido em 10/12/2026, 14:14; retorno completo em `/tmp/claude-1000/s/543096109970/scratchpad/03-4-retorno.md`. As escolhas D1 a D17 foram adotadas pelo orquestrador no momento da leitura, antes do passo seguinte; a recomendação de cada uma é do agente. O ajuste do D4 vem logo depois delas.

#### D1. O agregado do envelope em cada mensagem

- **Questão**: o que são `aggregateId` e `aggregateVersion` em mensagens que não são do cartão.
- **Opções**: (1) o agregado que o produtor grava: cartão no `board`, execução no `run`, tarefa no `task`; ganha a ordem por agregado do ADR 0032 com a revisão que o produtor de fato incrementa; perde o uniforme "sempre o cartão". (2) sempre o `cardId`: o `run` e o `task` não têm a revisão do cartão, então o número não teria sentido. (3) sempre o `runId`: a reserva do início e o movimento do marco acontecem no cartão, na transação do `board`.
- **Escolhida**: 1.
- **Por quê**: o consumidor confere a ordem pela revisão do agregado do produtor; o `run.start-requested.v1` nasce na transação do cartão e a projeção da execução tem a revisão dela.
- **Fonte**: ADR 0032 ("A ordem por agregado é conferida pelo `aggregateVersion`"); ADR 0040 (reserva no cartão; atividade grava a projeção da execução e a outbox); esquemas existentes (`aggregateId` é o cartão).

#### D2. O teste do envelope e o `origin` fixo por serviço

- **Questão**: o teste `mantém o mesmo envelope em todos os esquemas` compara a definição inteira de cada propriedade, inclusive a `description` e o `const` do `origin`; com `origin` `run` e `task` e descrições por agregado, ele falharia.
- **Opções**: (1) comparar a estrutura sem a `description` e sem o `const` do `origin`, e testar à parte que o `origin` é um dos serviços (`board`, `run`, `task`); (2) manter as descrições idênticas em todos os esquemas e mexer nos dois esquemas existentes; perde a descrição por agregado e toca arquivo que não pedi; (3) apagar a comparação do envelope; perde a garantia de que os tipos e limites são iguais.
- **Escolhida**: 1.
- **Por quê**: o pedido manda `origin` fixo no serviço que publica, então a premissa antiga do teste (`origin` igual em todos) deixou de valer; o que o teste protege (`type`, `minLength`, `minimum`, `pattern`, `required` iguais) continua conferido. Os números do teste (2 e 18) e a lista de esquemas mudaram porque os arquivos mudaram.
- **Fonte**: `packages/contracts/src/check-contracts.spec.ts` (antes: linhas 68 a 95); pedido do passo.

#### D3. Nomes dos campos

- **Questão**: como chamar a ativação, a chave da etapa, o marco, o gatilho e a versão do processo.
- **Opções e escolha**: `activationId` (opção: `token`, o nome interno do interpretador; escolhi o termo do plano, `Activation` no `run-core`, e a descrição diz que é a ficha `token-<n>`); `step` (o endereço `<subprocesso>/<nó>`, o que `RunEvent.step` exige, em vez de uma chave de dados da etapa, que `RunStep.key` pode ser nula); `stepName` e `nodeKind` (valores de `NodeKind.value()`); `milestone` e `milestones` (o texto que o documento grava, como `RunEffect.MilestoneReached.milestone` e `BoardMilestoneLane.milestone`; alternativa `milestoneKey`); `bindingKey` e `bindingVersion` (a rota `.../bindings/{bindingKey}`); `processVersion` (o `{number}` de `.../versions/{number}`, inteiro >= 1); `trigger` com `column` e `manual` (alternativas: `startedBy`, `source`).
- **Por quê**: manter o vocabulário que o código e o OpenAPI já usam, para o adaptador não traduzir nome.
- **Fonte**: `RunEffect.java`, `RunEvent.java`, `RunStep.java`, `RunToken.java`; `milestones.ts`; `apps/backend/process/openapi/openapi.yaml` (`versions/{number}`); plano 03, tabela de rotas.

#### D4. Formato do identificador da tarefa

- **Questão**: como derivar o `taskId` da execução e da ativação para a repetição não criar outra tarefa.
- **Opções**: (1) `<runId>:<activationId>`, por exemplo `e7f8a9b0-...:token-3`; legível em log e rota, sem dependência de hash; o `:` não aparece em UUID nem em `token-<n>`, então não há colisão. (2) UUID por nome (v3 ou v5) de `runId` e ativação: tamanho fixo e cara de ID, mas pede combinar algoritmo e namespace entre linguagens, e esconde a origem. (3) hash hexadecimal (SHA-256): tamanho fixo, ilegível.
- **Escolhida**: 1, só documentada na descrição; o esquema não impõe `pattern`, como nenhum ID dos esquemas existentes.
- **Por quê**: só o `run` gera o `taskId`; o `task` nunca o recalcula. A ficha nunca se repete na execução (`token-<n>` em sequência).
- **Ressalva**: o `:` é legal em segmento de caminho (RFC 3986), mas o `taskId` vai em `GET .../tasks/{taskId}`; se a API do `task` preferir ID opaco, troca-se a derivação (opção 3, por exemplo) sem mudar o esquema.
- **Fonte**: `RunToken.java` ("o id muda a cada parada"); `RunFlow.java:112` (`"token-" + nextToken`); ADR 0040; plano 03.12.

#### D5. `nodeKind` restrito aos seis tipos que esperam pessoa

- **Questão**: quais tipos de nó a mensagem aceita.
- **Opções**: (1) texto livre; (2) os 18 de `NodeKind`; (3) só os que esperam pessoa: `task`, `human-task`, `approval`, `decision`, `inclusive-split`, `subprocess` (sem canvas interno).
- **Escolhida**: 3.
- **Por quê**: o pedido diz "etapa que pede pessoa"; `RunStep.waiting()` devolve `PERSON` só para esses. Pega o produtor que mandar `automated-task`. **Custo**: um tipo novo que espere pessoa pede mudança no esquema (acrescentar valor de enum é incompatível para quem valida estrito).
- **Fonte**: `RunStep.java` (`resolution()`, `waiting()`, `COMPLETE_KINDS`, `CHOOSE_KINDS`, `ACTIVITY_KINDS`), `NodeKind.java`.

#### D6. `resolution` amarrada a `choices`

- **Questão**: o que `choices` precisa ser em cada resolução.
- **Opções**: (1) `choose` exige ao menos 1 e `complete` exige vazia, por `if`/`then`/`else`; (2) só tipar a lista.
- **Escolhida**: 1.
- **Por quê**: o interpretador só devolve opções na resolução `CHOOSE`; o consumidor não precisa adivinhar.
- **Fonte**: `RunOpenSteps.java` (`choicesOf`, `pending ? step.resolution() : null`), `RunOpenStep.java`.

#### D7. O que cada item de `choices`, `exceptions` e `fields` carrega

- **Questão**: quanto do `RunOpenStep` entra na mensagem.
- **Opções**: (1) `{id, name}` para saídas e exceções, e `{id, label, type, required, options?}` para campos; (2) incluir `trigger`, `interrupting`, `key`, `initial`.
- **Escolhida**: 1.
- **Por quê**: é o que a pessoa vê e o que a decisão devolve (`RunEvent.Raise` leva só o id da exceção; `Choose`, os ids das saídas; `values`, o id do campo). `label` aceita vazio porque o interpretador usa "Campo N" quando está vazio. `options` é opcional e só vale em `choice`, sem regra no esquema.
- **Fonte**: `RunOpenStep.java`, `StepField.java` (`nameAt`), `RunEvent.java`.

#### D8. O que deixei fora do `task.dispatched.v1` (lacunas a decidir, nada foi perdido: acrescentar campo opcional é compatível)

- `multiple` (várias saídas): derivável de `nodeKind == inclusive-split` (`RunStep.allowsManyChoices`); a descrição de `nodeKind` e de `exits` diz isso.
- `initialValues` (valores iniciais calculados por expressão dos campos): a tela do `task` só os teria se a mensagem os levasse. **Decisão pendente do orquestrador**: sem eles, o formulário abre sem preenchimento inicial.
- `role` (papel ou raia), prazos (`dueIn`, `deadline`) e `within` (nomes dos subprocessos): o plano pede tarefa "mínima" (sem atribuição), e o pedido não os lista.
- **Quais exceções entram em `exceptions`**: `RunOpenStep.exceptions` traz todas as presas à etapa, inclusive as de gatilho `timeout`. A descrição diz "que a pessoa pode acionar"; o produtor decide se filtra as de tempo. Vale conferir.
- **Fonte**: `RunOpenStep.java`, `RunStep.java`, plano 03 (HumanTask mínima).

#### D9. Regras do `task.decided.v1`

- **Questão**: o que é obrigatório em cada ação, e o que `values` aceita.
- **Opções**: (1) sempre obrigatórios: `taskId`, `runId`, `activationId`, `step`, `action`; `choose` exige `exits` (ao menos 1, sem repetição); `raise` exige `exception`; `complete` não exige nada; nenhum campo é proibido por ação (objeto aberto, como os existentes); (2) proibir `exits` fora de `choose` e `exception` fora de `raise` (`not required`): mais estrito, mas a política do projeto é objeto aberto.
- **`values`**: mapa com `additionalProperties` tipando o valor como texto, número, booleano ou nulo. **Nulo entra** porque `RunEvent.copy` o preserva ("o valor nulo fica no mapa, porque é um valor recusado pelo campo"); sem nulo, o produtor que mandasse nulo travaria na validação do publicador. **`note`**: texto sem `minLength` (vazio é aceito, para não travar a outbox por uma nota em branco).
- **Escolhida**: 1.
- **Fonte**: `RunEvent.java` (`Complete`, `Choose`, `Raise`, `copy`); plano 03.13 e L3.

#### D10. `run.decision-rejected.v1`: valores do motivo

- **Questão**: texto dos três motivos.
- **Opções**: (1) snake_case alinhado aos códigos de erro da API (`run_paused`, `run_closed`, `step_already_resolved`); (2) kebab-case, como os tipos de nó.
- **Escolhida**: 1; enum fechado, porque o `task` age de forma diferente em cada um (pausa: a tarefa volta a aberta; encerrada ou etapa já resolvida: superada).
- **Fonte**: plano 03.13 e 03.19 (`409 run_paused`); ADR 0040 (tabela, linha `run.decision-rejected.v1`).

#### D11. `card.milestone-applied.v1`

- **Questão**: valores de `result`, obrigatoriedade de `columnId` e formato do motivo.
- **Opções**: `result`: `applied` e `refused` ("recusado" do pedido; o termo do código é `RunRefusal`; alternativa `rejected`, que já nomeia a decisão recusada). `columnId` sempre obrigatório (destino do movimento, aplicado ou recusado) em vez de só no aplicado. `reason`: (1) texto livre não vazio, com o código da regra do `board` (`column_removed`, `column_locked`, `card_archived`), obrigatório em `refused`; (2) enum fechado.
- **Escolhida**: `applied`/`refused`; `columnId` sempre; `reason` aberto.
- **Por quê**: o conjunto de recusas cresce com as regras do `board` (`column_locked`, `column_wip_limit`, `card_blocked` já existem na API), e o `run` só repassa o motivo ao workflow; fechar o enum pediria versão nova a cada regra. A correlação com o pedido é o `causationId` (o `eventId` do `card.milestone-requested.v1`), sem campo no corpo.
- **Fonte**: plano 03.14; ADR 0040; relatório da 03, E9 e C4.

#### D12. `run.closed.v1`: causa, desfecho e motivo

- **Questão**: como juntar "resultado nomeado" e "causa (concluída, cancelada, falha)".
- **Opções**: (1) `cause` (`completed`, `cancelled`, `failed`) sempre; `outcome` `{kind, label}` obrigatório só quando `cause` é `completed`; `reason` opcional; (2) `outcome` sempre, com um desfecho inventado para cancelamento e falha; (3) um só enum com os quatro nomes do plano (`aprovado`, `devolvido`, `cancelado`, `falha`).
- **Escolhida**: 1.
- **Por quê**: o desfecho nomeado pertence ao Fim que o processo declara (`RunStep.Outcome`, tipos `completed`, `rejected`, `cancelled`, `expired`, `other` mais o rótulo); cancelamento e falha não percorreram um Fim. Inventar desfecho (opção 2) mistura "falhou" com o desfecho `other` do desenho. `reason` é texto da falha ou o que a pessoa disse ao cancelar, opcional como o pedido ("quando houver").
- **Divergência a decidir**: o plano 03.17 lista `aprovado`, `devolvido`, `cancelado`, `falha`; o pedido deste passo manda `cause` mais o resultado nomeado, e foi o que segui. O que o `board` faz com o `outcome` ao aplicar `processEndMovesCard` (olha o `kind`, o `label`?) não está definido nas fontes que li: o consumidor precisa fixar isso.
- **Fonte**: `RunStep.java` (`Outcome`); plano 03.10, 03.17; ADR 0040 (linha `run.closed.v1`).

#### D13. `run.start-requested.v1`

- **Questão**: `milestones` obrigatória? vazia? repetida?
- **Escolhida**: obrigatória (o produtor sempre sabe a lista), pode ser vazia, sem repetição (`uniqueItems`), cada chave não vazia. `bindingVersion` e `processVersion` inteiros >= 1. `trigger` obrigatório.
- **Por quê**: o workflow só pede e espera os marcos da lista (E8); lista ausente seria ambígua com "nenhum marco".
- **Fonte**: relatório da 03, E8; pedido do passo.

#### D14. `actor` e `eventId` por mensagem

- **Escolha**: o esquema mantém `actor` como `string` com `minLength` 1 (igual ao envelope); a descrição diz quem entra: pessoa (início, decisão, pausa, retomada e cancelamento) ou `system` (abertura de etapa, recusa, marco pedido e aplicado, encerramento sem pessoa). Nas mensagens do `run`, a descrição do `eventId` diz que é determinístico (execução e passo), como o ADR 0040 manda. `causationId` diz a causa direta de cada mensagem.
- **Por quê**: fixar `const` ou `pattern` no `actor` quebraria a igualdade do envelope entre esquemas; é documentação.
- **Fonte**: ADR 0037 (linha 79), ADR 0040, ADR 0032.

#### D15. Sem `maxLength`, `maxItems` nem `pattern` de ID

- **Questão**: os "limites coerentes com os existentes".
- **Conferido**: os dois esquemas existentes usam ID como `string` com `minLength` 1, sem `maxLength` nem `pattern` de ID, e não fecham os objetos. O OpenAPI do `board` usa `maxLength` 80 a 255 nos nomes, mas isso é da API, não do contrato de mensagem.
- **Escolhida**: seguir os existentes (sem `maxLength`, `maxItems` ou `pattern` de ID; `minLength` 1 nos textos obrigatórios; `uniqueItems` nas listas de chaves e de saídas). Lacuna: o corpo da mensagem não tem teto de tamanho (o SQS limita a 256 KB); se quiserem teto, entra num esquema novo em lote, não por esquema.
- **Fonte**: `schemas/card.created.v1.json`, `card.moved.v1.json`; README do `contracts`.

#### D16. Regras entre campos por `if`/`then`/`else` dentro do `body`

- **Questão**: como expressar "`choose` exige `exits`" etc. no JSON Schema.
- **Escolhida**: `allOf` com `if`/`then`/`else` dentro do `body`. O Ajv em modo estrito (`strictRequired`) exige que o `then` declare `properties` com o campo que o `required` cita, então cada `then` traz `properties: {campo: {}}` ou o tipo do campo.
- **Ressalva**: não conferi o `com.networknt:json-schema-validator` (Java, linha 2.x pelo ADR 0031) com estas regras; essa conferência fica para o publicador do Java.
- **Fonte**: erro do Ajv na primeira geração (`strict mode: required property "reason" is not defined`); ADR 0031.

#### D17. Outras

- Exemplos: UUIDs no formato dos existentes; `taskId` de exemplo `e7f8a9b0-c1d2-4e3f-8a4b-5c6d7e8f9a0b:token-3`; chaves de marco em PT-BR ("Em análise", "Aprovado") por serem dado do usuário.
- Descrição dos esquemas: "Comando" para `run.start-requested`, `task.dispatched` e `card.milestone-requested` (o consumidor executa uma operação) e "Evento" para os demais.
- Cada esquema tem os exemplos inválidos comuns (`body-as-text`, `other-origin`) mais os do erro típico daquele corpo.

#### Ajuste do orquestrador ao D4: separador do `taskId`

- **Questão**: o `taskId` vai no caminho (`GET .../tasks/{taskId}` e `POST .../tasks/{taskId}/decisions`), passando pelo BFF em Go, pelo API Gateway do Floci e pelo JAX-RS.
- **Opções**: 1) trocar o separador para `.` (`<runId>.<activationId>`, por exemplo `e7f8...9a0b.token-3`): o ponto é caractere não reservado na RFC 3986 e nunca pede codificação; continua legível e sem colisão (não aparece em UUID nem em `token-<n>`); perde nada, porque o esquema só documenta a forma na descrição. 2) manter o `:`: é válido em segmento de caminho, mas alguns roteadores o tratam como especial, e um cliente pode codificá-lo como `%3A`; o risco só apareceria nos testes de rota.
- **Escolhida**: 1, aplicada na descrição do `task.dispatched.v1` e nos 40 exemplos que usavam o `:`.
- **Fonte**: RFC 3986, seção 2.3 (caracteres não reservados); D4 acima.
- **Registro**: 10/12/2026, 14:16, antes de validar de novo o `contracts`.

#### Tamanho do `check-contracts.spec.ts` depois do 03.4

- **Questão**: o spec passou de 297 para 340 linhas, acima da referência de ~300 da rule `file-size-limits`, que manda avisar e propor a decomposição, sem quebrar de forma mecânica.
- **Opções**: 1) manter num arquivo: o spec testa um módulo só (`check-contracts.ts`) e continua coeso (envelope, esquemas e exemplos do mesmo conferidor); 13% acima de uma referência que a própria rule chama de heurística. 2) separar os testes do envelope num `check-contracts-envelope.spec.ts`: ganha dois arquivos menores; perde a divisão por tamanho de um mesmo assunto, que a rule desaconselha.
- **Escolhida**: 1, com o aviso registrado aqui.
- **Fonte**: `.agents/rules/file-size-limits.md` ("Os números são heurísticas de coesão"; "Não quebre módulo de forma mecânica"); retorno do agente de contratos.
- **Registro**: 10/12/2026, 14:18.

### 03.4b: escolhas da extração das libs, do retorno do agente

Origem: retorno do agente da extração (`process-graph` e `process-cel`), lido em 10/12/2026, 14:22; retorno completo em `/tmp/claude-1000/s/543096109970/scratchpad/03-4b-retorno.md`. As escolhas D1 a D13 foram adotadas pelo orquestrador no momento da leitura, antes do passo seguinte; a recomendação de cada uma é do agente. As duas que ele deixou para o mantenedor estão resolvidas logo depois, pelo caminho recomendado.

#### D1: Como a lib `process-graph` deixa de depender do `ProcessError`

- **Questão**: o fecho de `Interpreter` e `RunCompiler` traz o `ProcessError` (erro de domínio do `process`, com 10 códigos e a lista de `ValidationIssue`) só por causa do `SubprocessCall`, que mistura a verificação de profundidade e a leitura das chamadas de um grafo com a fábrica `of(called, published)`, que lança `ProcessError.invalidInput`. A lib não pode depender do `process-core`.
- **Opções**:
  1. Mover `ProcessError` (e `ValidationIssue` e `Severity`, que ele puxa) para a lib. Ganha: nenhuma edição no `SubprocessCall`. Perde: o erro do `process` (`name_taken`, `forbidden`, `idempotency_key_reused`...) passa a morar numa lib que o `run` também usará; o `run` herdaria códigos que não são dele; 3 classes a mais na lib; muda o pacote de uma classe usada em 43 arquivos.
  2. A lib ganha uma exceção própria e o `process-core` a traduz para `ProcessError`. Ganha: `SubprocessCall.of` fica inteiro na lib. Perde: muda o caminho do erro (nova exceção, tradução em cada chamador), e é mudança de comportamento no limite do código.
  3. Separar o `SubprocessCall` por responsabilidade: a lib fica com o que o compilador e a validação precisam do grafo (`MAX_DEPTH`, `depthOf`, `calledIn`), numa classe nova `SubprocessCalls`; o `process-core` fica com o `SubprocessCall` (o registro, a fábrica `of` e as duas mensagens de recusa), que passa a usar a `SubprocessCalls`. Ganha: nenhuma mudança de comportamento, o `ProcessError`, o `ValidationIssue` e o `Severity` ficam no `process-core`, e a lib sai com 57 classes em vez de 60. Perde: uma classe nova de 3 funções e a divisão do `SubprocessCallTest`.
- **Escolhida**: 3.
- **Por quê**: o interpretador só usa a profundidade máxima; a fábrica `of` é da modelagem (cópia do desenho na escolha da versão) e nem tem chamador em código de produção, só no teste. A opção 3 não muda o que o `process` devolve e deixa os erros do `process` no `process`.
- **Fonte**: `SubprocessCall.java` (o `ProcessError` só aparece em `of`); `RunCompiler.java:254` (só usa `MAX_DEPTH`); `rg SubprocessCall` (a fábrica `of` só tem chamador em `SubprocessCallTest`); fecho calculado por script sobre as referências de tipo (60 classes e 4.722 linhas com o `ProcessError`; 57 sem `ProcessError`, `Severity` e `ValidationIssue`).

#### D2: Pacotes internos da `process-graph`

- **Questão**: a regra `services-java` define os pacotes de um serviço (`domain/model`, `domain/port/out`...) e o gerador `lib-java` cria o pacote base `dev.processplatform.process.graph`, mas nenhuma fonte diz como uma lib de domínio organiza o que há dentro (as libs existentes são só de adaptadores, e planas).
- **Opções**:
  1. Manter as camadas do núcleo de onde o código sai: `dev.processplatform.process.graph.domain.model` e `dev.processplatform.process.graph.domain.port.out`. Ganha: o mesmo caminho relativo de hoje, nenhum nome de camada inventado (a rule lista exatamente `domain/model` e `domain/port/out`), e a troca de pacote nos arquivos do `process-core` é só o prefixo. Perde: dois níveis de pasta numa lib.
  2. Tudo plano em `dev.processplatform.process.graph` (como `rest-errors` e `board-persistence`). Ganha: menos pastas. Perde: 57 classes e a porta misturadas, e as libs existentes são de adaptadores, não de domínio.
- **Escolhida**: 1.
- **Por quê**: segue a convenção que a rule já dá para código de domínio e não inventa estrutura (`conventions-first`). **Lacuna a levar ao mantenedor**: a rule não cobre a organização interna de uma lib de domínio; vale registrar a decisão em `services-java` depois que ele confirmar.
- **Fonte**: `apps/backend/.agents/rules/services-java.md` (seção "Pacotes"); `tools/serverless/src/generators/lib-java` (pacote base por palavra do nome); `packages/board-persistence` e `packages/rest-errors` (planas).

#### D3: Pacote do `process-cel`

- **Opções**: (1) plano em `dev.processplatform.process.cel` (as 4 classes do adaptador): igual às libs de adaptadores existentes. (2) `dev.processplatform.process.cel.adapters.out.expression`: mantém o caminho de hoje; perde porque são 4 classes e a lib só tem adaptador.
- **Escolhida**: 1.
- **Por quê**: o pacote que o gerador cria é o da lib, e `board-persistence` e `rest-errors` (libs de adaptadores) são planas; a camada `adapters/out` descreve a posição dentro de uma aplicação, e a lib inteira é o adaptador.
- **Fonte**: `packages/board-persistence/src/main/java/dev/processplatform/board/persistence` (37 classes planas); gerador `lib-java`.

#### D4: O `CelExpressionEngine` deixa de ser bean por anotação

- **Questão**: a classe tem `@ApplicationScoped` e o `UseCases` recebe o `ExpressionEngine` por injeção. Na lib, a anotação exigiria a API do CDI e um `beans.xml`.
- **Opções**:
  1. Manter `@ApplicationScoped` na lib (com `jakarta.enterprise.cdi-api` e `META-INF/beans.xml`, como a `board-persistence`). Ganha: nenhuma mudança no `process`. Perde: a lib deixa de ser Java sem framework, e o `run` vai usá-la dentro do workflow do Temporal (P09), onde o objeto é criado sem injeção do CDI (inferência minha sobre como o SDK do Temporal instancia o workflow, a confirmar no 03.10).
  2. Tirar a anotação e produzir o bean no `UseCases` (`config/`, a raiz de composição). Ganha: a lib só depende do `dev.cel` e da porta; o `process` continua com o mesmo bean. Perde: um método produtor de 3 linhas no `UseCases`.
- **Escolhida**: 2.
- **Por quê**: a porta e o adaptador ficam sem container de DI no núcleo, como pede o `AGENTS.md` de `apps/backend` ("Sem container de DI no núcleo", a raiz de composição é o `config/`), e o comportamento do `process` não muda.
- **Fonte**: `apps/backend/AGENTS.md` (Núcleo e entrypoints); `apps/backend/.agents/rules/services-java.md` (`config/` é a raiz de composição); plano 03 P09.

#### D5: Quais testes e quais fixtures vão para a `process-graph`

- **Questão**: separar o que testa só as classes da lib do que testa as da modelagem.
- **Critério**: o teste vai para a lib quando todos os tipos de produção que ele usa estão na lib (script sobre as referências de tipo). Foram 9 testes: `InterpreterTest`, `InterpreterDecisionTest`, `InterpreterParallelTest`, `InterpreterSignalsTest`, `InterpreterSubprocessTest`, `NodeTypesTest`, `RunCompilerTest`, `RunFieldValuesTest` e `RunNumbersTest`. Os que misturam lib e modelagem ficam no `process-core` e importam a lib.
- **Fixtures compartilhadas**: `TestGraphs`, `RunGraphs`, `RunDriver` e `ScriptedExpressions` são usados pelos testes da lib e pelo `SimulationTest`/validadores do core. **Opções**: (1) copiar para os dois (duplica); (2) `testFixtures` da `process-graph`, usado pelo core (`testImplementation testFixtures(project(':process-graph'))`). **Escolhida**: 2, que é o mecanismo que o `process-core` já usa para os fakes. A `TestGraphs` tem duas funções (`keys` e `issue`) que dependem do `ValidationIssue` (modelagem): ficam numa classe nova `TestIssues` no `process-core`, em vez de a lib depender do `process-core`.
- **Fonte**: `core/build.gradle` (`java-test-fixtures`); script `tests.py` sobre as referências.

#### D6: Gerador com `--skipGradle` e execução

- **Opções**: rodar o gerador com o Gradle (formata e grava o lock do exemplo `Greeter`) ou com `--skipGradle`. **Escolhida**: `--skipGradle`, depois apaguei o `Greeter` e o `GreeterTest` de exemplo (`trash`) e regenero os locks uma vez, no fim, com as dependências finais (evita duas execuções do Gradle, com a máquina no limite de memória). O `--dry-run` rodou antes, para as duas libs.
- **Fonte**: `.agents/rules/agent-orchestration.md` (validação uma vez, sem repetir); rule `resource-safety`.

#### D7: As classes de `Run*` que o interpretador não usa ficam no `process-core`

- **Questão**: `RunOpenSteps`, `RunOpenStep` e `RunStepStates` só dependem de classes da lib, mas só `Simulation` e `SimulationResult` as usam (a projeção das etapas abertas da simulação).
- **Opções**: (1) deixar no `process-core` e tornar públicas as classes da lib que elas usam (`RunExpressions`, `RunFieldValues`, `RunNumbers`, `RunPlace`, `RunRefs` e o que o `Simulation` usa). Ganha: segue o pedido ("`Interpreter` e as classes `Run*` que ele usa") e a lib não carrega a projeção da simulação. Perde: mais classes públicas na lib. (2) Mover as três para a lib: ganha classes fechadas e pacote-privadas; perde porque a lib passa a ter o que o `run` talvez nem use, sem evidência, e foge do fecho pedido.
- **Escolhida**: 1.
- **Por quê**: o escopo pedido é o fecho de `Interpreter` e `RunCompiler`; o `run` vai pedir o que precisar quando for usar.
- **Fonte**: pedido do passo; `rg RunOpenSteps` (só `Simulation`, `SimulationResult` e o teste/resposta REST da simulação).

#### D8: Como achar os erros de compilação da extração

- **Questão**: a troca de pacote expõe tudo o que era pacote-privado e passou a ser usado entre projetos; o Gradle para no primeiro projeto que falha e a fila da trava `heavy.lock` (várias sessões na máquina) leva minutos por rodada.
- **Opções**: (1) só `./gradlew compile*` a cada correção (uma rodada por erro). (2) Um `javac` direto, uma vez por rodada, sobre todas as fontes de `process-graph`, `process-core` (main, testFixtures e test) com os JARs do cache do Gradle, que lista todos os erros de uma vez; depois, o Gradle de verdade. Ganha: menos rodadas na fila. Perde: um comando fora do Gradle (só diagnóstico, nada do resultado vem dele).
- **Escolhida**: 2, pela mesma trava e pelo `heavy-run`. O resultado que vale é o do Gradle e dos testes.
- **Fonte**: `.agents/rules/agent-orchestration.md` (uma trava única); log das rodadas na fila.

#### D9: Os testes mistos de `process-core` que testam classes da lib são divididos

- **Questão**: `GraphModelTest`, `FieldValuesTest` e `DataKeysTest` ficaram no core pelo critério do D5 porque cada um tem um teste ou uma asserção de classe da modelagem, mas quase tudo neles testa classes da lib (`Graph`, `Node`, `NodeData`, `Duration`, `CalendarText`, `Names`, `DataKeys`, `OfferedStep`, `NodeKind`...).
- **Opções**: (1) deixar no core: a lib depende de testes de outro projeto para a cobertura e o `process-core` testa o que não é dele. (2) Dividir: cada teste que só usa a lib vai para a lib, e o que usa a modelagem fica no core, sem mudar o corpo do teste. (3) Escrever testes novos na lib: gasta mais e duplica.
- **Escolhida**: 2. Corpo dos testes inalterado, exceto `eachEnumNamesItsValueAsTheDocumentWrites`, que mistura 6 enums da lib e 3 do core (`Severity`, `RevisionChange`, `VersionState`): vira dois testes com as mesmas asserções.
- **Por quê**: o pedido é mover as classes "e os testes delas"; a cobertura de 90% de cada projeto tem de vir dos testes dele.
- **Fonte**: pedido do passo; `GraphModelTest`, `FieldValuesTest`, `DataKeysTest` (métodos listados por `grep void`).

#### D10: Visibilidade das classes da lib que a modelagem do `process-core` usa

- **Questão**: o fecho trouxe classes e métodos pacote-privados que a validação do desenho e a simulação (no `process-core`) usam: `Names`, `Numbers`, `DataKeys`, `CalendarText`, `OfferedStep`, `StepField.nameAt` e `lacksOptions`, e, para a projeção das etapas abertas da simulação (D7), `RunExpressions` (com `Computed`, `scopeOf`, `value`, `ok`), `RunFieldValues` (`CHECKBOX`, `NUMBER`, `DATE`, `isNumber`, `isDateText`), `RunNumbers.text`, `RunPlace` (`in`, `all`, `innerStart`), `RunRefs` (`SEPARATOR`, `idOf`, `exitKey`, `of`) e `RunRules.UNDECIDED`.
- **Opções**: (1) tornar públicos só o que o `process-core` usa, medido pelo compilador. Ganha: a menor superfície pública que serve; perde: a lib expõe 11 classes que eram internas. (2) Duplicar no `process-core` as funções pequenas (`Names.trim`, `Numbers.isInteger`...). Perde: duas cópias da mesma regra para manter em sincronia. (3) Mover para a lib o que usa essas classes (`GraphValidator` e as regras): contra o pedido (a validação do desenho fica no `process-core`).
- **Escolhida**: 1. A lista exata é a dos membros acima; nada foi publicado "por precaução". Os construtores compactos de `OfferedStep` (record público) e o método `offers` também ficaram públicos, porque o compilador exige.
- **Fonte**: erros do `javac` (14 na primeira rodada, 0 na segunda, depois das correções) e o primeiro `compileJava` do Gradle; `rg` das referências de tipo.
- **Para o mantenedor**: a superfície pública da lib cresce com o D7. Se o `run` for usar a projeção das etapas abertas, vale mover `RunOpenSteps`, `RunOpenStep` e `RunStepStates` para a lib e fechar de novo `RunExpressions`, `RunFieldValues`, `RunNumbers`, `RunPlace` e `RunRefs`; isso exige testes na lib (hoje só o `SimulationTest` do core os cobre).

#### D11: `package-info.java` nos pacotes da lib

- **Opções**: (1) criar um `package-info.java` de uma linha em `domain/model` e `domain/port/out` da `process-graph`, como os três pacotes de camada do `process-core` têm. (2) Sem eles (as libs planas `rest-errors` e `board-persistence` não têm). **Escolhida**: 1, porque os pacotes da lib são os mesmos pacotes de camada de onde o código saiu. **Fonte**: `core/src/main/java/.../package-info.java` (3 arquivos de uma linha).

#### D12: Documentos fora da lista de arquivos do passo não foram editados

- **Questão**: a rule `process-enforcement` manda atualizar na mesma entrega os docs e ADRs que citam o que mudou, mas o pedido restringe os arquivos meus a `apps/backend/process/**`, `packages/process-graph/**`, `packages/process-cel/**`, `settings.gradle` e o `verification-metadata.xml`.
- **Escolhida**: editar só o `README.md` do `process` e os das duas libs, e listar abaixo o que ficou para quem orquestra. **Por quê**: outros agentes e o orquestrador mexem em `docs/adr`, `packages/contracts` e nos planos ao mesmo tempo.

#### D13: `process-cel` aplica o BOM do Quarkus com `api`, como as outras libs

- **Opções**: (1) `api enforcedPlatform(quarkus-bom)` (como `rest-errors` e `board-persistence`): as versões das dependências da CEL (guava, protobuf, ANTLR, jspecify) saem as mesmas que o `process` já usava, e o teste da lib exercita o mesmo classpath do serviço. (2) Sem BOM, só a versão da CEL: perde porque as versões transitivas ficariam diferentes das do serviço. **Escolhida**: 1; conferi depois nos locks que as versões resolvidas coincidem (única diferença: o JaCoCo).

#### Resolução do orquestrador: pacotes de uma lib de domínio (D2)

- **Questão**: a rule `services-java` não diz como uma lib de domínio organiza os pacotes; o agente manteve `domain/model` e `domain/port/out` dentro de `dev.processplatform.process.graph` e pediu o aval do mantenedor.
- **Opções**: 1) adotar a escolha do agente e registrá-la na rule `services-java` no 03.4c, junto dos pacotes novos da E21 (a mesma edição da rule): uma lib de domínio usa as camadas do núcleo de onde o código saiu; uma lib de adaptadores pode ser plana, como a `board-persistence`. Ganha: a lacuna fecha no lugar certo e a dúvida não volta (rule `conventions-first`, "Depois da decisão"). Perde: nada. 2) deixar só aqui, sem mexer na rule: perde, porque a próxima lib de domínio repete a dúvida.
- **Escolhida**: 1, pelo modo da entrega, que delega as escolhas ao caminho recomendado; fica destacada para o mantenedor no fechamento, como a E21.
- **Registro**: no momento da leitura do retorno, antes do 03.4c.

#### Resolução do orquestrador: as classes públicas da lib e a projeção das etapas abertas (D7 e D10)

- **Questão**: para o `process-core` manter a projeção das etapas abertas da simulação (`RunOpenSteps`, `RunOpenStep`, `RunStepStates`), 11 classes da lib ficaram públicas; o agente sugere mover as três para a lib, se o `run` usar a projeção.
- **Opções**: 1) decidir no 03.11, quando o workflow e a projeção da execução do `run` forem escritos: se o `run` precisar das etapas abertas (a tela de execução e a linha do tempo mostram etapas em curso), as três classes vão para a lib, com testes, e as 11 voltam a ser internas; senão, fica como está. Ganha: a decisão com o uso real à vista. Perde: a superfície pública maior até lá. 2) mover agora: perde, porque pede testes novos na lib sem saber se o `run` usa a projeção.
- **Escolhida**: 1.
- **Registro**: no momento da leitura do retorno, antes do passo seguinte.

### 03.5 a 03.8: segunda leva de agentes

- **Questão**: com o 03.4 e o 03.4b fechados e o agente do 03.3 ainda em curso, o que entra em paralelo sem passar de 3 agentes nem cruzar arquivos.
- **Opções**: 1) dois agentes novos: o lado do `board` da primeira metade (03.5, 03.6 e 03.8; `apps/backend/board/**` e `packages/board-persistence/**`) e o núcleo do `run` e do `task` (03.7; `apps/backend/run/core/**` e `apps/backend/task/core/**`); o 03.4c (geradores, que mexem no `settings.gradle`) fica para depois do 03.3, como terceiro agente. Ganha: os dois passos de domínio maiores andam juntos, sem arquivo em comum. Perde: o 03.4c espera. 2) o 03.4c agora, no lugar do núcleo do `run`: perde, porque o 03.7 é pré-requisito de mais passos (03.10, 03.12, 03.13) que o 03.4c.
- **Escolhida**: 1.
- **Fonte**: plano 03 (dependências dos passos); `.agents/rules/agent-orchestration.md` (até 3 agentes, listas exclusivas).
- **Registro**: 10/12/2026, 14:27, antes de abrir os dois agentes.

### 03.3: escolhas da infraestrutura L2, do retorno do agente

Origem: retorno do agente do Terraform L2, lido em 10/12/2026, 14:28; retorno completo em `/tmp/claude-1000/s/543096109970/scratchpad/03-3-retorno.md`. As escolhas D1 a D19 foram adotadas pelo orquestrador no momento da leitura, antes do passo seguinte; a recomendação de cada uma é do agente. As resoluções do orquestrador vêm depois delas.

#### D1: Forma da variável `rules` do `event-bus`

- **Opções**: (a) `map(list(string))`, tipo para lista de ARNs: ganha simplicidade; perde id estável do alvo (reordenar a lista recria alvos) e não deixa espaço para outros campos. (b) `map(object({ targets = map(string) }))`, chave do mapa interno é o id do alvo: ganha id estável e campo extensível; perde um nível a mais de objeto no chamador. (c) lista de objetos `{ detail_type, targets }`: ganha ordem explícita; perde a garantia de um tipo por regra, que o mapa dá por construção.
- **Escolhida**: (b).
- **Por quê**: o pedido exige "uma regra por tipo"; chave do mapa = tipo garante isso sem validação extra, e o id estável (`run-inbox`) evita recriar alvo quando a lista muda. Fonte: ADR 0040, linha "Uma fila de entrada por aplicação consumidora ... uma regra do barramento por tipo"; pedido do passo 3.

#### D2: Nome da regra

- **Opções**: (a) o próprio `detail-type`, com pontos (`run.start-requested.v1`): ganha rastreio direto e zero tradução; perde nada, o EventBridge aceita ponto no nome. (b) trocar pontos por hífen: ganha nome "limpo"; perde a identidade 1 para 1 com o tipo e acrescenta uma função de tradução.
- **Escolhida**: (a), com validação do nome (1 a 64 caracteres, letras, números, ponto, hífen, sublinhado).
- **Por quê**: a regra de nome do EventBridge permite `.`; confirmado pelo `apply` no Floci (12 regras criadas) e pelo `list-rules`. Fonte: `03-3-apply.log` e `events list-rules`. A regra de nome da AWS é de memória; o que está provado é o comportamento do Floci, e a AWS real não foi testada.

#### D3: Como a fila conhece as regras que podem enviar

- **Opções**: (a) variável `allowed_event_rule_arns` no módulo da fila (lista de ARNs de regras): ganha o princípio do menor privilégio por regra (`aws:SourceArn` exato) e fica no módulo; perde a dependência fila → regra → fila entre módulos (virou o ciclo de D4). (b) policy fora do módulo, no env: ganha nenhum ciclo de módulo; perde a policy fora do módulo da fila e duplica código. (c) `aws:SourceArn` com curinga do barramento (`rule/<barramento>/*`): ganha simplicidade; perde o "só pelas regras que apontam para ela" do pedido.
- **Escolhida**: (a), conforme o pedido (item 1: "variável opcional para a policy").
- **Fonte**: pedido, itens 1 e 3; ADR 0040, "Donos" (a policy da fila é a única policy de recurso, em L2).

#### D4: Ciclo no grafo do Terraform: `for_each` nas filas x três módulos explícitos

- Fato: a primeira versão tinha um `module "inbox_queue"` com `for_each`; o `validate` falhou com `Cycle: module.domain_bus.aws_cloudwatch_event_rule.this, module.domain_bus.output.rule_arns (expand), module.inbox_queue.var.allowed_event_rule_arns (expand), module.inbox_queue.aws_sqs_queue_policy.event_rules, module.inbox_queue (close), module.domain_bus.var.rules (expand), module.domain_bus.var.rules (validation)` (`03-3-vlt.log`). A referência a um módulo com `for_each` depende do módulo inteiro (`(close)`), e a policy da fila depende da regra, que depende da fila.
- **Opções**: (a) três módulos explícitos (`run_inbox`, `task_inbox`, `board_inbox`) e `locals` que cruzam por saída: ganha o grafo sem ciclo e segue o estilo do arquivo (um módulo por recurso, com `NOTE:`); perde um pouco de repetição (três blocos iguais). (b) mover a policy para fora do módulo (D3-b): perde o desenho do pedido. (c) `depends_on` ou separar em dois `apply`: não resolve o ciclo, ou piora a ordem de implantação.
- **Escolhida**: (a).
- **Por quê**: resolve na causa e deixou `validate` passando. Fonte: `03-3-vlt.log` (erro), `03-3-vlt2.log` (passou), `main.tf` do env.

#### D5: `redrive_policy` embutida na fila x recurso `aws_sqs_queue_redrive_policy`

- **Opções**: (a) embutida em `aws_sqs_queue.this` com `jsonencode`: ganha um recurso a menos e plano mais simples; perde a separação que a AWS recomenda quando as duas filas se referenciam em loop (aqui não há, a DLQ não aponta para a fila). (b) recurso separado: ganha o desacoplamento; perde um recurso à toa.
- **Escolhida**: (a).
- **Por quê**: a DLQ não aponta de volta; não há ciclo. Verificado pelo teste (`jsondecode(redrive_policy)`) e pela CLI.

#### D6: `visibility_timeout_seconds` das filas: 360 nas três

- **Opções**: (a) 30 (padrão do SQS): ganha reentrega rápida; perde segurança, o consumidor em Lambda (timeout 60 s do `board-consumer`) reprocessaria a mensagem no meio. (b) 360 em todas: ganha a convenção "pelo menos 6x o timeout da função"; perde reentrega lenta (6 min) se o worker do `run` morrer no meio da mensagem. (c) valor por fila: ganha ajuste fino; perde sem número definido hoje para o `run-worker`.
- **Escolhida**: (b), numa constante do env (`inbox_visibility_timeout_seconds`); o padrão do módulo continua 30.
- **Por quê**: o ADR e o plano não definem o valor. A convenção do repositório é `apps/backend/AGENTS.md`, linha 60 ("`VisibilityTimeout` de pelo menos 6x o timeout da função"), e o único consumidor com função hoje, `apps/backend/board/consumer/serverless.yml:51`, tem `timeout: 60`. **Pendência do mantenedor**: confirmar 360 para a `run-inbox`, que o worker consome em container (a convenção não cobre isso).

#### D7: Retenção

- **Opções**: (a) fila 4 dias (padrão do SQS) e DLQ 14 dias (máximo): ganha a DLQ guardar mais que a fila, porque a retenção conta desde o envio original; perde nada. (b) iguais: perde, a DLQ expiraria junto.
- **Escolhida**: (a), com validação na variável da DLQ (maior que a da fila e no máximo 1209600). Fonte: pedido ("retenção da DLQ maior que a da fila"); documentação do SQS (de memória, não reconferida com ferramenta).

#### D8: Long polling nas duas filas, sem variável

- **Opções**: (a) 20 s fixo nas duas, numa `local` com `WHY:`; (b) variável; (c) só na fila principal.
- **Escolhida**: (a). Porquê: o pedido fixa 20 e só pede variável para `maxReceiveCount` e visibilidade; a DLQ também é lida por uma pessoa ou por ferramenta, e 20 evita receives vazios. Fonte: pedido, item 1.

#### D9: Filas padrão, e não FIFO

- O ADR 0040 diz que o consumidor deduplica pelo `eventId` e não pede ordem; FIFO limitaria a vazão e não aceita alvo do EventBridge sem `MessageGroupId`. Fonte: ADR 0040 (decisão "O consumidor grava o `eventId` na mesma transação do efeito e descarta a repetição"). A parte do EventBridge exigir `MessageGroupId` é de memória.

#### D10: Endpoints `events` e `sqs` no provider do env

- Sem eles, o provider apontaria para a AWS real. Opção única segura. A chave `events` foi aceita pelo `validate` e pelo `apply`. Fonte: `providers.tf`; `03-3-apply.log`.

#### D11: `.terraform.lock.hcl` dos módulos novos: cópia do de `dynamodb-table`

- O README do terraform pede o lock versionado por módulo (o `init` do teste usa `-lockfile=readonly`). As restrições de versão do provider são as mesmas (`>= 6.0, < 7.0`), então o lock é válido; o `init -lockfile=readonly` do `test` passou. Alternativa (gerar com `terraform init`) daria o mesmo conteúdo.

#### D12: `project.json`: entrei os dois módulos no `fmt`, no `test` e em `terraform`/`terraformModuleTests`

- O README do terraform manda ("Módulo novo com teste entra na lista do `test` e nas entradas `terraformModuleTests`"). Sem isso o Nx não rodaria o teste nem invalidaria o cache.

#### D13: Contrato SSM escrito chave a chave, sem `for`

- Opções: explícito (12 linhas das filas) ou `merge` de `for`. Escolhida: explícito, que segue o arquivo e é fácil de buscar (`rg "run/inbox-queue/url"`).

#### D14: O que deixei de fora de propósito

- (a) DLQ do alvo do EventBridge e `retry_policy`: o EventBridge repete a entrega por até 24 horas (de memória), e o pedido não pede. (b) `aws_sqs_queue_redrive_allow_policy` na DLQ. (c) `input_transformer`: o corpo da mensagem é o evento inteiro, e o consumidor lê o `detail`. (d) Outputs novos no `outputs.tf` do env. (e) Agendamento, `sweep` e demais recursos do passo 03.2b. Se algum for necessário, é decisão sua.

#### D15: Limites de validação das variáveis

- `max_receive_count` de 1 a 1000, visibilidade de 0 a 43200, retenção de 60 a 1209600, nome da fila de 1 a 76 caracteres (para o nome da DLQ caber nos 80 do SQS) e nome do barramento sem `default`. Valores de memória sobre os limites do SQS e do EventBridge; o que importa aqui é que o `plan` recuse o absurdo.

#### D16: Atualização da tabela `board` no lugar

- O plano mostrou `~ update in-place` (não recriação); segui para o `apply` sem pedir confirmação porque o pedido já mandava aplicar. O Floci aceitou o `UpdateTable` com o `gsi3` (`ACTIVE`, stream mantido). Dados antigos do `board` não foram conferidos (a tabela não foi recriada).

#### D17: Testes com `mock_provider`

- Usei `command = apply` nos testes que leem `arn`/`policy` (no `plan` esses valores ficam desconhecidos). Primeira rodada: `event_rules_policy` falhou porque comparei uma `tuple` (resultado do `jsondecode`) com uma `list`; corrigi o teste (`tolist(...)`), e não o módulo, porque o módulo estava certo.

#### D18: Prova do `PutEvents`

- Acrescentei o tipo `run.unknown.v1` (sem regra) como prova negativa. Meu primeiro script travou: o `aws sqs receive-message` não imprime nada quando a fila está vazia, e o `jq` sobre entrada vazia não devolve "0", então o laço nunca terminava; a primeira rodada consumiu as mensagens da `run-inbox` sem gravar (6 de 14). Parei o script, descartei as 8 mensagens restantes de `task` e `board` (todas com `source probe.03-3`, mensagens de teste minhas) e repeti a rodada inteira com o script corrigido; só a segunda rodada vale como prova.

#### D19: Execução da validação

- Para não esperar a trava 4 vezes (a fila tinha outros agentes), encadeei `fmt`, `validate`, `lint` e `test` num só `heavy-run`, um depois do outro (nunca ao mesmo tempo), e na 3a rodada rodei também o teste do `event-bus` direto. Por causa do aviso do orquestrador, matei a rodada que estava na fila (ainda sem começar) e reenfileirei com `NX_GRADLE_DISABLE=true`. Também usei `: >` num log do scratchpad por engano (alvo com variável, fora da exceção de `/tmp` da política de exclusão); foi só um log meu, sem efeito, e não repeti.

#### Resoluções do orquestrador sobre o retorno do 03.3

Registradas em 10/12/2026, 14:29, logo depois da leitura do retorno e antes do passo seguinte.

- **Visibilidade da `run-inbox` (D6)**: opções: 1) manter os 360 s nas três filas e rever o da `run-inbox` no 03.9b, quando o prazo por mensagem do worker for definido (a regra de 6 vezes o timeout vale para Lambda; no container, a visibilidade só precisa passar do prazo de processamento com folga); ganha um valor seguro agora e a medida certa com o worker à vista; perde até 6 min de espera para reentregar depois de uma queda do worker, até lá. 2) baixar agora para 60 s: perde, porque o prazo do worker ainda não existe. Escolhida: 1.
- **Policy da fila não provada como negação (achado 3)**: opções: 1) registrar como lacuna do Floci na tabela "O que o Floci suporta" do README do Terraform (feito) e seguir, porque a policy existe com o conteúdo certo e a AWS a aplica; ganha nada travado; perde a prova da negação no local. 2) escrever uma sonda de negação agora: perde tempo sem mudar a configuração. Escolhida: 1.
- **Documentação fora dos arquivos do agente (achado 5)**: atualizados `infra/terraform/README.md` (módulos, env `data`, testes e três linhas novas na tabela do Floci: EventBridge e SQS, ECS sem ALB e client de máquina do Cognito), `infra/terraform/AGENTS.md` (13 módulos), `.agents/rules/process-enforcement.md` (o que o L2 publica) e o ADR 0011 (13 módulos e o env `data`), pela rule `process-enforcement` ("atualize na mesma entrega a documentação que a descreve").
- **Registro fiel de um desvio do agente**: o agente zerou um log seu no scratchpad com `: >` sobre uma variável, fora da exceção de `/tmp` da política de exclusão (que exige caminho literal). Foi só um log do próprio agente, sem dado do mantenedor; fica registrado, e os próximos briefings repetem a regra de exclusão só com `trash`.

### 03.4c (parte da documentação): a rule `services-java`

- **Feito** (10/12/2026, 14:30): a lista de pacotes da rule ganhou `adapters/in/queue/`, `adapters/in/engine/`, `adapters/out/engine/` e `adapters/out/events/` (E21) e perdeu `adapters/out/expression/`, porque o CEL saiu do `process` para a lib `process-cel` e nenhum serviço usa mais o pacote (`rg` sem resultado no código); entrou a regra da lib de domínio e da lib de adaptadores (resolução do D2 do 03.4b). `node tools/ai/check-instructions.mjs`: ok (13 escopos, 20 rules, 20 skills, 3 agentes).
- **Ordem escolhida para o resto do 03.4c**: opções: 1) os geradores (`run-consumer`, `task-consumer`, `run-persistence`, `task-persistence`) só depois do agente do 03.7, porque o build deles compila o `run-core` e o `task-core`, que esse agente está editando; ganha uma validação que não falha por obra pela metade. 2) agora: perde, pelo risco de falha de compilação alheia ao passo. Escolhida: 1.

### Correção do orquestrador ao D5 do 03.4: tipos de nó que viram tarefa

- **Questão**: o agente do 03.7 apontou que o `nodeKind` do `task.dispatched.v1` aceitava só os tipos com `waiting() == PERSON` (`task`, `human-task`, `approval`, `decision`, `inclusive-split`, `subprocess`), mas pela P07 a atividade automática, a mensagem, o temporizador e a espera por evento também são resolvidos por uma pessoa nesta entrega (`RunStep`: `COMPLETE_KINDS` e `CHOOSE_KINDS` abrem etapa com resolução; `waiting()` só diz quem resolveria na execução real).
- **Opções**: 1) acrescentar `automated-task`, `send-message`, `timer` e `wait-event` ao enum, com a descrição explicando que uma pessoa os resolve até existir a execução real deles (06 e 07); ganha a paridade da P07 sem mapear tipo no worker; perde nada (acrescentar valor ao enum agora, antes de qualquer consumidor, não quebra ninguém). 2) o worker mandar esses tipos como `task`: perde a informação do tipo na tela da tarefa e esconde a semântica provisória.
- **Escolhida**: 1. O exemplo inválido `automated-task-kind.json`, que provava a recusa, passou a válido (`valid/automated-task-with-fields.json`).
- **Validação**: `contracts:validate` "11 esquemas e 118 exemplos conferidos"; `contracts:test` 22 passaram (pela trava, com `NX_GRADLE_DISABLE=true`).
- **Fonte**: retorno do agente do 03.7; `packages/process-graph/.../RunStep.java` (linhas 42 a 48 e 95 a 106); P07 no relatório.
- **Registro**: 10/12/2026, 14:59, antes da mudança.

### Achado: a proposta citada pelos planos não existe

- **Fato**: `docs/proposals/proposta-backend-kanban-processos-v0.md`, que o índice e os planos citam como alvo ("O alvo é a proposta...") e como fonte de seções (1, 3, 4, 7, 8, 9), não existe: a pasta `docs/proposals` está vazia, o arquivo nunca entrou no git (`git log --all -- docs/proposals/...` vazio) e não há cópia em `~` nem em `/tmp` (busca por `fd`).
- **Opções**: 1) seguir com o que os planos já transcrevem da proposta (estados do cartão, tabela de rotas, regras do vínculo e dos marcos, critérios da entrega 1), os ADRs e o comportamento atual do painel (a paridade da P07), e levar o achado ao mantenedor no fechamento; ganha nada parado; perde detalhes da proposta que os planos não copiaram. 2) parar e pedir o arquivo ao mantenedor: perde, porque o modo da entrega pede seguir pelo caminho recomendado, e as fontes que existem cobrem o que a 03 precisa.
- **Escolhida**: 1. Os agentes já usaram essas fontes (retorno do 03.7, C1).
- **Registro**: 10/12/2026, 15:00.

### 03.7: escolhas dos núcleos do `run` e do `task`, do retorno do agente

Origem: retorno do agente do 03.7, lido em 10/12/2026, 14:58; retorno completo em `/tmp/claude-1000/s/543096109970/scratchpad/03-7-retorno.md`. As escolhas C1 a C22 foram adotadas pelo orquestrador no momento da leitura, antes do passo seguinte; a recomendação de cada uma é do agente. O C2 levou à correção do `ErrorMapper` das aplicações `run` e `task` (entrada seguinte), e o C1 é o achado da proposta ausente, registrado acima.

#### C1. Fonte ausente: a proposta `docs/proposals/proposta-backend-kanban-processos-v0.md`

- **Questão**: o pedido manda ler as seções 1, 3 e 8 da proposta.
- **Fato**: `docs/proposals/` está vazia; `git log --all -- 'docs/proposals/*'` não traz nada e `find` não acha o arquivo em nenhum lugar da máquina.
- **Escolhida**: seguir o plano 03 (`plans/backend/03-execucao-e-vinculo.md`, seções "Modelo", "Rotas" e passos 03.12 a 03.19), o relatório da 03 (E7, L3, D4, D10, D12, ajuste do `taskId`), os esquemas e os ADRs 0029, 0030, 0032, 0033 e 0040.
- **Fonte**: `ls docs/proposals`, `git log --all -- 'docs/proposals/*'`.

#### C2. Códigos de recusa próprios no `RunError` e no `TaskError` (quebra o `ErrorMapper` das aplicações)

- **Questão**: como o núcleo recusa `run_closed`, `run_paused`, `run_not_paused` (run) e `task_closed`, `run_paused` (task).
- **Opções**:
  1. Constantes novas em `RunError.Code` e `TaskError.Code`, como o `BoardError` faz com `column_locked`, `card_blocked` etc. Ganha: o código estável que a rota do plano devolve (`409 run_closed`...) nasce no núcleo, no padrão do repositório. Perde: o `ErrorMapper` de `apps/backend/run/src` e de `apps/backend/task/src` tem um `switch` exaustivo sem `default` e deixa de compilar até ganhar os casos novos; esses arquivos estão fora da minha lista.
  2. Usar o `conflict` existente com um campo de motivo. Ganha: não quebra a aplicação. Perde: o `code` da fronteira deixa de ser o do plano, e o mapeamento teria de ler um campo extra.
  3. Uma exceção separada do `RunError`. Ganha: não quebra a compilação. Perde: dois tipos de erro de domínio no núcleo, contra a rule `services-java` ("`<Serviço>Error`, erro de domínio, na raiz do núcleo") e o `ErrorMapper` traduziria como 500.
- **Escolhida**: 1.
- **Por quê**: é o padrão vivo (`BoardError`) e o código que o plano fixa nas rotas; a correção nas aplicações é de três linhas em cada uma (abaixo, em "Pendência fora da minha lista").
- **Fonte**: `apps/backend/board/core/.../BoardError.java`; `apps/backend/run/src/.../ErrorMapper.java` e `apps/backend/task/src/.../ErrorMapper.java` (`switch` sem `default`); plano 03, tabela de rotas.

#### C3. Porta `Grants` nos dois núcleos, além das portas listadas no pedido

- **Questão**: os casos de uso de API (pedir cancelamento, pausa e retomada; decidir a tarefa) precisam do autor e da permissão.
- **Opções**:
  1. Porta `Grants` no núcleo, com `WorkspaceGrants` e a permissão do serviço (`executions:manage`, `tasks:complete`), como o `board-core` e o `process-core`. Ganha: segue o ADR 0033 ("cada serviço tem uma porta `Grants`, no núcleo") e o padrão vivo; o autor vem da consulta, como o `CommandRequest` do `board` documenta. Perde: uma porta a mais do que a lista do pedido.
  2. O caso de uso recebe o autor já resolvido e a rota confere a permissão. Ganha: só as portas listadas. Perde: contra o ADR 0033 e o padrão do `board`; a rota de 03.18/03.19 teria de mudar a assinatura do caso de uso.
- **Escolhida**: 1.
- **Por quê**: o ADR 0033 é uma das leituras do pedido e é explícito; a lista de portas do pedido repete a do plano, que não fala de autorização.
- **Fonte**: ADR 0033, "Pessoa e permissões"; `board-core` `Grants`, `WorkspaceGrants`, `CommandRequest`; `process-core` `Grants`, `FakeGrants`.

#### C4. O `run-core` não depende da lib `process-graph`

- **Questão**: a projeção precisa dos tipos do interpretador (`RunEffect`, `RunEvent`, `RunState`)?
- **Opções**:
  1. Depender e receber os `RunEffect` do interpretador. Ganha: menos tipos no `run-core`. Perde: o `StepOpened` do interpretador não traz o que o `task.dispatched.v1` pede (resolução, saídas, exceções, campos: hoje no `RunOpenStep` do `process-core`), então o worker teria de mandar outro objeto de qualquer jeito; a API pública do núcleo ficaria presa aos efeitos internos do interpretador (subprocesso, problema por nó, caminho terminado), que a projeção não usa.
  2. Tipos próprios do `run-core` para os efeitos que a projeção consome (`InterpreterEffect`: etapa aberta, decisão tomada, marco alcançado, marco resolvido, fim), montados pelo worker a partir do resultado do interpretador.
- **Escolhida**: 2. **Não dependi** da `process-graph`.
- **Por quê**: a projeção não precisa dos tipos dela, e o pedido condiciona a dependência a essa necessidade.
- **Fonte**: `packages/process-graph/.../RunEffect.java` (`StepOpened` sem formulário); esquema `task.dispatched.v1` (`resolution`, `choices`, `exceptions`, `fields`); relatório da 03, D8 (`RunOpenStep`).

#### C5. O que a porta `ProcessVersions` devolve e onde o núcleo a usa

- **Opções**:
  1. Devolver o grafo da versão (tipo `Graph` da `process-graph`). Perde: dependência da lib só para isso; o grafo é carregado pela atividade do workflow (E13), fora do núcleo.
  2. Devolver a versão publicada (referência e nome do processo) e usá-la no registro do início: versão inexistente encerra a execução como `failed`, com `run.closed.v1`, para o `board` liberar a reserva e o cartão mostrar a falha (ADR 0030: "se o início falhar, o cartão mostra a falha").
- **Escolhida**: 2. O nome do processo fica na execução, para a lista não consultar o `process` por item.
- **Por quê**: dá à porta um uso no núcleo sem a lib e cobre a falha do início que o ADR 0030 pede.
- **Fonte**: ADR 0030 ("O que deixa de ser transação comum"); relatório da 03, E13.

#### C6. Ciclo de vida da pausa e da retomada: pedido pendente até o resultado do motor

- **Questão**: o plano lista quatro estados (ativa, pausada, em cancelamento, encerrada) e o pedido manda "aplicar o resultado do motor (pausada, retomada, encerrada)".
- **Opções**:
  1. O pedido de pausa fica como intervenção pendente na execução ativa; a execução só fica `paused` quando o motor confirma, e o `run.paused.v1` sai nesse momento, com o autor e a `Idempotency-Key` do pedido (o esquema pede essa causa e esse autor). Ganha: a projeção não mostra pausa que o motor ainda não fez; o `task` só bloqueia depois da pausa real. Perde: um campo a mais (`pending`).
  2. A projeção passa a `paused` no pedido. Perde: a tarefa seria bloqueada antes de o workflow pausar, e a recusa do motor deixaria a projeção errada.
  3. Um quinto estado "em pausa". Perde: foge dos quatro estados do plano.
- **Escolhida**: 1. O cancelamento, como o plano manda (03.18), põe o ciclo de vida em `cancelling` já no pedido.
- **Fonte**: plano 03, "Modelo" e 03.18/03.19; esquemas `run.paused.v1` e `run.resumed.v1` (`actor` e `causationId`).

#### C7. Pedidos que o estado não comporta

- **Escolhida**: pausa: `closed` e `cancelling` recusam `run_closed`, `paused` recusa `run_paused`, a segunda pausa com uma pendente não muda nada. Retomada: `closed` e `cancelling` recusam `run_closed`, `active` recusa `run_not_paused`, a segunda retomada pendente não muda nada. Cancelamento: `closed` recusa `run_closed`, `cancelling` não muda nada.
- **Opções para `cancelling`**: (1) `run_closed`, porque a execução já está sendo encerrada; (2) um código novo `run_cancelling`. Escolhida a 1: a tabela de rotas do plano só tem os três códigos.
- **Opções para o pedido repetido**: (1) sem mudança, devolvendo a execução como está; (2) recusar. Escolhida a 1: o pedido repetido é inofensivo, e a chave de idempotência já cobre a repetição do mesmo pedido.
- **Fonte**: plano 03, tabela de rotas (`409 run_closed`, `409 run_paused`, `409 run_not_paused`).

#### C8. Um tipo só para o estado do motor (`EngineState`), usado pelo resultado e pelo "descrever"

- **Opções**: (1) `EngineState` selado com `Running`, `Paused` e `Closed(causa, desfecho, motivo)`, que o `ApplyEngineResult` reconcilia com a projeção e que o `describe` da porta devolve; (2) um tipo de resultado (pausada, retomada, encerrada) e outro de descrição. Escolhida a 1: o reconciliador (03.20) pode passar o que o `describe` devolve direto ao mesmo caso de uso; "retomada" vira `Running` sobre uma execução pausada.
- **Fonte**: plano 03, 03.20; ADR 0029 (porta `ExecutionEngine`).

#### C9. Casos de uso do lado do worker além dos quatro grupos do pedido

- **Questão**: a porta `ExecutionEngine` tem cancelar, pausar, retomar, entregar decisão e confirmar marco, mas os casos de uso listados só chamam o iniciar.
- **Opções**: (1) só os casos listados, com os métodos da porta sem uso no núcleo; (2) três casos finos para o consumidor da `run-inbox`: `ForwardIntervention` (o comando interno pedido pela API vai ao motor), `DeliverDecision` (o `task.decided.v1` vai ao motor; a recusa vira `run.decision-rejected.v1`) e `ConfirmMilestone` (o `card.milestone-applied.v1` vai ao motor).
- **Escolhida**: 2. O `describe` fica sem caso de uso, para o reconciliador (03.20).
- **Por quê**: o pedido lista o `task.decided.v1` e o `run.decision-rejected.v1` entre os esquemas que o núcleo traduz; sem esses casos, o adaptador chamaria a porta sem passar pelo núcleo.
- **Fonte**: pedido do 03.7; ADR 0040 (tabela de mensagens); plano 03, 03.13 e 03.14.

#### C10. Quem grava a projeção: o workflow (efeitos e resultado) e não o consumidor

- **Escolhida**: o consumidor da `run-inbox` só registra o início (projeção e `start`) e a recusa de decisão; os efeitos do interpretador e o resultado do motor chegam pelas atividades do workflow (`ProjectRunEffects` e `ApplyEngineResult`). Por isso o efeito `MilestoneSettled` existe: a ativação de marco sai da projeção quando o workflow segue, e não quando o consumidor confirma.
- **Opções**: (1) a acima; (2) o `ConfirmMilestone` também apaga a ativação. Escolhida a 1: o ADR 0040 diz que "a atividade do workflow grava a projeção da execução e a outbox juntas", e o motor é a verdade.
- **Fonte**: ADR 0040, "Um caminho só para toda mensagem".

#### C11. Todo mudança de estado gera um fato, inclusive os internos, e cada fato leva autor e causa próprios

- **Opções**: (1) fatos só para as mensagens que saem; (2) um fato por mudança (`run.started.v1`, `run.step-decided.v1`, `run.milestone-settled.v1`, `task.opened.v1`, `task.blocked.v1`...), como o `board`, em que "sem fatos, nada mudou e nada é gravado"; só os fatos com esquema em `contracts` e os três comandos internos saem do serviço.
- **Escolhida**: 2, com a `Occurrence` levando `actor` e `cause` por fato (o `board` usa a chave do contexto como causa).
- **Por quê**: o `run.paused.v1`, o `run.resumed.v1` e o `run.closed.v1` do cancelamento saem bem depois do pedido, com o autor e a `Idempotency-Key` do pedido (esquemas), e não com os da atividade que aplica o resultado; e a linha do tempo da 03.21 (E19) tem de onde ler.
- **Fonte**: `board-core` `Change`, `DomainFact`, `Occurrence`; esquemas `run.paused.v1`, `run.resumed.v1`, `run.closed.v1`; relatório da 03, E19.

#### C12. Gravação disputada: até três tentativas e, depois, `conflict`

- **Opções**: (1) sem nova tentativa: a gravação recusada pela revisão volta `conflict`; (2) reler e tentar de novo até três vezes, como o `WriteAttempts` do `board`.
- **Escolhida**: 2, nos dois núcleos, com a porta recusando com `conflict` a revisão que mudou (o `RunError` e o `TaskError` não têm `precondition_failed`, e nenhuma recusa de domínio usa `conflict`).
- **Por quê**: o critério do 03.13 ("duas pessoas decidindo ao mesmo tempo: uma vence, a outra recebe `409 task_closed`") só sai assim: quem perde relê a tarefa já decidida e recebe `task_closed`.
- **Fonte**: `board-core` `WriteAttempts`; plano 03, 03.13.

#### C13. A tarefa guarda a pausa da execução e a versão dela

- **Questão**: `run.paused.v1`, `run.resumed.v1` e `run.decision-rejected.v1` chegam por entregas separadas, sem ordem garantida.
- **Opções**: (1) só o estado (aberta, bloqueada...), com a recusa por pausa voltando a tarefa a aberta, como diz o esquema; (2) o estado mais a pausa da execução (pausada ou não) e a revisão da execução que a informou, descartando o evento de pausa ou retomada mais velho que o aplicado (ADR 0032: "a ordem por agregado é conferida pelo `aggregateVersion`"); a recusa por pausa volta a tarefa a bloqueada se a execução segue pausada e a aberta se não.
- **Escolhida**: 2.
- **Por quê**: com a 1, a sequência pausa, decisão, retomada e recusa deixa a tarefa aberta numa execução retomada (certo), mas pausa e recusa sem retomada deixam a pessoa decidir de novo numa execução pausada; e retomada entregue antes da pausa deixaria a tarefa bloqueada para sempre.
- **Fonte**: ADR 0032, "Consumo sem efeito duplicado"; esquema `run.decision-rejected.v1` (`reason`).

#### C14. Validação da decisão no `task-core`

- **Escolhida**: a ação tem de casar com a resolução da etapa (`complete` só em `complete`; `choose` só em `choose`, com saídas da lista, sem repetição, uma só fora do `inclusive-split`), `raise` só com uma exceção da lista, e os campos obrigatórios com valor em `complete` e `choose`; recusa com `invalid_input`. Sem conferir o tipo de cada valor.
- **Opções**: (1) a acima; (2) também o tipo de cada valor (texto, número, data, lista); (3) nada, deixando para o workflow. Escolhida a 1: a recusa do workflow só tem três motivos (`run.decision-rejected.v1`), então o formato da decisão tem de ser barrado antes; o tipo de cada valor fica com o validador do interpretador e com o esquema da rota (03.13), para a tarefa "mínima" não reescrever o `RunFieldValues`.
- **Fonte**: esquemas `task.dispatched.v1` e `task.decided.v1`; `packages/process-graph` `RunFieldValues`; plano 03, "HumanTask mínima".

#### C15. Efeito tardio e repetição na projeção

- **Escolhida**: efeito sobre execução encerrada não muda nada; abrir de novo a mesma ativação não muda nada; decisão de ativação que já saiu não muda nada; marco que o vínculo não liga a coluna não cria espera.
- **Opções**: (1) ignorar; (2) recusar com erro. Escolhida a 1: o erro faria a atividade tentar de novo sem fim, e o motor é a verdade.
- **Fonte**: ADR 0040 (o reconciliador corrige a projeção); relatório da 03, E8.

#### C16. Delegação fora do `task-core`

- **Questão**: o plano ("Modelo") diz `HumanTask` mínima "com a delegação (`task-core`)", e o ADR 0040 diz "o `task` não guarda a delegação".
- **Escolhida**: seguir o ADR 0040 e o pedido do 03.7, que não lista a delegação. Contradição a levar ao mantenedor.
- **Fonte**: plano 03, "Modelo"; ADR 0040, "Delegação a cartão filho".

#### C17. Dependências do núcleo

- **Escolhida**: o `build.gradle` de cada núcleo ganha o `java-test-fixtures` (fakes das portas, como o `board-core`) e o Mutiny como `api` (ADR 0022); só os `gradle.lockfile` dos dois núcleos mudam.
- **Conferido**: o Mutiny 3.3.0, o `jctools-core` 4.0.5, o `smallrye-common-annotation` 2.19.0 e o `quarkus-bom` 3.40.1.2 já estão no `compileClasspath` e no `runtimeClasspath` dos locks das aplicações `run` e `task` (lambda e container), então os locks delas não mudam; os checksums já estão no `gradle/verification-metadata.xml`, porque o `board-core` usa as mesmas versões.
- **Fonte**: `apps/backend/{run,task}/gradle.lockfile` e `gradle-container.lockfile`; `apps/backend/board/core/gradle.lockfile`.

#### C18. Registro do início: projeção primeiro, depois o motor, sempre

- **Opções**: (1) gravar a projeção e chamar o `start` do motor sempre, inclusive quando a execução já existe e não está encerrada (o motor deduplica pelo `runId`); (2) chamar o motor só quando a projeção é nova. Escolhida a 1: se a primeira entrega gravou a projeção e falhou antes do motor, a reentrega precisa iniciar o workflow.
- **Fonte**: ADR 0040 ("o início usa `workflowId` igual ao `runId`"); relatório da 03, 03.24 (reentrega).

#### C19. Decisão sobre execução encerrada não vai ao motor

- **Escolhida**: o `DeliverDecision` recusa com `run_closed` sem chamar o motor quando a projeção está encerrada; a pausa fica com o motor, guarda final (E7).
- **Opções**: (1) a acima; (2) sempre chamar o motor. Escolhida a 1: o encerramento é final e não volta; a pausa da projeção pode estar atrasada em relação ao motor.
- **Fonte**: relatório da 03, E7; ADR 0040, linha `run.decision-rejected.v1`.

#### C20. Mensagem que muda várias tarefas: a deduplicação é por chave e tarefa, no adaptador

- **Questão**: `run.paused.v1`, `run.resumed.v1` e `run.closed.v1` mudam todas as tarefas da execução, cada uma numa gravação, com o mesmo `eventId` como chave do contexto.
- **Opções**: (1) manter a chave (o `eventId`) e escrever no contrato da porta `Tasks` que o registro da chave é por tarefa, para a segunda tarefa não parecer repetição da primeira; (2) o núcleo derivar uma chave por tarefa (`<eventId>/<taskId>`): perde a causa legível e pode passar dos 128 caracteres da `IdempotencyKey`; (3) gravar todas as tarefas numa transação só: perde o limite de 100 itens da `TransactWriteItems` numa execução com muitas tarefas.
- **Escolhida**: 1.
- **Por quê**: o esquema de deduplicação é do adaptador de persistência (ADR 0032, "num ponto só do adaptador"), e cada tarefa continua idempotente sozinha (bloquear a bloqueada, fechar a fechada não muda nada).
- **Fonte**: ADR 0032; `board-core` `FollowDoneChildren` (a chave do fato vira a chave do comando).

#### C21. Invariante do pedido pendente na execução

- **Questão**: a cobertura mostrou um ramo inalcançável em `ProcessRun` (o pedido pendente de um tipo que o ciclo de vida não admite ao aplicar a pausa ou a retomada do motor).
- **Opções**: (1) manter o filtro defensivo e aceitar o ramo sem teste; (2) tornar a combinação uma invariante do construtor (ativa só espera pausa, pausada só espera retomada, em cancelamento só espera cancelamento, encerrada não espera nada) e simplificar o autor do fato para "quem fez o pedido pendente, ou quem informou".
- **Escolhida**: 2.
- **Por quê**: a regra fica escrita no agregado, a projeção lida do banco com combinação impossível falha na leitura, e o código não carrega caminho morto.
- **Fonte**: relatório do JaCoCo do `run-core` (linha 326 de `ProcessRun.java`, um ramo e uma instrução sem cobertura).

#### C22. O formulário da etapa e os identificadores ficam duplicados nos dois núcleos

- **Questão**: `TaskForm` (e `WorkspaceId`, `Actor`, `IdempotencyKey`, `CommandContext` e afins) têm a mesma forma no `run-core` e no `task-core`; a rule `file-organization` manda promover a uma lib em `packages/` o que dois projetos usam.
- **Opções**: (1) uma lib Java em `packages/` com a forma do `task.dispatched.v1`: ganha uma fonte só; perde porque cada serviço é um contexto (skill `skill-ddd`) e o contrato entre eles já é o esquema em `packages/contracts` (ADR 0031), e a lib e o `settings.gradle` estão fora da minha lista; (2) um modelo por núcleo, como o `board-core` e o `process-core` já fazem com os identificadores, o `Actor` e a `IdempotencyKey`.
- **Escolhida**: 2. A promoção a lib fica para o mantenedor decidir, se quiser.
- **Fonte**: `board-core` e `process-core` (`WorkspaceId`, `PersonId`, `IdempotencyKey`, `CommandContext` em cada um); rule `file-organization`; ADR 0031.

#### Resoluções do orquestrador sobre o retorno do 03.7

Registradas em 10/12/2026, 15:03.

- **C2, o `ErrorMapper` das aplicações**: os códigos novos (`run_closed`, `run_paused`, `run_not_paused` no `run`; `task_closed`, `run_paused` no `task`) deixavam o `switch` sem `default` incompleto. Opções: 1) mapear os códigos novos para `409` no `ErrorMapper` de cada aplicação e acrescentar um caso por código no `ErrorMapperTest` (como o plano pede `409` para cada um); ganha a compilação de volta e o código estável no corpo; perde nada. 2) um `default` para `409`: perde, porque um código novo esquecido viraria `409` em silêncio. Escolhida: 1. Validação pela trava: `:run:test` e `:task:test` do `ErrorMapperTest` e `spotlessCheck` dos dois, ok.
- **C16, a delegação no plano**: o texto do "Modelo" do plano 03 ainda punha a delegação no `task-core`; corrigido para o `board`, como o ADR 0040 e a L1 já dizem.
- **Achado do resultado nomeado (plano 03.17 x D12)**: opções: 1) o plano passa a usar a forma do esquema (`cause` em `completed`, `cancelled` ou `failed`, mais o desfecho do Fim com `kind` e rótulo), e o que o `board` faz com o desfecho fica para o 03.17, que lê o `processEndMovesCard` do painel; ganha um contrato só. 2) voltar o esquema aos quatro nomes do plano: perde a informação do desfecho do Fim que o interpretador já produz. Escolhida: 1; o texto do 03.17 foi ajustado.
- **Achado do `nodeKind`**: já corrigido no esquema (correção do D5, acima).

### 03.4c: escopo do agente e adaptadores de persistência

- **Questão**: o 03.4c só cria os projetos (geradores) e a rule; os adaptadores DynamoDB das portas `Runs` e `Tasks`, que os núcleos do 03.7 declaram, não têm passo próprio no plano e seriam escritos dentro do 03.10, do 03.12 e do 03.13.
- **Opções**: 1) o mesmo agente cria os projetos e escreve os adaptadores das duas portas nas libs `run-persistence` e `task-persistence` (itens, chaves e índices do 03.3, outbox e idempotência na mesma transação, no molde da `board-persistence`), com testes e o desenho da tabela no README de cada serviço; ganha os adaptadores prontos antes dos passos que os usam, num agente com arquivos exclusivos; perde um passo maior. 2) só os projetos agora: perde, porque três passos seguintes dependeriam de escrever a mesma camada às pressas.
- **Escolhida**: 1; a numeração do plano não muda, e o Registro diz em qual passo cada parte entrou.
- **Registro**: 10/12/2026, 15:04, antes de abrir o agente.

### 03.5, 03.6 e 03.8: escolhas do vínculo e do início no `board`, do retorno do agente

Origem: retorno do agente do `board` (primeira metade), lido em 10/12/2026, 15:06; retorno completo em `/tmp/claude-1000/s/543096109970/scratchpad/03-board-a-retorno.md`. As escolhas B1 a B27 foram adotadas pelo orquestrador no momento da leitura, antes do passo seguinte; a recomendação de cada uma é do agente. As resoluções do orquestrador vêm depois delas.

#### B1. Fonte da semântica do vínculo (a proposta não existe)

- **Questão**: o briefing manda ler `docs/proposals/proposta-backend-kanban-processos-v0.md`, seções 3 e 4; o arquivo não existe no repositório (`docs/proposals/` está vazia).
- **Opções**: (1) parar e perguntar: ganha a semântica exata; perde o passo inteiro parado. (2) Seguir pelo plano 03, pelos ADRs 0037 e 0040, pelo esquema `run.start-requested.v1` e pelo modelo do painel (`start-bindings.ts`, `binding-guards.ts`, `milestone-moves.ts`, `lane-guard.ts`, `milestones.ts`): ganha o passo andando com paridade do painel; perde o que só a proposta dizia (`manualColumnChangesDuringRun` e a tabela "Movimento manual e retorno automático").
- **Escolhida**: 2, com cada ponto que dependia só da proposta marcado como lacuna (B9, B10).
- **Por quê**: o relatório da 01 já registrou a ausência da proposta (`plans/backend/01-relatorio-de-decisoes.md:1877`) e as entregas seguiram pelo plano e pelos ADRs.
- **Fonte**: `ls docs/proposals/` vazio; `plans/backend/01-relatorio-de-decisoes.md:1877`.

#### B2. Onde mora a reserva do `runId`

- **Questão**: a reserva é estado do cartão (plano 03, "Modelo"); como guardar?
- **Opções**: (1) componente novo do `Card` (`Optional<RunReservation> run`), gravado no item `CARD`: ganha a condição da revisão do cartão já existente, a gravação junto do movimento sem item novo e a leitura do cartão com a reserva; perde o construtor canônico do `Card` com mais um componente (os 4 pontos que usam o construtor completo mudam). (2) Item próprio na partição do cartão (`RUN`): ganha o `Card` intacto; perde mais uma ação por transação, mais uma leitura por comando e a regra de uma execução por cartão fora do agregado.
- **Escolhida**: 1, com um construtor de 21 argumentos mantido (sem reserva) para quem cria cartão novo ou cópia.
- **Por quê**: o ADR 0037 põe cada agregado com a própria condição; a reserva muda junto com o cartão (movimento, revisão), e a cópia não leva a reserva.
- **Fonte**: ADR 0037 ("Transação com mais de um agregado"); `CardItem`, `CardActions.revised`, `InMemoryCards.revised`.

#### B3. Fato da reserva na outbox

- **Questão**: o `run.start-requested.v1` é um comando do `board` para o `run`; como ele entra na transação?
- **Opções**: (1) um fato de cartão (`CardFact.RunStartRequested`, `type` = `run.start-requested.v1`), com o corpo do esquema: ganha a outbox e o histórico do cartão pelo ponto único (`CommandRecords`), o `aggregateId` = cartão e o `aggregateVersion` = revisão do cartão depois da reserva, como o esquema pede; perde nada. (2) Um fato de cartão "reserva feita" mais um comando separado só na outbox: ganha a separação entre fato e comando; perde um tipo a mais e um caminho novo no `CommandRecords`.
- **Escolhida**: 1.
- **Por quê**: o envelope que o `CommandRecords` monta já bate com o do esquema (causa = `Idempotency-Key`, correlação = `requestId`, `origin` = `board`), e o histórico do cartão passa a mostrar o pedido de início com o `runId` (o "início pendente" da tela).
- **Fonte**: `packages/contracts/schemas/run.start-requested.v1.json`; `CommandRecords.outbox`.

#### B4. Como o `runId` é gerado

- **Questão**: o `runId` vira o `workflowId` no `run`; a repetição do mesmo comando precisa devolver o mesmo valor.
- **Opções**: (1) derivado (hash do workspace, cartão, autor e chave): ganha o mesmo valor sem estado; perde, quando a mesma chave volta depois das 24 h do recibo num cartão já liberado, um `runId` repetido, que o `run` descartaria como início duplicado. (2) Aleatório (`Supplier<RunId>`, UUID, como os outros ids), com a repetição atendida pelo recibo da chave (24 h) e, na corrida de dois pedidos iguais, pela identidade do pedido gravada na reserva (`requestedBy` e `requestKey`): ganha nenhum valor repetido entre execuções; perde dois campos a mais na reserva.
- **Escolhida**: 2.
- **Por quê**: o recibo já devolve a resposta do primeiro pedido com o mesmo `runId`; o pedido igual que chega junto e lê o cartão já reservado reconhece a própria reserva (mesmo autor e mesma chave) e responde com ela, em vez de `409 card_has_active_run`.
- **Fonte**: ADR 0032; `Commands.run`, `CommandRecords.settle`; `Ids.newId()`.

#### B5. A condição de não haver execução ativa

- **Opções**: (1) regra do domínio sobre o cartão lido mais a condição da revisão do cartão na transação: ganha o padrão de todos os comandos (qualquer reserva muda a revisão); perde nada. (2) Condição extra `attribute_not_exists(runId)` no item: ganha uma segunda barreira; perde uma variante nova de gravação do cartão no adaptador, redundante com a revisão.
- **Escolhida**: 1.
- **Por quê**: toda gravação da reserva passa pelo cartão inteiro sobre a revisão lida (`CardActions.over`), então a corrida de duas reservas faz uma perder a condição, ler de novo e receber `409 card_has_active_run`.
- **Fonte**: `CardActions.over`, `DynamoCards.move` e `DynamoCards.save`.

#### B6. "A versão do vínculo" na transação do movimento

- **Opções**: (1) a versão fica no cartão (`bindingKey` e `bindingVersion` na reserva) e no `run.start-requested.v1`: ganha o que a 03.14 precisa (achar a coluna do marco "no vínculo fixado no cartão"); perde nada. (2) Também um contador de uso no item da versão do vínculo: ganha saber quais versões têm execução; perde a liberação na 03.17 tendo de descontar e a disputa do item da versão. (3) `ConditionCheck` da cabeça do vínculo: ganha o início sempre na versão em uso no instante da gravação; perde mais uma ação por movimento, sem efeito prático (a versão lida era a vigente na leitura).
- **Escolhida**: 1.
- **Por quê**: o esquema do `card.milestone-requested.v1` diz que o `board` procura a coluna "no vínculo fixado no cartão"; a 03.16 (`column_in_use`) pode olhar a versão em uso de cada vínculo.
- **Fonte**: `packages/contracts/schemas/card.milestone-requested.v1.json`; plano 03, 03.14 e 03.16.

#### B7. Onde e como o vínculo é guardado

- **Opções**: (1) agregado próprio na partição do quadro: item cabeça `BINDING#<chave>` com a versão em uso, e cada versão imutável em `BINDINGVERSION#<chave>#<n com 10 dígitos>`: ganha a lista dos vínculos em uso numa `Query` e a versão fixada no cartão legível depois; perde dois itens por ativação. (2) Dentro do item do quadro: perde a disputa do item do quadro (ADR 0037 já o trata como disputado) e o histórico das versões.
- **Escolhida**: 1. A ativação grava, numa transação, a versão (condição de não existir), a cabeça (condição da versão anterior ou de não existir), o recibo e o fato `binding.activated.v1` na outbox, sem histórico de cartão.
- **Por quê**: segue o desenho da partição do quadro (colunas e tipos são agregados próprios nela) e o "cada ativação grava uma versão nova do vínculo" do plano.
- **Fonte**: README do `board`, "Dados"; plano 03, 03.6.

#### B8. Ativação com o mesmo conteúdo da versão em uso

- **Opções**: (1) gravar versão nova sempre: ganha a leitura literal de "cada ativação grava uma versão nova"; perde versões iguais acumuladas e foge da regra do serviço. (2) Responder `200` sem gravar: ganha a regra do ADR 0037 ("comando sem efeito responde 200 sem gravar").
- **Escolhida**: 2.
- **Fonte**: ADR 0037; README do `board`, "Revisão".

#### B9. Valores de `manualColumnChangesDuringRun` (lacuna da proposta)

- **Opções**: (1) `allowed` e `blocked`, com `allowed` como padrão (o painel de hoje deixa mover durante a execução, salvo as colunas protegidas) e "o próximo marco leva o cartão de volta" como leitura de "retorno automático": ganha a paridade e um campo que a 03.15 aplica; perde os valores que só a proposta tinha. (2) Esperar a proposta: perde o passo.
- **Escolhida**: 1. O vínculo só grava a política; a aplicação (recusa com `409 card_guarded_column`) é da 03.15. **Lacuna para o mantenedor**: confirmar os valores contra a tabela "Movimento manual e retorno automático" da proposta, que não está no repositório.
- **Fonte**: plano 03, 03.5 e 03.15; `lane-guard.ts` do painel.

#### B10. "Uma execução principal por cartão"

- **Opções**: (1) invariante do cartão: uma reserva por vez (`CardRunning.reserve`); ganha a regra no agregado que a grava; perde nada. (2) Campo no vínculo (`runsPerCard`): perde, porque não há outro valor previsto.
- **Escolhida**: 1. O movimento para a coluna de gatilho de um cartão que já tem execução só move, sem início e sem erro (como `startBoundProcesses` do painel, que pula o cartão `running`); o início manual recusa com `409 card_has_active_run`.
- **Fonte**: `start-bindings.ts` (`free = card.process?.status !== 'running'`); plano 03, tabela de rotas.

#### B11. Filtro de tipo de cartão no gatilho

- **Opções**: (1) `any`, `default` (tipo padrão, sem tipo do catálogo) e `catalog` (com `cardTypeId`), o do tipo vencendo o de qualquer tipo na mesma coluna e um gatilho (coluna e filtro) por vínculo no quadro: ganha a paridade com o `typeKey` do painel e a tela da 03.26 ("tipo de cartão"); perde dois campos no corpo. (2) Sem filtro: perde a paridade.
- **Escolhida**: 1. O gatilho igual ao de outro vínculo é `422 binding_invalid` (`triggerColumnId`).
- **Fonte**: `start-bindings.ts` (`bindingFor`, `bindingTrigger`, "o do tipo dele vence o de qualquer tipo"); plano 03, 03.26.

#### B12. Quais marcos a versão publicada tem

- **Opções**: (1) os `data.milestone` dos nós do documento da versão (`GET .../processes/{id}/versions/{n}`), inclusive dos canvases internos (`data.process`, recursivo), sem seguir as chamadas a outro processo (`data.called`): ganha a paridade com `planMilestones` do painel (que lê `step.inner` = `data.process`) numa consulta só; perde os marcos de um processo chamado. (2) Seguir também as chamadas, até 5 níveis: perde uma consulta por chamada, sem paridade com o painel.
- **Escolhida**: 1. A chave do marco é o nome, como no esquema do `run.start-requested.v1` (exemplo "Em análise").
- **Fonte**: `shared/process/plan.ts` (`planMilestones`), `plan-compile.ts:233` (`inner: data.process`); `NodeField.MILESTONE` e `DocumentReader` do `process`.

#### B13. Respostas do `process` na ativação

- **Opções e escolhida**: `200` vira a versão (com `active`); `404` vira "não publicada" (`422 binding_invalid` em `processVersion`); `403` vira `403 forbidden` ("sem permissão de ler o processo"), porque é a pessoa que não pode ver o processo, e não o vínculo que está errado; qualquer outra falha (prazo, 5xx, 401, rede) vira `503 process_unavailable`, sem efeito. A alternativa de `500` (como o `access`) perde o "erro controlado" que o plano pede.
- **Fonte**: plano 03, 03.6 ("indisponibilidade do process vira erro controlado, sem efeito"); README do `board` (o `access` que não responde dá `500`).

#### B14. Forma do `422 binding_invalid`

- **Opções**: (1) com `fields` (`{name, message}`), um por recusa, com o caminho do campo do corpo (`triggerColumnId`, `cardTypeId`, `processVersion`, `milestones[i].milestone`, `milestones[i].columnId`, `guardedColumnIds[i]`, `bindingKey`): ganha o "erro por campo" da tela da 03.26 no formato que a lib `rest-errors` já escreve; perde nada. (2) Um código por motivo: perde a lista de campos e foge do corpo comum.
- **Escolhida**: 1.
- **Fonte**: `apps/backend/AGENTS.md` ("o corpo pode trazer também `fields`" no 422); plano 03, 03.26.

#### B15. `runId` e `startPending` na resposta do cartão

- **Opções**: (1) `runId` (a execução reservada, ou `null`) e `startPending` no corpo do cartão, este verdadeiro só quando o próprio pedido reservou a execução (a reserva guarda a `Idempotency-Key` do pedido, e a repetição pelo recibo responde igual): ganha o "200 com runId reservado e startPending" do plano sem mudar a forma do corpo; perde, na leitura do cartão, um `startPending` sempre falso (o `board` não sabe quando o `run` iniciou). (2) Um objeto `run` com a reserva inteira: ganha detalhe; perde a leitura literal do plano e duplica o que o histórico do cartão (`run.start-requested.v1`) e o `GET` dos vínculos já dão.
- **Escolhida**: 1.
- **Fonte**: plano 03, tabela de rotas; proposta (seção 1, "início do processo pendente") citada no plano.

#### B16. Corpo e resposta do início manual

- **Opções e escolhida**: corpo `{"bindingKey"}`; `202` com o cartão (com `runId` e `startPending`), o `ETag` e o `Location` `/v1/workspaces/{ws}/runs/{runId}`, também na repetição; o vínculo que o quadro não tem ou que não vale para o tipo do cartão é `422 binding_invalid` (`bindingKey`). Sem `If-Match` (o plano não pede). A alternativa de um corpo só com o `runId` perde o cartão que a tela precisa redesenhar.
- **Fonte**: plano 03, tabela de rotas e 03.8; relatório da 03, E5.

#### B17. Criar o cartão já na coluna de gatilho

- **Opções**: (1) fora deste passo: o 03.8 fala só do `MoveCard`; ganha o escopo pedido; perde a paridade do painel, que inicia também ao criar o cartão na coluna vinculada. (2) Iniciar também no `CreateCard`: foge do escopo.
- **Escolhida**: 1, registrada como **lacuna para o mantenedor** (ADR 0037, "Contexto": "inclusive ao criar o cartão nela").
- **Fonte**: plano 03, 03.8; ADR 0037.

#### B18. Formato da chave do vínculo

- **Escolhida**: letras minúsculas sem acento e números, com hífens só entre eles, até 64 caracteres (como `contract-review`, o exemplo do esquema); fora disso, `400 invalid_input`. Conferido sem expressão regular, como a `IdempotencyKey`, para não haver regex de tempo polinomial. A alternativa de texto livre perde uma chave estável e segura em caminho de URL e na chave do item.
- **Fonte**: exemplo de `packages/contracts/examples/run.start-requested.v1/valid`.

#### B19. Quando o movimento lê os vínculos

- **Escolhida**: só quando o cartão muda de coluna e não tem execução (os outros casos nunca iniciam); a leitura é uma `Query` forte na partição do quadro (`begins_with BINDING#`). A alternativa de ler sempre custa uma `Query` em todo movimento.
- **Fonte**: `MoveCard.bindingsFor`.

#### B20. Consulta ao `process` na ativação

- **Escolhida**: uma vez por pedido, depois da permissão e do quadro e antes das tentativas de gravação (a versão publicada não entra na transação). A alternativa de consultar a cada tentativa só repete a chamada remota.
- **Fonte**: `ActivateBinding.execute`; `AssignCard` (consulta ao `access` por pedido).

#### B21. Marco ou coluna protegida repetidos

- **Escolhida**: `400 invalid_input` (pedido malformado), e não `422 binding_invalid` (que fica para o que depende do quadro e do processo).
- **Fonte**: `BindingTerms`.

#### B22. `If-Match` na ativação

- **Escolhida**: opcional, conferido contra a versão em uso quando vem (`412` se não bate; o vínculo sem versão conta como `0`), como os demais comandos de política do ADR 0037. O `ETag` é a versão.
- **Fonte**: ADR 0037, "Comandos".

#### B23. Endereço e prazos do `process`

- **Escolhida**: `BOARD_PROCESS_URL`, do SSM `process/api/base-url` (no Floci, montado com `process/api/id`, como o do `access`), e os mesmos prazos do `access` (1 s para conectar, 5 s para responder); um teste confere que a permissão e a versão cabem nos 29 s da função. O `process` passa a ser implantado antes do `board`.
- **Fonte**: `apps/backend/process/serverless.yml` (publica `process/api/base-url` e `process/api/id`); `AccessClientDeadlineTest`.

#### B24. `Location` do início manual

- **Opções**: (1) caminho relativo `/v1/workspaces/{ws}/runs/{runId}` pelo cabeçalho cru, declarado uma vez em `components.headers` do `META-INF/openapi.yaml` (como o `process` faz): ganha o caminho certo, porque a execução mora na API do `run`. (2) `ResponseBuilder.location(URI)`: o JAX-RS resolveria o caminho contra o endereço do `board`, apontando para um host que não tem a rota.
- **Escolhida**: 1.
- **Fonte**: `ProcessReplies.LOCATION` do `process`; plano 03, tabela de rotas.

#### B25. Fato da ativação do vínculo

- **Escolhida**: `binding.activated.v1` (`BindingFact`, novo na lista do `DomainFact`), com quadro, chave, versão, processo e versão do processo; `aggregateId` = `<boardId>/<chave>` e `aggregateVersion` = versão do vínculo; só outbox, sem histórico de cartão. O conteúdo inteiro fica no item da versão. A alternativa de um fato de quadro (`BoardFact`) misturaria o vínculo ao agregado do quadro, que não é gravado.
- **Fonte**: ADR 0037 ("Fatos e eventos": `type` no formato `<agregado>.<fato>.v<n>`; fato só na outbox quando não há consumidor fora).

#### B26. Validação, com o `javac` antes do Gradle

- **Escolhida**: durante a escrita, só compilação com o `javac` direto (núcleo, lib, aplicação e consumidor, com o classpath tirado dos locks), leve e sem Gradle; os testes e a cobertura rodam uma vez no fim, pela trava e pelo `heavy-run`. A alternativa de rodar os testes do Gradle a cada etapa contraria a rule `agent-orchestration`.
- **Fonte**: rule `agent-orchestration` ("roda, uma única vez no fim").

#### B27. Falha da primeira rodada: estado do fake dos vínculos entre classes de teste

- **O que falhou**: 2 testes existentes do `CardsResourceTest` (`movesTheCardToTheEndOfAnotherColumnWithTheRevisionInTheETag` e `repeatsTheMoveForTheSameKeyWithoutMovingAgain`) receberam `[card.moved.v1, run.start-requested.v1]` em vez de `[card.moved.v1]`: o `InMemoryBindings` da aplicação é um bean singleton, e o vínculo que o `CardRunsResourceTest` guardou (coluna `c-doing` do quadro `b-compras`) continuou valendo.
- **Opções**: (1) limpar o fake no `@AfterEach` das duas classes novas, que são as que guardam vínculos: ganha o isolamento sem tocar nos testes existentes. (2) Limpar no `@BeforeEach` de cada classe existente que move cartões: muda vários arquivos de teste que não são do passo.
- **Escolhida**: 1. Não é teste errado corrigido para passar: o código de produção está certo (o movimento para a coluna de gatilho inicia), e o problema era o estado deixado pelos testes novos.
- **Fonte**: `build/test-results/test/TEST-...CardsResourceTest.xml` da primeira rodada.

#### Resoluções do orquestrador sobre o retorno do `board` (primeira metade)

Registradas em 10/12/2026, 15:08, logo depois da leitura do retorno.

- **B17, criar o cartão já na coluna de gatilho**: opções: 1) também iniciar a execução no `CreateCard` de pessoa na coluna de gatilho, como o painel faz e como o ADR 0037 já descreve ("inclusive ao criar o cartão nela"), num complemento do 03.8 feito junto do 03.9, pelo próximo agente do `board`; ganha a paridade da P07; perde um pedaço do 03.8 fora da leva. 2) deixar como lacuna até a 04: perde a paridade, contra a P07. Escolhida: 1; o plano ganha o item na linha do 03.9.
- **B9, valores de `manualColumnChangesDuringRun`**: `allowed` (padrão) e `blocked`, adotados; sem a proposta, são os dois comportamentos que o painel já tem (mover livre ou barrado pela coluna protegida), e o 03.15 os exercita.
- **B12, marco de processo chamado**: fica sem ligação a coluna, como no painel; adotado.
- **ADR 0037 (pendência 1)**: o catálogo de fatos ganhou `RunStartRequested` no cartão e o agregado "Vínculo" com `BindingActivated`, e a tabela de comandos de política ganhou as duas rotas novas (ativar o vínculo e iniciar a execução).
- **Ordem de implantação (pendência 4)**: o `board` passa a ler o endereço do `process` no SSM; a ordem do 03.23 (`process` antes do `board`) já cobre.
- **`flociTest` do `board`**: não rodado pelo agente; entra na validação do lote, com o Floci no ar (target `flociTest` do `board`, com `-Pruntime=container` e `--no-daemon`), pela trava.
- **Registro fiel de um desvio do agente**: ele usou `rm -rf` uma vez em pastas de saída do `javac` que ele mesmo criou no scratchpad, contra a política de exclusão (só `trash`); sem dado do mantenedor; depois disso usou só `trash`. Os próximos briefings repetem a regra.

### 03.9 e 03.25: ordem dos próximos agentes e publicador compartilhado

- **Publicador da outbox**: opções: 1) uma lib Java compartilhada (`packages/outbox-publisher`, pelo `lib-java`) com o publicador do stream, a varredura de pendentes e a validação contra o esquema, usada pelo `board-consumer`, pelo `run-consumer` e pelo `task-consumer`; ganha um código só para os três (o 03.9 diz "o mesmo desenho vai para o `run-consumer` e o `task-consumer`") e a regra "o que dois serviços compartilham vira lib"; perde uma lib a mais. 2) uma cópia por aplicação: perde, porque são três cópias da mesma lógica de publicação e deduplicação. Escolhida: 1, com o nome final escolhido pelo agente do 03.9 e registrado aqui.
- **Ordem**: o 03.9 cria a lib pelo gerador, que mexe no `settings.gradle`, hoje com o agente do 03.4c; por isso o 03.9 espera esse agente. O espaço de agente livre vai ao BFF (03.25, só as rotas novas; a retirada das 6 rotas dos campos de transição fica para depois do 03.22), que não cruza arquivo com ninguém.
- **Fonte**: plano 03 (03.9, 03.22, 03.25); `apps/backend/AGENTS.md` ("O que dois serviços compartilham vira lib em `packages/`"); `.agents/rules/agent-orchestration.md`.
- **Registro**: 10/12/2026, 15:11, antes de abrir o agente do BFF.

### 03.25 (rotas novas): escolhas do BFF, do retorno do agente

Origem: retorno do agente do BFF, lido em 10/12/2026, 15:16; retorno completo em `/tmp/claude-1000/s/543096109970/scratchpad/03-25-bff-retorno.md`. As escolhas D1 a D9 foram adotadas pelo orquestrador no momento da leitura, antes do passo seguinte; a recomendação de cada uma é do agente.

#### D1: um repasse por serviço (run e task ganham o próprio), e não um repasse único da execução

- **Passo/questão**: o BFF hoje tem repasses para `access`, `board` e `process`. As rotas novas vão a `board` (já existe),
  `run` e `task` (não existem no BFF). Como organizar.
- **Opções**:
  1. um `relayRoutes` por serviço dono, cada um com a sua lista, o seu endereço (`RUN_BASE_URL`, `TASK_BASE_URL`), o seu
     `http.Client` com prazo e o seu `code` de indisponibilidade. Ganha: é o padrão que o `board` e o `process` já seguem,
     o 502 diz qual serviço caiu e o ADR 0030 pede "um destino por serviço, lido do SSM". Perde: dois arquivos e duas
     variáveis de ambiente a mais.
  2. um repasse único "execução" que escolhe o serviço pelo caminho. Ganha: menos arquivos. Perde: o BFF passa a decidir
     roteamento por regra própria (fora do `ServeMux`), mistura os 502 de `run` e `task` e foge do padrão existente.
- **Escolhida**: 1.
- **Por quê**: segue a convenção do código (`board_routes.go`, `process_routes.go`) e o ADR 0030; o `ServeMux` já resolve
  o método e o caminho por padrão.
- **Fonte**: `apps/backend/backoffice-bff/cmd/backoffice-bff/{board,process}_routes.go`, `main.go` (`buildRouter`),
  `apps/backend/run/serverless.yml` e `task/serverless.yml` (publicam `.../run/api/base-url` e `.../task/api/base-url`
  no SSM, como o `board`).

#### D2: `GET .../cards/{cardId}/runs` fica na lista do `run` e `POST .../cards/{cardId}/runs` na do `board`

- **Passo/questão**: o mesmo caminho serve dois donos, um por método.
- **Opções**:
  1. cada lista leva o método dela; o `ServeMux` do Go 1.22 registra método e caminho como padrões distintos e não
     conflitam. Ganha: sem código novo. Perde: nada, desde que um teste fixe qual serviço recebe cada método.
  2. tratar o caminho como exceção, com um despachante por método. Ganha: nada que o `ServeMux` não faça. Perde:
     código próprio para o que a biblioteca padrão resolve.
- **Escolhida**: 1, com teste que confere o serviço que recebe `GET` e o que recebe `POST`.
- **Por quê**: regra "procurar antes de escrever" (biblioteca padrão primeiro) e a tabela de rotas do plano.
- **Fonte**: tabela "Rotas" de `plans/backend/03-execucao-e-vinculo.md` (linhas 35 a 52) e `Location` do
  `CardRunsResource.java` do `board` (`/v1/workspaces/{ws}/runs/{runId}`, que o BFF devolve sob `/panel-api` e que cai na
  lista do `run`, porque os repasses dividem o prefixo `/panel-api`).

#### D3: o teste de contrato dos repasses do `run` e do `task` segue a convenção (as duas direções)

- **Passo/questão**: o `board` e o `process` têm teste que confere a lista do BFF contra o OpenAPI do serviço, nas duas
  direções. O OpenAPI do `run` e do `task` hoje só tem a listagem (`GET .../runs`, `GET .../tasks`), e o do `board` ainda
  não tem `delegations` (outros agentes estão escrevendo esses contratos agora).
- **Opções**:
  1. teste nas duas direções, como o do `board` e do `process`. Ganha: segue a convenção e mantém a trava "rota nova do
     serviço só chega ao painel depois de entrar na lista". Perde: fica vermelho até os contratos dos donos chegarem.
  2. só uma direção (contrato contido na lista). Ganha: verde agora. Perde: rota da lista sem contrato passa sem aviso, e
     a convenção deixa de valer para esses dois serviços.
  3. lista de exceções "planejadas e ainda fora do contrato" dentro do teste. Ganha: verde agora. Perde: código de teste
     novo só para esconder a diferença, e a lista envelhece.
- **Escolhida**: 1.
- **Por quê**: a rule `conventions-first` manda seguir a convenção existente, e o AGENTS da raiz proíbe mudar teste só
  para fazê-lo passar. O vermelho provisório é o sinal correto de que o contrato do dono ainda não tem a operação; a
  lista de operações que faltam em cada contrato vai na seção "Validação".
- **Fonte**: `board_routes_test.go` (`TestBoardRoutesSeguemOContratoDoBoard`), `process_routes_test.go`,
  `contract_operations_test.go`, `apps/backend/{run,task,board}/openapi/openapi.yaml` lidos em 10/12/2026.

#### D4: `RUN_BASE_URL` e `TASK_BASE_URL` são obrigatórias na partida

- **Passo/questão**: o BFF lê o endereço de cada serviço do ambiente (vindo do SSM no `serverless.yml`). As duas novas
  variáveis são obrigatórias ou opcionais?
- **Opções**:
  1. obrigatórias, como `ACCESS_BASE_URL`, `BOARD_BASE_URL` e `PROCESS_BASE_URL`: a partida falha com a lista do que falta.
     Ganha: segue a regra "valide na partida e falhe cedo" do `AGENTS.md` de `apps/backend` e não deixa o painel subir
     sem os serviços. Perde: `run` e `task` passam a ser implantados antes do BFF (o `serverless.yml` lê o SSM deles).
  2. opcionais (sem a variável, as rotas de `run` e `task` não são registradas e caem no 404 do BFF). Ganha: o BFF sobe
     antes de `run` e `task`. Perde: cria um modo "meio ligado" que o resto do BFF não tem e esconde configuração
     esquecida.
- **Escolhida**: 1.
- **Por quê**: convenção do código e da rule; `run` e `task` já publicam `.../api/base-url` e `.../api/id` no SSM.
- **Fonte**: `config.go` (`requiredURL`), `apps/backend/AGENTS.md` ("Configuração: leia o ambiente em um ponto ... falhe
  cedo"), `apps/backend/{run,task}/serverless.yml` (linhas 91 e 102).

#### D5: prazo de 10 s por chamada e tetos de 1 MiB (pedido) e 5 MiB (resposta) para `run` e `task`

- **Passo/questão**: cada serviço tem um `http.Client` com prazo e os tetos do corpo; `run` e `task` precisam de valores.
- **Opções**:
  1. prazo de 10 s, o do `board` e do `process`; pedido de 1 MiB e resposta de 5 MiB. Ganha: o pior caminho da função
     (chamar, renovar o token no provedor em 5 s e chamar de novo) dá 10 + 5 + 10 = 25 s, abaixo dos 29 s dela, e o
     serviço cobre a partida a frio dele mais a do `access`, que ele consulta, como os outros. Perde: nada medido para o
     `run` e o `task`.
  2. prazo maior (12 s ou mais). Ganha: folga para partida a frio. Perde: 12 + 5 + 12 = 29 s, no limite da função.
  3. prazo menor (5 s). Ganha: falha mais cedo. Perde: não cobre a partida a frio de duas funções (cerca de 5,5 s medidos
     no Floci para o `board`).
     Tetos de corpo: 1 MiB no pedido (granular, como o `board`) e 5 MiB na resposta (o limite de 6 MB da Lambda menos folga,
     como `board` e `process`), porque o contrato do `run` e do `task` ainda não fixa tamanho máximo.
- **Escolhida**: 1.
- **Por quê**: o pedido do mantenedor é repassar "como as rotas que já existem"; os valores seguem as constantes e os
  `WHY:` do `board` e do `process`, sem medida nova.
- **Fonte**: `main.go` (`boardTimeout`, `processTimeout`), `board_routes.go` e `process_routes.go` (tetos), testes
  `TestBoardTimeout...` e `TestProcessTimeout...`.
- **Limite do que a fonte cobre**: os tetos de corpo do `run` e do `task` são suposição defensiva; nenhum contrato
  de `run` ou `task` informa o maior corpo legítimo.

#### D6: o que mais entra além das listas de rotas (variáveis do `serverless.yml`, `local-env.sh`, smoke, inputs do `test`)

- **Passo/questão**: o pedido diz "encaminhar as rotas novas ... cada uma para o serviço dono, lido do SSM". Isso exige
  mexer em mais arquivos do projeto do BFF do que as listas.
- **Opções**:
  1. entrar, dentro de `apps/backend/backoffice-bff/**`, só no que o BFF precisa para subir e ser conferido: `config.go`,
     `main.go`, `serverless.yml` (as duas variáveis lidas do SSM, como `board` e `process`), `scripts/local-env.sh` (sem as
     variáveis a partida local falha, porque são obrigatórias), `project.json` (os OpenAPI de `run` e `task` entram nos
     `inputs` do `test`, senão o cache do Nx não se invalida quando o contrato muda), o smoke (pré-condição e duas
     leituras de 200, nos modos HTTP e Lambda) e o `README.md`. Ganha: o BFF sobe local e na Lambda e a esteira conferida
     pelo cache. Perde: o smoke novo não pôde ser executado aqui (exige o Floci com `run` e `task` implantados).
  2. só as listas e os repasses. Ganha: menor. Perde: o BFF não sobe (variável obrigatória sem valor) e o cache do `test`
     fica velho.
  3. incluir também documentação fora da pasta (`docs/guides/backoffice-api.md`, ADRs 0023 e 0030). Ganha: documentação
     em dia. Perde: fora dos arquivos que são meus; vai como pendência para quem orquestra.
- **Escolhida**: 1; o item 3 vai como pendência no retorno.
- **Por quê**: a lista de arquivos do pedido é `apps/backend/backoffice-bff/**`, e as duas variáveis são a consequência
  direta de "um destino por serviço, lido do SSM".
- **Fonte**: `serverless.yml` e `local-env.sh` do BFF, `project.json` (`inputs` do `test` já listam `board` e `process`),
  `apps/backend/AGENTS.md`.

#### D7: testes novos em arquivos próprios, sem tocar nos testes existentes do `board` e do `process`

- **Passo/questão**: os testes de transporte do `process` usam o `fakeProcess`, que é genérico no corpo mas tem nome do
  serviço. Reusar, renomear ou duplicar.
- **Opções**:
  1. um auxiliar neutro novo (`fakeService`) num arquivo de teste novo, usado por `run` e `task`; o `fakeProcess`
     continua como está. Ganha: nenhum teste existente muda. Perde: o auxiliar duplica o `fakeProcess`.
  2. reusar o `fakeProcess` nos testes do `run` e do `task`. Ganha: sem duplicação. Perde: nome enganoso.
  3. renomear o `fakeProcess` para um nome neutro e usar nos três. Ganha: sem duplicação e nome certo. Perde: edita o
     teste do `process`, que não é parte do pedido.
- **Escolhida**: 1; a unificação vai como achado do Escoteiro.
- **Por quê**: regra do AGENTS da raiz ("faça o que foi pedido, nos arquivos pedidos; melhorias são reportadas") e a
  proibição de mexer em teste existente sem necessidade.
- **Fonte**: `process_routes_test.go` (`fakeProcess`, `receivedByProcess`).

#### D8: como validar, e o que fazer com os 3 testes de contrato vermelhos

- **Passo/questão**: depois de rodar o `test` do projeto, 3 testes de contrato falham por falta de operação no OpenAPI
  do dono. Corrigir de que lado, e quantas vezes rodar.
- **Opções**:
  1. deixar os testes como estão, rodar o `test` uma única vez (o `go test` já lista cada falha), e relatar a lista exata
     do que falta em cada contrato. Ganha: segue a convenção, não esconde a divergência e não gasta uma segunda rodada.
     Perde: o `pnpm nx test backoffice-bff` não fica verde enquanto os donos não entregarem os contratos.
  2. editar o OpenAPI do `run`, do `task` e do `board` para acrescentar as operações. Ganha: verde. Perde: arquivos de
     outros agentes (`apps/backend/run/**`, `task/**`, `board/**`), fora da lista que é minha, e um contrato escrito sem o
     serviço que o implementa.
  3. afrouxar os testes (uma direção só ou lista de exceções), já descartado em D3.
- **Escolhida**: 1.
- **Por quê**: AGENTS da raiz ("não altere um teste só para fazê-lo passar") e a lista de arquivos do pedido. As falhas
  vêm de contratos em construção por outros agentes.
- **Fonte**: `/tmp/claude-1000/s/543096109970/scratchpad/03-25-bff-test.log` (linhas 43 a 54) e a releitura dos três
  `openapi.yaml` depois da rodada.

#### D9: escopo cortado

- **Passo/questão**: o pedido deixa fora a retirada das 6 rotas dos campos de transição (03.22) e qualquer tela; a
  documentação fora da pasta do BFF não está na lista de arquivos.
- **Opções**: (a) fazer junto: ganha menos rodadas; perde escopo e mexe em arquivos de outros. (b) não fazer e listar
  como pendência.
- **Escolhida**: (b); as 6 rotas continuam na lista do `board`, e a documentação aparece em "Pendências".
- **Fonte**: texto do pedido ("Fora do escopo") e a lista de arquivos que são meus.

### 03.4c: escolhas dos projetos e da persistência do `run` e do `task`, do retorno do agente

Origem: retorno do agente do 03.4c, lido em 10/12/2026, 15:36; retorno completo em `/tmp/claude-1000/s/543096109970/scratchpad/03-4c-retorno.md`. As escolhas P1 a P22 foram adotadas pelo orquestrador no momento da leitura, antes do passo seguinte; a recomendação de cada uma é do agente. As resoluções do orquestrador vêm depois delas.

#### P1. Opções dos geradores das aplicações: `--domain`

- **Questão**: o pedido dá `service-java run-consumer --type=dynamodb-stream --service=run` (e o mesmo para o `task`); a referência viva `board-consumer` tem a tag `scope:board`, que o gerador só põe com `--domain`.
- **Opções**:
  1. Acrescentar `--domain=run` e `--domain=task`. Ganha: a tag `scope:<serviço>` nasce do gerador, igual à do `board-consumer` e à da aplicação `run`. Perde: nada; a opção não muda arquivo nenhum além do `project.json`.
  2. O comando literal do pedido e a tag à mão depois. Perde: edição manual do que o gerador já faz.
- **Escolhida**: 1.
- **Fonte**: `apps/backend/board/consumer/project.json` (`scope:board`); `pnpm nx g ./tools/serverless:service-java --help` (`--domain`: "gera a tag Nx scope:<domain>").

#### P2. Geradores pela trava e pelo `heavy-run`

- **Questão**: os geradores rodam o Gradle (Spotless e `resolveAndLockAll --write-locks` do projeto novo), e o Nx monta o grafo pelo `@nx/gradle`.
- **Opções**: 1) rodar cada `nx g` (o `--help`, os `--dry-run` e a geração) pela trava e pelo `heavy-run`, com `GRADLE_OPTS=-Dorg.gradle.daemon=false`; 2) rodar direto. Escolhida a 1: a rule `agent-orchestration` põe na trava toda validação pesada e manda o Gradle sem daemon.
- **Fonte**: `.agents/rules/agent-orchestration.md`; `tools/serverless/src/generators/shared/gradle-tasks.ts` (`spawnSync` do `./gradlew`).

#### P3. As aplicações `run-consumer` e `task-consumer` ficam como o gerador as criou

- **Questão**: o pedido cria as aplicações de gatilhos não HTTP, mas deixa fora o publicador da outbox, os consumidores de fila e o `serverless.yml` além do gerador.
- **Opções**: 1) manter o que o gerador criou (o `LoggedChanges`, que só registra a mudança), sem ligar a lib de persistência; ganha o escopo exato, e o passo do publicador liga a lib quando precisar dela. 2) já depender da `run-persistence`/`task-persistence`: perde, porque nada da aplicação a usaria e o lock dela cresceria sem uso.
- **Escolhida**: 1.
- **Fonte**: pedido ("Fora do escopo"); `apps/backend/board/consumer/build.gradle` (a dependência da lib entrou junto do caso de uso que a usa).

#### P4. Cliente de baixo nível do DynamoDB nos adaptadores, e não o enhanced

- **Questão**: a `board-persistence` mapeia os itens com o cliente enhanced (beans `@DynamoDbBean`) e monta a transação com mapas de baixo nível (`itemToMap`).
- **Opções**:
  1. Itens como mapas de `AttributeValue`, montados e lidos por uma classe por item (`RunItem`, `TaskItem`), com o `DynamoDbAsyncClient` nas leituras e na transação, e as partes aninhadas em texto JSON, como o `RunJson` e o `FieldsJson` do `board`. Ganha: o agregado é lido e gravado inteiro, sem atualização parcial nem leitura tipada por índice neste passo, então o bean só acrescentaria getters e setters; o teste simula o mesmo cliente de baixo nível que o `MockedDynamo` do `board` simula. Perde: a forma difere da do `board` nas classes de item.
  2. Beans enhanced, como o `CardItem`. Ganha: a mesma forma do `board`. Perde: cerca de 50 getters e setters por item sem uso próprio, e a transação continuaria em mapas.
- **Escolhida**: 1.
- **Fonte**: `packages/board-persistence` (`CommandRecords`, `DynamoReceipts` e `MockedDynamo` já usam o cliente de baixo nível; `RunJson` e `FieldsJson` guardam o aninhado em JSON).

#### P5. Dependências das libs

- **Escolhida**: `quarkus-amazon-dynamodb` (o cliente de baixo nível, sem o enhanced), `quarkus-arc` (os adaptadores são beans de CDI, como na `board-persistence`), `jackson-databind` (o JSON das partes aninhadas e do corpo da outbox) e, nos testes, `mockito-core`. O núcleo entra como `api`, porque os tipos dele estão na API pública dos adaptadores.
- **Opções**: 1) a lista acima; 2) a mesma lista da `board-persistence`, com o `quarkus-amazon-dynamodb-enhanced`: perde, porque traria o enhanced sem uso (P4).
- **Por quê**: todas as versões vêm dos BOMs do Quarkus e já estão no `gradle/verification-metadata.xml` (o `quarkus-amazon-dynamodb` 3.22.1 e o `dynamodb` 2.54.13 entram hoje como transitivas do enhanced), então o arquivo de checksums não deve mudar; a conferência fica para a validação.
- **Fonte**: `packages/board-persistence/build.gradle`; `gradle/verification-metadata.xml` (linhas do `quarkus-amazon-dynamodb`, `dynamodb`, `mockito-core`).

#### P6. Tags `scope:run` e `scope:task` nas libs

- **Questão**: o `lib-java` gera `scope:shared`, e a referência `board-persistence` tem `scope:board` (o pedido também diz `scope:<serviço>`).
- **Escolhida**: trocar a tag no `project.json` gerado por `scope:run` e `scope:task`. Única opção que cumpre o pedido; o gerador não tem opção de escopo.
- **Fonte**: `tools/serverless/src/generators/lib-java/generator.ts` (`LIB_TAGS`); `packages/board-persistence/project.json`; rule `services-java` ("tag `scope:<serviço>`").

#### P7. Itens e chaves da tabela do `run`

- **Escolhida**: a execução em `WS#<ws>#RUN#<runId>` / `RUN`, numa partição própria (a linha do tempo da 03.21 cabe nela depois); o `gsi1` em `WS#<ws>#RUNS` / `<ciclo de vida>#<iniciadaEm>#<runId>`; o `gsi2` em `WS#<ws>#CARD#<cardId>#RUNS` / `<iniciadaEm>#<runId>`, com o instante em largura fixa (o `SORTABLE` do `board`).
- **Opções para o `gsi1`**: 1) uma partição do índice por workspace, com o estado no começo da chave de ordenação: a lista de um estado é um `begins_with`, e a de todos os estados é uma `Query` só; 2) uma partição por workspace e estado: a lista de um estado também é uma `Query`, mas a de todos os estados vira quatro. Escolhida a 1, a forma do `gsi2` do `board` (`WS#<ws>#BOARDS` / `NAME#<nome>#<id>`). Perde: a lista de todos os estados sai agrupada por estado, e não só por data.
- **Fonte**: relatório da 03 ("03.3: índices das tabelas"); `infra/terraform/envs/local/data/main.tf` (`run_table`); plano 03, rotas `GET .../runs?state=` e `GET .../cards/{cardId}/runs`; `BoardTable` (`sortable`, chaves com o workspace na frente, ADR 0033).

#### P8. Itens e chaves da tabela do `task`, e a leitura das tarefas da execução (`ofRun`)

- **Questão**: a porta `Tasks` lê a tarefa pelo `taskId` (`find`) e todas as tarefas de uma execução (`ofRun`), e nenhum dos índices do Terraform é "tarefas da execução"; o esquema do `task.dispatched.v1` diz que o consumidor não decompõe o `taskId`.
- **Opções**:
  1. A tarefa em `WS#<ws>#TASK#<taskId>` / `TASK` e um item de índice `WS#<ws>#RUN#<runId>` / `TASK#<taskId>` gravado na mesma transação da criação, como o `CHILD#` do `board`; o `ofRun` lê a partição da execução com leitura forte e depois cada tarefa. Ganha: `find` numa leitura, `ofRun` forte (a pausa que chega logo depois da abertura acha a tarefa), sem índice novo. Perde: o `ofRun` faz uma leitura por tarefa.
  2. A tarefa na partição da execução e um ponteiro pelo `taskId`. Perde: `find` em duas leituras, e é o caminho mais usado (a decisão).
  3. Um índice secundário. Perde: não existe no Terraform, e o índice é eventual (a pausa logo depois da abertura poderia não achar a tarefa).
- **Escolhida**: 1. O `gsi1` em `WS#<ws>#TASKS` / `<estado>#<abertaEm>#<taskId>` e o `gsi2` em `WS#<ws>#BOARD#<boardId>#TASKS` / `<estado>#<abertaEm>#<taskId>`, pela mesma razão do P7.
- **Fonte**: `apps/backend/task/core/.../Tasks.java`; `packages/contracts/schemas/task.dispatched.v1.json` (`taskId`); `CardReads.children` e `ChildItem` do `board`; plano 03, rota `GET .../tasks?state=open&boardId=`.

#### P9. Uma leitura por tarefa no `ofRun`, em sequência

- **Opções**: 1) `GetItem` forte por tarefa, um depois do outro (`transformToUniAndConcatenate`); 2) em paralelo (`merge`); 3) `BatchGetItem` forte, com o laço das chaves não processadas. Escolhida a 1: o `ofRun` serve às mensagens da execução (pausa, retomada, fim), assíncronas, com poucas tarefas por execução; a 3 traria o laço de reenvio para um ganho que ninguém mediu.
- **Fonte**: `RunTasksUpdate` do `task-core` (uma tarefa depois da outra); rule `performance` (medir antes de otimizar).

#### P10. Registro da chave: um recibo por autor, chave e agregado, para os pedidos da API e as mensagens

- **Questão**: o ADR 0032 pede o recibo da `Idempotency-Key` (hash do pedido e resposta) e o registro do `eventId` da mensagem consumida, os dois na transação da mudança; o `CommandContext` dos núcleos é o mesmo nos dois casos (na mensagem, a chave é o `eventId`), e a porta `Tasks` diz que o registro é por tarefa (C20 do 03.7).
- **Opções**:
  1. Um item só, o recibo, em `WS#<ws>#IDEMPOTENCY#<autor>#<chave>` / `RUN#<runId>` (ou `TASK#<taskId>`), com o hash do pedido, o desfecho, a imagem do agregado gravado e `expiresAt`, gravado com a condição de não existir ou ter expirado, como o `ReceiptItem` do `board`. A condição que falha no recibo é a repetição: com o mesmo hash, a porta devolve o agregado como o primeiro gravou, sem efeito novo; com outro hash, `conflict`. Ganha: um mecanismo para os dois casos, a mesma chave que o `board` usa, e o registro por agregado que a C20 pede. Perde: a mesma mensagem que causa duas mudanças diferentes no mesmo agregado com o mesmo autor precisa de chaves diferentes (escrito no README).
  2. Dois itens (recibo da API e registro do `eventId`). Perde: o adaptador não sabe de onde veio o contexto; a porta teria de mudar.
  3. O hash dentro da chave do recibo. Perde: a repetição com outro corpo deixa de ser percebida (o ADR 0032 manda recusar).
- **Escolhida**: 1.
- **Fonte**: ADR 0032 ("Consumo sem efeito duplicado", "Comandos idempotentes"); `ReceiptItem`, `DynamoReceipts` e `CommandRecords.settle` do `board`; `Tasks.java` e `Runs.java` (contrato das portas).

#### P11. Recusa da chave reusada com `conflict`, porque os núcleos não têm `idempotency_key_reused`

- **Questão**: o `board` recusa a chave reusada com outro pedido com `idempotency_key_reused`; o `RunError` e o `TaskError` só têm `conflict` para a gravação recusada, e eu não posso editar os núcleos.
- **Opções**: 1) `conflict` com a mensagem do `board` ("A chave de idempotência já foi usada em outro pedido."); o caso de uso relê e tenta de novo (até 3 vezes) e devolve `conflict`. 2) Parar e pedir o código novo nos núcleos. Escolhida a 1, porque a porta não muda e o código novo só faz falta quando as rotas da 03.13 e da 03.18 existirem, junto da conferência do recibo antes do caso de uso (o `Commands` do `board`).
- **Pendência para quem orquestra**: acrescentar `idempotency_key_reused` ao `RunError` e ao `TaskError` no passo das rotas e trocar a recusa nas duas libs (uma linha em cada `CommandRecords`).
- **Fonte**: `RunError.java`, `TaskError.java`; `apps/backend/board/src/.../Commands.java`.

#### P12. Item da outbox e o `gsi3` da outbox pendente

- **Escolhida**: o envelope do ADR 0032 em `WS#<ws>#OUTBOX#<eventId>` / `EVENT`, como o `board` (com `actor` e `causationId` de cada fato, a C11 do 03.7), `expiresAt` de 7 dias e, enquanto pendente, `gsi3pk` = `WS#<ws>#OUTBOX` e `gsi3sk` = `<gravadoEm>#<eventId>`; o índice é esparso, e o publicador tira os dois atributos ao marcar o envio.
- **Opções para o `gsi3pk`**: 1) por workspace: segue o ADR 0033 ("a chave de todo dado começa por ele"), e a varredura lê o índice esparso inteiro (só os pendentes estão nele) e filtra pelo prazo; 2) uma partição fixa (`OUTBOX`): a varredura seria uma `Query` por prazo, mas todo pedido de todo workspace cairia na mesma partição do índice, e a chave fugiria do ADR 0033. Escolhida a 1.
- **Pendência**: o `gsi3` do `board` está com outro agente; vale conferir que as três tabelas usam a mesma forma.
- **Fonte**: ADR 0040 (publicador e varredura); relatório da 03 ("03.3: índices"); `CommandRecords.outbox` do `board`.

#### P13. `eventId` determinístico: execução (ou tarefa), revisão e posição do fato

- **Questão**: o ADR 0040 manda a atividade do workflow gravar a outbox "com `eventId` determinístico e condição de não existir", e os esquemas do `run` dizem "determinístico (execução e passo)".
- **Opções**:
  1. UUID aleatório, como o `board`. Perde: contra o ADR 0040 no `run`.
  2. Derivado da chave do contexto e da posição do fato. Perde: a mesma mensagem leva a duas gravações na mesma execução (o registro do início e a primeira projeção usam o `eventId` do `run.start-requested.v1`), e os ids colidiriam.
  3. UUID por nome (`UUID.nameUUIDFromBytes`) de serviço, workspace, agregado, revisão gravada e posição do fato na mudança. Ganha: a revisão só é gravada uma vez (condição), então o id é único, e a mesma tentativa repetida gera o mesmo id; é um UUID, como nos exemplos do `contracts`.
- **Escolhida**: 3, nas duas libs (no `task` o ADR não exige, mas o mesmo desenho dispensa o fornecedor de ids e tem a mesma garantia). O item da outbox é gravado com `attribute_not_exists(pk)`.
- **Fonte**: ADR 0040 ("Um caminho só para toda mensagem"); `packages/contracts/schemas/run.closed.v1.json` (`eventId`); exemplos em `packages/contracts/examples`.

#### P14. Corpo da outbox montado por tipo de fato, no formato do esquema

- **Questão**: o `board` grava como corpo o fato sem a ocorrência (`JSON.valueToTree`); os fatos do `run` e do `task` não têm a forma dos esquemas (falta o `runId`, o `Optional` não é JSON, o formulário vem aninhado e o `card.milestone-requested.v1` não leva o `activationId`).
- **Opções**: 1) o despejo do fato, como o `board`: o publicador recusaria o corpo ao validar contra o esquema; 2) um mapeamento explícito por tipo (`EventBodies`), com o `runId`, o formulário achatado (`nodeKind`, `resolution`, `choices`, `exceptions`, `fields`, com `options` só no campo de lista), e os opcionais vazios fora do corpo, como nos exemplos válidos; os fatos internos levam os próprios campos mais o id do agregado.
- **Escolhida**: 2.
- **Fonte**: esquemas e exemplos válidos de `task.dispatched.v1`, `task.decided.v1`, `card.milestone-requested.v1`, `run.paused.v1`, `run.resumed.v1`, `run.closed.v1`, `run.decision-rejected.v1`; `CommandRecords.body` do `board`.

#### P15. Conferência dos corpos: testes com o JSON esperado, sem validador de JSON Schema

- **Opções**: 1) testes que comparam o corpo com o JSON esperado, montado como os exemplos válidos do `contracts`; 2) validar cada corpo contra o esquema com o `com.networknt:json-schema-validator` nos testes: ganha a conferência automática, perde uma dependência de teste nova nas duas libs e a leitura de arquivos fora do projeto. Escolhida a 1; a validação contra o esquema é do publicador (ADR 0040), que fica para o passo dele.
- **Fonte**: ADR 0040; `apps/backend/board/build.gradle` (o validador só na aplicação).

#### P16. Prazos e mensagens das recusas

- **Escolhida**: recibo com 24 h e outbox com 7 dias, os do `board`; todas as recusas da gravação com `conflict` (a criação que acha o agregado, a revisão que mudou, a transação disputada, a chave reusada), com mensagens próprias, porque o contrato das portas fixa `conflict` e o caso de uso relê e tenta de novo.
- **Opções para a disputa (`TransactionConflict`)**: 1) `conflict`, que o caso de uso já trata como gravação disputada; 2) um código próprio, como o `precondition_failed` do `board`: não existe nos núcleos. Escolhida a 1.
- **Fonte**: `CommandRecords` do `board` (`RECEIPT_LIFETIME`, `OUTBOX_LIFETIME`, `disputedOr`); `RunWrites` e `TaskWrites` dos núcleos.

#### P17. Código repetido entre as três libs de persistência

- **Questão**: as libs do `run` e do `task` repetem a forma do `board` (o nome da tabela, o recibo, a outbox, as ações da transação e o JSON); a rule `services-java` manda para uma lib em `packages/` o código que dois serviços usam.
- **Opções**: 1) uma lib genérica nova (ações da transação, recibo, envelope da outbox): ganha uma fonte só; perde porque o projeto novo está fora da minha lista e mexeria também na `board-persistence`, que outro agente edita agora; 2) cada lib com a sua cópia, como os núcleos já fazem com os identificadores (C22 do 03.7).
- **Escolhida**: 2, com a extração levada a quem orquestra.
- **Fonte**: rule `services-java` (libs em `packages/`); pedido (lista de arquivos); C22 do retorno do 03.7.

#### P18. Leitura da imagem gravada como retorno da gravação

- **Questão**: o `board` devolve o agregado da gravação reconstruindo o estado com a revisão nova (`revised`); o `ProcessRun` e o `HumanTask` não têm um "com outra revisão" no núcleo.
- **Opções**: 1) um `revised` na lib, que copia os 15 ou 16 campos; 2) devolver o agregado lido da imagem que a transação gravou (`RunItem.toRun`, `TaskItem.toTask`), o mesmo caminho da leitura e do recibo. Escolhida a 2: um caminho só entre item e agregado, e toda gravação confere o mapeamento de volta.
- **Fonte**: `DynamoCards.create` e `save` do `board` (`revised`); `Revision` dos núcleos ("devolve a execução com a seguinte").

#### P19. O item que põe a tarefa na partição da execução vai sem condição

- **Opções**: 1) sem condição, porque a condição de não existir já está no item da tarefa, na mesma transação, e o item de índice só nasce com ela; 2) com `attribute_not_exists`: só acrescentaria um motivo de recusa a mais para o mesmo caso. Escolhida a 1, como o `childLink` do `board`.
- **Fonte**: `CardActions.childLink` e `CardTreeWrites` do `board`.

#### P20. O workspace das chaves vem do parâmetro da porta

- **Questão**: a porta recebe o `WorkspaceId` e o agregado, que também tem o workspace.
- **Escolhida**: as chaves, o `workspaceId` do item, o recibo e a outbox usam o parâmetro da porta, como o `image(workspace, card, stored)` do `board`; o agregado lido volta com o workspace gravado. Opção descartada: conferir que os dois são iguais e recusar a diferença, que acrescenta um ramo para um caso que os casos de uso não produzem (eles passam o workspace da própria execução ou tarefa).
- **Fonte**: `DynamoCards.save` do `board`; casos de uso do `run-core` e do `task-core`.

#### P21. "ainda vazias" sai da linha do núcleo na lista de projetos dos READMEs do `run` e do `task`

- **Questão**: a lista de projetos (que é minha) dizia que as camadas do `run-core` e do `task-core` estavam "ainda vazias", e o 03.7 as preencheu.
- **Opções**: 1) tirar só as duas palavras, sem descrever o núcleo; 2) deixar como estava e reportar: a lista ficaria errada no mesmo parágrafo que eu edito; 3) descrever as portas e os casos de uso: foge do pedido (só a lista de projetos e a seção "Dados"). Escolhida a 1.
- **Fonte**: `apps/backend/run/README.md` e `apps/backend/task/README.md` (seção "Estrutura"); retorno do 03.7.

#### P22. Biome só nos arquivos que criei ou editei

- **Questão**: o `pnpm format` formata o repositório inteiro, e outros agentes editam arquivos agora.
- **Escolhida**: `pnpm exec biome check --write` e `biome ci` só nos READMEs, nos `project.json` e nas pastas das aplicações novas, pela trava; o Biome alinhou as tabelas de dois READMEs. Opção descartada: o `pnpm format`, que tocaria arquivos de outros agentes.
- **Fonte**: `package.json` (`format`, `format:check`); rule `agent-orchestration` (listas exclusivas de arquivos).

#### Resoluções do orquestrador sobre o retorno do 03.4c

Registradas em 10/12/2026, 15:37, logo depois da leitura do retorno.

- **P12, forma do `gsi3`**: adotada a do agente (`gsi3pk` = `WS#<ws>#OUTBOX`, `gsi3sk` = `<gravadoEm>#<eventId>`, índice esparso só com os pendentes), que segue o ADR 0033 (a chave começa pelo workspace); a varredura lê o índice esparso inteiro e filtra pelo prazo, o que é barato porque o índice só tem o que ficou pendente. O `board` passa a usar a mesma forma no 03.9.
- **P17, código repetido nas três libs de persistência**: opções: 1) no 03.9, a lib compartilhada da outbox (a da entrada "03.9 e 03.25") passa a ter também a forma do item da outbox (envelope, chaves, `gsi3`, TTL) e, se a extração for mecânica, o recibo e as ações da transação, e as três libs de persistência passam a usá-la; ganha uma fonte só para o que o publicador lê e o que as libs gravam; perde um passo 03.9 maior, que mexe também na `board-persistence`. 2) manter as cópias: perde, porque o item que o publicador lê precisa ser idêntico nas três tabelas, e a rule `services-java` manda o código de dois serviços para uma lib. Escolhida: 1; o que o agente deixar de fora volta para cá com o motivo.
- **P11, `idempotency_key_reused`**: o código entra nos núcleos do `run` e do `task` junto das rotas de escrita (03.13, 03.18 e 03.19); até lá, a chave reusada com outro pedido responde `conflict`.
- **Achados fora da lista do agente**: o `README.md` da raiz ganhou as duas libs na árvore; o `.github/labeler.yml` passou a levar `packages/process-*` para `area:process`, `packages/run-*` para `area:run` e `packages/task-*` para `area:task`, fora do `area:shared` (`bash tools/lint-actions.sh` ok); as seções "Comandos" e "Dependências" dos READMEs do `run` e do `task` ficam para os agentes que mexem nesses serviços a seguir.

### 03.9: nome da lib compartilhada e quem a cria

- **Nome**: opções: 1) `outbox` (projeto `outbox`, pacote `dev.processplatform.outbox`): o assunto da lib inteira (forma do item, publicação e varredura); 2) `outbox-publisher`: perde, porque a lib também guarda a forma do item que as libs de persistência gravam. Escolhida: 1.
- **Quem cria**: o orquestrador roda o gerador agora (`lib-java outbox`, `--dry-run` antes), para o agente do 03.9 não precisar do `settings.gradle`, que fica com o agente do 03.9b (o worker nasce do gerador). Ganha dois agentes em paralelo sem arquivo em comum.
- **Registro**: 10/12/2026, 15:38, antes de rodar o gerador.

### 03.9 e 03.9b: retomada depois do limite de uso

- **Fato**: o limite de uso da API interrompeu os dois agentes por volta das 15:45 (o do 03.9 no meio da troca do `BoardBindings` e do `CreateCard`; o do 03.9b antes de rodar o Gradle), com o que já tinham escrito gravado nos arquivos; o limite voltou às 17:50.
- **Opções**: 1) retomar os mesmos agentes por mensagem, para continuarem do ponto em que pararam, conferindo o estado com `git status` e `git diff`; ganha o contexto de cada um e nenhum trabalho refeito. 2) abrir agentes novos: perde o contexto e arrisca refazer ou duplicar o que já está nos arquivos.
- **Escolhida**: 1, em 10/12/2026, 18:57. A tarefa de shell antiga do agente do 03.7, que ainda aparecia como em andamento sem processo vivo, foi parada; o agente confirmou que os arquivos já estavam gravados e validados.

### 03.9: escolhas da outbox compartilhada, do publicador e do início na criação, do retorno do agente

Origem: retorno do agente do 03.9, lido em 10/12/2026, 19:13; retorno completo em `/tmp/claude-1000/s/543096109970/scratchpad/03-9-retorno.md`. As escolhas O1 a O21 foram adotadas pelo orquestrador no momento da leitura, antes do passo seguinte; a recomendação de cada uma é do agente. As resoluções do orquestrador vêm depois delas.

#### O1. Onde moram os handlers `publisher` e `sweep`

- **Questão**: as três aplicações de gatilhos não HTTP ganham as mesmas duas funções; a lib `outbox` entra também nas libs de persistência, que a API do `board` (com `quarkus-amazon-lambda-http`) usa. A rule `services-java` lista `adapters/in/stream/` para o handler do stream, mas nenhum pacote para um handler agendado.
- **Opções**:
  1. Handlers na lib, como beans `@Named("publisher")` e `@Named("sweep")`, e a lib **sem** `beans.xml`; cada aplicação de gatilhos não HTTP liga a lib ao índice do Quarkus com `quarkus.index-dependency.outbox.*` no `application.properties`. Ganha: o código das funções num lugar só, cada aplicação só faz a ligação (configuração), nenhum pacote novo nas aplicações; a API do `board`, que não indexa a lib, não descobre os handlers (a `quarkus-amazon-lambda-http` recusa outro handler no mesmo artefato, ADR 0008). Perde: um passo de configuração que, se esquecido, deixa a função sem handler (o teste de ligação de cada aplicação pega).
  2. Handlers em cada aplicação: o `publisher` em `adapters/in/stream/`, o `sweep` num pacote novo (`adapters/in/schedule/`). Ganha: o padrão do `board-consumer`. Perde: três cópias de cada handler e um pacote fora da lista da rule, que a rule manda levar ao mantenedor antes de escrever.
  3. Handlers na lib com `beans.xml`. Perde: a API do `board` passaria a ver os handlers pela `board-persistence` e o build dela quebraria.
- **Escolhida**: 1.
- **Por quê**: cumpre o "só a ligação, pela lib" do pedido sem pacote novo nas aplicações e sem tocar a API.
- **Fonte**: `apps/backend/.agents/rules/services-java.md` ("Pacotes"); `apps/backend/board/consumer/build.gradle` (WHY da `quarkus-amazon-lambda-http`); documentação do Quarkus sobre descoberta de beans (`beans.xml`, índice Jandex ou `quarkus.index-dependency`).

#### O2. Quais itens da outbox ficam pendentes (com as chaves do `gsi3`)

- **Questão**: o ADR 0037 diz que só vira evento de integração, publicado no barramento, o fato com esquema em `packages/contracts` e consumidor fora do serviço; "os outros fatos ficam na outbox até o TTL". O `board` grava mais de 60 tipos de fato; o `run` grava fatos internos (`run.started.v1`, `run.step-decided.v1`, `run.milestone-settled.v1`) e os comandos internos `run.cancel-requested.v1`, `run.pause-requested.v1` e `run.resume-requested.v1`, que vão pelo barramento sem esquema (ADR 0040, E2); o `task` grava fatos internos (`task.opened.v1`, `task.closed.v1` e outros).
- **Opções**:
  1. Todo item da outbox pendente; o publicador publica todos. Perde: contradiz o ADR 0037 e põe no barramento dezenas de tipos sem regra.
  2. Todo item pendente; o publicador publica só as mensagens e marca os demais como resolvidos. Perde: uma gravação a mais (`UpdateItem`) por fato interno, em todo comando do `board`.
  3. Só a mensagem fica pendente: o tipo com esquema em `packages/contracts` (a lib os carrega do classpath) ou um comando interno que a lib de persistência declara (no `run`, os três `*-requested`). O publicador valida contra o esquema quando ele existe e publica sem validação o comando interno. Ganha: o índice esparso guarda só o que espera publicação, sem gravação extra; segue o ADR 0037 e o ADR 0040. Perde: a lib de persistência precisa saber os comandos internos do próprio serviço.
- **Escolhida**: 3.
- **Por quê**: "pendente" no P12 é "à espera de publicação"; o fato interno nunca espera publicação.
- **Fonte**: ADR 0037 ("Fatos e eventos"); ADR 0040 (tabela de mensagens); relatório da 03, E2 e P12; `infra/terraform/envs/local/data/main.tf` (`message_destinations`).

#### O3. A varredura lê o `gsi3` com `Scan`, e não com `Query`

- **Questão**: o pedido dá à role "`Query` no `gsi3`"; a P12 escolheu o `gsi3pk` por workspace (`WS#<ws>#OUTBOX`) e diz que "a varredura lê o índice esparso inteiro (só os pendentes estão nele) e filtra pelo prazo".
- **Opções**:
  1. `Scan` paginado do índice `gsi3`, com filtro `gsi3sk < <prazo>` (a chave começa pelo instante de largura fixa). Ganha: acha os pendentes de todo workspace, como a P12 descreve. Perde: a role pede `dynamodb:Scan` no índice, e não `Query`.
  2. `Query` por workspace. Perde: a varredura teria de saber a lista de workspaces, que é do `access`.
- **Escolhida**: 1, com `dynamodb:Scan` só em `<tabela>/index/gsi3`.
- **Por quê**: com a chave por workspace, a `Query` não acha o pendente sem saber o workspace; o índice é esparso, então o `Scan` lê só os pendentes.
- **Fonte**: relatório da 03, P12; `infra/terraform/envs/local/data/main.tf` (`gsi3` com projeção `ALL`, conferida no Floci com `describe-table`).

#### O4. Cliente do EventBridge (dependência nova)

- **Questão**: o publicador faz `PutEvents`, e nenhum projeto Java tem cliente do EventBridge.
- **Opções** (conferidas no Maven Central em 10/12/2026):
  1. Extensão `io.quarkiverse.amazonservices:quarkus-amazon-eventbridge` 3.22.1, da Quarkiverse (repositório `quarkiverse/quarkus-amazon-services`, a mesma família da `quarkus-amazon-dynamodb` 3.22.1 e da `quarkus-amazon-s3` já usadas), gerida pelo BOM `quarkus-amazon-services-bom` da plataforma 3.40.1.2; POM publicado em 10/09/2026; a linha mais nova é a 4.1.0 (metadados de 06/12/2026), fora do BOM da plataforma. Traz o `software.amazon.awssdk:eventbridge` 2.54.13 (AWS, `aws/aws-sdk-java-v2`, publicado em 04/09/2026; a mais nova é a 2.60.3). Ganha: o cliente como bean, com região, `endpoint-override`, prazos e cliente HTTP pela mesma configuração do DynamoDB, e suporte ao nativo. Perde: uma extensão a mais em cada aplicação de gatilhos não HTTP.
  2. Só o SDK `software.amazon.awssdk:eventbridge` 2.54.13, com o cliente montado à mão na raiz de composição. Ganha: nenhuma extensão. Perde: a configuração (endpoint do Floci, prazos, cliente Netty) escrita à mão em três aplicações, fora do padrão das outras.
- **Escolhida**: 1 nas três aplicações; a lib compila contra o `software.amazon.awssdk:eventbridge` como `compileOnly` (e o usa nos testes), para a API do `board`, que recebe a lib pela `board-persistence`, não levar o SDK do EventBridge no artefato.
- **Por quê**: a mesma forma das extensões já usadas, com as versões do BOM da plataforma.
- **Fonte**: `https://repo1.maven.org/maven2/io/quarkiverse/amazonservices/quarkus-amazon-eventbridge/` (metadados e POM 3.22.1); `https://repo1.maven.org/maven2/software/amazon/awssdk/eventbridge/` (metadados e POM 2.54.13); `apps/backend/board/consumer/gradle.lockfile` (`quarkus-amazon-dynamodb:3.22.1`, `dynamodb:2.54.13`); `apps/backend/AGENTS.md` ("Artefato enxuto").

#### O5. Validador de JSON Schema e origem dos esquemas

- **Questão**: o publicador valida contra o esquema do `type`.
- **Opções**: (1) o `com.networknt:json-schema-validator` 2.0.8, que o `board` já usa (`JsonSchemaCardFieldsValidator`, já no lock e no `verification-metadata.xml`), com os esquemas copiados de `packages/contracts/schemas` para os recursos da lib pelo `processResources`, como o `process-cel` copia o `conformance`; (2) outra biblioteca. Escolhida a 1: nenhuma dependência nova para o repositório, a linha 2.x que o ADR 0031 fixa, e uma fonte única dos esquemas.
- **O que é validado**: a mensagem inteira (envelope com o corpo como objeto), porque cada esquema do `contracts` descreve o envelope e o corpo juntos.
- **Fonte**: ADR 0031 ("Como chegam a cada linguagem"); `packages/process-cel/build.gradle`; `packages/contracts/schemas/run.start-requested.v1.json`.

#### O6. Barramento e `Source` do `PutEvents`

- **Escolhida**: `EventBusName` = o ARN do SSM `events/domain-bus/arn` (o mesmo valor da role); conferido no Floci 2.6.0: um `PutEvents` com o ARN do barramento e `DetailType` `run.start-requested.v1` chegou à `process-platform-local-run-inbox` (a mensagem de sonda foi apagada). `Source` = `dev.processplatform.<origin>` (`dev.processplatform.board`), o grupo dos projetos Java; a alternativa de só `board` perde o prefixo que evita colisão com outras fontes no mesmo barramento. As regras filtram só por `detail-type`.
- **Fonte**: `infra/terraform/modules/event-bus/main.tf` (`event_pattern` por `detail-type`); sonda com a AWS CLI contra o Floci.

#### O7. Recusa do esquema

- **Questão**: o corpo que o esquema recusa não melhora com nova tentativa.
- **Opções**: (1) falhar o registro: segura o shard nas tentativas e acaba na fila de falhas; (2) deixar pendente: a varredura tenta e registra de novo a cada minuto, por 7 dias; (3) não publicar e marcar o item como recusado: tira as chaves do `gsi3` e grava `rejectedAt` e `rejection` (as palavras-chave e os caminhos do erro, sem valores), com um log de erro. Escolhida a 3: o registro equivalente a uma DLQ, com o contexto para reprocessar, sem tentativa inútil (rule `senior-engineering`, seção 4).
- **Fonte**: rule global `senior-engineering.md` (projetar para a falha); ADR 0040.

#### O8. Marcação do envio

- **Escolhida**: `UpdateItem` com `REMOVE gsi3pk, gsi3sk` e a condição `attribute_exists(gsi3pk)`; a condição que falha quer dizer que o outro caminho (publicador ou varredura) já marcou, ou que o item sumiu, e conta como feito. Sem a condição, o `UpdateItem` num item apagado pelo TTL criaria um item só com a chave.
- **Fonte**: pedido ("marca o item como enviado tirando os atributos do `gsi3`"); comportamento do `UpdateItem` do DynamoDB (cria o item quando ele não existe).

#### O9. Prazo e tamanho da varredura

- **Escolhida**: republica o pendente gravado há mais de 2 minutos (o dobro da agenda de 1 minuto, para o publicador do stream ter um ciclo inteiro antes), até 100 itens por execução, um de cada vez; o resto fica para o minuto seguinte. A repetição que escapar (publicador e varredura juntos) é descartada pelo consumidor pelo `eventId` (ADR 0032).
- **Fonte**: pedido (`rate(1 minute)`); `serverless.yml` do `board-consumer` (`timeout: 60`).

#### O10. Escopo da extração do código repetido (P17)

- **Questão**: o pedido manda a lib ficar também com o recibo e as ações da transação, se a extração for mecânica.
- **Escolhida**: entram na lib as ações da transação com condição e a leitura da recusa (`putIfAbsent`, `putIfAbsentOrExpired`, `putOverRevision`, `refusedAt`, `disputed`) e os atributos do recibo (hash, desfecho, imagem, `expiresAt`, a condição de ausente ou vencido e a conferência do vencido), usados pelas três libs. Ficam em cada lib, porque não são mecânicos: o `CommandRecords` (cada um traduz a recusa no erro do próprio núcleo, e o do `board` grava também o histórico do cartão), o `Receipt` e o `Outcome` (tipos públicos com o agregado de cada núcleo, usados pela API do `board`), o `TableName` (o nome da tabela de cada serviço, produzido pela raiz de composição de cada aplicação) e o `ReceiptItem` de cada lib, que guarda a chave (o `board` usa `RECEIPT`; o `run` e o `task`, o id do agregado) e lê a imagem no agregado do próprio núcleo.
- **Fonte**: relatório da 03, P17; diferenças conferidas entre os arquivos das três libs.

#### O11. O que muda no item da outbox do `board`

- **Escolhida**: só o que o pedido exige: o item passa a ser montado pela lib, com as chaves do `gsi3` quando pendente (O2). O `eventId` aleatório, a causa (a chave de idempotência do comando), o corpo (o fato sem a ocorrência) e a revisão continuam os mesmos; o `run` e o `task` mantêm o `eventId` determinístico e a causa do fato.
- **Fonte**: pedido ("sem mudar comportamento"); `CommandRecords` das três libs.

#### O12. O teste do `task` que esperava o fato interno no índice

- **Questão**: o `DynamoTasksTest.writesEachFactToTheOutboxInTheEnvelope` conferia as chaves do `gsi3` no `task.blocked.v1`, um fato interno, sem esquema; pela O2 ele deixa de ficar pendente.
- **Opções**: (1) mudar o código para manter o fato interno pendente: contraria a O2 e o ADR 0037; (2) ajustar a expectativa, porque o comportamento mudou de propósito: o teste passa a conferir que o fato interno fica fora do índice (`leavesAnInternalFactOutOfThePendingIndex`), e um teste novo confere o `task.decided.v1`, com esquema, no índice (`keepsAMessageWithSchemaInThePendingIndex`).
- **Escolhida**: 2. Não é teste ajustado para passar: a expectativa antiga descrevia a regra que a O2 troca. No `run`, o teste do pendente usa o `run.pause-requested.v1`, um comando interno, e continua igual; entrou um teste do fato interno (`run.started.v1`) fora do índice; no `board`, dois testes novos no `CommandRecordsTest`.
- Os testes do `refusedAt` sem motivos do `RunTableTest` e do `TaskTableTest` saíram com o código: a lib tem o equivalente (`TransactionActionsTest.readsACancellationWithoutReasonsAsNeitherRefusedNorDisputed`).
- **Fonte**: O2; `DynamoTasksTest`, `DynamoRunsTest`, `RunTableTest`, `TaskTableTest`.

#### O13. Complemento do 03.8 (B17): o cartão criado já na coluna de gatilho

- **Questão**: como o `CreateCard` reserva a execução e grava o `run.start-requested.v1`.
- **Opções**: (1) a regra no domínio, ao lado da do movimento: `BoardBindings.startingOnBirth` recebe a mudança do nascimento e, quando uma pessoa cria o cartão numa coluna que um vínculo dispara (`triggeredBy`, o mesmo do movimento: o do tipo vence o de qualquer tipo; a coluna de conclusão nunca dispara), encadeia `CardRunning.reserve`; o `CreateCard` lê os vínculos do quadro (uma `Query`, pulada quando a coluna é a de conclusão) e troca a mudança do cartão no `Cards.NewCard`. Ganha: a mesma regra e o mesmo fato do movimento, na mesma transação da criação (o `DynamoCards.create` já grava a reserva no item do cartão e o fato na outbox e no histórico), sem porta nova. Perde: uma leitura a mais por criação fora da coluna de conclusão. (2) Um caso de uso separado depois da criação: perde a mesma transação.
- **Escolhida**: 1. O cartão novo não tem tipo do catálogo, então só o vínculo de qualquer tipo (`any`) ou do tipo padrão (`default`) dispara na criação. O construtor do `CreateCard` ganhou `Bindings` e o fornecedor de `RunId`, como o `MoveCard`.
- **Resposta da rota**: a criação (`POST .../boards/{boardId}/cards`) passa a responder com `startPending` verdadeiro quando o próprio pedido reservou a execução, também na repetição pelo recibo, como o movimento (`CardReplies.reply` e `replay` com a chave), e a descrição do `201` cita isso (o `openapi/openapi.yaml` é regenerado pelo `quarkusBuild`).
- **Fonte**: relatório da 03, B17; `MoveCard`, `BoardBindings.startingOnEntry`, `CardRunning.reserve`, `CardBirth`, `DynamoCards.create`; `CardsResource.move` (resposta com a chave).

#### O14. Cópia de segurança dos arquivos fora do git

- **O que aconteceu**: a lib `outbox`, as duas libs de persistência novas e as duas aplicações novas ainda não estão no git. Mandei o `Greeter` e o `GreeterTest` gerados para a lixeira e reescrevi o `packages/outbox/build.gradle` antes de copiar os arquivos não versionados; a cópia veio logo depois, antes das outras edições.
- **Escolhida**: cópia de todos os 142 arquivos não versionados da minha lista em `/tmp/claude-backups/20261210_155429/`, com o `Greeter.java` e o `GreeterTest.java` tirados da lixeira e o `build.gradle` original da lib (3 linhas de comentário, lidas antes) em `packages/outbox/build.gradle.original`.
- **Fonte**: rule global `deletion-policy.md` ("Backup obrigatório antes de modificar conteúdo não versionado").

#### O15. Violação: um `rm -f` num arquivo temporário

- **O que aconteceu**: ao gravar a O12 a O14, criei por engano um arquivo vazio (`/tmp/claude-1000/s/543096109970/scratchpad/03-9-retorno.md.tmp`, com um `cat >>` sem conteúdo) e o apaguei com `rm -f` no mesmo comando, antes do `trash`. O arquivo era vazio, criado por mim segundos antes, no scratchpad; nenhum dado se perdeu, mas a política do mantenedor manda usar só o `trash`.
- **Correção**: daqui em diante, só `trash`; registrado aqui para quem orquestra.
- **Fonte**: pedido ("Exclusão de arquivo SÓ com `trash`").

#### O16. Fila de falhas do gatilho do `publisher`

- **Opções**: (1) a mesma `FailedBatches` do `stream`: ganha nenhum recurso novo; a mensagem de falha do Lambda traz o ARN da função e do mapeamento, então dá para separar as duas; (2) uma fila própria: ganha a triagem separada; perde um recurso a mais por aplicação.
- **Escolhida**: 1, nas três aplicações, com o mesmo lote (100), as mesmas 5 tentativas, a divisão do lote e o `ReportBatchItemFailures` do `stream`.
- **Fonte**: `serverless.yml` do `board-consumer`; relatório da 03, E11.

#### O17. A ligação no `run-consumer` e no `task-consumer`

- **Escolhida**: como no `board-consumer`: `config/ConsumerConfig` (`@ConfigMapping` com prefixo `run` ou `task`: `table-name` de `RUN_TABLE_NAME`/`TASK_TABLE_NAME`, do SSM `<serviço>/table/name`, e `domain-bus-arn` de `DOMAIN_BUS_ARN`, do SSM `events/domain-bus/arn`) e `config/UseCases` (o `OutboxSettings` e o `Clock`); o BOM `quarkus-amazon-services-bom`, a lib `outbox` (que traz a `quarkus-amazon-dynamodb` como `api`), a `quarkus-amazon-eventbridge` e o `netty-nio-client`; os prazos e o `endpoint-override` dos dois clientes iguais aos do `board-consumer`; e o `quarkus.index-dependency.outbox.*`. As aplicações não usam a `run-persistence` nem a `task-persistence`: o publicador e a varredura só precisam do item da outbox. O `stream` e o `LoggedChanges` do gerador ficam como estavam.
- **Alternativa**: declarar a `quarkus-amazon-dynamodb` também em cada aplicação: repetiria o que a lib já exporta pela API pública dela.
- **Fonte**: `apps/backend/board/consumer` (`ConsumerConfig`, `UseCases`, `application.properties`); pedido ("só a ligação, pela lib").

#### O18. Desenho do `flociTest` do publicador

- **Escolhida**: `FlociPublisherTest` no `board-consumer` (tag `floci`, JUnit sem `@QuarkusTest`, como o `FlociFollowChildrenTest`): ativa um vínculo pelo `ActivateBinding` (com o `process` simulado por uma porta que devolve a versão publicada), cria o cartão pelo `CreateCard` e o move pelo `MoveCard`, todos sobre os adaptadores de verdade na tabela do Floci. No primeiro teste, lê os registros do stream e os entrega ao `PublisherHandler` da lib; no segundo, não chama o publicador, confere que o item continua no `gsi3` e roda a `OutboxSweep` com o relógio 3 minutos à frente, até o item sair do índice (no máximo 20 execuções, porque a varredura lê o índice de todos os workspaces e para em 100 itens por execução). Nos dois, acha o `run.start-requested.v1` na `process-platform-local-run-inbox` pelo `eventId` e apaga só essa mensagem; a fila é lida com visibilidade de 1 s, para a mensagem de outro teste voltar logo.
- **Alternativas**: ler o ARN do barramento e a URL da fila do SSM (pede o cliente do SSM no teste) ou fixar os valores; escolhido o `DescribeEventBus` pelo nome e o `GetQueueUrl` pelo nome, como o teste existente fixa o nome da tabela. O cliente do SQS entra só nos testes (`testImplementation 'software.amazon.awssdk:sqs'`, versão do BOM, 2.54.13, já no `verification-metadata.xml`).
- **Risco aceito**: um `publisher` implantado no Floci publicaria o item antes da varredura; o segundo teste falha com essa mensagem, em vez de passar sem provar a varredura.
- **Fonte**: pedido ("com o `publisher` sem rodar, a `sweep` o envia depois"); `FlociFollowChildrenTest`.

#### O19. O `gradle/verification-metadata.xml`

- **Questão**: o arquivo está na minha lista "se uma dependência nova pedir", mas ele já tinha, sem commit, 434 linhas novas gravadas às 16:06 por outro agente (o do worker do `run`: Temporal, gRPC e SQS), entre elas a `quarkus-amazon-eventbridge` 3.22.1 (com a `-deployment` e a `devservices`), o `software.amazon.awssdk:eventbridge` 2.54.13 e o `software.amazon.awssdk:sqs` 2.54.13, que são o que as minhas dependências pedem.
- **Opções**: (1) regravar o arquivo com `--write-verification-metadata`: dois agentes no mesmo arquivo, o que a rule `agent-orchestration` proíbe; (2) não tocar no arquivo e só regravar se o build estrito recusar alguma dependência, avisando quem orquestra.
- **Escolhida**: 2.
- **Fonte**: `git diff -- gradle/verification-metadata.xml`; rule `agent-orchestration` ("dois agentes no mesmo arquivo").

#### O20. Esquemas no executável nativo

- **Questão**: a lib lê os esquemas do classpath (`contracts/schemas/<tipo>.json`), e o executável nativo (stages `dev`, `homolog` e `prod`) só leva os recursos que alguém declara; sem eles, nenhum tipo teria esquema, nada ficaria pendente e nada seria publicado na AWS.
- **Opções**: (1) `quarkus.native.resources.includes=contracts/schemas/*.json` no `application.properties` de cada aplicação que usa a lib (a API do `board` e as três de gatilhos não HTTP): a forma que o Quarkus documenta; (2) um `resource-config.json` em `META-INF/native-image` da própria lib: vale para qualquer aplicação sem configuração, mas é o formato antigo do GraalVM, que as versões novas trocam pelo `reachability-metadata.json`.
- **Escolhida**: 1. O build nativo não roda nesta validação (8 minutos e 4,3 GB por aplicação); fica para quem orquestra conferir no primeiro build de um stage da AWS.
- **Fonte**: rule `services-java` ("Gradle e Quarkus": o nativo nos stages da AWS); documentação do Quarkus sobre recursos no nativo (`quarkus.native.resources.includes`).

#### O21. Falha intermitente do `FlociFollowChildrenTest` na primeira rodada do `flociTest`

- **O que falhou**: na primeira rodada, `movesTheParentAfterTheLastChildOnceEvenWithTheRecordRepeated` recebeu `0` em vez de `1` no `causedBy(eventId)` (linha 160), com o pai já na conclusão; os dois testes novos (`FlociPublisherTest`) e o outro da política passaram.
- **O que achei**: o Floci tem implantado o `board-consumer-local-stream` de 06/12/2026 (código anterior às entregas 02 e 03), ligado ao stream atual da tabela (`.../stream/2026-12-06T04:31:44.272`); o log dele, durante a rodada, mostra "Parent card followed its children to the done column", ou seja, a função implantada moveu o pai em corrida com o handler do teste.
- **Opções**: (1) mudar o teste para tolerar a corrida: mexe num teste que não é do passo e esconde a causa; (2) reimplantar ou tirar o consumidor antigo do Floci: não foi pedido e muda o ambiente compartilhado com outro agente; (3) rodar só aquele arquivo uma vez, para classificar, e levar a causa a quem orquestra.
- **Escolhida**: 3. A segunda rodada, só do `FlociFollowChildrenTest`, passou (3 testes, 1 pulado, o do `-Pdeployed`). **Pendência**: reimplantar o `board-consumer` no Floci (`pnpm nx deploy board-consumer`, que agora traz também o `publisher` e o `sweep`) ou removê-lo antes do próximo `flociTest`; com o `publisher` implantado, o segundo teste do `FlociPublisherTest` falha de propósito (O18).
- **Fonte**: `build/test-results/flociTest` do `board-consumer`; `aws lambda list-functions` e `list-event-source-mappings` e o grupo de logs `/aws/lambda/board-consumer-local-stream` no Floci.

#### Resoluções do orquestrador sobre o retorno do 03.9

Registradas em 10/12/2026, 19:16, logo depois da leitura do retorno.

- **O21, `board-consumer` antigo no Floci**: opções: 1) reimplantar o `board-consumer` (o desta entrega, com `publisher` e `sweep`) antes do próximo `flociTest`, na validação do lote; ganha o ambiente igual ao código e tira a corrida que derrubou o `FlociFollowChildrenTest` na primeira rodada; perde nada. 2) remover a função antiga: perde, porque o 03.23 a implanta de novo. Escolhida: 1.
- **O3, `Scan` no `gsi3`**: adotado, coerente com a P12 (partição por workspace).
- **O4, `quarkus-amazon-eventbridge`**: adotada, na versão do BOM da plataforma (Quarkiverse 3.22.1, SDK 2.54.13), com a evidência do agente; o `verification-metadata.xml` já tinha as entradas, gravadas pelo agente do 03.9b.
- **Cache do Nx (pendência 5)**: opções: 1) `implicitDependencies: ["contracts"]` na `outbox` e na `process-cel`, que copiam arquivos do `contracts` no build; ganha a invalidação do cache quando um esquema ou o arquivo de conformidade muda; perde nada. 2) entradas explícitas no alvo `test`: perde, porque substituiria as entradas que o `@nx/gradle` infere. Escolhida: 1; conferido no grafo do Nx (`outbox` e `process-cel` dependem de `contracts`).
- **Documentação (pendência 2)**: ADR 0032 (a lib `outbox`, o índice esparso por workspace lido inteiro pela varredura, a marcação de recusa e o `Source`), ADR 0040 (as funções vêm da lib) e ADR 0037 (o `card.created.v1` e o `card.moved.v1` vão ao barramento sem regra que os entregue) atualizados; README da raiz com a lib `outbox`.
- **Nativo (O20)**: a conferência de que os esquemas entram no executável fica no 03.31.
- **Registro fiel**: o agente usou um `rm -f` num arquivo temporário vazio dele (O15) e fez a cópia de segurança de dois arquivos fora do git depois, e não antes, de mexer neles, recuperando os originais (O14); nenhum dado do mantenedor foi perdido.

### Segunda metade: terceira leva de agentes

- **Questão**: com o 03.9 fechado e o 03.9b em curso (dono do `settings.gradle`, do gerador, do `run-worker` e do Terraform de serviços), o que da segunda metade anda em paralelo sem cruzar arquivos.
- **Opções**: 1) dois agentes: o lado do `board` (03.13b delegação, 03.14 marcos pelo `board-consumer` na `board-inbox`, 03.15 colunas protegidas, 03.16 arquivamento e coluna em uso, 03.17 encerramento no `board`; `apps/backend/board/**` e `packages/board-persistence/**`) e o lado do `task` (03.12 tarefa a partir do `task.dispatched.v1`, 03.13 decisão com as três ações, as reações à pausa, à recusa e ao encerramento, e a consulta de tarefas do 03.21, com o OpenAPI completo do `task`; `apps/backend/task/**` e `packages/task-persistence/**`); as rotas do `run` (03.18, 03.19 e a parte do `run` no 03.21) e o workflow (03.10, 03.11) ficam para quando o 03.9b terminar. Ganha a segunda metade andando enquanto o worker nasce. Perde: os dois lados são testados contra as mensagens do esquema, sem o worker de verdade até o 03.23. 2) esperar o 03.9b: perde tempo, sem ganho de teste, porque o percurso inteiro só roda no 03.23 de qualquer jeito.
- **Escolhida**: 1.
- **Registro**: 10/12/2026, 19:18, antes de abrir os dois agentes.

### 03.9b: escolhas do worker em container, do retorno do agente

Origem: retorno do agente do 03.9b, lido em 10/12/2026, 19:24; retorno completo em `/tmp/claude-1000/s/543096109970/scratchpad/03-9b-retorno.md`. As escolhas W1 a W12 (a W1 é a E22, com a comparação das três opções) foram adotadas pelo orquestrador no momento da leitura, antes do passo seguinte; a recomendação de cada uma é do agente. As resoluções do orquestrador vêm depois delas.

#### W1 (E22): driver de long-polling da `run-inbox`

- **Questão**: com que peça o worker lê a fila `process-platform-local-run-inbox` no container (relatório da 03, E22).
- **Evidência** (conferida em 10/12/2026, 15:40, pelo Maven Central e pelos fontes no GitHub; o Context7 não indexa o conector SQS do SmallRye nem a extensão de mensageria da Quarkiverse, só o `amazon-sqs.adoc` do cliente):
  - BOM da plataforma do Quarkus 3.40.1.2 (`io.quarkus.platform:quarkus-amazon-services-bom:3.40.1.2`): fixa `io.quarkiverse.amazonservices:quarkus-amazon-sqs` **3.22.1** e `io.quarkiverse.amazonservices:quarkus-messaging-amazon-sqs` **3.22.1** (POMs publicados em 10/09/2026). A família `quarkus-amazon-*` já é dependência do repositório (`quarkus-amazon-dynamodb` 3.22.1, pela `run-persistence` e pela `board-persistence`). Mantenedor: Quarkiverse (repositório `quarkiverse/quarkus-amazon-services`, 62 estrelas, último push em 10/12/2026, não arquivado). As linhas 4.x (4.1.0, 06/12/2026) são do Quarkus 4 e não servem.
  - BOM `io.quarkus.platform:quarkus-bom:3.40.1.2`: fixa `io.smallrye.reactive:smallrye-reactive-messaging-aws-sqs` **4.37.0** (POM de 07/08/2026), mantido pelo SmallRye (repositório `smallrye/smallrye-reactive-messaging`, 280 estrelas, push em 08/12/2026). A 5.0.0 (13/11/2026) é da linha do Quarkus 4.
  - A extensão `quarkus-messaging-amazon-sqs` 3.22.1 só registra a feature e junta `quarkus-messaging`, o conector do SmallRye e o `quarkus-amazon-sqs` (o conector usa o `SqsAsyncClient` do CDI quando ele existe, `SqsManager.getClient`). O `quarkus-extension.yaml` dela declara `status: "preview"`.
  - Conector 4.37.0 (`SqsConnector`, `SqsInboundChannel`): `wait-time-seconds` (padrão 1), `max-number-of-messages` (10), `visibility-timeout`, `ack-strategy` (`delete`), `failure-strategy` (`ignore`, `fail`, `visibility`, `delete`), `receive.request.pause.resume` (backpressure). O fechamento do canal só liga uma flag e para de pedir mensagens; não há espera explícita das mensagens em processamento, e uma falha de recebimento não reintentável é reportada como fatal e fecha o canal até o processo reiniciar.
- **Opções**:
  1. Cliente `SqsAsyncClient` da `quarkus-amazon-sqs` 3.22.1 com um laço próprio no adaptador (`adapters/in/queue`). Ganha: a mesma família e o mesmo BOM do cliente do DynamoDB que o repositório já usa, sem framework novo; controle explícito do que o contrato de container pede (parar de receber no `SIGTERM`, esperar as mensagens em curso com prazo, visibilidade por recebimento, prazo por mensagem, apagar só depois do caso de uso). Perde: o laço é código nosso (pequeno), com teste próprio.
  2. `quarkus-messaging-amazon-sqs` 3.22.1 com o conector `smallrye-reactive-messaging-aws-sqs` 4.37.0. Ganha: o laço pronto, com backpressure e `ack` que apaga. Perde: extensão em `preview`; traz o Reactive Messaging inteiro para um canal só; a drenagem no `SIGTERM` não é garantida pelo conector (fecha o canal sem esperar as mensagens em curso); falha de recebimento não reintentável fecha o canal de vez.
  3. Conector do SmallRye sem a extensão da Quarkiverse (só `quarkus-messaging` e o conector). Ganha: menos uma peça em `preview`. Perde: o mesmo da opção 2, mais a integração do cliente à mão.
- **Escolhida**: 1.
- **Por quê**: critério da rule `process-enforcement` (reuso, maturidade, encaixe na porta e adaptador). Reuso: a 1 usa a família `quarkus-amazon-*` que o repositório já tem no BOM da plataforma; a 2 e a 3 trazem um framework novo. Maturidade: o cliente é a peça estável da família; a extensão de mensageria está em `preview`. Encaixe: as três ficam no adaptador, mas só a 1 entrega a drenagem do `SIGTERM` que o contrato de container exige sem depender de comportamento não documentado do conector. O código próprio fica restrito ao laço (receber, entregar, apagar, parar).
- **Fonte**: `https://repo1.maven.org/maven2/io/quarkus/platform/quarkus-amazon-services-bom/3.40.1.2/` e `.../quarkus-bom/3.40.1.2/` (POMs); `maven-metadata.xml` de `quarkus-amazon-sqs`, `quarkus-messaging-amazon-sqs` e `smallrye-reactive-messaging-aws-sqs`; `last-modified` dos POMs 3.22.1 e 4.37.0; `quarkus-messaging-amazon-sqs/runtime/src/main/resources/META-INF/quarkus-extension.yaml` e `.../runtime/pom.xml` na tag 3.22.1; `SqsConnector.java`, `SqsInboundChannel.java` e `SqsManager.java` na tag 4.37.0; `gh api repos/...` (estrelas e push); `packages/run-persistence/build.gradle` e os locks (`quarkus-amazon-*` 3.22.1). Cópias em `/tmp/claude-1000/s/543096109970/scratchpad/e22/`.

#### W2: o que o driver entrega ao `run-core` neste passo, e onde fica a deduplicação

- **Questão**: o pedido diz que o driver "só recebe, deduplica pelo `eventId` (pela lib `run-persistence`) e entrega a um caso de uso do `run-core`". Os seis tipos que chegam à `run-inbox` vão para `RecordRunStart` (início), `DeliverDecision` (decisão), `ConfirmMilestone` (marco) e `ForwardIntervention` (cancelar, pausar, retomar). Todos dependem da porta `ExecutionEngine` com o contrato do workflow interpretador (tipo do workflow, entrada, sinais e update), que nasce no 03.10 e no 03.11, e o início depende também do adaptador `ProcessVersions`, do 03.10b.
- **Fatos conferidos**: `RecordRunStart` já é idempotente pela execução gravada (relê e chama o início do motor de novo, que não cria outro workflow); a `run-persistence` grava o recibo da chave do contexto (o `eventId`) na mesma `TransactWriteItems` do efeito (`CommandRecords`, README da lib); um "já vi este `eventId`" no driver, pelo `Receipts`, pularia a reentrega que precisa completar o início gravado e não chegado ao motor, e não serve aos casos de uso que não gravam (`ForwardIntervention`, `ConfirmMilestone`).
- **Opções**:
  1. Driver genérico com rotas por tipo (`InboxRoute`, uma por tipo, bean do CDI): ele recebe, lê o envelope (o evento do EventBridge com o envelope do ADR 0032 em `detail`), monta o `CommandContext` do `run-core` com o `eventId` como chave, o `actor` e a correlação do envelope e um resumo do `detail`, e entrega à rota do tipo; a deduplicação é a do efeito (recibo da `run-persistence` na mesma transação e `workflowId`/id do update no Temporal, ADR 0040). Neste passo não entra rota de produção: a primeira (início para `RecordRunStart`) chega com o 03.10, quando o motor e o `ProcessVersions` existem. Ganha: nenhum contrato do interpretador inventado antes do 03.11, nenhum método da porta com implementação provisória. Perde: o caminho até um caso de uso real só é provado no 03.10; até lá, mensagem sem rota fica na fila e vai à DLQ.
  2. Ligar já as intervenções (`ForwardIntervention`) com um `ExecutionEngine` parcial (`cancel` genérico do Temporal; pausa e retomada por sinais com nome escolhido agora; os outros métodos falhando). Ganha: uma rota de produção já neste passo. Perde: implementação provisória da porta e nomes de sinal decididos antes do workflow que os atende.
  3. Deduplicar no driver pelo `Receipts` antes de entregar. Perde: quebra a reentrega que completa o início (acima) e é inócua para os casos de uso que não gravam.
- **Escolhida**: 1.
- **Por quê**: o ADR 0040 põe a deduplicação na transação do efeito ("o consumidor grava o `eventId` na mesma transação do efeito"), que é o que a `run-persistence` faz com a chave do contexto; o driver só precisa entregar o `eventId` como chave. Ligar rotas agora exigiria inventar o contrato do workflow do 03.11.
- **Consequência**: a leitura da fila fica atrás de `RUN_INBOX_ENABLED` (padrão ligado na aplicação). No ECS, fica desligada no `services.auto.tfvars` até existir a primeira rota, para o worker não esconder nem mandar à DLQ os `run.start-requested.v1` que o `board` passa a publicar no 03.9 (outro agente, em paralelo). A prova da leitura é feita pelo `docker:run`, com a fila vazia conferida antes.
- **Fonte**: plano 03 (03.10, 03.10b, 03.11, 03.13, 03.18); `RecordRunStart.java`, `ForwardIntervention.java`, `DeliverDecision.java`, `ConfirmMilestone.java`, `ExecutionEngine.java` e `ProcessVersions.java` do `run-core`; `packages/run-persistence/README.md` e `DynamoReceipts.java`; ADR 0040 ("Uma fila de entrada por aplicação consumidora"); `infra/terraform/modules/sqs-queue/README.md` (o corpo é o evento inteiro do EventBridge).

#### W3: forma do tipo `worker` no gerador `service-java`

- **Questão**: o que o tipo `worker` gera e com que regras (o pedido fixa: aplicação Quarkus sem extensão de Lambda, `Dockerfile` no padrão do guia, targets `docker:*` e o contrato de container).
- **Opções e escolhas** (cada item foi decidido antes de escrever o template):
  1. **Nome, pasta e núcleo**: (a) as regras do `dynamodb-stream` (`--service` obrigatório, nome `<serviço>-<resto>`, pasta `apps/backend/<serviço>/<resto>`, sobre o `<serviço>-core`, pacote por palavra do nome); ganha o mesmo modelo de "aplicação que faz parte de um serviço" e o `run-worker` em `apps/backend/run/worker`, como o pedido diz; perde nada. (b) serviço próprio com núcleo, como o `http`; perde, porque o worker usa o `run-core`. **Escolhida: (a)**. As funções de dono e de layout saíram do `generator.ts` para `java-layout.ts` (dono comum aos dois tipos) e `worker-layout.ts`, para o arquivo não passar de 300 linhas e evitar ciclo de import; a `streamGradleInvocations` virou `componentGradleInvocations`, a mesma lista para os dois tipos (formatar e travar só a aplicação).
  2. **Código de partida**: (a) só o `WorkerLifecycle` em `config/` (registra a partida e, no `ShutdownEvent`, derruba a prontidão enquanto o trabalho drena), com teste unitário e um `@QuarkusTest` do `/health`; ganha um template pequeno, que compila, passa na cobertura e mostra onde ligar a drenagem; perde não trazer um driver de fila. (b) já com o laço de long-polling do SQS no template; perde, porque o primeiro worker ainda define o modelo do laço (precedente do README do plugin: "o primeiro serviço Java em container define o modelo, que então vira template"). **Escolhida: (a)**, com o item no "Próximos passos" do README do plugin.
  3. **Serverless na raiz**: o `worker` não implanta pela Lambda; o `JavaLayout` ganhou `usesServerless`, e o worker não acrescenta `serverless` e `serverless-localstack` ao `package.json`. Alternativa (manter a instalação) perde por trazer dependência que o projeto não usa.
  4. **Tag de plataforma**: (a) manter a `platform:serverless` que o gerador põe em todo serviço; ganha a regra "use as tags existentes antes de inventar outras" do `AGENTS.md` da raiz, a entrada no grupo `services-git-tag` do `nx release` (o worker é um artefato versionado como os outros serviços) e a fronteira do ESLint (`platform:serverless` não importa libs do painel); perde precisão (o worker não é serverless). (b) criar `platform:container`; perde por ser tag nova sem decisão registrada e por tirar o worker do grupo de release. **Escolhida: (a)**; fica destacada para o orquestrador. O `scope:run` entrou no `project.json` à mão, porque gerei sem `--domain=run` (o `run` e o `run-consumer` têm a tag).
  5. **Targets**: os três no `project.json`, todos pelo `tools/container/image.sh`, com `docker:build` sem dependência (contexto na raiz; o `@nx/docker` inferiria a pasta do projeto), `docker:run` dependendo do build e entrando na rede `process-platform-floci` com as variáveis de `scripts/container-env.sh`, e `docker:push-floci` sem cache. É o mesmo desenho do `example-quarkus` removido (histórico do git, commit `2fd3fc68^`), mais a rede e as variáveis.
- **Fonte**: `docs/guides/imagens-de-container.md`; `git show 2fd3fc68^:apps/services/example-quarkus/{Dockerfile,project.json}`; `tools/serverless/README.md` ("Próximos passos"); `AGENTS.md` da raiz ("Tags do Nx"); `nx.json` (`release.groups`); `apps/backend/run/project.json` e `apps/backend/run/consumer/project.json` (tags).

#### W4: o que a imagem copia, a tag e as bases

- **Questão**: o `Dockerfile` do `example-quarkus` copiava só a aplicação e o núcleo; o `run-worker` depende de libs de `packages/` (a `run-persistence` no 03.10, a `process-graph` e a `process-cel` no 03.11).
- **Fato conferido**: o `settings.gradle` inclui todos os projetos, e o Gradle 9 recusa projeto incluído sem a pasta; o `.dockerignore` da raiz já tira `build/`, `.gradle/` e `node_modules/`.
- **Opções**: 1) copiar `apps/backend` e `packages` inteiros; ganha um `Dockerfile` que não muda a cada dependência nova; perde cache de camada (qualquer mudança Java invalida a cópia; o cache mount do Gradle segura as dependências). 2) copiar projeto a projeto; perde, porque cada lib nova exigiria mexer no `Dockerfile` e o Gradle recusaria os projetos ausentes. **Escolhida: 1**. Por consequência, o `tools/container/image-tag.sh` passou a contar `packages` nas entradas da tag; sem isso, uma mudança numa lib Java não trocaria a tag e o `apply` pediria uma imagem velha.
- **Bases**: `eclipse-temurin:21-jdk-noble` e `21-jre-noble` fixadas pelos digests de 10/12/2026 (`docker buildx imagetools inspect`), e não pelos do `example-quarkus`, que já tinham atualização; a JRE traz `curl` (conferido com `docker run`), usado no health check do container no ECS.
- **Fonte**: `settings.gradle`; `.dockerignore`; `tools/container/image-tag.sh`; `docker buildx imagetools inspect eclipse-temurin:21-{jdk,jre}-noble`.

#### W5: `image.sh run` com rede e variáveis

- **Questão**: como o `docker:run` entra na rede do `infra/local` e recebe as variáveis lidas do SSM (o pedido diz que o script "precisa aceitar rede e variáveis").
- **Opções**: 1) opções nomeadas `--network <rede>` e `--env-from <script>` (o script imprime `NOME=valor` por linha; o `image.sh` passa a saída ao `docker run --env-file` por um descritor, sem arquivo em disco, e para se o script falhar); ganha um contrato pequeno e conferido; perde não aceitar outras opções do `docker run`. 2) repassar qualquer opção ao `docker run`, como o `build`; ganha flexibilidade; perde controle (o `project.json` teria de montar o arquivo de variáveis, e o `nx:run-commands` roda em `sh`, sem substituição de processo). **Escolhida: 1**. Junto: nome fixo `process-platform-<projeto>` (impede dois containers do mesmo projeto e deixa `docker stop process-platform-<projeto>` mandar o `SIGTERM`) e `--stop-timeout 30`, o mesmo `stopTimeout` da task do ECS, para a drenagem caber nos dois.
- **Fonte**: `tools/container/image.sh` (antes: `run` só publicava a porta); `infra/terraform/modules/service-ecs/main.tf` (`stopTimeout = 30`); `apps/backend/backoffice-bff/scripts/local-env.sh` (leitura do SSM para rodar local).

#### W6: a cola do SDK do Temporal

- **Questão**: como o SDK 1.42.0 entra no Quarkus (produtores, partida, parada, configuração), já que a extensão ficou de fora (relatório da 03, "integração do SDK do Temporal com o Quarkus").
- **Escolhas**:
  1. **Produtores** (`adapters/out/engine/TemporalConnection`): `WorkflowServiceStubs`, `WorkflowClient` e `WorkerFactory` como `@Singleton` do CDI, com o disposer que fecha a conexão (5 s, e `shutdownNow` se ela não fechar). Conexão **preguiçosa** (`newServiceStubs`) em vez de `newConnectedServiceStubs`: ganha o worker subindo com o servidor fora do ar (prontidão em baixa, o SDK tenta de novo sozinho), sem laço de reinício no ECS; perde a falha imediata na partida, que a prontidão `temporal` compensa. Alternativa (conectar na partida e falhar) perde porque derrubaria a task a cada indisponibilidade passageira do servidor.
  2. **Partida e parada** (`adapters/in/engine/EngineWorker`): no `StartupEvent`, registra os workflows na fila de tarefas e chama `factory.start()`; no `ShutdownEvent`, `shutdown()` (para de buscar tarefas, termina as recebidas), `awaitTermination` até `run-worker.temporal.drain-timeout` (10 s) e `shutdownNow()` se passar. É a sequência que a documentação do SDK descreve (`WorkerFactory.shutdown()` não espera; `awaitTermination` espera; conferido no Context7, `/temporalio/sdk-java`).
  3. **Ordem** (`config/LifecycleOrder`, `@Priority` nos observadores): na partida, o motor antes da fila; na parada, a prontidão cai (1, `WorkerLifecycle`), a fila drena (10) e o motor drena por último (20), porque as entregas da fila ainda chamam o motor. Prazos: HTTP 5 s + fila 12 s + motor 10 s = 27 s, dentro dos 30 s de parada (`stopTimeout` do ECS e `--stop-timeout` do `docker:run`).
  4. **Configuração** (`run-worker.temporal.*`, `@ConfigMapping`): `TEMPORAL_ADDRESS` e `TEMPORAL_NAMESPACE` obrigatórias fora do modo dev (a partida falha sem elas, regra "valide na partida" do `AGENTS.md` de `apps/backend`), resolvidas do SSM (`temporal/frontend/address`, `temporal/namespace/name`) pelo Terraform no ECS e pelo `scripts/container-env.sh` no `docker:run`; no perfil `dev`, `localhost:7233` e `process-platform-local`. Alternativa (padrão `localhost:7233` em todo perfil) perde porque um container mal configurado na AWS cairia em silêncio no endereço local.
  5. **Fila de tarefas**: `run-worker` (o nome da aplicação que a ouve), fixa no `application.properties`; o workflow de verificação roda na mesma fila do interpretador futuro, então a prova é da fila real.
  6. **Versionamento de workers** (Worker Versioning, ADR 0029): não ligado neste passo; o interpretador e a versão dele entram no 03.11, quando o registro precisa dele. Ligar agora sem workflow versionado só exigiria marcar a versão corrente no servidor a cada implantação, sem ganho.
- **Fonte**: Context7 `/temporalio/sdk-java` (shutdown e awaitTermination); `javap` do `temporal-sdk` e do `temporal-serviceclient` 1.42.0 (`newServiceStubs`, `newConnectedServiceStubs`, `healthCheck`, `setHealthCheckTimeout`, `WorkerFactory.isStarted/isTerminated`); ADR 0029; `apps/backend/AGENTS.md` ("Configuração").

#### W7: como o driver da `run-inbox` recebe, entrega e para

- **Questão**: os detalhes do laço próprio escolhido em W1.
- **Escolhas**:
  1. **Laço** com Mutiny (`Multi.createBy().repeating().uni(...).until(...)` e `transformToUniAndConcatenate`): um lote por vez, as mensagens do lote em paralelo (`transformToUniAndMerge`, no máximo 10), o próximo recebimento só depois do lote. Alternativa (uma thread com laço bloqueante) perde pela rule `services-java` (I/O com Mutiny, sem orquestrar threads à mão).
  2. **Recebimento**: long polling de 20 s (o máximo do SQS), até 10 mensagens, com `ApproximateReceiveCount` para o log, e prazo da chamada de 30 s só nesse pedido (`overrideConfiguration`), porque o prazo padrão do cliente (5 s) cortaria a espera. Falha de recebimento: nova tentativa com espera crescente (1 a 30 s, com jitter, sem limite), um aviso por falha.
  3. **Entrega**: a rota roda no pool de workers do Mutiny (o caso de uso pode bloquear, como o cliente do Temporal), com **prazo por mensagem de 30 s**; concluída, a mensagem é apagada; falha, prazo estourado, tipo sem rota ou mensagem malformada deixam a mensagem na fila (volta pela visibilidade; a redrive policy a manda à DLQ depois de 5 recebimentos). Um log por mensagem com problema (tipo, `eventId`, recebimentos, motivo) e uma linha-resumo por lote. Alternativa (apagar a malformada ou a sem rota com um log de erro) perde porque some com a mensagem em vez de deixá-la na DLQ para reprocessar.
  4. **Visibilidade**: o worker não sobrescreve a visibilidade por recebimento (o dono da fila é o Terraform, ADR 0004); na partida, confere pela `GetQueueAttributes` que a visibilidade da fila passa do prazo por mensagem e recusa subir se não passar.
  5. **Parada**: o recebimento em espera é cancelado (sinal de parada combinado ao recebimento por `Uni.combine().any()`), o lote em curso termina até `run-worker.inbox.drain-timeout` (12 s) e nada novo é recebido; o que passa do prazo volta à fila pela visibilidade, e o caso de uso é idempotente pela chave.
  6. **Liga e desliga**: `RUN_INBOX_ENABLED` (padrão ligado), conforme W2.
- **Correção feita na validação**: a primeira rodada dos testes achou um defeito do driver: a espera da drenagem (`Uni.createFrom().completionStage(finished).await().atMost(...)`) cancelava o próprio sinal de fim ao estourar o prazo. A espera passou a usar uma cópia (`finished::copy`), como o sinal de parada já fazia. Outra falha era do teste (a parada rodava no `ForkJoinPool` comum, sem o class loader do teste, e a propagação de contexto do SmallRye recusava a extensão do Mutiny): o teste passou a parar o driver numa thread própria; o código de produção roda a parada na thread do `ShutdownEvent`.
- **Fonte**: Context7 `/smallrye/smallrye-mutiny` (semântica de `until` e `whilst`); `apps/backend/AGENTS.md` ("Fila", "Container"); `infra/terraform/modules/sqs-queue/README.md`; atributos da `process-platform-local-run-inbox` no Floci (`VisibilityTimeout` 360, `ReceiveMessageWaitTimeSeconds` 20, `maxReceiveCount` 5).

#### W8: health do worker

- **Escolhas**: `/health` (raiz do SmallRye Health) com três verificações de prontidão: `worker` (cai no `SIGTERM`), `temporal` (o `grpc.health` do frontend, com prazo de 2 s, só o código do gRPC no corpo) e `run-inbox` (lendo, ou desligada). No ECS, o health check do container chama `/health/live`, e não `/health`: com o Temporal fora do ar, reiniciar a task não resolve, então a prontidão em baixa não deve derrubar o container. Alternativa (health do container em `/health`) perde por transformar indisponibilidade do servidor em laço de reinício.
- **Fonte**: `apps/backend/AGENTS.md` (contrato de execução); `docs/guides/imagens-de-container.md` ("Sem `HEALTHCHECK` na imagem: quem checa a saúde é o orquestrador").

#### W9: o workflow de verificação e a prova

- **Escolhas**: `VerificationWorkflow` (em `adapters/in/engine`), determinístico e sem atividade, que devolve `run-worker:<marca>`. A prova não fica no código de produção (nenhum workflow começa sozinho na partida): o target `smoke` do `run-worker` (`scripts/smoke-local.sh`) confere o `/health` e executa o workflow pela CLI do container do Temporal (`temporal workflow execute`), com `workflowId` `run-worker-smoke-<instante>`, e o `temporal workflow list` mostra a execução. Alternativa (o worker iniciar um workflow de verificação a cada partida) perde por encher o histórico do namespace com uma execução por partida.
- **Fonte**: pedido ("um workflow mínimo de verificação basta"; prova por `temporal workflow list`); padrão dos `scripts/smoke-local.sh` dos serviços.

#### W10: como testar o worker

- **Escolhas**: unitários sem Quarkus para o driver (fila SQS em memória que implementa o `SqsAsyncClient`, com sincronização pelo n-ésimo recebimento, sem esperar relógio), para o envelope, para as rotas, para a prontidão e para o worker do Temporal (no `TestWorkflowEnvironment` do `temporal-testing`, e Mockito só para os ramos de parada forçada); `@QuarkusTest` com produtores alternativos (`@Alternative @Priority(1)`) que trocam a conexão pelo servidor em memória do `temporal-testing`, para provar a ligação do CDI e o `/health`. O log usa o `org.jboss.logging.Logger` em campo estático, como o `board-consumer`, e não o `io.quarkus.logging.Log`, que depende da transformação do build do Quarkus e não roda nos unitários. O teste de integração com o Floci (tag `floci`) não entrou: a leitura da fila real é provada pelo `docker:run` (abaixo), e um `flociTest` exigiria uma fila própria do teste.
- **Fonte**: rule `testing-conventions` (mock só na porta, determinismo); rule `services-java` ("Testes"); `apps/backend/board/consumer/src/main/java/.../StreamHandler.java` (logger).

#### W11: o ECS sem ALB no Terraform

- **Questão**: o módulo `service-ecs` criava sempre o target group e ligava o serviço ao ALB, e o env `services` exigia `priority` e criava a regra para todo serviço; o worker não recebe tráfego.
- **Escolhas**:
  1. **Módulo**: variável `load_balancer_enabled` (padrão `true`, sem mudança para quem já usa); com `false`, sem target group (`count`), sem bloco `load_balancer` no serviço (`dynamic`), sem `health_check_grace_period_seconds` (só vale com ALB) e `target_group_arn` nulo. Junto, `health_check_command` (padrão nulo), o health check do container do ECS, porque sem ALB a saúde precisa de outro dono; a chave `healthCheck` só entra na definição quando há comando, para o plan não acusar diferença a cada execução. Saída nova `task_role_name`, para a policy do env. Alternativa (um módulo `service-ecs-worker` separado) perde por duplicar a task, as roles e os logs.
  2. **Env**: no objeto de `services`, `load_balancer` (padrão `true`), `priority` opcional (obrigatória só com ALB, validado), `health_check_command`, `environment_parameters` (variável do container a partir de uma chave do contrato SSM, que entra na lista de chaves exigidas do `postcondition`) e `task_permissions` (ações sobre os ARNs de chaves do contrato, numa `aws_iam_role_policy` na role da task, identity-based, como manda o ADR 0009). A regra do ALB (`module.route`) e a saída `routes` passam a cobrir só os serviços com ALB. Serviço sem ALB só no estágio `ecs` (validado), porque o `service-ec2` e o `service-eks` ainda criam target group sempre. Alternativa (escrever as variáveis e a policy do worker à mão no `main.tf`) perde por fazer do env um caso especial por serviço.
  3. **Registro do `run-worker`** no `services.auto.tfvars`: `{ ecs = 100 }`, sem ALB, 0,5 vCPU e 1 GiB (o 00.8f mediu de 146 a 213 MiB por worker Java; o heap é 60% do cgroup), health check `curl` em `/health/live`, `TEMPORAL_ADDRESS`, `TEMPORAL_NAMESPACE` e `RUN_INBOX_QUEUE_URL` do contrato SSM, `sqs:ReceiveMessage`, `DeleteMessage`, `ChangeMessageVisibility` e `GetQueueAttributes` só na `run-inbox`, e `RUN_INBOX_ENABLED=false` (W2). O endpoint do Floci (`http://floci:4566`) e as credenciais fictícias vão como variáveis do container, como a sonda do 03.2b fez, porque as tasks do ECS local rodam na rede `process-platform-floci`.
- **Fonte**: `infra/terraform/modules/service-ecs/main.tf` (antes: target group e `load_balancer` fixos); `infra/terraform/envs/local/services/{main,variables,outputs}.tf`; ADR 0009 (permissão na role do serviço); `infra/local/scripts/probe-orchestration.sh` (`register_floci_reach_task`); registro do 00.8f no plano da fundação (memória do worker).

#### W12: a lacuna do health check do container no ECS do Floci, e o que fica valendo

- **Fato** (10/12/2026, 22:2x no relógio do Floci): com o `apply`, a task do `run-worker` ficou `RUNNING`, o serviço `ACTIVE` com 1 de 1 e o rollout `COMPLETED`; o `/health` dentro do container (pelo `docker exec`) responde `UP`, com `temporal` `SERVING`; o smoke contra o IP da task executou o workflow de verificação. Mas o `healthStatus` da task e do container fica `UNKNOWN`: o Floci 2.6.0 não repassa o `healthCheck` da definição ao Docker (`docker inspect` mostra `Config.Healthcheck` nulo e `State.Health` nulo).
- **Opções**: 1) manter o `health_check_command` no módulo e no registro, com a lacuna registrada; ganha a definição certa para a AWS (onde o ECS usa o health check do container para repor a task) e nenhuma diferença no Floci; perde a prova do `HEALTHY` no Floci. 2) tirar o health check até o Floci o suportar; perde a definição certa sem ganho. **Escolhida: 1**, com o estado da task (`RUNNING`, 1 de 1), o `/health` do container e o smoke como prova local da saúde, e a lacuna para a tabela do que o Floci suporta (`infra/terraform/README.md`, que não é arquivo meu).
- **Fonte**: `aws ecs describe-tasks` e `describe-services` no Floci; `docker inspect floci-aws-process-platform-ecs-<task>-run-worker`; `docker exec ... curl /health`.

#### Resoluções do orquestrador sobre o retorno do 03.9b

Registradas em 10/12/2026, 19:30, logo depois da leitura do retorno.

- **Visibilidade da `run-inbox` (D6 do 03.3, revista)**: o worker usa 30 s por mensagem; opções: 1) 60 s, o dobro do prazo, como o agente recomenda; ganha reentrega em 1 min depois de uma queda do worker, com folga para o prazo; perde nada. 2) manter 360 s: perde, porque a regra de 6 vezes o timeout é da Lambda. Escolhida: 1. Feito no `infra-local-data` (`run_inbox_visibility_timeout_seconds = 60`, com a nota acima do `locals`): `fmt`, `validate` e `plan` "0 to add, 1 to change" (só a visibilidade, no lugar); `apply` ok; `VisibilityTimeout` = 60 conferido pela CLI.
- **`RUN_INBOX_ENABLED=false` no ECS**: mantido até o 03.10 ligar a primeira rota da fila (`run.start-requested.v1` para `RecordRunStart`); o 03.10 tira o `false`.
- **Lacuna do health check no ECS do Floci (W12)**: registrada na tabela "O que o Floci suporta" do README do Terraform (o `healthStatus` fica `UNKNOWN`; a saúde é o `/health` dentro do container).
- **Tag da imagem (pendência)**: o worker no Floci roda a tag `sha-c811b41-dirty-036e1cf4dfb5`; no 03.23, a imagem é construída e publicada com a tag do momento antes do `apply` do `infra-local-services`.
- **`nx-release-publish` inferido no `run-worker` (W3.4)**: conferido no fechamento, com `pnpm release:dry`, antes do PR.
- **Documentação desatualizada (pendência 3)**: `apps/backend/AGENTS.md` (o tipo `worker` do gerador e o `run-worker` como a única imagem OCI), `docs/guides/servico-serverless.md` (os tipos do `service-java`), `infra/terraform/README.md` (o env `services` com o `run-worker` em ECS sem ALB, e a lacuna do health check), a skill `skill-architecture-patterns` (os dois drivers de fila em Java) e a seção "Estrutura" do README do `run` atualizados; `node tools/ai/check-instructions.mjs` ok.

### 03.10, 03.10b e 03.11: agente do `run`

- **Questão**: com o 03.9b fechado, o caminho crítico é o `run` (início, identidade do worker e workflow interpretador), e um espaço de agente ficou livre.
- **Opções**: 1) um agente com os três passos juntos (o início, a leitura do grafo com a credencial de máquina e o workflow dependem uns dos outros), dono de `apps/backend/run/**`, `packages/run-persistence/**`, `packages/process-graph/**`, do necessário em `apps/backend/process/**` e `apps/backend/access/**` para o 03.10b e do Terraform de serviços; as rotas da API do `run` (03.18, 03.19 e a parte do `run` no 03.21) e o reconciliador (03.20) vêm depois, quando ele terminar. Ganha o caminho crítico andando sem cruzar com os agentes do `board` e do `task`. Perde: um agente com escopo grande. 2) três agentes separados: perde, porque os três passos mexem no mesmo `run-worker` e passariam do limite de 3 agentes.
- **Escolhida**: 1.
- **Registro**: 10/12/2026, 19:31, antes de abrir o agente.

### 03.13b a 03.17: escolhas do lado do `board`, do retorno do agente

Origem: retorno do agente do `board` (segunda metade), lido em 10/12/2026, 20:15; retorno completo em `/tmp/claude-1000/s/543096109970/scratchpad/03-board-b-retorno.md`. As escolhas K1 a K22 foram adotadas pelo orquestrador no momento da leitura, antes do passo seguinte; a recomendação de cada uma é do agente. As resoluções do orquestrador vêm depois delas.

#### K1. Onde mora o elo entre o cartão filho e a tarefa delegada (03.13b)

- **Questão**: o `task` não guarda a delegação (relatório, L1); o `board` precisa achar o filho pelo `taskId` (o `task.decided.v1` só traz `taskId` e `runId`), saber se a tarefa já está delegada e desfazer o elo quando o filho sai do quadro.
- **Opções**: (1) componente novo do `Card` (`Optional<StepDelegation> delegation`, com a tarefa, o cartão dono e a execução), gravado no item do cartão, mais um item técnico de índice na tabela (`WS#<ws>#TASK#<taskId>`, `DELEGATION`, com o id do filho), gravado com condição na transação da criação; ganha: o filho sabe a etapa que executa (a tela e a cópia leem do próprio cartão), o arquivamento desfaz o elo no item que ele já grava, e o índice dá a busca pelo `taskId` e a barreira da corrida de duas delegações; perde: o construtor canônico do `Card` ganha o 23º componente (os construtores menores continuam, e os 15 `withX` passam o componente adiante). (2) Só itens técnicos (o índice e um item reverso na partição do filho): ganha o `Card` intacto; perde uma leitura a mais em toda leitura de cartão que mostra a etapa e um item a mais para manter no arquivamento (que já está perto do limite de 100 ações). (3) Agregado próprio da delegação: perde, porque a transação da criação ganharia um agregado fora da lista do ADR 0037.
- **Escolhida**: 1. O índice conta como item técnico (como o índice dos filhos e a guarda do nome do quadro, ADR 0037, "Condições").
- **Por quê**: segue a B2 (a reserva também é componente do cartão) e o ADR 0037 (um agregado por transação, itens técnicos fora da conta).
- **Fonte**: relatório da 03, L1 e B2; ADR 0037 ("Transação com mais de um agregado"); `step-links.ts` do painel (o elo vale nas duas pontas).

#### K2. Como o `board` sabe que a tarefa "não está delegada"

- **Questão**: L1 manda conferir "tarefa aberta, do mesmo cartão e não delegada", e o `task` não guarda a delegação.
- **Opções**: (1) o `board` confere pelo próprio índice: há item para o `taskId` e o filho dele ainda segura o elo (vivo, com a delegação daquela tarefa) → `409 task_delegated`; o filho que saiu do quadro (arquivado, com o elo desfeito) libera a tarefa, e a gravação nova troca o índice com a condição de ele ainda apontar para o filho lido (ou não existir); ganha a regra inteira no dono do cartão, sem mudar o contrato do `task`. (2) pedir ao `task` um campo de delegação: contraria a L1.
- **Escolhida**: 1. A corrida de duas delegações da mesma tarefa faz a segunda perder a condição do índice, ler de novo e receber `409 task_delegated`.
- **Fonte**: relatório da 03, L1 ("o `task` não guarda a delegação"); `CreateCard` e `WriteAttempts` (nova leitura na disputa).

#### K3. Respostas do `task` na delegação e os códigos de erro

- **Questão**: o que o `board` faz com cada resposta da consulta `GET .../tasks/{taskId}`.
- **Opções e escolhida**: estado `open` delega; `blocked` (execução pausada) é `409 run_paused`, porque o painel recusa delegar com a execução pausada (`engine.ts`, `advance`) e é o mesmo código da decisão no `task` (plano, tabela de rotas); `decided`, `superseded` e `closed` são `409 task_closed`; a tarefa de outra execução do cartão (o `runId` dela não é o da reserva do dono) também é `409 task_closed`, porque a execução dela já acabou; `404` do `task`, ou a tarefa de outro cartão, é `404 not_found` ("tarefa não encontrada neste cartão"), sem dizer que ela existe em outro cartão; `403` é `403 forbidden` (a pessoa não lê tarefas), como a B13; qualquer outra falha (prazo, 5xx, 401, rede) é `503 task_unavailable`, sem efeito, como o `process_unavailable` da B13. A alternativa de `422` para a tarefa de outro cartão perde a forma do `404` de recurso fora do alcance.
- **Fonte**: plano 03, tabela de rotas (`409 task_closed`, `409 task_delegated`, `409 column_locked`; `409 run_paused` na decisão); relatório da 03, B13; `apps/frontend/backoffice/src/shared/process/engine.ts` (`advance` recusa com a execução pausada).

#### K4. Contrato da consulta ao `task` e o adaptador

- **Questão**: a rota `GET /v1/workspaces/{ws}/tasks/{taskId}` está sendo escrita agora por outro agente; o adaptador precisa de um contrato.
- **Escolhida**: o adaptador lê do corpo só `taskId`, `runId`, `cardId`, `stepName` e `state` (os nomes do `task.dispatched.v1` e do `TaskState` do `task-core`: `open`, `blocked`, `decided`, `superseded`, `closed`), ignora o resto (`@JsonIgnoreProperties(ignoreUnknown = true)`), manda o `Bearer` da pessoa, e é testado com o cliente simulado (Mockito), como o `ProcessPublishedVersions`. Endereço em `BOARD_TASK_URL`, do SSM `task/api/base-url` (no Floci, montado com `task/api/id`, como o do `process`), com os mesmos prazos do `access` e do `process` (1 s para conectar, 5 s para responder). A alternativa de esperar a rota pronta para copiar o OpenAPI perde o passo parado; o risco é o nome de um campo divergir, e o teste de contrato do 03.23 (smoke no Floci) pega.
- **Pendência para quem orquestra**: conferir os nomes dos campos contra o OpenAPI do `task` quando a rota dele existir.
- **Fonte**: `packages/contracts/schemas/task.dispatched.v1.json`; `apps/backend/task/core/.../TaskState.java`; `apps/backend/task/serverless.yml` (publica `task/api/base-url` e `task/api/id`); relatório da 03, B23.

#### K5. Título do cartão filho

- **Escolhida**: o `stepName` da tarefa, sem espaços nas pontas; vazio, "Etapa do processo" (o `UNNAMED_STEP_TITLE` do painel). Acima de 200 caracteres (o teto do título), cortado em 200. A alternativa de recusar o nome longo perde a delegação por um texto que a pessoa não escolheu.
- **Fonte**: `step-delegation.ts` (`active?.step.label.trim() || UNNAMED_STEP_TITLE`); `Card.TITLE_MAX_LENGTH`.

#### K6. Fato da delegação no histórico do filho

- **Opções**: (1) fato novo do cartão filho, `StepDelegated` (`card.step-delegated.v1`, com `taskId`, `ownerCardId` e `runId`), além do `CardCreated` e do `CardParentChanged` que a criação como filho já grava; ganha o histórico do filho dizendo de onde veio a etapa; perde nada (fato interno, sem esquema, não fica pendente na outbox, O2). (2) Sem fato: o histórico mostraria só um cartão filho comum.
- **Escolhida**: 1.
- **Fonte**: ADR 0037 ("Fatos e eventos": todo comando produz fatos; fato sem consumidor fora fica só na outbox e no histórico); relatório da 03, O2.

#### K7. O que o `task.decided.v1` faz no `board`

- **Questão**: concluir ou escolher leva o filho para a conclusão; acionar exceção não (L1, L3). Falta fixar como o movimento acontece e o que acontece com o elo.
- **Opções**: (1) movimento de política (`actor` `system`), como o "pai acompanha os filhos": passa pelas barreiras, pela coluna travada e pelo limite; a recusa encerra a reação sem movimento; sem coluna de conclusão, ou com o filho já nela, nada acontece; o elo fica no filho como registro da etapa que ele executou. (2) Mover ignorando o limite rígido, como o painel faz em todo movimento que não é de pessoa (`done-lane.ts`): contraria o ADR 0037 ("o comando emitido por uma política passa pelas mesmas barreiras e limites que o de uma pessoa"). (3) Desfazer o elo também na decisão: ganha a paridade do `syncStepLinks` do painel; perde uma gravação a mais na exceção acionada, que não move nada.
- **Escolhida**: 1.
- **Por quê**: o ADR 0037 é a regra em vigor para movimento de política no `board`; o elo que fica aponta para uma tarefa decidida, e só tem efeito no `board` para isentar o filho da guarda de coluna e do início automático (K9 e K13), o que está registrado como lacuna menor.
- **Fonte**: ADR 0037 ("Reações"); `FollowDoneChildren`; `step-delegation.ts` (`resolveDelegatedStep`); `reactions.ts`.

#### K8. Arquivar com execução e o elo do filho que sai do quadro (03.16 e 03.13b)

- **Questão**: arquivar exige cancelamento (`409 card_has_active_run`); o arquivamento leva os descendentes junto (até 20). E o filho delegado que sai do quadro desfaz o elo.
- **Opções**: (1) a regra no `CardArchiving.archiveWith`, que roda para cada cartão da árvore: qualquer cartão da árvore com reserva recusa o arquivamento inteiro; o arquivado com delegação perde o elo (o item dele já é gravado na transação), sem fato próprio; ganha nenhuma execução órfã num cartão arquivado e nenhuma ação a mais na transação (que chega a 82 no pior caso). (2) Conferir só a raiz: perde, porque um descendente em execução iria para o arquivo com a reserva. (3) Apagar o índice da delegação no arquivamento: perde até 20 ações a mais numa transação perto do teto de 100; o índice velho é tratado como livre quando o filho dele já não segura o elo (K2).
- **Escolhida**: 1. A restauração não devolve o elo (no painel, o `syncStepLinks` tira o `stepOf` do cartão que sai das colunas, e ele não volta).
- **Por quê**: o painel não gera registro ao desfazer a delegação (`step-links.ts`, NOTE de `withoutOrphans`).
- **Fonte**: plano 03, 03.16; ADR 0037 (arquivar leva até 20 cartões, 82 ações); `step-links.ts`.

#### K9. Alcance da guarda das colunas protegidas (03.15)

- **Questão**: o pedido diz "o movimento manual durante a execução recebe `409 card_guarded_column` quando o vínculo protege a coluna (ou `manualColumnChangesDuringRun` = `blocked`)"; o painel (`lane-guard.ts`, item C05 do inventário) recusa também o cartão **sem** execução que uma pessoa leva, ou cria, numa coluna protegida por um vínculo do tipo dele.
- **Opções**: (1) só durante a execução, pela versão do vínculo fixada na reserva: ganha a leitura literal do pedido; perde a função do painel para o cartão parado (uma pessoa poria à mão um cartão na coluna "Aprovado"), contra a D2 e a P07. (2) Durante a execução, pela versão fixada (colunas protegidas e a política `blocked`); fora dela, pelas versões em uso dos vínculos que valem para o tipo do cartão (só as colunas protegidas), no movimento e na criação por pessoa, como o painel; ganha a paridade com os testes de `lane-guard.spec.ts`; perde uma leitura da versão fixada no movimento de cartão em execução que muda de coluna (o cartão parado já lia os vínculos, B19, e a criação também, O13). (3) Também na cópia de cartão: o painel recusa a cópia de um cartão que está numa coluna protegida; perde o escopo do passo, com o `CopyCard` e a transação dele.
- **Escolhida**: 2. Livres, como no painel: reordenar na mesma coluna, sair da coluna protegida, o movimento de política (`system`), a restauração do arquivo e o cartão filho de uma delegação (que executa uma etapa). A cópia para coluna protegida fica como **lacuna para o mantenedor**.
- **Por quê**: o inventário (C05) liga o comportamento do painel ao 03.15, e o objetivo da entrega é o painel não perder função quando o motor sair (D2).
- **Fonte**: `lane-guard.ts` e `lane-guard.spec.ts` ("recusa o card criado direto na coluna protegida", "deixa o card voltar do arquivo, sair da coluna protegida e mudar de posição nela", "não vale para card de outro tipo nem para o card criado por um processo"); `plans/backend/03-inventario.md`, C05; relatório da 03, B9.

#### K10. Conteúdo de `allowedActions`

- **Questão**: o `409 card_guarded_column` leva "as ações do processo" (`allowedActions`), que a tela mostra no arraste recusado (03.27); a lista não está escrita em fonte nenhuma (a proposta não existe).
- **Opções**: (1) códigos estáveis do que a pessoa pode fazer em vez de mover: com execução, `decide_task` (decidir a etapa pendente, que é o que leva o cartão pelo processo) e `cancel_run` (cancelar a execução); sem execução, `start_run` (iniciar o processo, que é quem leva o cartão para a coluna protegida); ganha uma lista que a tela traduz em botão, sem o `board` consultar o `run` (E20). (2) A lista das etapas abertas da execução: perde, porque o `board` não consulta o `run` nem o `task` fora da delegação (ADR 0040, "Consultas sem ciclo"). (3) Só a mensagem, sem lista: perde o que o plano pede.
- **Escolhida**: 1, como lista de textos em `error.allowedActions`.
- **Fonte**: plano 03, tabela de rotas e 03.27; ADR 0040 ("Consultas sem ciclo"); relatório da 03, E20.

#### K11. Onde o corpo do `card_guarded_column` ganha `allowedActions`

- **Questão**: o corpo comum (`ErrorResponse` da lib `rest-errors`) só tem `code`, `message`, `requestId` e `fields`; a lib não está na minha lista de arquivos.
- **Opções**: (1) o `ErrorMapper` do `board` monta, só para esse código, um corpo próprio com a mesma forma mais `allowedActions` (`{"error":{"code","message","requestId","allowedActions"}}`), com o `requestId` pela `ErrorReplies.requestId`; ganha o campo sem mexer na lib; perde um corpo montado fora da lib. (2) Mudar a `rest-errors` para aceitar campos extras: fora da minha lista; fica como sugestão se outro serviço precisar. (3) Pôr as ações em `fields`: contraria o `AGENTS.md` de `apps/backend` (`fields` só no 400 e no 422).
- **Escolhida**: 1. O `details` do `BoardError` leva a lista (como o `column_wip_limit` já leva os números).
- **Fonte**: `packages/rest-errors` (`ErrorResponse`, `ErrorReplies`); `apps/backend/AGENTS.md` (corpo de erro); ADR 0034.

#### K12. O que é "coluna referenciada por versão de vínculo em uso" (03.16)

- **Opções**: (1) a coluna de gatilho, as colunas dos marcos e as colunas protegidas da versão em uso de cada vínculo do quadro; ganha a leitura de uma `Query` (a mesma do `current`); perde nada: uma versão antiga, ainda fixada num cartão em execução, que aponte para a coluna não segura a remoção, e o marco dela é recusado com `column_removed` (D11). (2) Também as versões fixadas nas reservas: perde, porque pede ler todos os cartões em execução do quadro.
- **Escolhida**: 1; a resposta é `409 column_in_use`, com a chave do vínculo na mensagem.
- **Risco aceito**: a ativação de um vínculo que passe a citar a coluna no mesmo instante da remoção não é barrada pela transação (a ativação não condiciona a revisão da coluna); a janela é de milissegundos e o marco recusado com `column_removed` cobre o efeito.
- **Fonte**: relatório da 03, B6 ("a 03.16 pode olhar a versão em uso de cada vínculo") e D11.

#### K13. Pedido de marco (03.14): o que move, o que recusa e o que não responde

- **Questão**: o pedido manda mover com `actor` `system`, sem reativar o gatilho humano e ignorando o WIP rígido (lacuna até a 05), e gravar o `card.milestone-applied.v1` aplicado ou recusado na mesma transação.
- **Opções e escolhida**:
  - Destino: a coluna do marco na versão do vínculo fixada na reserva do cartão (`bindingKey` e `bindingVersion`), lida pela chave (`GetItem` da versão imutável), e não a versão em uso, como diz o esquema ("no vínculo fixado no cartão").
  - Limite da coluna: o movimento do marco entra acima de qualquer limite, rígido ou flexível, e grava o fato do limite excedido, como o painel (`milestone-moves.ts`: "o card entra e o histórico registra a entrada acima do limite"). Isso é exceção à regra do ADR 0037 de que a política passa pelos mesmos limites da pessoa, pedida no plano ("ignora o WIP rígido"), e fica escrita no README como lacuna até a 05.
  - Coluna travada (a do cartão ou a do marco) e as barreiras da coluna de conclusão continuam valendo, como no painel (`moveToLane` não move com a coluna travada); a recusa vai no `reason` com o código do `board` (`column_locked`, `card_blocked`).
  - Coluna do marco que não existe mais: recusado com `column_removed`; cartão arquivado: recusado com `card_archived`; cartão já na coluna do marco: aplicado, sem movimento (o workflow segue).
  - Sem resposta, só com log: o cartão que não existe, a reserva que não é mais desta execução (ou não há reserva) e o marco que a versão fixada não conhece. A reserva só é liberada pelo `run.closed.v1` da própria execução (03.17) e o arquivamento exige cancelamento (03.16), então o pedido de uma execução que não segura mais o cartão vem de uma execução já encerrada, e ninguém espera a resposta; o esquema também exige `columnId`, que nesses casos não existe. A alternativa de responder recusado com um `columnId` vazio seria recusada pelo próprio esquema no publicador.
  - Gatilho humano: o movimento é de `system`, e `BoardBindings.startingOnEntry` já não reserva para política.
- **Fonte**: `packages/contracts/schemas/card.milestone-requested.v1.json` e `card.milestone-applied.v1.json`; relatório da 03, D11, B6 e E9; `milestone-moves.ts`; plano 03, "Fora de escopo" (WIP rígido) e 03.14.

#### K14. Onde mora o fato do marco aplicado ou recusado

- **Opções**: (1) fato do cartão (`aggregateId` = cartão, `aggregateVersion` = revisão nova), gravado com a mudança do cartão; na recusa e no "já está na coluna", o cartão é regravado com revisão nova só para levar o fato, o recibo e o histórico; ganha o caminho único de gravação (`Cards.save` e `Cards.move` pelo `CommandRecords`), o histórico do cartão mostrando o marco, e o agregado que o D1 escolheu para o `board`. (2) Gravação só de outbox e recibo, sem tocar o cartão: ganha a revisão intacta; perde um caminho novo no `CommandRecords` e na porta, e o histórico do cartão sem o marco recusado.
- **Escolhida**: 1. Dois registros no núcleo, um por resultado (`MilestoneApplied` e `MilestoneRefused`, ambos `card.milestone-applied.v1`), porque o corpo do fato é o registro inteiro serializado pelo Jackson e o `reason` nulo no aplicado seria recusado pelo esquema (`type: string`).
- **Fonte**: relatório da 03, D1; `CommandRecords.body` (o fato vira JSON sem a ocorrência); esquema `card.milestone-applied.v1`.

#### K15. Encerramento (03.17): liberação, fato e `processEndMovesCard`

- **Questão**: o `run.closed.v1` libera a reserva só se o `runId` ainda for o do cartão e aplica `processEndMovesCard`; o D12 deixou para o consumidor fixar o que ele faz com o `outcome`.
- **Opções e escolhida**:
  - Liberação: só com o mesmo `runId`; outro `runId`, ou nenhuma reserva, é nada a fazer (a repetição e a mensagem velha caem aqui). Fato novo `RunReleased` (`card.run-released.v1`, com `runId` e `cause`), interno, para o histórico do cartão mostrar o fim da execução e a gravação ter fato, como todo comando do ADR 0037.
  - `processEndMovesCard`: só com `cause` = `completed`, qualquer que seja o `outcome.kind`, como o painel (`reactions.ts`, `followEndedProcesses`, olha só `status === 'completed'`, que o motor dá a todo Fim); o cancelamento e a falha não movem.
  - O movimento é de política, com as barreiras, a coluna travada e o limite (ADR 0037, como o K7); a reserva liberada na mesma transação deixa a barreira `doneWaitsProcess` passar. Quando o movimento é recusado, a liberação é gravada sozinha (a reserva não pode ficar presa porque a coluna está travada). A alternativa de ignorar o limite, como o `moveToDone` do painel, contraria o ADR 0037, e o pedido só abre essa exceção para o marco.
- **Fonte**: esquema `run.closed.v1`; relatório da 03, D12; `reactions.ts` e `done-lane.ts`; ADR 0037 ("Reações").

#### K16. Barreira `doneWaitsProcess`

- **Escolhida**: no `DoneEntry`, antes das outras barreiras (a ordem do painel: processo, filhos, bloqueios), o cartão com reserva recusa a entrada na coluna de conclusão com `409 card_blocked` e a mensagem do painel ("tem o processo em andamento: conclua ou cancele o processo antes de levar o cartão para..."). Vale para pessoa e para política, como as outras barreiras. A barreira do painel para o filho cuja etapa ainda pede dados (`stepRefusal`) fica fora: o `board` não sabe os campos da tarefa sem consultar o `task` em todo movimento; **lacuna para o mantenedor**.
- **Fonte**: `done-guard.ts` (`entryRefusal`: `process ?? children ?? blockers`); ADR 0037 ("Barreiras").

#### K17. Detalhes da guarda no código

- **Onde a guarda roda**: no movimento de pessoa (`MoveCard`), dentro do passo que já completa o movimento planejado (o mesmo do início pelo gatilho), porque ali a coluna de destino lida está à mão para a mensagem, sem leitura a mais; a coluna travada, o limite e as barreiras da conclusão, conferidos antes, respondem primeiro. Na criação (`CreateCard`), sobre a coluna da criação. A alternativa de conferir antes de ler as colunas pede uma leitura a mais só para o nome da coluna.
- **Versão fixada**: o cartão em execução que muda de coluna lê a versão do vínculo fixada na reserva pela chave (porta `Bindings.version`, `GetItem` forte da versão imutável). Sem a versão (não deveria acontecer: as versões não são apagadas), o movimento segue livre. A alternativa de guardar as colunas protegidas na própria reserva duplica o vínculo no cartão.
- **Criação na coluna de conclusão**: o `CreateCard` deixava de ler os vínculos quando a coluna era a de conclusão (O13), porque ela nunca dispara início; como a coluna de conclusão pode ser protegida (a ativação só recusa proteger a coluna de gatilho), a criação passa a ler os vínculos sempre: uma `Query` a mais só na criação direta na coluna de conclusão, que é rara.
- **Filho delegado e o início automático**: o cartão que executa etapa delegada não dispara o início ao entrar na coluna de gatilho, como o `startBoundProcesses` do painel (`free` exige `stepOf` vazio).
- **Fonte**: `MoveCard`, `CardMoving`, `CreateCard`, `BindingActivation.refuseGuarded`; `start-bindings.ts` (`startBoundProcesses`); relatório da 03, B19 e O13.

#### K18. Função `commands` do `board-consumer`: forma do handler e falhas

- **Onde**: `adapters/in/queue/` da aplicação de gatilhos não HTTP (a rule `services-java` lista esse pacote para o consumidor de fila), com o handler `@Named("commands")` lendo o lote do SQS como JSON cru (`RequestStreamHandler`), como o `stream`, sem a dependência `aws-lambda-java-events`. O corpo de cada mensagem é o evento do EventBridge; o tipo vem do `detail-type` e o envelope, do `detail`.
- **Deduplicação**: cada mensagem vira um comando de política com `actor` `system` e a chave de idempotência igual ao `eventId` (o mesmo desenho das reações do ADR 0037); o recibo, gravado na mesma transação do efeito pelo `CommandRecords` (lib `board-persistence`, sobre os atributos da lib `outbox`), descarta a repetição. O `causationId` dos fatos gravados é esse `eventId` e a correlação segue a da mensagem, como o D11 pede para o `card.milestone-applied.v1`. A alternativa de um registro próprio de `eventId` processado pede um item e uma porta a mais para o que o recibo já faz.
- **Falhas**: as mensagens são tratadas uma a uma, cada uma independente (a fila padrão não tem ordem), e o handler devolve em `batchItemFailures` os `messageId` de todas as que falharam: erro do DynamoDB, disputa que passou das tentativas, prazo de 10 s por mensagem estourado, e também a mensagem que o `board` não consegue aplicar (corpo fora do formato, campo obrigatório ausente, tipo que não é dele). Opções para a malformada: (1) falhar, para ela ir à DLQ da `board-inbox` depois de 5 recebimentos (o `maxReceiveCount` do módulo), com o conteúdo guardado para análise; (2) descartar com log: some sem registro além do log. Escolhida a 1 (rule global `senior-engineering`, seção 4: o que falha vai para a DLQ, em vez de sumir); o log diz o `messageId`, o `eventId` e o motivo, sem o corpo. A recusa de uma regra do quadro não é falha: é o resultado da mensagem (marco recusado, filho que fica), e a mensagem é confirmada.
- **Lote e prazo**: `batchSize` 5 e prazo de 10 s por mensagem, para o pior caso caber nos 60 s da função (`timeout` do `board-consumer`), e a visibilidade da fila (360 s, Terraform) segue acima de 6 vezes o `timeout`.
- **Fonte**: rule `services-errors` ("o handler de lote devolve só as mensagens que falharam"); rule `services-java` (pacote `adapters/in/queue/`); ADR 0032 e ADR 0037; `infra/terraform/modules/sqs-queue` (`max_receive_count` 5) e `envs/local/data/main.tf` (visibilidade 360 s); `StreamHandler` do `board-consumer`.

#### K19. Como validar durante a escrita

- **Opções**: (1) só compilar com o `javac` durante a escrita (como a B26) e rodar o Gradle uma vez no fim; ganha nenhuma execução de teste antes do fim; perde: uma falha dos testes novos do núcleo só aparece na rodada pesada (4 projetos, cobertura e `quarkusBuild`), que então precisa ser repetida inteira ou em parte. (2) Além da compilação, rodar uma vez só os testes novos e alterados do `board-core` (Java puro, sem Quarkus nem Gradle, poucos segundos), por um lançador mínimo do JUnit Platform sobre as classes compiladas pelo `javac`, pela trava e pelo `heavy-run`; ganha achar o erro de lógica antes da rodada pesada; perde uma execução leve a mais.
- **Escolhida**: 2, pela trava e pelo `heavy-run`, com os jars do cache do Gradle; a rodada oficial (Gradle, cobertura, Spotless e OpenAPI) continua uma só, no fim.
- **Fonte**: rule `agent-orchestration` (validação pesada pela trava e pelo `heavy-run`, uma vez no fim); relatório da 03, B26.

#### K20. Forma da rota de delegação e da resposta

- **Corpo**: `{"taskId"}`, com `@NotBlank` e o formato do `TaskId` do núcleo (1 a 200 caracteres ASCII visíveis, sem montar nem desmontar o valor `<runId>.<activationId>`); fora disso, `400 invalid_input`. A alternativa de validar a forma `<runId>.<activationId>` prende o `board` à derivação do `run` (D4), que pode mudar sem mudar o esquema.
- **Resposta**: `201` com o cartão filho (o `CardResponse` de sempre) e a revisão no `ETag`; a repetição com a mesma `Idempotency-Key` responde pelo recibo, também `201`, como a criação de cartão.
- **Campo novo no cartão**: `delegatedTaskId` (a tarefa que o cartão filho executa, ou `null`), só o id: o dono é o `parentId` na criação e a execução vem da tarefa no `task`. A alternativa de um objeto com dono e execução duplica o que a tela já lê do `task`.
- **Recurso**: `CardDelegationsResource`, na tag "Cards Resource", como o `CardRunsResource`.
- **Adaptador do `task` (ajuste ao K4)**: o cliente lê só `runId`, `cardId`, `stepName` e `state`; o `taskId` não é lido da resposta, porque o `board` já o tem do pedido (e o nome do campo de id na resposta do `task`, `id` ou `taskId`, ainda não está fixado).
- **Fonte**: `BoardCardsResource` (criação, `201`), `CardRunsResource`, `CardReplies`; relatório da 03, D4.

#### K21. Teste de integração novo da função `commands`

- **Opções**: (1) publicar no barramento e ler a `board-inbox` do Floci; ganha a prova da regra do barramento; perde: com a função `commands` implantada no Floci (o orquestrador vai reimplantar o `board-consumer`, O21), ela consumiria a mensagem antes do teste, e a entrega pelo barramento já foi provada no 03.3. (2) Montar no teste o lote no formato da fila, com o evento do barramento no corpo, e chamar o handler montado como na aplicação sobre a tabela do Floci; ganha a prova do handler, da gravação e da deduplicação pelo recibo, sem corrida com a função implantada.
- **Escolhida**: 2, no `FlociCommandsTest` (tag `floci`, JUnit sem `@QuarkusTest`, como os outros testes do consumidor): o marco move o cartão para a coluna dele e grava uma resposta só com a mensagem entregue duas vezes; o encerramento libera a reserva.
- **Comando** (para quem orquestra, com o Floci no ar): `flock /tmp/claude-1000/s/543096109970/scratchpad/heavy.lock ~/.claude/bin/heavy-run 'cd <raiz do repositório> && GRADLE_OPTS=-Dorg.gradle.daemon=false ./gradlew --no-daemon :board-consumer:flociTest --tests "*FlociCommandsTest"'`.
- **Fonte**: `FlociPublisherTest` e `FlociFollowChildrenTest`; relatório da 03, O18 e O21.

#### K22. Formatação dos arquivos que editei

- **Escolhida**: `pnpm exec biome check --write` só nos 3 READMEs e nos 2 `serverless.yml` que editei (como a P22), e o `spotlessApply` só dos 4 projetos meus, pela trava e pelo `heavy-run`, antes da rodada oficial. O Biome alinhou as tabelas de 2 READMEs; o Spotless mudou só um arquivo meu (`DynamoCardDelegationsTest`). A alternativa do `pnpm format` tocaria arquivos de outros agentes.
- **Fonte**: relatório da 03, P22; rule `agent-orchestration`.

#### Resoluções do orquestrador sobre o retorno do `board` (segunda metade)

Registradas em 10/12/2026, 20:16, logo depois da leitura do retorno.

- **Lacunas de paridade (pendência 6)**: a cópia de cartão para coluna protegida não é barrada (K9); falta a barreira do filho cuja etapa ainda pede dados (K16); o filho levado à conclusão à mão não conclui a etapa no backend (o painel fazia, `completeDelegatedSteps`); o elo do filho continua depois da decisão. Opções: 1) passo novo 03.13c, depois que o agente do `task` terminar: as três regras do `board` (barreira na cópia, barreira do filho cuja etapa pede dados, consultando o `task` em leitura, e o elo desfeito depois da decisão) e a conclusão pelo filho por mensagem, como manda o ADR 0024: o movimento do filho para a conclusão grava um pedido de conclusão da tarefa (`task.completion-requested.v1`, `board` para `task`, com o autor), e o `task-consumer` aplica a decisão `complete`; esquema, regra do barramento para a `task-inbox` e o ADR 0040 junto. Ganha a paridade da P07 sem operação síncrona entre serviços. Perde: uma mensagem nova e um passo a mais. 2) deixar as quatro como lacuna até a 04: perde a paridade, contra a P07 e a D2. Escolhida: 1.
- **ADR 0037 (pendência 1)**: catálogo do cartão com `StepDelegated`, `RunReleased` e `MilestoneApplied`; a rota de delegação na tabela de comandos de política; o parágrafo das regras "o cartão espera o processo" e "o fim do processo move o cartão" passou a dizer que são do `board`, com o marco entrando acima do limite de WIP até a entrega de paralelismo. Feito.
- **`flociTest` do `board-consumer` (pendência 3)**: entra na validação do lote, depois de reimplantar o `board-consumer` (agora com a função `commands` e o gatilho da `board-inbox`).
- **Ordem de implantação (pendência 4)**: o `task` antes do `board`, no 03.23.
- **Contrato do `task` (pendência 5)**: conferido quando o retorno do agente do `task` chegar.
- **Registro fiel**: o agente editou 6 arquivos fora do git sem a cópia de segurança antes e reconstruiu o estado anterior depois em `/tmp/claude-backups/20261210_201443-reconstruido/`; as edições foram acréscimos pontuais, e nada se perdeu.

### 03.12, 03.13 e 03.21 (`task`): escolhas do lado do `task`, do retorno do agente

Origem: retorno do agente do `task` (segunda metade), lido em 10/12/2026, 20:18; retorno completo em `/tmp/claude-1000/s/543096109970/scratchpad/03-task-b-retorno.md`. As escolhas T1 a T20 foram registradas pelo agente com a hora de cada uma e adotadas pelo orquestrador no momento da leitura, antes do passo seguinte. As resoluções do orquestrador vêm depois delas.

#### T1. Onde a chave de idempotência é conferida na rota de decisão (19:40)

- **Questão**: o `DecideTask` relê a tarefa e recusa com `task_closed` a que já está decidida; a repetição do mesmo pedido com a mesma `Idempotency-Key` cairia nessa recusa antes de chegar ao recibo da gravação.
- **Opções**: 1) conferir o recibo antes do caso de uso, como o `Commands` do `board` (pessoa pelo `Grants`, recibo por autor, chave e tarefa; mesmo hash devolve a resposta do recibo, outro hash recusa com `idempotency_key_reused`); ganha a repetição devolvendo o mesmo `202`, no padrão vivo; perde uma leitura a mais por decisão. 2) só o recibo da transação (o `CommandRecords`); perde: a repetição recebe `409 task_closed`, contra o ADR 0032 ("a repetição devolve o mesmo resultado").
- **Escolhida**: 1.
- **Fonte**: `apps/backend/board/src/.../adapters/in/rest/Commands.java`; P11 do relatório (a conferência do recibo antes do caso de uso entra com as rotas); ADR 0032.

#### T2. Hash do pedido da decisão (19:40)

- **Opções**: 1) como o `board`: `IncomingRequest`, `RequestCapture` e `BodyCapture` (SHA-256 do método, do caminho e do corpo como chegou); ganha o padrão vivo da rota com corpo; perde: o mesmo pedido com outro espaçamento conta como outro pedido. 2) como o `RequestHash` do `process` (método e caminho): perde, porque a decisão tem corpo e outro corpo com a mesma chave precisa ser recusado. 3) hash do corpo reserializado: ganha a indiferença ao espaçamento; perde o padrão vivo e depende da ordem das chaves do mapa de valores.
- **Escolhida**: 1.
- **Fonte**: `apps/backend/board/src/.../adapters/in/rest/IncomingRequest.java`, `BodyCapture.java`, `RequestCapture.java`; `apps/backend/process/src/.../RequestHash.java`.

#### T3. A lista de tarefas na porta `Tasks` (19:40)

- **Opções**: 1) `Tasks.list(workspace, Listing)` com `Results`, como o `Boards.list` do `board-core`; ganha o padrão vivo, uma porta só para a tarefa; perde: o fake e o adaptador ganham um método. 2) uma porta de leitura separada: perde, porque nenhum núcleo do repositório separa a leitura da lista da porta do agregado.
- **Escolhida**: 1, com `Listing(Optional<TaskState> state, Optional<BoardId> board, String cursor, int limit)`; o quadro escolhe o `gsi2`, e a falta dele, o `gsi1`.
- **Fonte**: `apps/backend/board/core/.../domain/port/out/Boards.java` e `ListBoards.java`; P8 do relatório (os dois índices).

#### T4. O filtro `state` da lista (19:40)

- **Opções**: 1) opcional: sem ele, todas as tarefas do workspace ou do quadro, na ordem do índice (estado e, dentro dele, a abertura); com ele, um `begins_with` na chave de ordenação; valor fora dos cinco estados é `400 invalid_input`. 2) obrigatório: perde, porque a tela que quiser abertas e bloqueadas faria duas chamadas de qualquer jeito, e a rota sem filtro deixaria de responder. 3) padrão `open` quando ausente: perde, porque um padrão escondido muda o que a rota devolve sem o cliente pedir.
- **Escolhida**: 1. Página de 20, como o `ListBoards`, da tarefa aberta há mais tempo para a mais nova.
- **Fonte**: plano 03, tabela de rotas (`GET .../tasks?state=open&boardId=&cursor=`); L2 do relatório; `TaskItem.of` (`gsi1sk` e `gsi2sk` = `<estado>#<abertaEm>#<taskId>`).

#### T5. O que a tarefa mostra na API ("sem dado técnico do motor") (19:40)

- **Escolhida**: `taskId`, `runId`, `cardId`, `boardId`, `processId`, `processVersion`, `step`, `stepName`, `state`, `nodeKind`, `resolution`, `choices`, `exceptions`, `fields` (com `options` só no campo de lista), `decision` (ação, saídas, valores, nota, exceção, autor e instante; nula enquanto não decidida) e `openedAt`. Ficam fora o `activationId` (a ficha do interpretador), a pausa da execução com a versão dela (`runPaused`, `runVersion`: o estado `blocked` já diz a pausa) e a revisão.
- **Opções**: 1) a acima; 2) o item inteiro: perde, porque expõe a ficha e a versão da execução, que são do motor.
- **Fonte**: plano 03, tabela de rotas ("a tarefa, sem dado técnico do motor"); `SimulationOpenStepResponse` do `process` (forma dos campos, `options` só na lista).

#### T6. Autor, chave, hash e correlação das mudanças por mensagem no `task-consumer` (19:40)

- **Opções para o autor**: 1) `system` em toda mensagem, como o `OpenTask` documenta e o `FollowDoneChildren` do `board` faz; 2) o `actor` do envelope (a pessoa que pausou, por exemplo): perde, porque o efeito na tarefa é do serviço, e o recibo passaria a ser por pessoa, o que muda a chave de deduplicação da mesma mensagem conforme o autor do fato de origem.
- **Opções para o hash**: 1) SHA-256 do `detail` (o envelope), que é o mesmo em toda reentrega e em toda republicação pela varredura (o `id` e o `time` do EventBridge mudam, o `detail` não); 2) SHA-256 do corpo inteiro da mensagem do SQS: perde, porque a republicação da mesma mensagem mudaria o hash e seria recusada como chave reusada; 3) só o tipo: perde a detecção de duas mensagens diferentes com o mesmo `eventId`.
- **Escolhida**: autor `system`, chave = `eventId`, hash = SHA-256 do `detail`, correlação = `correlationId` do envelope; a versão da pausa e da retomada é o `aggregateVersion` do envelope (o que o `BlockRunTasks` e o `ReleaseRunTasks` pedem).
- **Fonte**: `OpenTask.java` (NOTE do autor sistema), `BlockRunTasks.java` (NOTE do `runVersion`); `FollowDoneChildren.java` do `board`; `OutboxPublisher.java` da lib `outbox` (o envelope vai no `detail`).

#### T7. Mensagem que falha no `commands` (19:40)

- **Opções**: 1) toda falha volta em `batchItemFailures` (inclusive tipo desconhecido e corpo fora da forma), e a fila manda para a DLQ depois do `maxReceiveCount`; ganha nenhuma mensagem perdida em silêncio, e a mensagem com defeito fica na DLQ para análise; perde algumas entregas inúteis antes da DLQ. 2) descartar (dar como tratada) o que não tem conserto: perde a mensagem sem rastro além do log.
- **Escolhida**: 1, com uma linha `WARN` por mensagem que falha (`messageId`, tipo, `eventId`) e uma linha-resumo do lote.
- **Fonte**: rule `services-errors` ("devolve só as mensagens que falharam; não engula a falha"); `infra/terraform/modules/sqs-queue` (DLQ com `maxReceiveCount`); `StreamHandler` do `board-consumer`.

#### T8. Lote e prazo do `commands` (19:40)

- **Opções**: 1) lote de 10, uma mensagem por vez, prazo de 20 s por mensagem (o do `StreamHandler`) e, antes de cada mensagem, a conferência do tempo que resta à função: sem tempo para mais uma, as restantes voltam em `batchItemFailures` sem rodar; ganha nunca estourar os 60 s da função (o estouro devolveria o lote inteiro); perde algumas linhas no handler. 2) lote de 1: perde vazão (uma invocação por mensagem). 3) mensagens em paralelo: perde a leitura simples e disputa a mesma tarefa entre mensagens do mesmo lote.
- **Escolhida**: 1; a visibilidade da fila (360 s) já é 6 vezes o timeout da função (60 s).
- **Fonte**: `apps/backend/AGENTS.md` ("VisibilityTimeout de pelo menos 6x o timeout da função", "`batchItemFailures`"); `infra/terraform/envs/local/data/main.tf` (`inbox_visibility_timeout_seconds = 360`); `serverless.yml` do `task-consumer` (`timeout: 60`).

#### T9. Os valores da decisão no pedido (19:40)

- **Opções**: 1) `values` como mapa de `JsonNode`, traduzido na rota: texto, número como `BigDecimal` (sem passar por `double`), booleano e nulo; objeto ou lista é `400 invalid_input`; ganha a forma do `task.decided.v1` (D9) e o decimal exato, como a persistência guarda; perde uma tradução na rota. 2) `Map<String, Object>` do Jackson: perde, porque o decimal viria como `double`.
- **Escolhida**: 1.
- **Fonte**: esquema `task.decided.v1` (`values`); D9 do relatório; `JsonText` da `task-persistence` (`BigDecimal`).

#### T10. Teste contra o Floci (19:40)

- **Opções**: 1) sem `flociTest` novo: o 03.12 fica provado pelo teste do handler sobre os casos de uso e o fake da porta (a mesma mensagem duas vezes, uma tarefa só) e pelo teste da lista na persistência e na rota; o percurso com a fila de verdade fica no smoke do 03.23. 2) `flociTest` no `task-consumer`: ganha a fila e a tabela reais; perde porque a validação pedida não o inclui e o Floci é dividido com outros agentes agora.
- **Escolhida**: 1.
- **Fonte**: pedido (seção "Validação"); plano 03.23.

- **Complemento da T9 (19:55)**: a tradução segue o `FieldsBody` do `board` (`JsonNode.decimalValue()`); o mapeador do Jackson da aplicação não liga o `USE_BIG_DECIMAL_FOR_FLOATS`, então um número com casas decimais é lido como `double` e convertido em seguida, como no `board`. Ligar a opção na aplicação mudaria a leitura de todos os corpos e ficou fora; vale levar ao mantenedor se a precisão de decimais longos importar.

#### T11. Parâmetro vazio na lista (19:55)

- **Opções**: 1) `state=`, `boardId=` e `cursor=` vazios valem como ausentes; ganha a URL do plano (`?state=open&boardId=&cursor=`) funcionando como está escrita e nenhum `500` por id vazio (o `BoardId` recusa texto vazio com `IllegalArgumentException`); perde nada. 2) vazio é `400`: perde, porque o cliente que monta a URL com o campo em branco receberia erro sem motivo de domínio.
- **Escolhida**: 1.
- **Fonte**: plano 03, tabela de rotas; `BoardId` (`Texts.require`).

#### T12. Expectativa do `TaskValuesTest` sobre `tasks:read` (19:55)

- **Questão**: o teste `theGrantsRefuseWhatThePersonCannotDo` conferia `TaskPermission.of("tasks:read")` vazio, porque o núcleo só tinha `tasks:complete`; a rota de leitura pede a permissão `tasks:read` (plano 03, tabela de rotas).
- **Opções**: 1) a permissão `READ` entra no enum e a expectativa passa a ser `READ` para `tasks:read`, com `boards:read` como exemplo de permissão de outro serviço; não é teste ajustado para passar: a regra que ele descrevia mudou de propósito. 2) conferir a leitura fora do enum: perde, porque a permissão de tarefas mora no `TaskPermission`, como `processes:read` no `ProcessPermission`.
- **Escolhida**: 1.
- **Fonte**: `access-core` `Permission` (`TASKS_READ`); `ProcessPermission` do `process-core`.

#### T13. A conferência das rotas no Quarkus (19:55)

- **Escolhida**: como o `process`: fakes `@Mock @Singleton` da porta `Tasks` (subclasse do `InMemoryTasks` do `task-core`, que grava o recibo de cada gravação) e da porta `Receipts` da lib, o `AccessClient` simulado com `@InjectMock`, e a pessoa com `@TestSecurity` e `@OidcSecurity`; o `401` e o health num `AuthenticationTest` sem pessoa. O `InMemoryTasks` do `task-core` ganhou `list` e `clear`.
- **Opções**: 1) a acima; 2) o adaptador do DynamoDB com o cliente simulado: perde, porque testaria a lib de novo pela rota.
- **Fonte**: `apps/backend/process/src/test/.../ResourceTestBase.java`, `InMemoryDefinitions.java`, `AuthenticationTest.java`.

#### T14. Permissões das roles na tabela e na fila (20:05)

- **Opções**: 1) privilégio mínimo com o alvo conhecido: na API, `GetItem`, `PutItem` e `Query` na tabela e só nos índices `gsi1` e `gsi2`; no consumidor, `GetItem`, `PutItem` e `Query` somados ao `UpdateItem` que já existia, e `sqs:ReceiveMessage`, `DeleteMessage` e `GetQueueAttributes` só no ARN da fila de entrada (SSM `task/inbox-queue/arn`); sem `ConditionCheckItem`, porque a transação da `task-persistence` só tem `Put` com condição. 2) `index/*` e `ConditionCheckItem`, como o `serverless.yml` do `process`: perde, porque a rule `security` pede "sem `*` em ação ou recurso quando o alvo é conhecido".
- **Escolhida**: 1.
- **Fonte**: rule `security` da raiz ("Infraestrutura e IAM"); `CommandRecords` e `DynamoTasks` da `task-persistence`; `TransactionActions` da lib `outbox` (só `Put`); `serverless.yml` do `process`.

#### T15. Gatilho do `commands` (20:05)

- **Escolhida**: evento `sqs` com o ARN da fila (`task/inbox-queue/arn`; o mapeamento de origem de evento da Lambda pede o ARN, e a URL do SSM só serviria a quem lê a fila pelo SDK), `batchSize: 10` e `functionResponseType: ReportBatchItemFailures`; a fila e a DLQ continuam do Terraform (ADR 0004).
- **Opções**: 1) a acima; 2) fila própria no `serverless.yml` (`--queue=owned`): perde, porque a fila de entrada é do Terraform em L2 desde o 03.3.
- **Fonte**: `apps/backend/AGENTS.md` ("`--queue=external` por padrão"); `infra/terraform/envs/local/data/main.tf` (`task_inbox` e o contrato SSM).

#### T16. Dependências novas das aplicações e os locks (20:05)

- **Escolhida**: na API, a `task-persistence`, o BOM `quarkus-amazon-services-bom`, o `netty-nio-client` (o cliente assíncrono do DynamoDB, como no `process`), o `quarkus-rest-client-jackson` (o `access`) e os `testFixtures` do `task-core`; no consumidor, a `task-persistence` e os `testFixtures`. Todas já são dependências de outros projetos na mesma versão, e os checksums já estavam no `gradle/verification-metadata.xml` (conferido: `json-schema-validator` 2.0.8, `testcontainers-floci` 2.16.1, `netty-transport-classes-epoll` 4.1.139, `opentelemetry-aws-sdk-2.2`, `quarkus-rest-client-jackson`), então esse arquivo não mudou. Os locks foram regravados pela trava e pelo `heavy-run` (`:task` e `:task-consumer` no runtime `lambda`, `:task` no `container`); o lock do consumidor não ganhou coordenada nova.
- **Opções**: 1) a acima; 2) mockito no consumidor para simular o `Context` da Lambda: perde uma dependência de teste a mais; o teste usa um `Context` de mentira com o tempo restante.
- **Fonte**: rule `services-java` ("Dependências"); `apps/backend/process/build.gradle`; `apps/backend/board/consumer/build.gradle`.

#### T17. Esquema de segurança do OpenAPI (20:05)

- **Opções**: 1) `quarkus.smallrye-openapi.security-scheme=jwt`, como o `process` e o `board`: o contrato passa de `openIdConnect` sem URL (OpenAPI 3.1 inválido) para `http`/`bearer` JWT; 2) manter: perde, porque o contrato que o BFF lê fica inválido como documento.
- **Escolhida**: 1, junto do `mp.openapi.schema` do `JsonNode` (os valores da decisão) como `FieldValue`.
- **Fonte**: `apps/backend/process/src/main/resources/application.properties` (WHY do `security-scheme`); `apps/backend/board/src/main/resources/application.properties`.

#### T18. A página grande da lista travava na Lambda (20:20)

- **O que falhou**: na primeira rodada, `TasksResourceTest.pagesWithTheCursorOfThePreviousPage` (20 tarefas na página, uns 15 KB) recebeu o status e travou lendo o corpo até o `Read timed out` (30 s); as páginas pequenas passaram.
- **Causa achada**: o Quarkus REST manda em pedaços (`Transfer-Encoding: chunked`) a resposta maior que `quarkus.rest.output-buffer-size` (padrão de cerca de 8 KB) sem `Content-Length`; o `LambdaHttpHandler` do `quarkus-amazon-lambda-http` 3.40.1.2 descarta o valor `chunked`, mas grava o cabeçalho `transfer-encoding` com valor vazio (linhas 116 a 128 do `LambdaHttpHandler.java` no jar de fontes), e quem remonta a resposta HTTP (o `MockHttpEventServer` nos testes) vê o cabeçalho, não põe `Content-Length` e o cliente lê até a conexão fechar. Fonte da regra do buffer: guia de configuração do Quarkus (Context7, `quarkus.rest.output-buffer-size`: "If a response is larger than this and no content-length is provided then the request will be chunked").
- **Opções**: 1) `quarkus.rest.output-buffer-size` de 1 MiB na aplicação: a resposta de até 1 MiB sai inteira, com `Content-Length`, e a página de 20 tarefas fica muito abaixo disso; perde memória por pedido no runtime de container (o buffer pode ser alocado inteiro por pedido), onde o `task` ainda não roda. 2) reduzir o teste a páginas pequenas: esconde a causa, contra a rule `testing-conventions`. 3) devolver o JSON já serializado com `Content-Length` à mão: perde o padrão dos recursos e o contrato gerado.
- **Escolhida**: 1, com `WHY` no `application.properties`. Não conferido: se o API Gateway do Floci repassa o `transfer-encoding` vazio ao BFF; o `board`, o `process` e o `run` têm o mesmo risco em resposta acima de 8 KB (achado para quem orquestra).
- **Incidente**: para achar a causa rodei uma sonda (`ProbeLargeListTest`, já na lixeira) que lia o corpo sem prazo; ela travou e segurou a trava `heavy.lock` por cerca de 20 minutos, com dois agentes esperando, até eu parar a tarefa (`TaskStop`) e conferir que nenhum processo dela ficou vivo.

#### T19. Nomes e valores no contrato gerado (20:30)

- **Questão**: o primeiro OpenAPI saiu com `Field1`, porque o campo do formulário (`TaskResponse.Field`) colidiu com o `Field` do corpo de erro da lib `rest-errors`, e com os estados, os tipos e as ações como texto livre.
- **Opções**: 1) nomes próprios (`StepOption`, `StepField`) e `@Schema(enumeration = ...)` no `state`, no `nodeKind`, na `resolution`, no `type` do campo e na `action`, os valores do núcleo e dos esquemas do `contracts`; ganha um contrato legível e os falsos do e2e (03.30) conferidos contra os valores; perde nada. 2) deixar como saiu: perde, porque `Field1` depende da ordem em que o gerador acha os tipos.
- **Escolhida**: 1.
- **Fonte**: `openapi/openapi.yaml` gerado; esquema `task.dispatched.v1` (`nodeKind`, `resolution`, `fields[].type`); `TaskState`, `TaskForm` do `task-core`.

#### T20. `Location`, sem `If-Match` e sem `ETag` na decisão (20:45)

- **Opções para a concorrência**: 1) sem `If-Match`: a disputa entre duas pessoas já é da revisão da tarefa no núcleo (quem grava depois relê e recebe `task_closed`, como o plano 03.13 pede), e a decisão não edita um documento que a pessoa leu; 2) `If-Match` com a revisão: perde, porque a tela teria de guardar a revisão só para receber o mesmo `409` que o núcleo já dá, e a revisão é dado que a API deixou fora (T5).
- **Opções para a resposta**: 1) `202` com `Location` da tarefa (`/v1/workspaces/{ws}/tasks/{taskId}`), como o início manual do `board` aponta a execução; 2) sem `Location`: perde o caminho para acompanhar a tarefa depois da recusa do processo.
- **Escolhida**: sem `If-Match` e com `Location`.
- **Fonte**: plano 03, tabela de rotas e 03.13; `CardRunsResource` do `board` (`Location`); `TaskWrites` do `task-core`.

#### Resoluções do orquestrador sobre o retorno do `task`

Registradas em 10/12/2026, 20:21, logo depois da leitura do retorno.

- **Resposta acima de 8 KB nas Lambdas HTTP (T18)**: opções: 1) `quarkus.rest.output-buffer-size=1048576`, com `WHY`, em todas as aplicações Java com API em Lambda (`board`, `process`, `access`, já no `task`; o `run` pelo agente dele, avisado por mensagem) e no modelo `http` do gerador `service-java`, para serviço novo nascer certo; ganha as listas grandes sem travar em nenhum serviço; perde até 1 MiB de buffer por resposta grande, dentro da memória das funções. 2) só no `task`: perde, porque o `board` (quadros e cartões), o `process` (definições e versões) e o `run` (execuções e linha do tempo) têm listas do mesmo tamanho. Escolhida: 1. Os testes desses serviços rodam na validação do lote.
- **Contrato do `task` para o `board` (pendência 5 do `board` e 5 do `task`)**: a resposta do `GET .../tasks/{taskId}` traz `runId`, `cardId`, `stepName` e `state`, os nomes que o adaptador do `board` usa; a informação de "já delegada" fica no índice do próprio `board` (K2), como o ADR 0040 manda.
- **Precisão de decimal longo (T9)**: o mesmo caminho do `board` (`double` antes de `BigDecimal`); fica como achado para o Escoteiro do fechamento, porque mudar só aqui deixaria os dois serviços diferentes.
- **Código repetido (`Commands`, `IncomingRequest`, `RequestCapture`, `BodyCapture`, `AccessClient`, `AccessGrants`)**: achado para o Escoteiro do fechamento, com a lib candidata; extrair agora mexeria em quatro serviços fora do escopo da 03.
- **Registro fiel**: o agente segurou a trava `heavy.lock` por cerca de 20 min com uma sonda presa lendo o corpo da resposta (T18); a sonda foi parada e mandada para a lixeira, sem processo vivo.

### 03.13c, 03.22 e o painel: quarta leva de agentes

- **Questão**: com o `board` e o `task` da segunda metade fechados e o agente do `run` em curso, o que anda em paralelo.
- **Opções**: 1) dois agentes: um com o 03.13c (paridade do cartão filho e da coluna protegida, com a mensagem `task.completion-requested.v1`) e, em seguida, o 03.22 (retirada dos campos de transição do `board`, da `board-persistence`, do OpenAPI, do `serverless.yml` e das 6 rotas do BFF), porque os dois mexem nos mesmos arquivos do `board`; e um do painel com a primeira parte das telas (03.26 vínculo; a parte de tarefas e da visão "Etapas" do 03.28), contra as APIs do `board` e do `task`, que já existem, com o cliente simulado na porta; o que depende do `run` (seção de processo do cartão, execuções e diagrama) e a retirada do motor (03.29) vêm depois do agente do `run`. Ganha o painel começando cedo, onde a entrega tem mais arquivos. Perde: o painel em dois agentes, um depois do outro. 2) esperar o `run` para fazer o painel inteiro de uma vez: perde tempo numa entrega já atrasada.
- **Escolhida**: 1. A troca do painel para a API acontece pelos próprios agentes do painel; ninguém usa o painel no meio da entrega, e o e2e reescrito (03.30) confere o estado final.
- **Ajuste da L7**: a L7 previa a troca do painel uma vez só, no fim, para dois motores não agirem no mesmo cartão. Esse risco só existe com o painel em uso, e nada é implantado nem commitado no meio da entrega; por isso a troca pode acontecer por partes, desde que o 03.29 retire o motor do navegador antes do e2e e da conferência pela tela.
- **Registro**: 10/12/2026, 20:23, antes de abrir os dois agentes.

### Segunda interrupção pelo limite de uso

- **Fato**: o limite de uso da API parou os três agentes da quarta leva (`run`, 03.13c com 03.22, e o painel) às 20:25 de 10/12/2026, com o que tinham escrito gravado; o limite voltou às 23:50.
- **Escolhida**: a mesma da primeira interrupção, retomar os mesmos agentes por mensagem, conferindo o estado com `git status` e `git diff` (11/12/2026, 01:08).

### 03.10, 03.10b e 03.11: escolhas do `run`, do retorno do agente

Origem: retorno do agente do `run` (primeira parte), lido em 11/12/2026, 01:31; retorno completo em `/tmp/claude-1000/s/543096109970/scratchpad/03-run-a-retorno.md`. As escolhas R1 a R24 (com a R10 revista) foram adotadas pelo orquestrador no momento da leitura, antes do passo seguinte; a recomendação de cada uma é do agente. As resoluções do orquestrador vêm depois delas.

#### R1. Cópia de segurança antes de editar o que não está no git

- **Questão**: quase todo o `run-core`, o `run-worker`, a `run-persistence` e parte da `process-graph` estão fora do git (`??`), e a rule global `deletion-policy` pede cópia antes de modificar conteúdo não versionado.
- **Opções**: 1) copiar de uma vez todos os arquivos não versionados da minha lista e o diff dos versionados com mudança sem commit, antes da primeira edição; ganha a cópia completa e nenhuma edição esquecida; perde nada. 2) copiar arquivo a arquivo antes de cada edição; perde, porque é fácil esquecer um (os agentes anteriores erraram aqui, O14).
- **Escolhida**: 1. Em `/tmp/claude-backups/20261210_192948/`: 184 arquivos não versionados (lista em `/tmp/claude-1000/s/543096109970/scratchpad/runa-untracked.txt`), mais `tracked-uncommitted.diff` e `tracked-staged.diff` dos versionados.
- **Fonte**: rule global `deletion-policy.md`; `git ls-files --others --exclude-standard`.

#### R2. Ferramenta para ler o Floci

- **Questão**: as instruções do MCP da AWS pedem as ferramentas dele em vez da AWS CLI, mas o Floci é um endpoint local (`http://localhost:4566`).
- **Opções**: 1) AWS CLI com `--endpoint-url` do Floci, como os scripts do repositório (`container-env.sh`, `smoke-local.sh`) e os agentes anteriores fazem; ganha alcançar o emulador; perde nada. 2) MCP da AWS: não tem parâmetro de endpoint e iria à conta real, o que o `AGENTS.md` da raiz proíbe para o stage local.
- **Escolhida**: 1, só para leitura de nomes e valores de configuração (nunca o segredo).
- **Fonte**: `AGENTS.md` da raiz ("Ambiente local"); `apps/backend/run/worker/scripts/container-env.sh`.

#### R3. 03.10b: a autorização do token de máquina no `process` passa pelo `access` ou só pelo escopo

- **Questão**: o ADR 0033 ("Pessoa e permissões") e o texto do 03.10b no plano preveem "uma rota de leitura do `access` para esse cliente"; o 03.3b criou o servidor de recursos `process-platform-services` com "um escopo por permissão de máquina" e deixou "a conferência do escopo no `process`" para o 03.10b. As duas fontes não dizem a mesma coisa (contradição a levar ao mantenedor).
- **Fatos conferidos**: o `access` exige `user-info-required=true` e `required-claims.client_id` do painel (`apps/backend/access/src/main/resources/application.properties`, linhas 40 a 46): um token de `client_credentials` não tem `userinfo` e seria recusado em toda rota; o `process` lê as permissões no `GET /me` do `access` com o `Bearer` recebido (`AccessGrants`, `AccessClient`); o cliente de máquina não é membro de nenhum workspace no `access`, então a rota nova responderia uma permissão de plataforma, igual em todo workspace; o escopo `process-platform-services/processes.read` já sai no token, emitido pelo Cognito com o que o Terraform da plataforma declara.
- **Opções**:
  1. Pelo `access`: tenant OIDC novo no `access` sem `userinfo`, rota de leitura para clientes de máquina (mapa cliente para permissões na configuração do `access` ou numa tabela), e o `AccessGrants` do `process` chamando essa rota quando o token é de máquina. Ganha: o texto do ADR 0033 e do plano ao pé da letra, e a decisão "o que a máquina pode" num serviço só. Perde: a permissão da máquina passa a existir em dois lugares (o escopo no Cognito e o mapa no `access`), mais um salto e mais uma dependência em tempo de execução por leitura do grafo; se o mapa morar numa tabela, vira recurso operado por pessoas e pede tela (rule `frontend-delivery`); o `access` muda de configuração de segurança (dois tenants) numa entrega que não é dele.
  2. Só pelo escopo, no `process`: o `process` aceita o `client_id` do cliente de máquina do `run`, só com o escopo `process-platform-services/processes.read`, só nas rotas de leitura de versões (`GET .../versions` e `GET .../versions/{number}`), sem consultar o `access`; qualquer outra rota recusa com `403 forbidden`. Ganha: o padrão do OAuth 2.0 para credencial de cliente (o servidor de recursos confere o escopo), uma fonte só para a permissão da máquina (o escopo que o Terraform da plataforma dá ao cliente), nenhum salto a mais e nenhuma mudança no `access`; é o que o 03.3b preparou. Perde: o texto do ADR 0033 e do 03.10b muda (a rota do `access` fica para quando um cliente de máquina precisar de permissão por workspace).
- **Escolhida**: 2. **Pede o aval do mantenedor**: muda o texto de uma decisão em vigor (ADR 0033) e do plano; os dois arquivos não são meus, e a mudança de texto fica para quem orquestra.
- **Por quê**: a rota do `access` só repetiria o escopo que o token já traz, porque a máquina não é membro de workspace; o escopo é a forma que o 03.3b escolheu para a permissão de máquina.
- **Fonte**: ADR 0033 ("Pessoa e permissões", "Consequências"); plano 03, 03.10b; relatório da 03, "03.3b: cliente de máquina do `run`" (escopo e "a conferência do escopo no `process` é do 03.10b"); `apps/backend/access/src/main/resources/application.properties`; `apps/backend/process/src/main/java/.../adapters/out/rest/AccessGrants.java`.

#### R4. 03.10b: como o `process` aceita dois `client_id`

- **Questão**: hoje `quarkus.oidc.token.required-claims.client_id` fixa só o do painel.
- **Fato conferido**: no Quarkus 3.40.1.2, `requiredClaims` é `Map<String, Set<String>>`, mas o validador recusa mais de um valor quando a claim é texto ("expected claim ... must be a list of strings"; `OidcProvider$CustomClaimsValidator`, fonte do `quarkus-oidc-3.40.1.2-sources.jar`). O `OidcProvider` aplica os beans `org.jose4j.jwt.consumer.Validator` do CDI na verificação do token (`TenantFeatureFinder.find(oidcConfig, Validator.class)`).
- **Opções**: 1) um `Validator` do jose4j como bean (`AllowedClients`), que aceita o `client_id` do painel ou o do cliente de máquina, no lugar do `required-claims.client_id`; ganha um tenant só e a recusa na verificação do token (401, como hoje); perde a regra numa classe, e não só no `application.properties`. 2) dois tenants do OIDC e um `TenantResolver` que lê o `client_id` do token antes de verificá-lo; ganha a configuração declarativa por tenant; perde, porque escolhe o tenant por um campo ainda não verificado e duplica a configuração do emissor. 3) tirar a conferência do `client_id`: perde, porque qualquer client do pool passaria.
- **Escolhida**: 1.
- **Fonte**: `quarkus-oidc-3.40.1.2-sources.jar` (`OidcProvider`, linhas 79 a 139 e 710 a 750); `apps/backend/process/src/main/resources/application.properties` (linhas 34 a 41).

#### R5. 03.10b: o nome do processo na leitura da versão

- **Questão**: a porta `ProcessVersions` do `run-core` devolve a versão e o nome do processo (C5 do 03.7: "o nome do processo fica na execução"), mas o `GET .../versions/{number}` do `process` não traz o nome, e a R3 deixa a máquina só nas rotas de versões.
- **Opções**: 1) a resposta da versão ganha `processName` (campo novo, compatível), e o `ReadVersion` do `process-core` devolve o nome junto da versão que ele já lê (a definição já é carregada para conferir o processo); ganha o nome sem abrir outra rota à máquina; perde uma mudança pequena no `process`. 2) liberar também o `GET .../processes/{processId}` à máquina; perde o menor privilégio (a máquina leria o resumo do processo inteiro). 3) o nome opcional na porta e vazio sempre; perde o que a C5 quis.
- **Escolhida**: 1.
- **Fonte**: `ReadVersion.java` (`ProcessLookup.require` antes de `versions.find`); `VersionResponse.java`; C5 do 03.7.

#### R6. 03.10: versão desativada

- **Questão**: o passo manda encerrar com falha visível a versão desativada ou inexistente; a porta só distingue "existe" de "não existe" (`PublishedVersion` ou `null`), e o `ProcessRun.start` só tem o motivo "não foi encontrada".
- **Opções**: 1) a `PublishedVersion` ganha `active` (o `process` já responde `active`), e o `ProcessRun.start` encerra com falha e o motivo próprio ("A versão publicada do processo está desativada.") quando ela não está ativa; ganha o motivo certo no `run.closed.v1`; perde um campo a mais no núcleo. 2) o adaptador devolve `null` para a desativada; perde o motivo (o cartão diria "não encontrada").
- **Escolhida**: 1.
- **Fonte**: plano 03, 03.10; `VersionSummaryResponse` (`active`); `ProcessRun.start`.

#### R7. 03.11: onde o worker lê o grafo do documento da versão

- **Questão**: a versão chega como o documento do editor (`ProcessDocument`, versão 2), e o leitor que o transforma em `Graph` (`DocumentReader`, `DocumentValues`, `DocumentPath`, cerca de 340 linhas, sobre o Jackson) mora no adaptador REST do `process`; o `run` não pode importar o `process`, e a `process-graph` é Java puro, sem Jackson (pronto do 03.4b).
- **Opções**: 1) lib nova `process-document` (pelo gerador `lib-java`), com o leitor e o escritor do documento (`GraphDocument` e as classes dele), lançando um erro próprio (`InvalidDocument`) que o `process` traduz em `invalid_input`, como o D1 do 03.4b fez com o `ProcessError`; usada pelo `process` e pelo `run-worker`. Ganha: um leitor só para o contrato do documento. Perde: um projeto novo fora da lista exata do pedido (a pasta é nova, ninguém mais a edita; o `settings.gradle` é meu). 2) um leitor próprio no worker: perde, porque são duas cópias do mesmo contrato (rule `services-java`: código de dois serviços vai para lib). 3) Jackson na `process-graph`: perde a pureza que o 03.4b fixou.
- **Escolhida**: 1. **Fica destacada para quem orquestra**, por ser projeto novo.
- **Fonte**: `apps/backend/process/src/main/java/.../adapters/in/rest/{GraphDocument,DocumentReader,DocumentValues,DocumentPath}.java`; rule `services-java` ("Código Java que dois ou mais serviços usam vai para uma lib"); relatório da 03, D1 e E14 do 03.4b.

#### R8. 03.11: D7 e D10 do 03.4b (projeção das etapas abertas)

- **Questão**: o worker precisa do formulário de cada etapa aberta (resolução, saídas, exceções, campos) para o `task.dispatched.v1`, que é o que o `RunOpenSteps` do `process-core` monta.
- **Opções**: 1) mover `RunOpenSteps`, `RunOpenStep` e `RunStepStates` para a `process-graph`, com testes próprios na lib, e fechar de novo as classes que só eles usavam, medindo pelo compilador; ganha uma regra só para a etapa aberta na simulação e na execução (a equivalência depende disso) e a superfície pública menor; perde testes novos na lib. 2) copiar a projeção no worker: perde, porque duplica a regra da etapa aberta.
- **Escolhida**: 1 (a resolução do orquestrador, "se o `run` precisar das etapas abertas, as três classes vão para a lib, com testes").
- **Fonte**: relatório da 03, D7, D10 e "Resolução do orquestrador: as classes públicas da lib e a projeção das etapas abertas"; `Simulation.java` (`RunOpenSteps.of`, `RunStepStates.of`).

#### R9. 03.11: Worker Versioning agora ou na implantação do percurso

- **Questão**: o ADR 0029 versiona o código do interpretador pelo Worker Versioning; a W6.6 do 03.9b deixou a ligação para o 03.11. O servidor local é o 1.32.2 (`temporal --version` no container), que tem as Worker Deployments; com o versionamento ligado, um workflow novo só vai para a versão marcada como corrente na deployment, e marcar a corrente é um passo da implantação (`temporal worker deployment set-current-version` ou a API), a cada imagem nova.
- **Opções**: 1) ligar agora no worker (deployment `run-worker`, build id = tag da imagem, comportamento `PINNED`) e pôr o passo de marcar a corrente no `docker:run` e no `apply`; ganha o ADR cumprido já no 03.11; perde: o passo de implantação fica sem prova até o 03.23 (o `apply` deste passo sobe a task, mas o percurso inteiro só roda no 03.23), e um worker sem a corrente marcada não pega workflow nenhum, o que esconde erro de implantação atrás de "nada acontece". 2) escrever o workflow pronto para versionar (determinístico, sem `getVersion` porque não há histórico aberto de versão anterior) e ligar o Worker Versioning no 03.23, junto da sequência de implantação que marca a corrente; o teste de replay de históricos gravados pega o não determinismo antes de qualquer troca (risco "Determinismo" do plano). Ganha: a ligação nasce junto do passo que a opera e é provada nele. Perde: entre o 03.11 e o 03.23, uma troca de código com execução aberta no Floci quebraria o replay dela (dados locais, beta, recriáveis).
- **Escolhida**: 2. **Fica destacada para quem orquestra**: o 03.23 passa a incluir o Worker Versioning (build id pela tag, `PINNED`, a corrente marcada depois do `apply`).
- **Fonte**: ADR 0029 ("Execução do grafo"); relatório da 03, W6.6; plano 03, "Riscos" (determinismo) e 03.23; `temporal --version` no container do Temporal do Compose de então (Server 1.32.2) e `temporal worker deployment list` (vazia).

#### R10. 03.11: a decisão volta ao consumidor quando o update é aceito ou quando termina

- **Questão**: a decisão é o update `decide` com o `eventId` como id; o consumidor da `run-inbox` tem 30 s por mensagem (W7), e o workflow pode estar esperando a confirmação de um marco quando a decisão chega.
- **Opções**: 1) esperar o estágio `ACCEPTED`: o validador do update recusa na hora (pausa, execução encerrada, etapa já resolvida, conferida pelo interpretador sem mudar o estado), e o aceito volta logo; o laço do workflow aplica a decisão na ordem e, se ela for recusada depois de aceita (outra decisão resolveu a etapa antes), grava o `run.decision-rejected.v1` por atividade. Ganha: a mensagem nunca prende o consumidor enquanto o workflow espera um marco; o Temporal deduplica o update aceito pelo id. Perde: a recusa tardia sai por outro caminho (a atividade), e não pela resposta do update. 2) esperar o estágio `COMPLETED`: ganha a recusa sempre na resposta; perde, porque uma decisão que chega durante a espera de um marco estoura os 30 s, volta à fila e, depois de 5 recebimentos, vai para a DLQ.
- **Escolhida**: 1.
- **Fonte**: relatório da 03, W7 (prazo por mensagem) e E7 (o workflow é a guarda final); `WorkflowStub.startUpdate(UpdateOptions, ...)` e `UpdateOptions.Builder.setWaitForStage` no `temporal-sdk-1.42.0.jar` (`javap`); documentação do Temporal (validador recusa lançando exceção, sem entrar no histórico; Context7 `/temporalio/documentation`, "message-passing").

#### R11. 03.11: como o workflow espera o marco ligado a coluna

- **Questão**: o interpretador é puro e não para no marco: o `MilestoneReached` sai no meio dos efeitos do mesmo passo, com as etapas seguintes já abertas no estado.
- **Opções**: 1) o workflow divide os efeitos de cada passo nos marcos ligados (os da lista do `run.start-requested.v1`, E8): projeta até o marco (o pedido `card.milestone-requested.v1` sai com a ativação de espera), espera o sinal da resposta do `board` daquele marco, projeta o `MilestoneSettled` e segue com o resto; as decisões que chegam nessa espera entram na fila do workflow e são aplicadas depois. Ganha: o cartão chega à coluna do marco antes de qualquer etapa seguinte virar tarefa ("o processo seguindo só depois", 03.14). Perde: o estado do interpretador já está adiante da projeção durante a espera (só por dentro do workflow). 2) mudar o interpretador para parar no marco: perde, porque mexe na semântica compartilhada com a simulação (P07, paridade). 3) não esperar: contraria o E9 e o 03.14.
- **Escolhida**: 1. A recusa do `board` (coluna removida, cartão arquivado) também solta a espera, e o processo segue (o motor do navegador segue quando o marco não move o cartão, `milestones.ts`); como o fato `run.milestone-settled.v1` do `run-core` não tem campo de motivo, o motivo vai para o log do worker, e guardá-lo na linha do tempo fica como lacuna para o 03.14 e o 03.21.
- **Fonte**: `RunEffect.MilestoneReached` (sem ficha, dentro do passo); relatório da 03, E8 e E9; plano 03, 03.14; `ProcessRun.reachMilestone` e `settleMilestone`.

#### R12. 03.11: contra o que o teste de equivalência compara o workflow

- **Questão**: o passo pede "equivalência entre a simulação do `process-core` e o workflow no `TestWorkflowEnvironment`"; o `run` não importa o `process`.
- **Opções**: 1) o `run-worker` depende do `process-core` só nos testes (`testImplementation project(':process-core')`) e compara o workflow com a `Simulation` de verdade (estado, desfecho, dados, etapas abertas e efeitos projetados), com as mesmas respostas; ganha a equivalência com a simulação que a pessoa vê no editor, como o ADR 0039 diz; perde: uma aresta de teste entre serviços (nada vai para o artefato). 2) comparar com o `Interpreter` direto, pelo `RunDriver` dos test fixtures da `process-graph`; ganha nenhuma aresta entre serviços; perde, porque compara o workflow com o próprio interpretador que ele usa, e não com a simulação (que junta os dados de exemplo e recusa a resposta inválida do jeito dela).
- **Escolhida**: 1. **Fica destacada para quem orquestra** (aresta de teste do `run-worker` para o `process-core`).
- **Fonte**: ADR 0039 ("O teste de equivalência entre a simulação e o workflow roda no `TestWorkflowEnvironment`"); `Simulation.java`; `apps/backend/AGENTS.md` ("Serviço não importa outro serviço").

#### R13. 03.10b: como o worker obtém e guarda o token de máquina

- **Questão**: o worker precisa de um token `client_credentials` do Cognito, com cache até perto de vencer, e o segredo do client mora no Secrets Manager (ARN no SSM `run/cognito-client/secret-arn`).
- **Evidência**: `io.quarkus:quarkus-oidc-client` e `io.quarkus:quarkus-rest-client-oidc-filter` são extensões do próprio Quarkus, no `quarkus-bom` 3.40.1.2 que o repositório usa (a `quarkus-oidc` já está nos serviços); o cliente OIDC faz a concessão `client` (credenciais de cliente), guarda o token e pede outro quando ele vence, com `refresh-token-time-skew` para antecipar, e lê o segredo de um `CredentialsProvider` (`quarkus.oidc-client.credentials.client-secret.provider.*`), conforme o guia "OpenID Connect (OIDC) and OAuth2 client and filters reference" (Context7 `/websites/quarkus_io_guides`). `io.quarkiverse.amazonservices:quarkus-amazon-secretsmanager` é da mesma família e do mesmo BOM (`quarkus-amazon-services-bom` 3.40.1.2, linha 3.22.1) da `quarkus-amazon-dynamodb`, `-sqs` e `-eventbridge` já usadas.
- **Opções**: 1) cliente OIDC do Quarkus com a concessão `client` e o filtro no REST Client do `process`, e um `CredentialsProvider` nosso que lê o segredo no Secrets Manager pelo ARN, sem guardar em log; ganha o cache, a renovação e o cabeçalho prontos, e o código nosso só na leitura do segredo. 2) pedir o token à mão com o REST Client e guardar num campo com o vencimento: perde, porque reescreve o que o cliente OIDC já faz (rule global `reuse-before-build`). 3) o ECS injetar o segredo como variável (`secrets` da definição da task): perde, porque o plano manda o worker ler o segredo, e o Floci não foi provado com `secrets` na definição.
- **Escolhida**: 1.
- **Fonte**: Context7 `/websites/quarkus_io_guides` (cliente OIDC, `client-secret.provider`, `OidcClientFilter`); `gradle.properties` (Quarkus 3.40.1.2); `packages/run-persistence/build.gradle` e `gradle/verification-metadata.xml` (família `quarkus-amazon-*` 3.22.1); `infra/terraform/envs/local/platform/identity.tf` (o segredo é um JSON com `client_id` e `client_secret`).

#### R14. 03.11 (D7 e D10): testes das classes movidas para a `process-graph`

- **Questão**: `RunOpenSteps`, `RunOpenStep` e `RunStepStates` só eram cobertas pelo `SimulationTest` do `process-core`; na lib, a cobertura de 90% tem de vir dos testes dela.
- **Opções**: 1) pelo critério do D9 do 03.4b: o teste que só usa classes da lib vai para a lib (`aTokenOutsideTheProcessIsNotDescribed`, sem mudança no corpo); os que passam pela `Simulation` ficam no `process-core`; e a lib ganha `RunOpenStepsTest` e `RunStepStatesTest`, com os mesmos cenários dirigidos pelo `RunDriver` dos test fixtures e dois cenários novos (as saídas da aprovação com o prazo, e a execução concluída sem etapa aberta). Ganha: cada projeto cobre o próprio código, sem tirar teste da simulação. Perde: os cenários de estado e valor inicial aparecem nos dois projetos, cada um pelo sujeito dele. 2) mover os testes da `Simulation` para a lib: perde, porque eles testam a composição da simulação.
- **Escolhida**: 1. Visibilidade: `RunExpressions`, `RunFieldValues`, `RunNumbers` e `RunPlace` voltaram a ser internas, e de `RunRefs` só o `idOf` continua público (o `process-core` só usa `RunRefs.idOf` e `RunRules.UNDECIDED`, conferido por `grep` em `apps/backend/process`; a conferência final é a compilação).
- **Fonte**: relatório da 03, D9 e D10 do 03.4b; `git show HEAD:` das classes (visibilidade antes da extração).

#### R15. 03.10b: como o `process` deixa a máquina só nas rotas de leitura de versões

- **Opções**: 1) uma anotação de rota (`@OpenToMachine`) nos dois métodos de leitura do `VersionsResource` e um filtro de pedido (`MachineCallers`) que recusa com 403 `forbidden` (corpo da `rest-errors`) o token de máquina em qualquer rota sem a anotação; o `AccessGrants` dá à máquina só `processes:read`, e só com o escopo `process-platform-services/processes.read`, sem ir ao `access`. Ganha: a lista de rotas abertas fica no próprio método, e a recusa vem antes de a rota rodar. Perde: uma anotação e um filtro novos. 2) permissões por caminho (`quarkus.http.auth.permission.*`) com papéis: perde, porque pediria um papel "pessoa" em todo token de pessoa e coringas no meio do caminho. 3) só a permissão `processes:read` na máquina: perde, porque ela leria também os rascunhos, a lista de processos e a simulação.
- **Escolhida**: 1. O id da máquina vai no lugar da pessoa nas permissões (`PersonId` com o nome do principal, que é o `sub` do token pela `principal-claim`, e no `client_credentials` o `sub` é o `client_id`): o `WorkspaceGrants` do `process-core` exige uma pessoa, e nenhuma gravação o alcança, porque o filtro barra as rotas de escrita.
- **Fonte**: `VersionsResource.java`; `AccessGrants.java`; `WorkspaceGrants.java` do `process-core`; `packages/rest-errors` (`ErrorReplies.reply`).

#### R16. 03.11: a decisão que o interpretador recusa pelo conteúdo

- **Questão**: além da pausa, do encerramento e da etapa que já saiu (as três recusas do `run.decision-rejected.v1`, enum fechado pelo D10 do 03.4), o interpretador recusa a decisão pelo conteúdo: ação que não serve à etapa (`wrong-action`), número ou id de saídas (`exit-count`, `invalid-exit`), motivo exigido na rejeição (`note-required`), exceção que não é da etapa (`unknown-event`) e campos (`missing-fields`, `invalid-fields`), e o laço sem fim (`endless-loop`) (`RunRefusal.java`, `RunFieldValues.java`). O `task-core` só confere a forma (C14 do 03.7), não os tipos dos valores nem o motivo.
- **Opções**: 1) mapear essas recusas para uma das três razões; perde, porque toda razão diz outra coisa ao `task` (`step_already_resolved` superaria a tarefa que a pessoa ainda pode refazer; `run_paused` mente sobre a pausa). 2) acrescentar uma razão ao esquema (`invalid_decision`, com a mensagem do interpretador, para o `task` devolver a tarefa à pessoa): ganha o caminho certo; perde, porque muda o `contracts`, que não é meu (o pedido manda parar e dizer). 3) até a razão nova existir, o validador do update recusa com o tipo `invalid_decision`, o adaptador do motor o trata como falha (e não como veredito), a mensagem fica na fila, volta pela visibilidade e vai à DLQ depois de 5 recebimentos, com um log por recebimento que diz a etapa, a recusa e o `eventId`. Ganha: nada some e nada mente; a mensagem fica na DLQ para reprocessar. Perde: a pessoa não recebe a recusa até o esquema ganhar a razão.
- **Escolhida**: 3, **com o pedido de decisão a quem orquestra**: acrescentar `invalid_decision` (com `message`) ao `run.decision-rejected.v1` e ao `DecisionVerdict` do `run-core`, e a reação no `task` (volta a aberta, com a mensagem). Recomendo, também, que a rota de decisão do `task` (03.13) recuse na hora o motivo ausente na rejeição da aprovação, que é o caso mais provável.
- **Fonte**: `RunRefusal.java`, `RunFieldValues.java` (`missing-fields`, `invalid-fields`); `packages/contracts/schemas/run.decision-rejected.v1.json` (enum de três); relatório da 03, D10 do 03.4 e C14 do 03.7.

#### R17. 03.10b: endereços do contrato vistos de dentro da rede dos containers

- **Questão**: o contrato SSM guarda a base da API do `process` e a do OAuth do pool como o host as vê (`http://localhost:4566/...`); dentro da task do ECS local, `localhost` é o próprio container, e o Floci atende por `floci:4566` (rede `process-platform-floci`).
- **Fato conferido**: o emissor (`iss`) do token não muda com o endereço pelo qual o token é pedido: um client temporário (`probe-runa-iss`, criado e apagado em seguida, sem gravar o segredo) recebeu `iss` = `http://localhost:4566/us-east-1_a69739861` pedindo por `localhost:4566` no host e por `floci:4566` de dentro da task do `run-worker`; o `process` confere esse emissor, então o token pedido de dentro da rede passa.
- **Opções**: 1) campo opcional `parameter_host` (`from`, `to`) no objeto de `services` do env local, que troca o endereço do Floci nos valores de `environment_parameters`, declarado no registro do worker ao lado do `AWS_ENDPOINT_URL`; ganha a regra explícita e só no env local; perde um campo a mais. 2) montar a URL no worker a partir do id da API e do endpoint: perde, porque põe regra do Floci no código da aplicação. 3) valores literais no `tfvars`: perde, porque o id da API muda a cada implantação.
- **Escolhida**: 1.
- **Fonte**: SSM do Floci (`process/api/base-url`, `platform/cognito-user-pool/oauth-base-url`); `infra/terraform/envs/local/services/main.tf` (`environment_parameters`); sonda do emissor pela CLI e pelo `docker exec` na task do worker.

#### R18. 03.10b: permissões da role da task do worker

- **Escolhida**: além da leitura da `run-inbox`, `dynamodb:GetItem`, `dynamodb:PutItem` e `dynamodb:ConditionCheckItem` na tabela do `run` (a `run-persistence` lê com `GetItem` e grava só com `Put` condicionado dentro da `TransactWriteItems`, que pede a permissão de cada ação, como a nota do `serverless.yml` do `process` diz) e `secretsmanager:GetSecretValue` no ARN do segredo do client de máquina. Opção descartada: `dynamodb:*` na tabela, contra o menor privilégio da rule `security`.
- **Fonte**: `packages/outbox/src/main/java/dev/processplatform/outbox/TransactionActions.java` (só `put`), `DynamoRuns` (`getItem`); `apps/backend/process/serverless.yml` (nota da transação); rule `security` ("Privilégio mínimo").

#### R10 (revista). O estágio do update que o consumidor espera, e onde a recusa aparece

- **Fatos novos**: (1) no adaptador, o `startUpdate` do stub não tipado devolve o handle sem lançar a recusa do validador: o worker registrou a recusa ("Workflow execution failure ... Esta etapa não está mais ativa"), e o adaptador devolveu `Accepted`; a exceção só aparece no `getResult()` do handle, que o stub tipado chama por dentro (por isso o teste do workflow pelo stub tipado recebia a recusa). (2) O handler do `decide`, como escrito, só põe a decisão na fila do workflow e termina na hora: ele não espera o laço principal aplicar a decisão.
- **Opções**: 1) `WorkflowUpdateStage.COMPLETED` e `getResult()` no handle: como o handler termina assim que enfileira, o update completa em milissegundos mesmo com o workflow parado num marco, e a recusa do validador chega como `WorkflowUpdateException`; ganha a recusa sempre visível; perde nada do que a R10 queria evitar. 2) `ACCEPTED` sem `getResult()`: perde, porque a recusa some (o consumidor apagaria a mensagem como aceita). 3) `ACCEPTED` com `getResult()`: o `getResult()` espera o fim do update de qualquer jeito, então é o mesmo que a 1 com um estágio que não acrescenta nada.
- **Escolhida**: 1. A razão da R10 continua (a mensagem não prende o consumidor enquanto o workflow espera um marco), agora garantida pelo handler que só enfileira.
- **Fonte**: `TemporalExecutionEngineTest` (rodadas de 10/12, 20:22 e 20:24: `expected Rejected[STEP_ALREADY_RESOLVED] but was Accepted[]`, com o log de recusa do validador no `system-out` do mesmo teste); `InterpreterWorkflow.decide`; `WorkflowStub.startUpdate` e `WorkflowUpdateHandle.getResult` no `temporal-sdk-1.42.0.jar`.

#### R19. Instrução do orquestrador: buffer de saída da Lambda HTTP

- **Feito**: `quarkus.rest.output-buffer-size=1048576` no `apps/backend/run/src/main/resources/application.properties`, com o `WHY:` acima (a resposta maior que o buffer sai em pedaços, sem `Content-Length`, e o cliente lê até a conexão fechar; as listas de execuções e a linha do tempo podem passar de 8 KB). O `process` já tinha a mesma linha (linha 132 do `application.properties` dele), gravada por outra mão durante a minha sessão; não mexi nela.
- **Fonte**: mensagem do orquestrador.

#### R20. 03.11: até onde a atividade carrega as versões chamadas por subprocesso

- **Questão**: o compilador lê as versões chamadas em qualquer nível, com o mesmo `PublishedGraphs`, até `SubprocessCalls.MAX_DEPTH` (5); a simulação do `process-core` (`CalledVersions.of`) carrega só as chamadas que aparecem no desenho principal (com os canvases embutidos), e não as que as versões chamadas fazem.
- **Opções**: 1) a atividade carrega também as versões que as versões chamadas chamam, nível a nível, até o limite de 5; ganha o subprocesso chamado por um subprocesso chamado rodando embutido, como o pedido diz ("até 5 níveis"); perde a igualdade com a simulação nesse caso (lá, o nível de dentro sem cópia vira etapa de pessoa). 2) carregar só o primeiro nível, como a simulação: ganha a igualdade; perde o segundo nível em diante.
- **Escolhida**: 1. **Achado para quem orquestra**: a simulação do `process-core` deveria carregar as versões chamadas do mesmo jeito (o `CalledVersions` só lê o primeiro nível); a equivalência cobre o subprocesso embutido e o chamado de primeiro nível, onde as duas coincidem.
- **Fonte**: `RunCompiler.calledDrawing` e `innerOf` (mesmo `published` em todos os níveis); `CalledVersions.java` do `process-core`; `EngineActivities.loadVersions`.

#### R21. 03.10 e 03.10b: forma da prova contra o Floci e o Temporal local

- **Questão**: a prova precisa de uma versão publicada e de outra desativada no `process` do Floci, e criar dado no `process` pede o token de uma pessoa (fluxo de código com PKCE, que só os scripts de smoke fazem); a prova do token de máquina precisa do segredo, que só o código pode ler.
- **Opções**: 1) um script (`scripts/prove-start.sh`, no molde do `smoke-local.sh` do `process`) que cria pessoa e workspace descartáveis, publica a versão 1 e a 2 desativada, roda o `flociTest` do `run-worker` (tag `floci`, `@QuarkusTest` com um perfil que aponta para o Floci e o Temporal local) e apaga o que criou; o teste usa uma fila de tarefas própria, para a task do ECS (imagem antiga) não pegar os workflows dele. Ganha: os dados da prova num workspace só dela, e o segredo lido só pelo código. Perde: um script a mais. 2) usar versões que já existem no Floci (há 5 publicadas, do uso do mantenedor): perde, porque a prova dependeria de dado de outra pessoa e mexeria nele. 3) gravar direto nas tabelas do `process`: perde, porque o `run` escreveria no dado de outro serviço.
- **Escolhida**: 1.
- **Fonte**: `apps/backend/process/scripts/smoke-local.sh`; `aws dynamodb scan` da tabela do `process` no Floci (5 itens `VERSION`); rule `services-java` ("Teste de integração contra o Floci").

#### R22. Referências a passos e decisões do plano no código

- **Fato**: escrevi, nos comentários de código e de teste, citações a decisões do plano e do relatório (P07, P09, E8, E9, E13, R10, R11, R16, "03.10"), que são artefatos efêmeros pela rule global de higiene.
- **Escolhida**: troquei pelas referências aos ADRs (ADR 0029, 0039, 0040) ou pelo texto do porquê, antes de validar; o README do worker e o relatório citam o resto.
- **Fonte**: rule global `higiene.md` ("Referências efêmeras").

#### R23. Locks regravados pelo `resolveAndLockAll --write-locks`

- **Fato**: a execução de 10/12, 20:04 (`gradlew --no-daemon --write-verification-metadata sha256 :process-document:resolveAndLockAll :run-worker:resolveAndLockAll :run-worker:quarkusGenerateCode --write-locks`) regravou os `gradle.lockfile` de todos os 23 projetos (o log diz "Persisted dependency lock state" para cada um), inclusive os do `board` e do `task`, que outros agentes editam. O conteúdo deles não deve mudar: o Gradle só reescreve as configurações que resolveu, e as dos outros projetos não foram resolvidas nessa execução; os `gradle-container.lockfile` não foram tocados (sem `-Pruntime=container`).
- **O que faço**: registro aqui para quem orquestra conferir com `git diff` dos lockfiles do `board` e do `task`; da próxima vez, travo só os projetos pedidos com `--update-locks` no lugar de `--write-locks`, ou rodo o `resolveAndLockAll` de um projeto por vez.
- **Fonte**: `/tmp/claude-1000/s/543096109970/scratchpad/runa-locks.log`; `find . -name 'gradle*.lockfile' -newer ...` (lista dos 23).

#### R24. 03.10b: o id da máquina nas permissões do `process`

- **Questão**: no `@TestSecurity` o `sub` do token não vem preenchido, e o `getSubject()` devolveu nulo (o `PersonId` recusou com `NullPointerException`, `500` no teste).
- **Escolhida**: o nome do principal (`JsonWebToken.getName()`), que o `quarkus-oidc` tira do `sub` pela `principal-claim=sub` da configuração; no token de máquina do Cognito o `sub` é o `client_id` (conferido na sonda da R17). Opção descartada: exigir o `sub` no teste, que deixaria o código frágil a um token sem `sub`.
- **Fonte**: `MachineCallersTest` (primeira rodada, `request_failed ... NullPointerException: value`); `application.properties` do `process` (`quarkus.oidc.token.principal-claim=sub`).

#### Resoluções do orquestrador sobre o retorno do `run` (primeira parte)

Registradas em 11/12/2026, 01:35, logo depois da leitura do retorno.

- **R3, autorização do token de máquina só pelo escopo**: adotada pelo caminho recomendado (a máquina não é membro de workspace, e uma rota no `access` só repetiria o escopo `process-platform-services/processes.read`); o ADR 0033 e o texto do 03.10b no plano foram atualizados. Fica destacada para o mantenedor no fechamento, porque muda um ADR aceito.
- **R16, `invalid_decision`, e as lacunas da tarefa (pendência 9)**: opções: 1) um passo novo, 03.13d, depois que o agente do 03.13c largar o `contracts`, o `task` e o Terraform de dados: (a) o motivo `invalid_decision`, com a mensagem, no `run.decision-rejected.v1` e no `DecisionVerdict` do `run-core`, e a tarefa volta à pessoa com a mensagem; (b) a exceção não interruptiva acionada não fecha a tarefa no `task` (a etapa continua aberta no workflow); (c) a etapa fechada sem decisão da pessoa (por exceção interruptiva, por prazo ou pelo fim de um caminho) faz o `run` gravar um aviso ao `task` (mensagem nova com esquema, regra do barramento para a `task-inbox` e linha no ADR 0040), e a tarefa fica superada; (d) o motivo da recusa de um marco entra na projeção da execução, para a tela e a linha do tempo. Ganha a paridade sem misturar arquivos com o agente em curso. Perde: um passo a mais. 2) mandar tudo ao agente do 03.13c agora: perde, porque mistura escopos de um agente que já está no meio do trabalho. Escolhida: 1.
- **R20, a simulação só carrega o primeiro nível de subprocesso chamado**: a simulação do `process-core` passa a carregar as versões chamadas nível a nível até 5, como o workflow, no próximo agente do `run` (o `process-core` está livre); ganha a equivalência também no subprocesso chamado por subprocesso.
- **R9, Worker Versioning**: no 03.23, junto da implantação do percurso (build id pela tag da imagem, `PINNED`, versão corrente marcada depois do `apply`).
- **R7, lib `process-document`**: adotada; README da raiz, ADR 0039 e o labeler (já coberto por `packages/process-*`) conferidos.
- **R23, locks regravados**: as diferenças nos lockfiles do `board` e do `task` vêm das dependências que os agentes acrescentaram (`outbox`, cliente REST); o build do lote confere todos.
- **R12, `process-core` só nos testes do `run-worker`**: adotada (a equivalência precisa da simulação).

### 03.18 a 03.21: agente da segunda parte do `run`

- **Escolhida** (11/12/2026, 01:36): um agente com o 03.18, o 03.19, o 03.20, a parte do `run` no 03.21 (com o OpenAPI completo, que fecha o teste de contrato do BFF) e o R20 (simulação com subprocesso chamado até 5 níveis), dono de `apps/backend/run/**`, `packages/run-persistence/**`, `apps/backend/process/core/**` e do Terraform de serviços, sem cruzar com os agentes do 03.13c e 03.22 (`board`, `task`, `contracts`, Terraform de dados, BFF) e do painel. Opções consideradas: esperar o 03.13c para incluir o 03.13d no mesmo agente; perde tempo, porque o 03.13d mexe no `contracts` e no `task`, que estão com outro agente.

### 03.26 e 03.28 (`task`): escolhas da primeira parte do painel, do retorno do agente

Origem: retorno do agente do painel (primeira parte), lido em 11/12/2026, 01:41; retorno completo em `/tmp/claude-1000/s/543096109970/scratchpad/03-painel-a-retorno.md`. O agente numerou as escolhas como P1 a P19; aqui viram PA1 a PA19, para não colidir com as do 03.4c. Todas foram adotadas pelo orquestrador no momento da leitura, antes do passo seguinte; a recomendação de cada uma é do agente. As resoluções do orquestrador vêm depois delas.

#### PA1: Onde o cliente do vínculo e o cliente de tarefas entram na `PanelApi`

- **Questão**: os clientes novos ficam em `src/shared/api`; a tela os pede por `usePanelApi()`. Em que chave?
- **Opções**: 1) `bindings` e `tasks` como chaves novas da `PanelApi`, como `cards`, que já é uma chave própria para outro recurso do mesmo serviço `board`; ganha: o falso de cada um entra só onde o teste precisa, e o falso do `board` (`board-service-test-kit.ts`, `fake-board-api.ts`) não muda; perde: os 5 lugares que montam uma `PanelApi` inteira nos testes ganham as duas chaves. 2) o vínculo dentro da `BoardApi` (como `BoardCatalogApi` e `BoardColumnApi`) e só `tasks` como chave nova; ganha a `BoardApi` com tudo do serviço `board`; perde: o falso do `board` em memória (`FakeWorld`) teria de guardar vínculos, e o `Omit` do `FakeBoardLayoutApi` mudaria.
- **Escolhida**: 1.
- **Por quê**: a `PanelApi` já separa por recurso (`board` e `cards` são do mesmo serviço), e a opção 1 não mexe no falso do quadro, que a 03.29 e o 03.22 ainda vão mudar (campos de transição).
- **Fonte**: `src/shared/api/panel-api.ts` (chaves `board`, `cards`, `processes`); `src/app/(painel)/quadro/store/board-service-test-kit.ts` (linha 76).

#### PA2: Onde a configuração do vínculo mora e quando ela grava

- **Questão**: a janela "Configurar quadro" grava tudo no "Salvar" (`configure` -> intenção `legacy-bindings`); a rota nova é `PUT .../bindings/{bindingKey}`, um comando por vínculo, com erro por campo (`422 binding_invalid`).
- **Opções**: 1) uma seção própria na janela "Configurar quadro", no lugar de "Início automático de processo", que lê `GET .../bindings` ao abrir e ativa cada vínculo com o próprio botão ("Ativar vínculo"), com a resposta e os erros por campo na hora; o "Salvar" da janela continua só com nome, prefixo, conclusão e regras; ganha o erro por campo ao lado do campo e nenhum vínculo gravado nos campos de transição; perde: a janela passa a ter duas gravações (a do vínculo, imediata, e a do resto, no "Salvar"). 2) gravar os vínculos no "Salvar" da janela, um `PUT` por vínculo mudado; perde: o erro por campo chega com a janela já fechando, e uma falha de um vínculo no meio deixaria o resto da janela gravado. 3) janela própria "Vínculos de processo", aberta pelo menu do quadro; ganha a separação; perde: foge do "nas configurações do quadro" do pedido e mexe no menu do quadro.
- **Escolhida**: 1.
- **Por quê**: o pedido diz "nas configurações do quadro" e pede os estados de erro por campo, de `503` e de sucesso, que só fazem sentido com a resposta à vista; a rota é um comando por vínculo (B7, B16 a B22 do relatório).
- **Fonte**: briefing; plano 03, seção "Painel" e passo 03.26; relatório da 03, B7, B14 e B22.

#### PA3: A chave do vínculo (`bindingKey`) de um vínculo novo

- **Questão**: a chave vai no caminho (`PUT .../bindings/{bindingKey}`), com o formato de B18 (minúsculas sem acento, números e hífens entre eles, até 64). Quem a escolhe?
- **Opções**: 1) o painel deriva do nome do processo (sem acento, minúsculas, o resto vira hífen) e acrescenta `-2`, `-3` quando já existe no quadro; ganha: a pessoa não vê dado técnico; perde: a chave não muda se o vínculo passar a outro processo (é só identidade). 2) campo de texto para a pessoa digitar; perde: dado técnico na tela e erro de formato evitável.
- **Escolhida**: 1, com `vinculo` quando o nome não deixa nenhuma letra ou número.
- **Por quê**: a chave é identidade estável do vínculo no quadro; o nome do processo dá uma chave legível no log e no evento (exemplo do esquema: `contract-review`).
- **Fonte**: relatório da 03, B18; `packages/contracts/examples/run.start-requested.v1/valid`.

#### PA4: De onde saem os marcos da versão escolhida

- **Questão**: a tela pede o destino de cada marco da versão; o painel lia os marcos do roteiro compilado (`planMilestones` de `shared/process/plan.ts`), que sai na 03.29.
- **Opções**: 1) ler o desenho da versão (`processes.readVersion`) e colher `data.milestone` de cada nó, inclusive dos canvases internos (`data.process`), sem seguir `data.called`: a mesma regra do `DocumentMilestones` do `board`, que confere os marcos na ativação; ganha nenhuma dependência do motor do navegador e o mesmo conjunto que o servidor aceita; perde: uma função pequena a mais no painel. 2) continuar com `readVersionPlan` e `planMilestones`; perde: a tela nova dependeria do que a 03.29 apaga.
- **Escolhida**: 1.
- **Fonte**: `apps/backend/board/src/main/java/dev/processplatform/board/adapters/out/rest/DocumentMilestones.java`; relatório da 03, B12; inventário, seção 4.2 (`milestones.ts`, `plan.ts`).

#### PA5: Os códigos de erro do vínculo no texto de tela

- **Questão**: `binding_invalid` (422), `process_unavailable` (503) e `column_in_use` (409, ao remover coluna usada por vínculo, 03.16) não estavam no `BOARD_ERROR_MESSAGES`; sem eles, a tela mostraria só "O servidor recusou os dados enviados".
- **Opções**: 1) acrescentar os três ao `board-errors.ts`, que já é o texto de tela de todo `code` do serviço `board`; ganha um lugar só; perde nada. 2) um arquivo de erros só do vínculo; perde: dois mapas para o mesmo serviço. 3) deixar o `column_in_use` de fora, por ser da remoção de coluna; perde: a pessoa que configura o vínculo pela tela nova não entenderia por que a coluna não sai.
- **Escolhida**: 1, com os três.
- **Por quê**: o `column_in_use` nasce do vínculo que esta tela cria; é uma linha no mapa que já existe.
- **Fonte**: `src/shared/api/board-errors.ts`; OpenAPI do `board` (`PUT .../bindings/{bindingKey}`: 422 e 503; relatório da 03, K12).

#### PA6: Pasta da configuração do vínculo e de onde vêm o quadro e o workspace

- **Questão**: a seção nova tem componentes, ganchos e funções puras; onde moram, e como a seção sabe o quadro e o workspace?
- **Opções de pasta**: 1) pasta nova `quadro/bindings/`, como `quadro/details/` (painel do cartão) e `quadro/toolbar/` (barra): uma pasta por parte da tela; ganha a colocalização (skill `skill-react-component-structure`, "colocalize primeiro"); perde nada. 2) espalhar em `quadro/dialogs/` e `quadro/model/`: perde, porque `dialogs/` e `model/` já guardam a versão antiga (`start-bindings-field.tsx`, `start-bindings.ts`), que a 03.29 apaga, e os dois conjuntos ficariam misturados.
- **Opções do quadro e do workspace**: 1) `boardId` em `BoardSettings` (montado em `service-board-workspace.tsx` com o quadro ativo) e o workspace da sessão (`useOptionalSession()?.activeWorkspace?.id`, como `process-workspace.tsx`); na visão "Etapas", o `boardId` que o `KanbanBoardLayout` já recebe, passado ao `BoardViews`; ganha nenhum contexto novo. 2) `useRelationsScope()?.boardId`: perde, porque o contexto é das relações entre cartões.
- **Escolhidas**: pasta 1; quadro e workspace 1.
- **Fonte**: `src/app/(painel)/quadro/details/`, `toolbar/`; `kanban-board-layout.tsx` (prop `boardId`); `relations-scope.tsx`; `processos/process-workspace.tsx:253`.

#### PA7: Quem pode ativar o vínculo na tela

- **Questão**: a ativação exige `boards:update` no `board`; a janela "Configurar quadro" hoje não esconde nada por permissão (o servidor recusa com 403).
- **Opções**: 1) sem barreira na tela, como o resto da janela; o 403 vira a mensagem "Você não tem permissão para fazer isso neste espaço."; ganha a janela coerente; perde: quem não pode vê o botão. 2) esconder "Vincular processo" e "Alterar" de quem não tem `boards:update`; ganha a tela mais limpa; perde a coerência com o resto da janela, que grava nome, prefixo e regras com a mesma permissão sem esconder nada.
- **Escolhida**: 1. O plano pede, para o 03.26, os estados carregando, sem versões, erro por campo e sucesso; a cobertura de "quem tem e quem não tem" é do 03.28 (tarefas e execuções).
- **Fonte**: plano 03, tabela de rotas (`PUT .../bindings/{bindingKey}`: `boards:update`) e passos 03.26 e 03.28; `dialogs/board-settings-dialog.tsx`.

#### PA8: O que sai da janela "Configurar quadro" e como a seção nova entra nela

- **Questão**: "a tela deixa de gravar o vínculo nos campos de transição do quadro". O `BoardFormDialog` guardava `startBindings` no estado e o `BoardSettingsDialog` os mandava ao `configure`, que vira a intenção `legacy-bindings`.
- **Opções**: 1) tirar `startBindings` e `cardTypes` do `BoardFormDialog` e do `BoardFormValues`, e o `BoardSettingsDialog` deixa de mandar `startBindings` (o `bindingsPart` do `service-board-configure.ts` passa a não gerar nada, sem mudar); a seção nova entra como filha do `BoardFormDialog`, fora do `<form>` dele (o formulário do vínculo não pode ficar dentro de outro); ganha: nenhuma gravação nos campos de transição pela janela e nenhum arquivo do motor apagado; perde: o caminho `legacy-bindings` fica sem quem o chame até a 03.29. 2) apagar já o `bindingsPart`, a intenção `legacy-bindings` e os componentes antigos; perde: contra o briefing ("não apague o motor do navegador; liste para o 03.29").
- **Escolhida**: 1.
- **Fonte**: briefing; inventário, seção 4.2 (`board-settings-dialog.tsx`, `start-bindings-field.tsx`, `new-binding-form.tsx`, `binding-guards.tsx`, `binding-milestones.tsx` mudam no 03.26); `store/board-intents.ts:239`, `service-board-configure.ts:81`.

#### PA9: Os falsos padrão dos testes de tela do quadro

- **Questão**: a janela "Configurar quadro" agora lê os vínculos e o catálogo de processos ao abrir; os kits `service-screen-test-kit.tsx` e `board-workspace-api-test-kit.tsx` montavam a `PanelApi` com `processes: {}`, e dois specs existentes abrem a janela (`kanban-rules.spec.tsx`, `board-workspace-api-boards.spec.tsx`).
- **Opções**: 1) os kits passam a usar, por padrão, `fakeProcessApi()` (vazio), `fakeBindingApi()` e `fakeTaskApi()`, e o teste que precisa de outro passa o dele; ganha os specs existentes sem mudança; perde: a tela que lia processos sem precisar agora lê um falso vazio. 2) a seção só ler o catálogo quando a pessoa pede um vínculo novo; perde: o vínculo em uso precisa do nome do processo para a lista.
- **Escolhida**: 1.
- **Fonte**: `src/app/(painel)/quadro/service-screen-test-kit.tsx` e `board-workspace-api-test-kit.tsx`; `src/shared/api/process-api-fake.ts` (`fakeProcessApi`).

#### PA10: Onde moram a decisão da tarefa e a leitura das tarefas abertas

- **Questão**: a tela "Tarefas" (`processos`) e a visão "Etapas" (`quadro`) leem `GET .../tasks` e decidem por `POST .../tasks/{taskId}/decisions`; `quadro` e `processos` não se importam.
- **Opções**: 1) a leitura paginada (`use-open-tasks.ts`), a janela de decisão (`task-decision-dialog.tsx`, `use-task-decision.ts`, `task-field-input.tsx`), o nome do tipo da etapa (`task-kind-text.ts`) e o endereço do cartão (`card-link.ts`) em `src/shared/process`, que é onde mora o que os dois dividem; ganha: um código para as duas telas e para a seção do cartão do 03.27; perde: `shared/process` ganha componentes de tela. 2) cada tela com a própria cópia; perde: duas cópias da mesma regra de decisão. 3) promover o `useReadPages` do quadro para `shared/hooks` e usá-lo nas tarefas; ganha uma leitura paginada só; perde: mexe em 5 arquivos do quadro fora do pedido (fica como achado).
- **Escolhida**: 1.
- **Por quê**: `AGENTS.md` do backoffice: "O que os dois dividem mora em `src/shared/process`"; rule `file-organization` (dois consumidores em pastas diferentes sobem para `shared`); `shared/process/run-data-list.tsx` já é componente de tela ali.
- **Fonte**: `apps/frontend/backoffice/AGENTS.md`, seção "Estrutura"; `.agents/rules/file-organization.md`.

#### PA11: Onde a decisão acontece nesta parte

- **Questão**: o pedido diz "ações de decidir com `tasks:complete`" no 03.28; hoje a visão "Etapas" só abre o cartão, e a seção de processo do cartão (03.27) ainda usa o motor do navegador.
- **Opções**: 1) botão "Decidir" em cada linha da tela "Tarefas" e da visão "Etapas", abrindo a mesma janela de decisão; a visão "Etapas" continua abrindo o cartão pelo título; ganha: a tarefa do backend é decidível já nesta parte, pelas duas listas; perde: até o 03.27, o cartão aberto ainda mostra a seção antiga. 2) decidir só na tela "Tarefas"; perde: a visão "Etapas" do quadro fica só de leitura até o 03.27.
- **Escolhida**: 1.
- **Fonte**: plano 03, passo 03.28 ("ações com ... `tasks:complete`"); rule `frontend-delivery` (o recurso operável pela tela).

#### PA12: O filtro manual da tela "Tarefas" e as colunas que somem

- **Questão**: "o filtro manual continua até a 04", mas o filtro de hoje é por papel, responsável do cartão e atrasadas, e a tarefa do `task` não traz papel nem prazo (T5 do relatório); o responsável é do cartão.
- **Opções**: 1) o filtro passa a ser por quadro, no servidor (`boardId`, que a rota aceita), guardado no navegador numa chave nova (`...:filtro:v2`); as colunas "Papel" e "Prazo" e o selo "Atrasada" saem, por falta de dado; ganha: filtro exato com paginação; perde: os filtros por papel, responsável e atraso até a 04. 2) manter papel e atraso com valores vazios; perde: filtro que nunca acha nada. 3) filtrar por responsável no navegador, lendo cada cartão; perde: o filtro valeria só para as páginas já lidas.
- **Escolhida**: 1. **Lacuna para o mantenedor**: o papel e o prazo da tarefa entram com a 04 (atribuição por papel, prazo e expiração); até lá, nenhuma das duas telas mostra papel nem atraso.
- **Fonte**: plano 03, seção "Painel" (filtro manual até a 04) e "Fora de escopo" (04); relatório da 03, T5; OpenAPI do `task` (`TaskResponse` sem papel nem prazo).

#### PA13: Os nomes que a tela "Tarefas" mostra (cartão, quadro, processo)

- **Questão**: a tarefa traz só ids (`cardId`, `boardId`, `processId`); a tabela antiga mostrava o código e o título do cartão com o link, o nome do quadro e o do processo.
- **Opções**: 1) ler à parte, sem bloquear a lista: os quadros por `board.listBoards` (todas as páginas, até 20), o catálogo por `useProcessCatalog` e cada cartão citado por `cards.viewCard`, no máximo 20 por página de tarefas; o que não puder ser lido (sem permissão, removido) fica sem nome ("Cartão indisponível", "—", "Processo"); ganha a tabela legível sem rota nova; perde: até 20 leituras de cartão por página. 2) composição no BFF (rule `services-bff`, "composição"); ganha uma chamada só; perde: o BFF não é deste agente e o plano não pede a rota. 3) mostrar só os ids; perde: a tela não diz de que cartão é a tarefa.
- **Escolhida**: 1. **Achado para quem orquestra**: a composição no BFF (tarefa com o título do cartão e o nome do quadro e do processo) tiraria essas leituras do navegador; fica para decidir com a 04 (caixa da pessoa).
- **Fonte**: OpenAPI do `task` (`TaskResponse`); rule `services-bff`; `use-boards-reading.ts` (a tela antiga lia todos os quadros e cartões).

#### PA14: A visão "Etapas" para quem não tem `tasks:read`

- **Opções**: 1) a visão continua no seletor e, sem a permissão, explica "Ver as etapas pede a permissão de ver tarefas neste espaço." sem chamar a API; ganha: nada muda na barra do quadro; perde: um botão que leva a uma mensagem. 2) esconder o botão "Etapas" da barra; perde: mexe na barra (`toolbar/`) e na preferência de visão gravada, fora do pedido.
- **Escolhida**: 1.
- **Fonte**: plano 03, passo 03.28 (testes de quem tem e quem não tem cada permissão).

#### PA15: Quando as listas de tarefas releem

- **Escolhida**: a primeira página ao montar; a releitura silenciosa ao voltar para a aba (`useReloadOnFocus`, já usado pelas telas de processos) e depois de cada decisão; a página seguinte pelo botão "Carregar mais". A releitura silenciosa que falha mantém o que está na tela.
- **Opções**: 1) a acima; 2) consulta periódica; perde: tempo real é da 08 ("a tela relê ao voltar para a aba e após cada comando").
- **Fonte**: plano 03, "Fora de escopo" (08); `src/shared/hooks/use-reload-on-focus.ts`.

#### PA16: O que a janela de decisão confere antes de enviar

- **Opções**: 1) confere no navegador os campos obrigatórios e o formato pelo `validateValues` de `shared/process/fields.ts` (que fica, inventário 4.3), exige o caminho na escolha (um, ou vários na decisão inclusiva) e a exceção no "acionar"; o motivo do `400 invalid_input` do serviço (já em PT-BR, como "Preencha o campo Valor.") aparece junto do texto da tela; ganha o erro antes da ida ao servidor e a mesma regra do `TaskForm` do `task-core`; perde: a regra de campo obrigatório escrita nos dois lados (o servidor continua sendo quem decide). 2) mandar direto e mostrar só a recusa; perde: ida e volta para o que a tela já sabe.
- **Escolhida**: 1, com a chave da intenção mantida entre as tentativas do mesmo formulário (`Idempotency-Key`) e trocada quando ele muda.
- **Fonte**: `apps/backend/task/core/.../TaskForm.java` (`check`, `missingField`); relatório da 03, T1 e T20; `src/shared/process/fields.ts`.

#### PA17: Testes existentes que mudaram, e por quê

- `layout/nav.spec.ts` e `layout/nav-routes.spec.ts`: dois testes diziam que "Tarefas" aparece sem permissão; a regra mudou de propósito (plano 03, passo 03.28: item "Tarefas" com `tasks:read`). Os testes passaram a conferir quem tem e quem não tem `tasks:read`; o exemplo de "rota de item sem permissão" passou a ser `/processos/execucao`, que continua sem permissão até a parte do `run`.
- `quadro/kanban-steps.spec.tsx`, `quadro/pending-steps-view.spec.tsx`, `quadro/pending-steps-table.spec.tsx` e `processos/tarefas/task-inbox.spec.tsx`: reescritos, porque a fonte das telas mudou (motor do navegador para o serviço `task`, relatório L2) e o papel, o prazo e o atraso não existem mais nelas (P12).
- `quadro/kanban-archive-focus.spec.tsx`: o teste "na visão Etapas, leva o foco ao botão da visão" passou a semear a tarefa no falso do `task` e a dar `tasks:read` à sessão; o comportamento conferido (foco depois de arquivar) não mudou.
- Kits: `processos/service-test-kit.tsx`, `quadro/service-screen-test-kit.tsx`, `quadro/board-workspace-api-test-kit.tsx`, `quadro/board-screen-test-kit.tsx` (opção `tasks`) e `shared/process/process-providers-test-kit.tsx` (P1 e P9).

#### PA18: Como validar sem o target `typecheck`

- **Questão**: o briefing pede o `typecheck` do projeto; `pnpm nx run backoffice:typecheck` responde `Cannot find target "typecheck" for project "backoffice"` (o `AGENTS.md` do backoffice diz que o `next build` faz a checagem).
- **Opções**: 1) `pnpm exec tsc --noEmit -p apps/frontend/backoffice/tsconfig.spec.json` pela trava e pelo `heavy-run` (fontes e specs, sem build); ganha a checagem de tipos sem o `next build`; perde: não é o alvo do Nx. 2) `pnpm nx run backoffice:build`; perde: build inteiro do Next, mais pesado e com o `.next` de saída.
- **Escolhida**: 1.
- **Fonte**: saída do `nx run backoffice:typecheck`; `apps/frontend/backoffice/AGENTS.md`, "Testes".

#### PA19: Documentação

- **Questão**: o `AGENTS.md` do backoffice diz que só o "Quadro" declara permissão e lista como contratos só o OpenAPI do `board` e do `process`; o guia `docs/guides/backoffice-api.md` e o e2e também descrevem o estado antigo.
- **Opções**: 1) não mexer agora e listar para o 03.29, que o plano encarrega de atualizar o `AGENTS.md` do backoffice e os guias; ganha um texto só, escrito com a retirada do motor; perde: o `AGENTS.md` fica atrás do código até lá. 2) atualizar já a linha das permissões e a dos contratos; perde: o 03.29 reescreve as mesmas seções.
- **Escolhida**: 1 (`docs/` também está fora dos arquivos deste agente).
- **Fonte**: plano 03, passo 03.29 ("atualizar `apps/frontend/backoffice/AGENTS.md`, o status dos ADRs 0017 e 0019 e os guias").

#### Resoluções do orquestrador sobre o retorno da primeira parte do painel

Registradas em 11/12/2026, 01:43, logo depois da leitura do retorno.

- **Os 4 tipos de nó no `task`**: o `task-core` e o OpenAPI do `task` conhecem só 6 tipos; com a correção do D5, o `task.dispatched.v1` aceita mais 4 (`automated-task`, `send-message`, `timer`, `wait-event`). Opções: 1) entram no `task-core` e no OpenAPI do `task` no 03.13d (que já mexe no `task`), com teste; ganha a paridade da P07 sem tocar o agente em curso. 2) mandar agora ao agente do 03.13c: perde, por misturar escopos. Escolhida: 1; o 03.13d ganha o item.
- **Remover um vínculo**: o painel antigo removia; o `board` só tem `GET` e `PUT`. Opções: 1) passo novo 03.6b, depois do agente do 03.13c (dono dos arquivos do `board`): `DELETE .../boards/{boardId}/bindings/{bindingKey}` desativa o vínculo gravando uma versão inativa (o histórico de versões continua, e o cartão em execução segue a versão fixada), com a tela oferecendo "Remover"; ganha a paridade. 2) sem remoção até a 04: perde função que existe hoje, contra a D2. Escolhida: 1.
- **Filtros por papel, responsável e atraso na tela "Tarefas" e na visão "Etapas" (PA12)**: a tarefa do serviço não tem papel nem prazo até a 04 (atribuição por papel, prazo e expiração). Opções: 1) aceitar a lacuna até a 04, registrada como tal, com o filtro por quadro feito no serviço; ganha nada inventado no `task` antes da 04. 2) trazer papel e prazo para a tarefa agora: perde, porque é o escopo da 04 e mudaria o contrato duas vezes. Escolhida: 1.
- **Arquivos sem uso (para o 03.29)**: a lista do agente vai para o 03.29, junto das regras L4 e L5.
- **e2e**: os falsos das rotas de vínculo e de tarefas e as permissões `tasks:read` e `tasks:complete` na sessão padrão entram no 03.30.
- **`tsc --noEmit`**: o erro de `use-bff-session.spec.tsx` é anterior à entrega (arquivo que nenhum agente tocou); fica para a validação do lote confirmar que já existia na `main`.

### 03.13c e 03.22: escolhas da paridade do cartão filho e da retirada dos campos de transição, do retorno do agente

Origem: retorno do agente do 03.13c e do 03.22, lido em 11/12/2026, 01:43; retorno completo em `/tmp/claude-1000/s/543096109970/scratchpad/03-13c-22-retorno.md`. As escolhas M1 a M14 foram registradas pelo agente com a hora de cada uma e adotadas pelo orquestrador no momento da leitura, antes do passo seguinte. As resoluções do orquestrador vêm depois delas.

#### M1. Alcance da barreira na cópia para coluna protegida (03.13c, a) (11/12, 01:20)

- **Questão**: o K9 deixou como lacuna a cópia de cartão que cai numa coluna protegida; falta fixar quais cópias a guarda olha.
- **Opções**: (1) todas as cópias da árvore (a raiz e os descendentes), cada uma pelos vínculos em uso que valem para o tipo dela, na coluna onde ela nasce, com a mesma recusa da criação (`409 card_guarded_column`, `allowedActions` `["start_run"]`); ganha a paridade do `guardRefusal` do painel, que recusa todo cartão novo que aparece numa coluna protegida (a cópia nasce na coluna do original, e os descendentes também); perde uma `Query` dos vínculos em toda cópia. (2) só a cópia da raiz: perde a paridade nos descendentes copiados junto.
- **Escolhida**: 1. A cópia nunca leva reserva nem elo de delegação (`CardCopying` monta o cartão sem os dois), então nenhuma cópia fica isenta.
- **Fonte**: `apps/frontend/backoffice/src/app/(painel)/quadro/model/lane-guard.ts` (`guardRefusal`: todo cartão que entrou numa coluna, menos o restaurado e o que executa etapa); `CardCopying.copy`; `ColumnGuard.requireBirth`; relatório da 03, K9.

#### M2. Barreira do filho cuja etapa ainda pede dados (03.13c, b) (11/12, 01:20)

- **Questão**: onde a barreira roda, o que ela lê e como recusa.
- **Opções**: (1) no `MoveCard` (movimento de pessoa), antes do movimento, só para o cartão com elo de delegação que entra na coluna de conclusão: o `board` consulta a tarefa no `task` (porta `Tasks`, com o `Bearer` de quem pede) e, com a tarefa aberta ou bloqueada que pede escolha (`resolution` `choose`) ou tem campo obrigatório, recusa com `409 card_blocked`, a mensagem do painel e sem depender das regras do quadro (o `stepRefusal` do painel vale sempre, antes das barreiras das regras); a tarefa que não existe mais (`404`) deixa mover; `403` do `task` é `403 forbidden`; outra falha é `503 task_unavailable`, sem efeito; ganha a paridade do `done-guard.ts` sem consulta em movimento nenhum além desse. (2) Também nos movimentos de política (pai que acompanha os filhos, fim do processo, marco): perde, porque a política não tem a credencial de uma pessoa, e o ADR 0040 só abre a consulta do `board` ao `task` com a credencial de quem pede; fica como lacuna menor (o filho delegado raramente é pai ou dono de execução). (3) Guardar no elo do filho, na delegação, se a etapa pede dados, e decidir sem consulta: ganha nenhuma chamada no movimento; perde, porque duplica no `board` o formulário da tarefa, que é do `task`.
- **Escolhida**: 1. O que a etapa pede vem da resposta do `GET .../tasks/{taskId}` (`resolution` e `fields[].required`, já no OpenAPI do `task`); a regra (`choose` ou campo obrigatório) fica no núcleo do `board` (`ProcessTask.needsInput`), como o `needsInput` do painel.
- **Fonte**: `done-guard.ts` (`stepRefusal`, aplicado antes de `entryRefusal`); `delegated-step.ts` (`needsInput`); `apps/backend/task/openapi/openapi.yaml` e `TaskResponse.java` (`resolution`, `StepField.required`); ADR 0040 ("Consultas sem ciclo"); relatório da 03, K3 e K16.

#### M3. Quando o movimento do filho pede a conclusão da tarefa (03.13c, c) (11/12, 01:20)

- **Opções**: (1) só com a tarefa aberta (`open`) que não pede dados; a bloqueada pela pausa, a decidida, a superada e a fechada deixam o filho entrar na conclusão sem pedido; ganha uma mensagem só quando o `task` pode aplicá-la, como o painel, cujo motor recusa a conclusão com a execução pausada e o cartão entra mesmo assim; perde: a tarefa bloqueada continua aberta depois da retomada, com o filho já na conclusão (a pessoa decide pela tela da tarefa). (2) Também com a tarefa bloqueada: o `task-consumer` recusaria com `run_paused` e a mensagem seria descartada; perde uma mensagem inútil, com o mesmo efeito.
- **Escolhida**: 1.
- **Fonte**: `reactions.ts` (`completedRun`: `advance` com a execução pausada devolve `ok: false`, e a reação não muda nada); `HumanTask.decide` do `task-core` (`run_paused` na bloqueada).

#### M4. Permissão para o filho concluir a etapa (03.13c, c) (11/12, 01:20)

- **Questão**: o movimento pede `boards:update`; levar o filho à conclusão passa a decidir a tarefa, o que a rota do `task` só deixa com `tasks:complete`. O `task-consumer` não consulta o `access` (não tem a credencial da pessoa).
- **Opções**: (1) o `board` confere `tasks:complete` de quem move, só quando o movimento vai pedir a conclusão; sem ela, `403 forbidden`, sem movimento; ganha nenhum caminho para decidir tarefa sem a permissão, e a mensagem diz o porquê. (2) mover sem pedir a conclusão quando falta a permissão: perde, porque a pessoa vê o filho concluído e a etapa continua aberta, sem aviso. (3) não conferir: perde, porque abre um atalho para decidir a tarefa só com `boards:update`.
- **Escolhida**: 1, com a permissão que o `BoardPermission` já tem (`COMPLETE_TASKS`, da delegação).
- **Fonte**: rule `security` da raiz ("Autorização de verdade é do servidor, a cada uso"); `DelegateTask` (pede `boards:update` e `tasks:complete`); plano 03, tabela de rotas (`POST .../tasks/{taskId}/decisions` com `tasks:complete`).

#### M5. Forma do `task.completion-requested.v1` (03.13c, c) (11/12, 01:20)

- **Opções**: (1) fato do cartão filho (`aggregateId` = filho, `aggregateVersion` = revisão depois do movimento), com o autor no `actor` do envelope (a pessoa que moveu), e o corpo `taskId`, `runId`, `cardId` (o filho) e `cardTitle`, todos obrigatórios; ganha o caminho único de gravação (o fato entra no movimento, como o `RunStartRequested`) e o título para a nota da decisão ("Concluída pelo cartão filho ...", como o painel); perde nada. (2) Sem o título, com uma nota genérica: perde o que o histórico da tarefa mostra no painel hoje. (3) A nota pronta no corpo: perde, porque o texto da decisão passaria a ser escrito pelo `board`.
- **Escolhida**: 1. O `runId` vem do elo do filho e deixa o `task` conferir que a tarefa é daquela execução.
- **Fonte**: `reactions.ts` (`note: Concluída pelo card filho ${child.title}.`); `CardFact.RunStartRequested`; esquema `run.start-requested.v1` (comando do `board`, com `actor` = pessoa); README do `contracts` ("Evolução", "Estrutura").

#### M6. Como o `task-consumer` aplica a decisão (03.13c, c) (11/12, 01:20)

- **Questão**: o pedido diz "aplica a decisão `complete` pelo `DecideTask`", mas o `DecideTask` começa por `grants.in(workspace)`, a porta que consulta o `access` com o token da pessoa (ADR 0033), e o consumidor não tem token.
- **Opções**: (1) caso de uso novo no `task-core`, `CompleteDelegatedTask`, com a mesma regra de domínio (`HumanTask.decide` com a ação `complete`, pela nova `HumanTask.completeForChild`) e o mesmo caminho de gravação (`TaskLookup`, `TaskWrites`, `Tasks.save`, com o `task.decided.v1` na mesma transação), em nome da pessoa do `actor` da mensagem, sem consultar o `access` (o `board` conferiu o `tasks:complete`, M4); ganha um caso de uso por intenção e nenhuma permissão fabricada; perde a leitura literal do pedido. (2) Usar o próprio `DecideTask` com um adaptador da porta `Grants` no consumidor que devolve, para a pessoa da mensagem, a permissão `tasks:complete`: ganha a leitura literal; perde, porque a porta passaria a ter um adaptador que inventa permissões, e o `DecideTask` seria montado por mensagem dentro do adaptador. (3) Mudar o `DecideTask` para aceitar permissões opcionais: perde, porque mistura duas formas de autorizar no mesmo caso de uso.
- **Escolhida**: 1. O autor da decisão é a pessoa (`decidedBy`), como no painel, e o recibo é por essa pessoa, com o `eventId` como chave.
- **Fonte**: `DecideTask.java` e `Grants.java` do `task-core`; rule `services-java` ("um caso de uso por classe"); relatório da 03, T6.

#### M7. O que o `task-consumer` faz com cada estado da tarefa pedida (03.13c, c) (11/12, 01:20)

- **Opções e escolhida**: tarefa aberta: decide (`complete`, a nota com o título do filho), grava o `task.decided.v1`. Tarefa que já não está aberta (decidida, superada, fechada, ou bloqueada pela pausa entre a leitura do `board` e a mensagem): nada muda, e a mensagem é confirmada, com uma linha `INFO` do estado; a alternativa de devolvê-la à fila só a levaria à DLQ depois de 5 entregas sem efeito. Tarefa de outra execução (o `runId` do corpo não é o da tarefa): nada muda, pelo mesmo motivo. Tarefa que não existe, ou etapa que recusa `complete` (escolha ou campo obrigatório: o `board` não deveria ter pedido, M2): falha da mensagem, que volta à fila e vai para a DLQ, porque é divergência de contrato a investigar (T7).
- **Fonte**: relatório da 03, T7; `ApplyDecisionRejection` (tarefa ausente falha); `HumanTask.decide` (`form.check`).

#### M8. O elo do filho desfeito depois da decisão (03.13c, d) (11/12, 01:20)

- **Opções**: (1) no `FinishDelegatedCard`, para toda decisão (`complete`, `choose` e `raise`): o filho perde o elo com um fato interno novo, `StepReleased` (`card.step-released.v1`, com a tarefa, a execução e a ação), gravado na mesma transação do movimento para a conclusão quando ele acontece, ou sozinho quando a ação é `raise`, o filho já está na conclusão, o quadro não tem coluna de conclusão ou o movimento é recusado (como o `CloseCardRun` grava a liberação sozinha); ganha a paridade do `syncStepLinks` do painel (a ficha que sai da etapa desfaz o elo, inclusive pela exceção) e um registro no histórico do filho; perde uma gravação a mais na exceção acionada. (2) Só em `complete` e `choose`: perde a paridade na exceção. (3) Sem fato: impossível, porque a `Change` sem fato não grava (`Change.isEmpty`).
- **Escolhida**: 1. A mensagem repetida acha o filho já sem o elo e não faz nada (o índice da tarefa aponta para um filho que não segura mais o elo).
- **Fonte**: `step-links.ts` (`holdsStep`, `syncedCard`); `CloseCardRun` (liberação sozinha quando o movimento é recusado); `Change` do `board-core`; relatório da 03, K7 (opção 3) e resoluções do `board` (segunda metade).

#### M9. Como conferir a compilação durante a escrita (01:15)

- **Opções**: (1) `javac` direto dos fontes de cada projeto, com os jars do cache do Gradle, fora da trava (poucos segundos e `-Xmx512m`, sem teste nem Gradle), e a rodada oficial pela trava e pelo `heavy-run` uma vez no fim de cada passo; ganha achar erro de compilação sem esperar a trava, que estava com o `nx deploy process` de outro agente; perde nada, porque não roda teste. (2) Só a rodada oficial: perde, porque um erro de compilação gastaria uma rodada pesada inteira.
- **Escolhida**: 1, com o script `/tmp/claude-1000/s/543096109970/scratchpad/m13c/javac-core.sh` (e os irmãos de cada projeto); testes só na rodada oficial, pela trava.
- **Fonte**: rule `agent-orchestration` (validação pesada pela trava, uma vez no fim); relatório da 03, K19 e B26.

#### M10. Formatação dos arquivos que editei no 03.13c (01:45)

- **Opções**: (1) `pnpm exec biome check --write` só nos Markdown e JSON que editei ou criei (READMEs do `board`, do `board-consumer`, do `task`, do `task-consumer` e do `contracts`, ADR 0040, o esquema e os exemplos novos) e o `spotlessApply` só dos projetos Java meus, pela trava e pelo `heavy-run`, antes da rodada oficial; ganha nenhum arquivo de outro agente tocado. (2) `pnpm format`: perde, porque formataria arquivos dos outros agentes.
- **Escolhida**: 1, como a K22. O `terraform fmt` só no `main.tf` do `data`.
- **Fonte**: relatório da 03, K22 e P22; rule `agent-orchestration`.

#### M11. Recriar a tabela do `board` no Floci depois da retirada (03.22) (01:50)

- **Questão**: o plano diz "pronto quando ... os dados locais foram recriados (beta)", e o pedido manda dizer se a tabela precisa ser recriada.
- **Fatos conferidos**: o `TableSchema.fromBean` do `dynamodb-enhanced` 2.54.13 ignora, ao ler, o atributo que o item tem e o mapeamento não conhece (`StaticImmutableTableSchema.mapToItem`, no jar de fontes do cache do Gradle: sem `attributeMapper` nem mapeador achatado, o atributo é pulado); o cartão é gravado inteiro (`Put`), então o `legacyProcess` e o `legacyStepOf` somem na próxima gravação de cada cartão; o quadro é gravado por `UpdateItem`, então o `legacyBindings` antigo fica no item, sem leitura; os fatos dos campos de transição nunca tiveram item de histórico (ADR 0037), e os da outbox expiram pelo TTL.
- **Opções**: (1) não recriar: o serviço lê os itens antigos sem erro, e os atributos que sobram não aparecem em lugar nenhum; ganha nenhum dado local perdido; perde: atributos mortos nos itens antigos. (2) recriar a tabela (destruir e aplicar de novo o `infra-local-data`, ou apagar os itens): ganha a tabela limpa; perde todos os quadros locais, é operação destrutiva em dado e passa pelo `prevent_destroy` da tabela, por isso pede a decisão do mantenedor.
- **Escolhida**: 1, sem recriar; fica a recomendação de recriar só se o mantenedor quiser o critério do plano ao pé da letra, depois do e2e e antes da conferência pela tela.
- **Fonte**: `dynamodb-enhanced-2.54.13-sources.jar`, `StaticImmutableTableSchema.java` (linhas 524 a 575); `CardActions` e `BoardConfigurationUpdate` da `board-persistence`; ADR 0037 ("Histórico"); rule `deletion-policy` global e rule `security` ("dado que sobrevive ao código é do Terraform, com `prevent_destroy`").

#### M12. Testes dos campos de transição (03.22) (01:50)

- **Opções**: (1) os testes que só cobrem os campos (`LegacyCommandsTest`, `LegacyFieldsTest`, `LegacyStateTest`, `LegacyItemsTest`, `LegacyResourceTest`) vão para a lixeira junto com o código, e os que citam os campos de passagem (`FactsTest`, `ApplyMilestoneTest`, `ErrorMapperTest`, `RawJsonTest`, `FlociActivityTest`, `CommandRecordsTest`, o teste de transporte do BFF) perdem só a parte dos campos; ganha nenhum teste de comportamento que não existe mais. (2) manter um teste que confere que as rotas antigas respondem `404`: perde, porque o contrato do BFF já confere a lista contra o OpenAPI, e a rota que não existe no Quarkus não tem comportamento próprio a fixar.
- **Escolhida**: 1. Não é teste apagado por falhar: o comportamento que eles descrevem sai do serviço, pelo 03.22.
- **Fonte**: plano 03, 03.22; `AGENTS.md` da raiz ("não altere um teste só para fazê-lo passar"); rule `testing-conventions` ("não apague teste que falha"); `board_routes_test.go` (`TestBoardRoutesSeguemOContratoDoBoard`).

#### Registro do passo 03.13c: validação (02:05)

- Rodada oficial, uma vez, pela trava e pelo `heavy-run`, `GRADLE_OPTS=-Dorg.gradle.daemon=false ./gradlew --no-daemon --max-workers=2 --continue -Pcoverage` com `test`, `jacocoTestCoverageVerification` e `spotlessCheck` de `:board-core`, `:board-persistence`, `:board`, `:board-consumer`, `:task-core`, `:task-persistence` e `:task-consumer`, mais `:board:quarkusBuild`: `BUILD SUCCESSFUL` em 1 min 54 s (log em `/tmp/claude-1000/s/543096109970/scratchpad/m13c/val1.log`).
- `contracts:validate`: `ok: 12 esquemas e 127 exemplos conferidos`. O primeiro `contracts:test` falhou em 2 testes do `check-contracts.spec.ts` que fixam a lista dos esquemas e a linha de resumo (`11 esquemas e 118 exemplos`); acertados para o esquema novo (não é teste ajustado para passar: a lista que ele descreve ganhou um esquema), e a segunda rodada passou: 22 testes.
- Terraform do `infra-local-data` (`NX_GRADLE_DISABLE=true`): `fmt` e `validate` ok; `test` ok (7, 2, 7, 9 e 9 testes dos módulos); `plan` revisado: 2 a criar (a regra `task.completion-requested.v1` do barramento e o alvo dela na `task-inbox`) e 1 a mudar no lugar (a policy da `task-inbox`, com o ARN da regra nova), nada destruído; `apply`: `2 added, 1 changed, 0 destroyed`.

| Projeto (03.13c)    | Resultado                                                                                     |
| ------------------- | --------------------------------------------------------------------------------------------- |
| `board-core`        | 820 testes, 0 falhas, 0 erros, 0 ignorados; linhas 99.7% (4962/4978), ramos 97.8% (1499/1533) |
| `board-persistence` | 181 testes, 0 falhas, 0 erros, 0 ignorados; linhas 98.6% (1886/1913), ramos 97.3% (286/294)   |
| `board`             | 313 testes, 0 falhas, 0 erros, 0 ignorados; linhas 99.4% (1254/1261), ramos 94.8% (184/194)   |
| `board-consumer`    | 26 testes, 0 falhas, 0 erros, 0 ignorados; linhas 97.7% (215/220), ramos 93.8% (75/80)        |
| `task-core`         | 63 testes, 0 falhas, 0 erros, 0 ignorados; linhas 100.0% (559/559), ramos 100.0% (135/135)    |
| `task-persistence`  | 52 testes, 0 falhas, 0 erros, 0 ignorados; linhas 100.0% (375/375), ramos 98.4% (62/63)       |
| `task-consumer`     | 25 testes, 0 falhas, 0 erros, 0 ignorados; linhas 95.9% (208/217), ramos 94.1% (48/51)        |

#### M13. O teto da resposta do `board` no BFF depois da retirada (03.22) (02:25)

- **Questão**: o `boardMaxReplyBytes` (5 MiB) tinha como motivo escrito a página de cartões com os campos de transição (até 128 KB por cartão).
- **Opções**: (1) manter o valor e reescrever o `WHY` (a página de cartões é a maior resposta; o teto fica abaixo dos 6 MB da Lambda); ganha nenhuma mudança de comportamento no BFF; perde nada. (2) baixar o teto: perde, porque seria uma mudança de comportamento sem medida e fora do pedido.
- **Escolhida**: 1. O teto do pedido (1 MiB) também fica, porque o maior pedido legítimo continua sendo o anexo em base64.
- **Fonte**: `apps/backend/backoffice-bff/cmd/backoffice-bff/board_routes.go` (`boardMaxRequestBytes`, `boardMaxReplyBytes`); rule `performance` da raiz ("meça antes de otimizar").

#### M14. A falha do teste de contrato do `run` no BFF (03.22) (02:45)

- **Fato**: o `pnpm nx run backoffice-bff:test` falhou só em `TestRunRoutesSeguemOContratoDoRun`: as 6 rotas do `run` da lista do BFF (`GET .../runs/{runId}`, `.../timeline`, `cancellations`, `pauses`, `resumptions` e `GET .../cards/{cardId}/runs`) não estão no `apps/backend/run/openapi/openapi.yaml`, que ainda é o da rota mínima (1,1 KB, de 09/12). Nada disso está nos meus arquivos nem mudou com eles; os testes do `board` no BFF passam (`go test -run TestBoard`, pela trava: `ok`).
- **Opções**: (1) relatar e não mexer: o OpenAPI do `run` é do agente do `run`, que o regenera no `quarkusBuild` dele; ganha nenhum arquivo de outro agente tocado. (2) tirar as rotas da lista do BFF: perde, porque desfaria o 03.25 e as rotas voltam quando o `run` gerar o contrato.
- **Escolhida**: 1. É falha que já existia antes da minha alteração, a ser conferida de novo pelo orquestrador depois do agente do `run`.
- **Fonte**: `/tmp/claude-1000/s/543096109970/scratchpad/m13c/bff-test.log`; `apps/backend/backoffice-bff/cmd/backoffice-bff/run_routes_test.go`; `apps/backend/run/openapi/openapi.yaml`; rule `agent-orchestration` (cada agente só nos próprios arquivos).

#### Resoluções do orquestrador sobre o retorno do 03.13c e do 03.22

Registradas em 11/12/2026, 01:47, logo depois da leitura do retorno.

- **ADR 0037 e README do `contracts` (pendência 1 e achado)**: o catálogo do cartão ganhou `TaskCompletionRequested` e `StepReleased`, e as "Regras do quadro" ganharam o cartão filho de etapa delegada (barreira, permissão, pedido de conclusão, elo desfeito) e a guarda na cópia; o README do `contracts` deixou de dizer que nenhuma mensagem é publicada. Feito.
- **Dados locais (M11)**: opções: 1) não recriar a tabela do `board`; o cliente do DynamoDB ignora o atributo que não conhece, os campos somem na próxima gravação de cada item, e o critério do 03.22 passa a ser "o OpenAPI do `board` não os tem, e o código não os lê nem grava"; ganha os dados locais preservados. 2) recriar a tabela: perde os dados locais e passa pelo `prevent_destroy`, sem ganho de correção. Escolhida: 1; o texto do 03.22 foi ajustado.
- **Lacunas que ficam (M2, M3)**: o elo do filho quando a execução acaba sem decidir a tarefa e o filho levado à conclusão com a execução pausada entram no 03.6b (o `board` desfaz os elos dos filhos da execução ao consumir o `run.closed.v1`; o movimento do filho para a conclusão com a tarefa bloqueada pela pausa recebe `409 run_paused`). A barreira da etapa só no movimento de pessoa (as políticas não têm credencial para consultar o `task`) fica como lacuna aceita: nenhuma política do quadro leva um filho delegado à conclusão sozinha.
- **Nomes das mensagens do 03.13d** (escolhidos agora, para os dois agentes usarem os mesmos): o `run.decision-rejected.v1` ganha o motivo `invalid_decision` e o campo opcional `message`; mensagem nova `task.withdrawn.v1` (origem `run`, para a `task-inbox`), com `taskId`, `runId`, `activationId` e `reason` (`interrupted` para a etapa fechada por exceção interruptiva ou por prazo, `path_ended` para a fechada pelo fim de um caminho), e a tarefa fica superada.
- **Divisão do resto**: o lado do `run` do 03.13d (o veredito `invalid_decision`, a gravação do `task.withdrawn.v1` quando uma ativação fecha sem decisão da pessoa e o motivo da recusa do marco na projeção) vai, por mensagem, ao agente da segunda parte do `run`, dono do `run` agora; o lado do `task`, do `contracts` e do Terraform de dados do 03.13d e o 03.6b vão a um agente novo, dono do `board`, do `task`, do `contracts` e do Terraform de dados.
- **Achados para o Escoteiro do fechamento**: comentários de classe longos do `MoveCard`, do `DoneEntry` e do `CardDelegating` (anteriores à entrega); o teto de resposta do `board` no BFF (5 MiB), dimensionado para os campos de transição.

### Terceira interrupção pelo limite de uso

- **Fato**: o limite de uso da API parou os dois agentes em curso (segunda parte do `run`; 03.6b com o lado do `task` do 03.13d) por volta das 02:25 de 11/12/2026, com o trabalho gravado e os retornos parciais no scratchpad; o limite voltou às 06:00.
- **Escolhida**: a mesma das interrupções anteriores, retomar os mesmos agentes por mensagem (11/12/2026, 07:08), depois de parar duas escritas de arquivo do agente do `run` que ficaram em segundo plano sem processo vivo; o agente foi avisado para conferir se os arquivos delas ficaram inteiros.

### 03.18 a 03.21, R20 e o lado do `run` do 03.13d: escolhas da segunda parte do `run`, do retorno do agente

Origem: retorno do agente do `run` (segunda parte), lido em 11/12/2026, 07:08; retorno completo em `/tmp/claude-1000/s/543096109970/scratchpad/03-run-b-retorno.md`. As escolhas S1 a S21 foram adotadas pelo orquestrador no momento da leitura, antes do passo seguinte; a recomendação de cada uma é do agente (as horas de S2 a S19 foram retiradas pelo próprio agente, porque eram estimadas). As resoluções do orquestrador vêm depois delas.

#### S1. Cópia de segurança antes de editar o que não está no git (11/12, 01:37)

- **Questão**: boa parte da minha lista está fora do git (`??` e `A`), e a rule global `deletion-policy` pede cópia antes de modificar conteúdo não versionado.
- **Opções**: 1) copiar de uma vez os 206 arquivos não versionados da minha lista e o diff dos versionados (com e sem `git add`), antes da primeira edição; ganha a cópia completa, sem edição esquecida; perde nada. 2) copiar arquivo a arquivo antes de cada edição; perde, porque é fácil esquecer um (O14 e R1 do relatório).
- **Escolhida**: 1. Em `/tmp/claude-backups/20261211_013723/`: os 206 arquivos (lista em `/tmp/claude-1000/s/543096109970/scratchpad/runb-untracked.txt`), mais `tracked-uncommitted.diff` e `tracked-staged.diff`.
- **Fonte**: rule global `deletion-policy.md`; `git ls-files --others --exclude-standard`.

#### S2. 03.20: de onde o reconciliador parte para achar a divergência

- **Questão**: o plano diz "execuções sem estado terminal na projeção são conferidas na visibilidade do Temporal (por `workspaceId`)"; a agenda é de sistema, sem workspace (ADR 0029: "conferem o de cada execução que tocam"), e as chaves da tabela do `run` começam todas pelo workspace (ADR 0033), sem índice das execuções abertas de todos os workspaces.
- **Opções**:
  1. Partir da projeção: `Scan` do `gsi1` com filtro pelo ciclo de vida diferente de `closed`, e `describe` de cada execução aberta no Temporal. Ganha: o texto do plano ao pé da letra; acha também a projeção aberta sem workflow. Perde: o `Scan` lê todas as execuções de todos os workspaces a cada rodada (o `gsi1` não é esparso), um custo que cresce para sempre; um índice esparso das abertas mudaria o Terraform de dados, que não é meu.
  2. Partir do motor: a visibilidade do Temporal lista os `RunWorkflow` encerrados desde a última rodada (`ExecutionStatus != 'Running' AND CloseTime` na janela), cada um traz o `workspaceId` como atributo de busca, e o caso de uso lê a projeção daquele workspace pelo `runId`; aberta, aplica o que o `describe` do motor diz (encerrada, com a causa e o desfecho) e grava o `run.closed.v1`. Ganha: o custo acompanha só os workflows encerrados na janela; a conferência do workspace de cada execução é a leitura da projeção com o workspace dela (ADR 0029); nenhum recurso novo. Perde: a projeção aberta de uma execução que nunca chegou ao motor (o início na fila ou na DLQ) não é achada, e isso fica com a reentrega do início (03.24) e com a DLQ.
  3. Consultar a lista de workspaces no `access` e fazer uma `Query` do `gsi1` por workspace: perde, porque cria consulta do worker ao `access` com credencial de máquina e ainda cresce com o número de workspaces.
- **Escolhida**: 2. A divergência que o passo pede ("execução encerrada no motor e aberta na projeção") só nasce de um workflow encerrado sem a última atividade (terminado pela CLI, tempo esgotado, falha), e todo workflow encerrado passa pela visibilidade.
- **Fonte**: plano 03, 03.20; ADR 0029 ("agendas de sistema ... conferem o de cada execução que tocam"; "um workflow de reconciliação ... confere as execuções abertas na visibilidade do motor"); `infra/terraform/envs/local/data/main.tf` e `RunTable` (o `gsi1` por workspace); documentação do Temporal (Context7 `/temporalio/documentation`: filtros de lista com `ExecutionStatus`, `CloseTime`, `WorkflowType` e atributo próprio em SQL desde a 1.20); `javap` do `temporal-sdk` 1.42.0 (`WorkflowClient.listExecutions(String)`, `WorkflowExecutionMetadata.getTypedSearchAttributes`).

#### S3. 03.20: a janela de cada rodada do reconciliador

- **Opções**: 1) janela fixa (por exemplo, as últimas 24 h) a cada rodada: ganha simplicidade; perde, porque relê os mesmos encerrados a cada 5 min e esquece o que fechou antes da janela se o worker ficar fora mais do que ela. 2) marca d'água: cada rodada devolve até onde conferiu, e a seguinte lê o resultado da anterior (`Workflow.getLastCompletionResult`) e confere de lá até agora menos 1 min (folga para a visibilidade, que é eventual); sem resultado anterior (a primeira rodada, ou a agenda recriada), volta 24 h. Ganha: cada encerramento é conferido uma vez, e uma parada longa do worker é coberta, porque a marca só anda quando a rodada termina. Perde: a dependência do último resultado, documentado pelo Temporal para cron e passado pelas agendas às ações (a conferir na prova contra o Temporal local; sem ele, a rodada cai nas 24 h, que é a opção 1).
- **Escolhida**: 2.
- **Fonte**: Context7 `/temporalio/documentation` ("Get last completion result": `Workflow.getLastCompletionResult`, nulo sem execução anterior concluída); a mesma documentação (visibilidade eventual e `CloseTime` só nos encerrados).

#### S4. 03.20: quem cria a agenda

- **Opções**: 1) o próprio worker, na partida, cria a agenda `run-reconciler` se ela não existe e a atualiza se existe (intervalo, fila de tarefas e sobreposição `SKIP`); ganha: a agenda nasce e muda junto do código do workflow que ela dispara, sem passo de implantação a mais; perde: as réplicas disputam a criação na partida (a que perde recebe "já existe" e atualiza, sem efeito). 2) o bootstrap do `infra/local` (CLI do Temporal), como o namespace: perde, porque o `infra/local` não é meu, e a agenda dispara um tipo de workflow do worker, que precisa existir antes. 3) o Terraform: perde, porque não há provedor do Temporal no repositório.
- **Escolhida**: 1, com a agenda ligada por configuração (`RUN_RECONCILER_ENABLED`, padrão ligado), para a prova e os testes poderem desligá-la.
- **Fonte**: ADR 0029 ("disparado por uma agenda do próprio Temporal no worker"); Context7 `/temporalio/documentation` (`ScheduleClient.createSchedule`, `ScheduleHandle.update`, sobreposição `Skip`).

#### S5. 03.20: o que o caso de uso do reconciliador corrige

- **Opções**: 1) um caso de uso novo no `run-core`, `ReconcileRun`, que lê a projeção pelo workspace e pelo `runId` que o motor deu, pede o estado ao motor (`describe`, o método da porta que o C9 deixou para o reconciliador) e aplica só o encerramento (`reconcile` com o estado `Closed`), assinado pelo sistema, com uma chave determinística (`<runId>/reconciled`); pausa e retomada ficam com o workflow, que as projeta pela atividade. Ganha: a regra no núcleo, testável com os fakes, e nenhuma corrida com a pausa que o workflow ainda vai projetar. 2) chamar o `ApplyEngineResult` direto do adaptador com o que a visibilidade traz: perde o desfecho do Fim (a visibilidade só dá o status; o desfecho vem do resultado do workflow, que o `describe` lê) e põe a leitura do motor fora do núcleo.
- **Escolhida**: 1.
- **Fonte**: relatório da 03, C8 e C9 do 03.7 ("o reconciliador pode passar o que o `describe` devolve direto ao mesmo caso de uso"; "o `describe` fica sem caso de uso, para o reconciliador"); `TemporalExecutionEngine.stateOf`.

#### S6. 03.21: onde mora a linha do tempo da execução e em que ordem ela sai

- **Questão**: a E19 pôs a linha do tempo numa rota do `run`, composta no painel com o histórico do cartão; a C11 do 03.7 fez cada mudança gerar um fato com autor e causa "para a linha do tempo da 03.21 ter de onde ler"; a P7 deixou a partição da execução livre para ela. A outbox guarda os fatos, mas com TTL de 7 dias.
- **Opções**:
  1. Ler a outbox: perde, porque o item some em 7 dias e é o registro da publicação, não da história.
  2. Um item por fato na partição da execução (`WS#<ws>#RUN#<runId>` / `TIMELINE#<revisão>#<posição>`, larguras fixas), gravado pelo `CommandRecords` na mesma transação da mudança, sem TTL, com o tipo, o autor, o instante, a correlação, a causa e o corpo do fato (o mesmo do `EventBodies`), como o histórico do cartão do `board` (`ActivityItem` na partição do cartão, gravado pelo `CommandRecords` dele). Ganha: a ordem exata dos fatos (revisão e posição, e não o instante, que se repete na mesma gravação), leitura forte numa `Query` da partição, nenhum índice novo, a mesma forma do histórico do cartão. Perde: dois itens por fato na transação (outbox e linha do tempo), o que baixa o teto de fatos por gravação de cerca de 98 para cerca de 49 (a `TransactWriteItems` aceita 100 ações).
  3. Um índice novo: perde, porque muda o Terraform de dados.
- **Ordem**: do mais recente ao mais antigo, como o histórico do cartão (`CardActivities`, `scanIndexForward(false)`), para o painel compor as duas listas página a página (E19). A alternativa, do mais antigo ao mais recente, é a ordem natural de leitura de uma execução, mas obrigaria o painel a ler tudo para juntar com o histórico do cartão.
- **Escolhida**: 2, do mais recente ao mais antigo, 20 por página, com o cursor opaco da `task-persistence` (`TaskListing`) e a resposta com os nomes do histórico do cartão (`items`, `eventId`, `type`, `occurredAt`, `actor`, `correlationId`, `causationId`, `body`). Execuções gravadas antes desta mudança não têm linha do tempo (dados locais, beta).
- **Fonte**: relatório da 03, E19, C11 e P7; `packages/board-persistence` (`ActivityItem`, `CommandRecords.activity`, `DynamoCardActivities`); `apps/backend/board/src/.../CardActivityResource.java` e `ActivityEntryResponse.java`; limite de 100 ações da `TransactWriteItems` (documentação do DynamoDB).

#### S7. 03.21: a forma das listas de execuções

- **Opções**: 1) um caso de uso `ListRuns` com o estado e o cartão opcionais, como o `ListTasks` do `task` (workspace ou quadro), e a porta `Runs.list(workspace, Listing)`; o cartão escolhe o `gsi2` (`<iniciadaEm>#<runId>`), a falta dele, o `gsi1` (`<ciclo de vida>#<iniciadaEm>#<runId>`), e o estado é o começo da chave do `gsi1`; o `Listing` recusa estado e cartão juntos, porque o `gsi2` não tem o ciclo de vida na chave e nenhuma rota pede os dois. Ganha: o padrão vivo do `task`, uma porta só. Perde: a regra "não os dois juntos" num construtor. 2) dois casos de uso e dois métodos na porta: perde, porque repete o mesmo caminho (permissão, página, cursor) para uma diferença de índice.
- **Ordem**: a do índice, como o `task`: no workspace, pelo ciclo de vida e, dentro dele, da iniciada há mais tempo para a mais nova; no cartão, da mais antiga para a mais nova. `state` vazio vale como ausente (T11); valor fora dos quatro ciclos de vida é `400 invalid_input`.
- **Escolhida**: 1, 20 por página.
- **Fonte**: `ListTasks`, `Tasks.Listing` e `TaskListing` do `task`; relatório da 03, P7, T3, T4 e T11; plano 03, rotas `GET .../runs?state=&cursor=` e `GET .../cards/{cardId}/runs`.

#### S8. 03.18 e 03.19: idempotência das rotas de intervenção

- **Opções**: 1) como o `task` (T1 e T2) e o `board`: `Idempotency-Key` obrigatória; antes do caso de uso, o recibo da pessoa na execução (`Commands` com `IncomingRequest`, `RequestCapture` e `BodyCapture`): o mesmo pedido responde de novo do recibo, sem gravar; outro pedido com a mesma chave, `409 idempotency_key_reused`; e o código entra no `RunError` e no `CommandRecords` da `run-persistence`, no lugar do `conflict` (P11 e a resolução do orquestrador: "o código entra nos núcleos do `run` e do `task` junto das rotas de escrita, 03.13, 03.18 e 03.19"). Ganha: o padrão vivo e a repetição devolvendo o mesmo `202`. Perde: as classes copiadas do `task` (achado de código repetido já registrado pelo orquestrador para o Escoteiro). 2) só o recibo da transação: perde, porque a repetição de um cancelamento cumprido receberia `409 run_closed`, contra o ADR 0032.
- **Escolhida**: 1. Sem `If-Match` (T20: a disputa é da revisão no núcleo, que relê e decide), com `Location` da execução no `202`.
- **Fonte**: relatório da 03, P11, T1, T2 e T20; `apps/backend/task/src/.../adapters/in/rest/{Commands,IncomingRequest,RequestCapture,BodyCapture,TaskDecisionsResource}.java`; ADR 0032.

#### S9. 03.18 e 03.19: o corpo do pedido e a resposta das intervenções

- **Questão**: o pedido diz "autor e motivo"; o autor vem do token (o id interno da pessoa pela consulta ao `access`, ADR 0033), e o motivo é o que a pessoa escreve.
- **Opções para o corpo**: 1) corpo JSON opcional `{"reason": "..."}` (até 500 caracteres) nas três rotas; ganha um formato só e o motivo também na pausa e na retomada, que o núcleo já guarda (`Intervention.reason`) e o `run.pause-requested.v1` leva; perde nada. 2) motivo obrigatório no cancelamento: perde, porque o plano não o exige e o painel do motor antigo cancelava sem motivo.
- **Opções para a resposta**: 1) `202` com a execução como ficou (o `RunResponse` da leitura, com o ciclo de vida e o pedido pendente) e `Location` da execução; ganha: a tela vê na hora o "em cancelamento" ou a pausa pendente; 2) `202` sem corpo: perde essa informação.
- **Escolhida**: 1 e 1. O limite de 500 caracteres é escolha minha, por não haver outro no repositório para motivo de intervenção.
- **Fonte**: plano 03, tabela de rotas e 03.18; `Intervention` e `RunFact.CancellationRequested` do `run-core`; `CardRunsResource` do `board` (`Location`).

#### S10. Acréscimo do orquestrador: o lado do `run` do 03.13d

- **Fato**: mensagem do orquestrador, no meio do trabalho, com três itens a mais: (1) o veredito `invalid_decision` no `DecisionVerdict`, gravando o `run.decision-rejected.v1` com o motivo `invalid_decision` e o campo opcional `message` (a decisão recusada pelo conteúdo deixa de ir para a DLQ); (2) a ativação que fecha sem decisão da pessoa grava, por atividade com `eventId` determinístico, o `task.withdrawn.v1` (origem `run`), com `taskId`, `runId`, `activationId` e `reason` (`interrupted` por exceção interruptiva ou prazo, `path_ended` pelo fim de um caminho); (3) o motivo da recusa de um marco na projeção, para a tela e a linha do tempo. O esquema, a regra do barramento e o `task` são de outro agente; os nomes vêm das "Resoluções do orquestrador sobre o retorno do 03.13c e do 03.22" do relatório.
- **Escolhida**: entram no meu escopo, com as escolhas de cada item registradas quando eu chegar a eles (S11 em diante); nada no `contracts` nem no `task`.
- **Fonte**: mensagem do orquestrador; `plans/backend/03-relatorio-de-decisoes.md`, linha 2713 em diante.

#### S11. 03.13d (1): como o `invalid_decision` chega ao núcleo e à mensagem

- **Opções**: 1) o `DecisionVerdict.Rejected` ganha o motivo `INVALID_DECISION` e a mensagem opcional (com um construtor só com o motivo, que mantém os outros usos); o `ProcessRun.rejectDecision` recebe o veredito inteiro, e o fato `DecisionRejected` leva a mensagem, que o `EventBodies` põe em `message`; o adaptador do motor traduz a recusa do validador de tipo `invalid_decision` no veredito, com a mensagem do interpretador (a `ApplicationFailure` original), em vez de deixá-la falhar; a recusa tardia no laço do workflow leva a mensagem pela `Rejection`, para a atividade. Ganha: um caminho só para as quatro recusas e a mensagem só onde ela tem uso. Perde: assinaturas que mudam (`RejectDecision.Command`, `ProcessRun.rejectDecision`, `Rejection`). 2) um fato separado para a recusa pelo conteúdo: perde, porque o nome (`run.decision-rejected.v1` com o motivo novo) já foi fixado pelo orquestrador.
- **A mensagem**: só no `invalid_decision`; nos outros três motivos o significado é fixo e o `task` decide pelo motivo. A mensagem é a do interpretador (`RunRefusal`), em PT-BR e própria para a pessoa (é a mesma que a simulação mostra).
- **Escolhida**: 1.
- **Fonte**: resolução do orquestrador (nomes do 03.13d); `TemporalExecutionEngine.verdictOf` (a recusa `invalid_decision` relançada); `Decisions.reasonOf`; `RunRefusal` da `process-graph`; R16 do relatório.

#### S12. 03.13d (2): como o workflow diz que a ativação fechou sem a decisão da pessoa

- **Questão**: hoje, a etapa que some do estado sem ser a da decisão sai como `DecisionTaken` sem saídas (`closedSteps` do workflow), e o núcleo grava `run.step-decided.v1` como se a pessoa a tivesse resolvido; o `task` só fecha a tarefa no `run.closed.v1`.
- **Opções**: 1) efeito novo do interpretador no `run-core`, `StepWithdrawn` (ativação, etapa, nome e motivo), que tira a ativação e grava o fato `task.withdrawn.v1` (`taskId`, `runId`, `activationId`, `reason`); o workflow o põe no mesmo segmento que a atividade `project` já grava, no lugar do `DecisionTaken` sem saídas, com o motivo `interrupted` quando os efeitos do passo trazem uma exceção interruptiva acionada (a exceção da etapa, o prazo vencido) e `path_ended` nos outros casos. O `eventId` é o determinístico da gravação (serviço, workspace, execução, revisão e posição). Ganha: nenhuma atividade nova (o replay dos históricos gravados não muda de comandos), o fato na mesma transação da projeção e da linha do tempo. Perde: o motivo é deduzido dos efeitos do passo. 2) uma atividade própria para o aviso: perde, porque acrescenta comandos ao histórico (os históricos gravados deixariam de bater) e separa o aviso da projeção.
- **Quando não sai**: no passo que encerra a execução (o interpretador terminou), o `run.closed.v1` já fecha as tarefas abertas no `task` (`CloseRunTasks`), e o aviso a mais deixaria a tarefa "superada" em vez de "fechada"; nesse passo, a etapa que sobrou continua saindo como hoje.
- **Escolhida**: 1.
- **Fonte**: resolução do orquestrador (nomes e motivos do `task.withdrawn.v1`); `InterpreterWorkflow.closedSteps` e `advance`; `RunEffect.ExceptionRaised` (`interrupting`), `PathEnded` e `ProcessFinished` da `process-graph`; `CloseRunTasks` do `task-core`; ADR 0040.

#### S13. 03.13d (3): onde o motivo da recusa do marco entra na projeção

- **Opções**: 1) no fato `run.milestone-settled.v1`, que a gravação da projeção escreve na linha do tempo da execução (S6) na mesma transação: o efeito `MilestoneSettled` do `run-core` ganha o resultado (`applied` ou `refused`), a coluna e o motivo, que o workflow já recebe na resposta do `board` (`MilestoneAnswer`); a tela lê na linha do tempo. Ganha: o motivo fica gravado onde a lacuna da R11 pedia ("guardá-lo na linha do tempo"), sem campo novo no item da execução, que perde a ativação do marco nesse mesmo passo. 2) um campo novo no item da execução (a última recusa de marco): ganha a leitura na própria execução; perde um campo que só descreve o passado, já coberto pela linha do tempo, e mais uma coisa no item a manter.
- **Escolhida**: 1.
- **Fonte**: resolução do orquestrador; R11 do relatório ("o motivo vai para o log do worker, e guardá-lo na linha do tempo fica como lacuna"); `InterpreterWorkflow.awaitAnswer`; `MilestoneAnswer`; S6.

#### S14. 03.20: onde mora a consulta à visibilidade

- **Opções**: 1) adaptador de saída do motor no worker (`adapters/out/engine/ClosedRuns`, sobre o `WorkflowClient.listExecutions` com o filtro de S2), chamado pela atividade do reconciliador, que entrega cada execução encerrada ao `ReconcileRun` do núcleo; ganha: janela de tempo e linguagem de filtro do Temporal fora do núcleo, como o laço da fila (`InboxPoller`) fica fora dele e chama um caso de uso por mensagem; perde: o laço "lista e corrige" no adaptador. 2) um método novo na porta `ExecutionEngine` (`closedBetween`) e um caso de uso que percorre a lista: perde, porque põe na porta do domínio um conceito da visibilidade do motor (janela, status), sem ganho de regra, já que a regra de cada execução está no `ReconcileRun`.
- **Escolhida**: 1. A consulta filtra `WorkflowType = 'RunWorkflow'`, para o workflow de verificação e o do próprio reconciliador ficarem fora; execução sem o atributo `workspaceId` é pulada com um aviso no log.
- **Fonte**: S2; `InboxPoller` e `InboxRoute` (o laço no adaptador, a regra no caso de uso); rule `services-java` (`adapters/out/engine` para o cliente do motor).

#### S15. 03.20: a agenda na partida, o intervalo e os testes

- **Opções para a partida**: 1) criar ou atualizar a agenda logo depois de o worker começar a buscar tarefas, em segundo plano, com novas tentativas (de 1 s a 1 min) até o Temporal responder, e cancelar na parada; ganha a regra da conexão preguiçosa da W6 (o worker sobe com o servidor fora do ar); perde nada. 2) criar na partida e falhar se o Temporal não responder: perde, porque derrubaria a task a cada indisponibilidade passageira do servidor (a mesma razão da W6.1).
- **Intervalo**: 5 min (`RUN_RECONCILER_EVERY`, configurável), com sobreposição `SKIP` (uma rodada por vez) e sem recuperar rodadas perdidas (a marca d'água da S3 cobre o intervalo parado). A alternativa de 1 min corrige mais rápido, mas a divergência é rara (S2) e cada rodada é uma consulta à visibilidade.
- **Nos testes do Quarkus**: a agenda fica desligada (`%test`), porque o servidor em memória do `temporal-testing` não tem agendas; o registro é testado com o `ScheduleClient` simulado, e a agenda de verdade, na prova contra o Temporal local.
- **Escolhida**: 1, 5 min, `SKIP`.
- **Fonte**: W6 do relatório (conexão preguiçosa e prontidão); `javap` do `temporal-sdk` 1.42.0 (`ScheduleClient.createSchedule`, `ScheduleAlreadyRunningException`, `ScheduleHandle.update`, `SchedulePolicy.setOverlap`, `ScheduleIntervalSpec`).

#### S16. 03.20: o motivo do encerramento que o reconciliador grava

- **Questão**: o `describe` do adaptador do motor dá, para o workflow terminado, com falha ou com tempo esgotado, o motivo técnico "O workflow terminou como WORKFLOW_EXECUTION_STATUS_TERMINATED"; esse motivo vai no `run.closed.v1`, e o cartão mostra a falha (ADR 0030).
- **Opções**: 1) frases para a pessoa, por status: terminado, "A execução foi encerrada no motor."; tempo esgotado, "A execução passou do prazo no motor."; falha, "A execução falhou no motor."; o status técnico vai para o log do reconciliador. Ganha: o que chega ao cartão e à linha do tempo é legível. 2) manter o nome do status: perde, porque é detalhe interno na tela (rule `error-handling`: nada de detalhe interno na resposta).
- **Escolhida**: 1.
- **Fonte**: `TemporalExecutionEngine.stateOf`; rule `error-handling` da raiz; ADR 0030 ("se o início falhar, o cartão mostra a falha").

#### S17. R20: quem passa a carregar as versões chamadas nível a nível

- **Questão**: o `CalledVersions.of` do `process-core` serve a três casos de uso (`SimulateProcess`, `ValidateProcess` e `PublishVersion`) e lê só as versões que o desenho principal chama; a resolução do orquestrador pede a simulação carregando nível a nível até 5, como o workflow (`EngineActivities.loadVersions`).
- **Fato conferido**: a validação e a publicação só consultam, nas versões lidas, as chamadas diretas do desenho (`CallRules.callIssues`: a versão existe e a profundidade dela cabe no limite); as versões de níveis mais fundos não mudam nenhum problema.
- **Opções**: 1) um método novo, `CalledVersions.ofAllLevels`, com o mesmo percurso do worker (nível a nível, sem repetir versão, até `SubprocessCalls.MAX_DEPTH`), usado só pela simulação; a validação e a publicação continuam com o primeiro nível. Ganha: a simulação igual ao workflow, sem leituras a mais na validação, que roda a cada edição no editor. Perde: dois métodos de leitura no mesmo arquivo. 2) mudar o `of` para todos: ganha um método só; perde leituras a mais (DynamoDB e S3 por versão) na validação e na publicação, sem mudar o resultado delas.
- **Escolhida**: 1.
- **Fonte**: resolução do orquestrador sobre a R20; `CalledVersions.java`, `CallRules.java`, `SimulateProcess.java`, `ValidateProcess.java` e `PublishVersion.java` do `process-core`; `EngineActivities.loadVersions` e `callsIn` do `run-worker`; `RunCompiler.calledDrawing` da `process-graph`.

#### S18. Forma da prova contra o Floci e o Temporal local

- **Fatos conferidos**: no Floci estão implantadas as Lambdas `access`, `backoffice-bff`, `board`, `board-consumer` (a antiga, só `stream`), `process`, `run` e `task`; o `run-consumer` (o publicador da outbox do `run`) e o `task-consumer` não estão (`aws lambda list-functions`); o ECS roda o `run-worker` da imagem anterior, que lê a `run-inbox` na fila de tarefas `run-worker` e não tem as rotas novas. Sem o publicador do `run`, nenhum comando interno sai da outbox para a `run-inbox`.
- **Opções**: 1) prova no `flociTest` do `run-worker`, na fila de tarefas própria do teste (`run-worker-floci-test`): o pedido gravado pelo caso de uso de verdade (`RequestCancellation`, `RequestPause`, `RequestResumption`, sobre a `run-persistence` na tabela do Floci, com uma `Grants` fixa no teste, porque o worker não consulta o `access`), o comando interno entregue à rota que o worker registra para o tipo (o mesmo que a fila entregaria) e o workflow de verdade no Temporal local; o reconciliador provado pela atividade com uma janela estreita em volta da execução terminada pela CLI do SDK (a rodada agendada olha até 1 min atrás e 24 h para trás, e pegaria execuções de outras pessoas no Temporal compartilhado), e a agenda criada, atualizada e apagada no servidor com um id só da prova. Ganha: a prova não espalha mensagens no barramento compartilhado nem deixa agenda apontando para a fila do teste. Perde: o salto da outbox até a fila e o fechamento da tarefa e da reserva no `task` e no `board` ficam para o percurso do 03.23, que implanta o `run-consumer`, o `task-consumer` e o `board-consumer` novos. 2) implantar agora o `run-consumer`, o `run` e o worker e provar pela API: perde, porque o `task-consumer` e o `board-consumer` novos são de outros agentes, ainda em curso, e o percurso inteiro é o 03.23.
- **Escolhida**: 1, num arquivo próprio por assunto (`FlociInterventionsTest` e `FlociReconcilerTest`), pelo `prove-start.sh`, cuja versão 1 passa a ter duas etapas (`task-1` e `task-2`), para a retomada mostrar a etapa concluída antes da pausa preservada. O worker no ECS não é reimplantado nesta parte (o `apply` do worker fica para o 03.23, com a imagem do lote).
- **Fonte**: `aws lambda list-functions` e `aws ecs list-services` no Floci; `FlociRunStartTest` e `FlociProfile`; rule `services-java` ("Teste de integração contra o Floci"); plano 03, 03.23.

#### S19. Locks da aplicação `run`

- **Fato**: a compilação recusou a resolução do `:run`, porque as dependências novas (`run-persistence`, `quarkus-rest-client-jackson`, `netty-nio-client`) não estão no lock dele.
- **Opções**: 1) `:run:resolveAndLockAll --write-locks`, uma vez no runtime `lambda` e outra no `container`, só do projeto que mudou, conferindo depois, pela data de gravação, que nenhum outro lockfile foi regravado (a R23 viu o `--write-locks` regravar os de todos os projetos quando a tarefa resolvia mais que um projeto); ganha o lock do projeto pelo comando do README; perde nada, se a conferência passar. 2) `--update-locks` com a lista dos módulos: perde, porque as dependências transitivas novas também entram no lock, e a lista teria dezenas de módulos.
- **Escolhida**: 1. O `run-worker`, o `run-core`, a `run-persistence` e o `process-core` não ganharam dependência.
- **Fonte**: README do `run` ("Dependências"); R23 do relatório; pedido ("trave só os projetos que mudaram").

#### S20. Duas falhas da primeira rodada de validação, no `run-worker` (rodada das 02:16 no relógio da máquina)

- **`EngineActivitiesTest.projectsTheStepsWithTheCauseAsTheKeyAndTheSystemAsTheAuthor`**: a asserção que eu acrescentei esperava o `run.milestone-settled.v1`, mas a execução do teste não liga o marco "Em análise" (lista de marcos vazia), e o marco não ligado não cria espera (C15). Era erro do meu teste: as três linhas saíram dali e viraram um teste próprio (`keepsTheRefusalOfTheBoardToTheMilestone`), com a execução que liga o marco.
- **`SimulationEquivalenceTest.theSubprocessCalledByACalledSubprocess`**: o auxiliar do teste (`documentsOf`) só passava ao workflow a versão `p-sub`, e não a de dentro; a simulação aplicou a resposta e o workflow não abriu `sc/sc2/ct`. Era erro do meu teste (a montagem dos documentos), e não do workflow: o auxiliar passa as duas versões.
- **Fonte**: `/tmp/claude-1000/s/543096109970/scratchpad/runb-final1.log` e os relatórios XML do `run-worker`.

#### S21. Retomada depois do limite de uso e conferência das escritas paradas (11/12, depois das 02:27)

- **Fato**: o orquestrador avisou que o limite de uso me interrompeu ao fechar o retorno e que a sessão principal parou duas escritas minhas em segundo plano (os casos de uso `ViewRun`, `ListRuns` e `ListRunTimeline` do `run-core`, e as respostas `RunResponse`, `RunsResponse`, `TimelineEntryResponse`, `RunTimelineResponse` e `InterventionBody` da aplicação `run`).
- **Conferido**: os dez arquivos dessas escritas (mais `TimelineEntry` e `RunTimeline`, gravados antes) estão inteiros, terminando no fechamento da classe; todos foram gravados antes de as tarefas ficarem presas (o comando de listagem no fim de cada uma é que não terminou) e passaram depois pela compilação, pelos testes, pela cobertura, pelo Spotless e pelo `quarkusBuild`. Nada a refazer. O acréscimo do 03.13d está feito (S10 a S13, e o resultado abaixo).
- **Fonte**: mensagem do orquestrador; `wc -l` e `tail -1` de cada arquivo; `runb-final1.log`, `runb-final2.log` e `runb-build.log`.

#### Resoluções do orquestrador sobre o retorno da segunda parte do `run`

Registradas em 11/12/2026, 07:10, logo depois da leitura do retorno.

- **Rota `DELETE` do vínculo no BFF (pendência 2)**: acrescentada à lista do `board` no BFF (`board_routes.go`); `go test ./...` do BFF passa inteiro, com os três testes de contrato (`board`, `run`, `task`); `gofmt` limpo. Com isso e a saída das 6 rotas dos campos de transição no 03.22, o 03.25 fecha.
- **Subprocesso em andamento sem tarefa (lacuna 4a)**: opções: 1) aceitar a lacuna até a entrega 06, que troca o subprocesso embutido por execução filha e traz as intervenções; ganha nada inventado agora sobre um desenho que a 06 refaz; perde a ação de acionar exceção presa a um subprocesso em andamento, que o painel oferece. 2) abrir uma tarefa só de exceção para o subprocesso em andamento: perde, porque cria um tipo de tarefa que a 06 descarta. Escolhida: 1, destacada ao mantenedor no fechamento.
- **Cancelamento de execução que nunca começou (4b)**: vai para o 03.24 (recuperação).
- **Limite de cerca de 49 fatos por gravação (4c) e páginas do reconciliador (4d)**: aceitos e registrados; nenhum caso desta entrega passa perto.
- **Documentação (pendência 5)**: o ADR 0029 descreve o reconciliador como ficou (agenda do worker, visibilidade com marca d'água, motivo legível); o ADR 0040 está com o agente do 03.6b e do 03.13d, que já acrescenta o `task.withdrawn.v1` e o `invalid_decision`.
- **03.23**: implantar o `run-consumer`, o `run`, a imagem nova do worker e o Worker Versioning (R9).

### Segunda parte do painel e a ordem do resto

- **Questão**: com o OpenAPI do `run` pronto, o que entra agora e em que ordem vêm o painel, a implantação (03.23), a recuperação (03.24), o e2e (03.30), o nativo (03.31) e a conferência pela tela (03.32).
- **Opções**: 1) agora, um agente do painel com o 03.27, a parte do `run` do 03.28 e, em seguida, o 03.29 (a retirada mexe nos mesmos arquivos das telas, então vai no mesmo agente, depois delas), sem tocar em `quadro/bindings/**` nem no `shared/api/binding-*` (do agente do 03.6b); depois do agente do 03.6b, um agente do 03.23 e do 03.24 (implantação no Floci, Worker Versioning, smoke do percurso e testes de recuperação); depois do painel, o 03.30; por último, o 03.31 e o 03.32 pelo orquestrador, com a validação de fechamento. Ganha o painel, que é o caminho mais longo, começando já. Perde nada. 2) o 03.23 antes do painel: perde tempo, porque o 03.23 espera o 03.6b de qualquer jeito.
- **Escolhida**: 1.
- **Registro**: 11/12/2026, 07:12, antes de abrir o agente do painel.

### 03.6b e 03.13d (`task`, `contracts`, Terraform): escolhas do retorno do agente

Origem: retorno do agente do 03.6b e do 03.13d, lido em 11/12/2026, 07:13; retorno completo em `/tmp/claude-1000/s/543096109970/scratchpad/03-6b-13d-retorno.md`. O agente numerou as escolhas como V1 a V11 e W1 a W5; as W viram X1 a X5 aqui, para não colidir com as do 03.9b. Todas foram adotadas pelo orquestrador no momento da leitura, antes do passo seguinte. **Ressalva sobre as horas**: o próprio retorno diz que a sessão parou às 02:27 e voltou às 07:07, mas as entradas X1 a X5, V8 e V9 trazem horas entre 02:50 e 04:00; essas horas conflitam com a interrupção e devem ser lidas como estimativas do agente, e não como hora de relógio.

#### V1: Como a remoção grava a "versão inativa" (03.6b) (11/12, 02:10)

- **Questão**: o plano manda gravar uma versão inativa do vínculo, com o histórico de versões intacto e o cartão em execução na versão fixada.
- **Opções**: (1) a versão seguinte (N+1), com os mesmos termos da N e a marca de inativa, gravada como a ativação: a cabeça `BINDING#<chave>` passa a N+1 (condição da revisão N) e a versão guardada `BINDINGVERSION#<chave>#N+1` nasce (condição de não existir), na mesma transação do recibo e da outbox, com o fato interno novo `BindingRemoved` (`binding.removed.v1`, só outbox, como o `binding.activated.v1`, B25); ganha a numeração contínua (a reativação grava N+2), o histórico de versões imutável e o mesmo caminho de gravação e de disputa da ativação; perde um atributo novo no item (`inactive`, só nas versões inativas). (2) apagar a cabeça e guardar as versões: perde a numeração (a reativação teria de achar a última versão por `Query`) e foge da "versão inativa" do plano. (3) marcar a cabeça sem versão nova: perde o histórico imutável (a versão N mudaria).
- **Escolhida**: 1. A versão inativa guarda os termos da N para o histórico; o `activatedBy` e o `activatedAt` dela são de quem removeu, e quando (o nome dos campos fica, porque é o contrato que o painel já lê; a descrição do OpenAPI diz isso).
- **Fonte**: plano 03, 03.6b; resolução do painel ("grava uma versão inativa ... o histórico de versões continua"); B7, B8 e B25; `DynamoBindings.activate`; ADR 0037 ("Fatos e eventos").

#### V2: Como as leituras deixam de ver o vínculo removido (03.6b) (11/12, 02:10)

- **Questão**: o início pelo gatilho, a guarda das colunas, o `column_in_use`, a cópia, o início manual e a lista leem `Bindings.current`; a ativação precisa da cabeça mesmo inativa (para a versão seguinte).
- **Opções**: (1) `current` passa a emitir só os vínculos em uso (o adaptador descarta a cabeça inativa depois da mesma `Query`), e a porta ganha `head` (a cabeça da chave, em uso ou inativa, por `GetItem` forte), lida só pela ativação e pela remoção; ganha nenhum caso de uso de leitura mudado; perde um `GetItem` a mais por ativação. (2) `current` emite também as inativas e o `BoardBindings` as separa: perde, porque todos os 7 usos teriam de filtrar ou o registro ganharia uma segunda lista.
- **Escolhida**: 1. A `BindingActivation` ganha o componente `removed` (a versão inativa da cabeça, quando há), com o construtor antigo mantido (sem ela), para a ativação numerar a partir dela.
- **Fonte**: `Bindings`, `ActivateBinding`, `MoveCard`, `CreateCard`, `CopyCard`, `RemoveColumn`, `StartCardRun`, `ListBindings` (todos leem `current`).

#### V3: `If-Match` e repetição na remoção e na reativação (03.6b) (11/12, 02:15)

- **Questão**: a remoção é comando de política com valor (ADR 0037, "política com valor é `PUT` para definir e `DELETE` para tirar"), e o painel manda `If-Match: 0` no vínculo novo (PA3 deriva a chave do nome do processo, a mesma depois de removida).
- **Opções**: (1) o vínculo removido conta como `0` no `If-Match`, como o que não existe, na ativação e na remoção; o `If-Match` é opcional, como o da ativação (B22); remover o que já está removido responde `200` com a versão inativa, sem gravar (comando sem efeito, ADR 0037); a chave que o quadro nunca teve é `404 not_found`; ganha a reativação pela mesma chave sem `412` e a repetição sem erro; perde nada. (2) o `If-Match` contra a versão inativa: perde, porque a tela que vincula de novo o mesmo processo receberia `412`. (3) `204` sem corpo, como o `DELETE` do recurso (etiqueta): perde, porque as rotas de política do quadro (`done-column`, `rules`) respondem `200` com o recurso, e a tela leria a versão no `ETag` sem o corpo.
- **Escolhida**: 1, com `200`, o vínculo na versão inativa (campo novo `active` no corpo) e a versão no `ETag`; `Idempotency-Key` obrigatória.
- **Fonte**: ADR 0037 ("Comandos"); `BoardDoneColumnResource.clearDoneColumn`, `BoardRulesResource.disableRule`; B22; PA3.

#### V4: Onde o `board` acha os filhos delegados da execução encerrada (03.6b) (11/12, 02:20)

- **Questão**: o `run.closed.v1` traz `runId`, `cardId` (o dono) e `boardId`; o elo do filho guarda a tarefa, o dono e a execução, e o índice é por tarefa (`WS#<ws>#TASK#<taskId>`), sem busca por execução.
- **Opções**: (1) ler os filhos do dono pelo índice dos filhos (`Cards.children`, leitura forte, com os arquivados) e desfazer o elo de cada filho vivo que segura uma etapa daquela execução; ganha nenhum índice novo nem dado a migrar; perde o filho delegado que uma pessoa pôs sob outro pai (ele fica com o elo, como hoje). (2) índice novo por execução (`WS#<ws>#RUN#<runId>`), gravado na delegação: ganha a busca exata; perde um item a mais na transação da delegação, as delegações já gravadas sem ele e mais código no adaptador.
- **Escolhida**: 1; o filho com outro pai fica como lacuna para o mantenedor.
- **Fonte**: esquema `run.closed.v1`; `Cards.children` (NOTE da porta); `CardDelegating`, `StepDelegation`; relatório da 03, K1 e K8.

#### V5: Fato do elo desfeito pelo fim da execução e o caso de uso (03.6b) (11/12, 02:20)

- **Opções para o fato**: (1) fato interno novo do filho, `StepEnded` (`card.step-ended.v1`, com `taskId`, `runId` e a `cause` do `run.closed.v1`); ganha o histórico dizendo que a etapa acabou com a execução, sem decisão, e um corpo sem campo nulo; perde mais um tipo no catálogo. (2) o `StepReleased` com `action` nulo: perde o sentido (a ação é da decisão da pessoa) e deixa nulo no corpo. (3) sem fato: impossível (a `Change` sem fato não grava, M8).
- **Opções para o caso de uso**: (1) caso de uso próprio, `ReleaseDelegatedSteps`, chamado pelo `InboxCommands` depois do `CloseCardRun` para a mesma mensagem, um filho por transação (cada filho é um agregado), com a chave = `eventId` e o pedido `run-closed-step#<filho>`; ganha um caso de uso por intenção (rule `services-java`); perde nada. (2) dentro do `CloseCardRun`: perde, porque mistura o dono e os filhos num caso de uso.
- **Escolhidas**: fato 1 e caso de uso 1. A repetição da mensagem acha o filho já sem o elo e não grava; a falha de um filho falha a mensagem, que volta pela fila (o dono, já liberado, é ignorado na volta).
- **Risco aceito**: se o `run.closed.v1` for tratado antes do `task.decided.v1` da mesma etapa (a decisão sai do `task` antes de o `run` fechar, mas a fila padrão não garante ordem), o filho perde o elo pelo fim da execução, e a decisão que chega depois não o leva para a conclusão.
- **Fonte**: `CloseCardRun`, `FinishDelegatedCard`, `CardDelegating.release`, `InboxCommands`; M8; rule `services-java`.

#### V6: O filho levado à conclusão com a tarefa bloqueada pela pausa (03.6b) (11/12, 02:25)

- **Questão**: a resolução manda `409 run_paused`; falta fixar a ordem com a barreira da etapa que pede dados (M2) e onde a recusa nasce.
- **Opções**: (1) na mesma barreira da etapa (`DoneEntry.requireStepResolved`, antes das barreiras do quadro): a etapa que pede dados continua `card_blocked`, aberta ou bloqueada (M2); a que não pede dados e está bloqueada pela pausa recusa com `409 run_paused`, sem movimento; ganha a recusa antes de qualquer gravação e a M2 intacta; perde nada. (2) `run_paused` antes da barreira de dados: perde, porque a recusa pelos dados continua depois da retomada, e a pessoa veria primeiro uma recusa que some.
- **Escolhida**: 1. A M3 muda só no caso da bloqueada: a decidida, a superada e a fechada continuam deixando o filho entrar sem pedido.
- **Fonte**: resolução do 03.13c ("o movimento do filho para a conclusão com a tarefa bloqueada pela pausa recebe `409 run_paused`"); M2, M3; `CardDelegating.requireDelegable` (o mesmo código na delegação).

#### V7: A confirmação de "Remover" na tela (03.6b) (11/12, 02:25)

- **Opções**: (1) confirmação dentro do próprio item da lista (o texto do que acontece, "Remover vínculo" e "Cancelar"), com o estado de gravação e a falha ali; ganha nenhum modal dentro da janela "Configurar quadro", que já é um modal; perde o padrão do `ConfirmModal`. (2) `ConfirmModal` sobre a janela: perde, porque abre um modal sobre outro (foco e fechamento disputados).
- **Escolhida**: 1, com o componente `BindingRemoval` e o gancho `useBindingRemoval` (chave da intenção igual em cada nova tentativa, como o `useBindingActivation`), "Remover" escondido enquanto um formulário de vínculo está aberto e a lista sem o vínculo depois do sucesso.
- **Fonte**: `dialogs/board-form-dialog.tsx` (a seção é filha da janela); `use-binding-activation.ts`; PA2 e PA8.

#### X1: Os 4 tipos de nó no `task` (03.13d, a) (11/12, 02:50)

- **Escolhida**: `automated-task`, `send-message`, `timer` e `wait-event` entram no `TaskForm.StepKind` (os valores do `task.dispatched.v1`, correção do D5) e no `@Schema(enumeration)` do `nodeKind` do `TaskResponse` (T19), com teste no núcleo (o formulário de cada um dos 10 tipos), no consumidor (a mensagem com `automated-task` abre a tarefa) e na rota (a tarefa de um tipo novo sai na API). A alternativa de mandar esses tipos como `task` foi descartada pelo orquestrador na correção do D5.
- **Fonte**: resolução do orquestrador sobre o painel ("Os 4 tipos de nó no `task`"); correção do D5; T19; `PA` achado 1.

#### X2: O `invalid_decision` e o `message` no `run.decision-rejected.v1` (03.13d, b) (11/12, 02:50)

- **Opções**: (1) `invalid_decision` no enum e `message` opcional em qualquer motivo (texto não vazio), sem regra que o exija no `invalid_decision`; o `task` usa um texto genérico quando falta; ganha a leitura literal da resolução ("campo opcional `message`") e nenhum risco de o publicador do `run` recusar a mensagem por um campo que o outro agente ainda não manda; perde a garantia, no esquema, de que a pessoa sempre recebe o texto do interpretador. (2) `if`/`then` exigindo `message` no `invalid_decision` (como o D16 faz com outras regras entre campos): perde, porque contraria o "opcional" combinado com o agente do `run`, e a recusa do esquema trava a outbox dele.
- **Escolhida**: 1, com os exemplos válidos (com e sem `message`) e inválidos (`message` vazio e `message` que não é texto).
- **Fonte**: resolução do 03.13c e do 03.22 ("Nomes das mensagens do 03.13d"); D10, D16; O7 (recusa do esquema no publicador).

#### X3: Onde a mensagem da recusa fica na tarefa (03.13d, b) (11/12, 02:55)

- **Opções**: (1) componente novo da `HumanTask`, `rejection` (o texto da última recusa `invalid_decision`), gravado no item (`rejection`, só quando há) e mostrado no `TaskResponse` (`rejection`, nulo sem recusa), que a decisão seguinte limpa; o fato `task.reopened.v1` leva o motivo e o texto; a tarefa volta a aberta, ou bloqueada se a execução segue pausada, como no `run_paused`; ganha a mensagem à vista da pessoa pela API, que é o que "volta à pessoa com a mensagem" pede; perde um campo a mais no contrato do `task` (acréscimo compatível). (2) só no fato `task.reopened.v1`: perde, porque a API não mostra o histórico da tarefa, e a pessoa não veria o motivo.
- **Escolhida**: 1, com o construtor antigo da `HumanTask` mantido (sem recusa), como a B2 fez no `Card`. O `run_paused` também volta a tarefa e limpa a recusa anterior.
- **Fonte**: R16 ("a tarefa volta à pessoa com a mensagem"); `HumanTask.rejectDecision`; `TaskResponse`; B2.

#### X4: A exceção não interruptiva (03.13d, c) (11/12, 03:00)

- **Fato conferido**: o `task.dispatched.v1` não traz a marca (os itens de `exceptions` têm só `id` e `name`, D7), e o `run` não a manda (`EventBodies.options` da `run-persistence`); no desenho, a exceção sem a marca é interruptiva (`RunCompiler`: `interrupting` é verdadeiro salvo `false` explícito, como o padrão do BPMN).
- **Opções**: (1) campo opcional `interrupting` (booleano) em cada exceção do `task.dispatched.v1`, verdadeiro quando falta; o `task-core` guarda a marca na exceção do formulário (`TaskForm.ExceptionOption`), e a decisão `raise` de uma exceção não interruptiva grava o `task.decided.v1` sem fechar a tarefa (fica `open`, com a decisão como a última gravada, e o recibo da rota diz `open`); ganha a regra no `task` pela marca, como o pedido manda, e o comportamento de hoje enquanto o `run` não manda a marca; perde: até o `run` mandar o campo, toda exceção conta como interruptiva. (2) o `task` nunca fechar a tarefa no `raise` e esperar o `task.withdrawn.v1`: perde, porque a exceção interruptiva acionada pela pessoa é decisão dela, e o `run` não manda o aviso nesse caso.
- **Escolhida**: 1. **Pendência para o agente do `run`**: mandar `interrupting` em cada exceção do `task.dispatched.v1` (o nome é o do `NodeField.INTERRUPTING` e do `RunStep`), e não mandar `task.withdrawn.v1` para a exceção não interruptiva acionada, cuja ativação continua aberta.
- **Consequência no `board` (escolhida no mesmo momento)**: a M8 desfaz o elo do filho em toda decisão, inclusive no `raise`; com a etapa que continua aberta, o filho segue executando-a. Opções: (a) o `task.decided.v1` ganha `interrupting` opcional (só no `raise`, verdadeiro quando falta), o `task` o grava, e o `FinishDelegatedCard` mantém o elo quando ele é falso; ganha a paridade do `syncStepLinks` do painel (o elo só sai quando a ficha sai da etapa); perde um campo a mais no `task.decided.v1` (acréscimo compatível, objeto aberto). (b) deixar a M8 como está: perde, porque o filho perderia o elo de uma etapa que continua aberta, e o movimento dele para a conclusão deixaria de pedir a conclusão da tarefa. Escolhida: (a).
- **Fonte**: esquema `task.dispatched.v1` e `task.decided.v1`; `packages/run-persistence/.../EventBodies.java`; `packages/process-graph/.../RunCompiler.java` (linha 157) e `NodeField.INTERRUPTING`; M8; `step-links.ts` do painel.

#### X5: A mensagem `task.withdrawn.v1` e a reação no `task` (03.13d, d) (11/12, 03:00)

- **Envelope**: o agregado é a execução, com a revisão da projeção (D1); `origin` `run`; `actor` `system`; o corpo leva `taskId`, `runId`, `activationId` e `reason` (`interrupted` ou `path_ended`), todos obrigatórios, como os nomes combinados.
- **Fato no `task`**: opções: (1) reaproveitar o `TaskSuperseded` (`task.superseded.v1`, interno), com o `reason` da mensagem; ganha o mesmo estado final e nenhum tipo novo; perde nada. (2) fato novo `task.withdrawn.v1` do próprio `task`: perde, porque o tipo é o da mensagem do `run`, com esquema de `origin` `run`, e o publicador do `task` o poria no barramento e o esquema o recusaria.
- **Escolhida**: 1. O caso de uso novo `WithdrawTask` supera a tarefa aberta, bloqueada ou decidida (a decisão que o workflow não aplicou); a final fica como está; a de outra execução ou ativação fica como está; a que não existe falha, e a mensagem volta pela fila (o `task.dispatched.v1` pode chegar depois) até a DLQ, como o `ApplyDecisionRejection` (T7).
- **Fonte**: resolução do 03.13c e do 03.22 (nomes); D1; T7; `Messages.published` da lib `outbox` (o tipo com esquema é publicado).

#### V8: Os falsos e os testes da tela da remoção (03.6b) (11/12, 03:40)

- **Opções**: (1) o falso dos vínculos (`fakeBindingApi`) ganha `removeBinding` com a mesma regra do serviço (`404` para a chave que nunca existiu, `412` para a versão que não é a em uso, o removido contando como `0`, a versão inativa guardada e a reativação numerando a partir dela), e os testes da remoção vão para um spec próprio (`process-bindings-removal.spec.tsx`), com a montagem da seção movida do spec existente para um kit (`process-bindings-test-kit.tsx`), sem mudar nenhum caso do spec existente; ganha nenhum código de montagem repetido e o spec existente abaixo de crescer mais (já tinha 343 linhas); perde: o spec existente muda só nos imports. (2) os casos novos no spec existente: perde, porque ele passaria de 450 linhas. (3) spec novo com a montagem copiada: perde, pela repetição.
- **Escolhida**: 1.
- **Fonte**: rule `file-size-limits`; rule `typescript` ("problema igual, solução igual"); `binding-api-fake.ts`; PA9 e PA17.

#### V9: Falha da primeira rodada: a contagem das versões nos meus testes novos (11/12, 04:05)

- **O que falhou**: 3 testes que escrevi nesta sessão (`RemoveBindingTest.writesTheNextVersionInactiveWithTheTermsInUseAndWhoRemovedIt`, `BoardBindingRemovalResourceTest.answersTheRepeatedRemovalFromTheReceipt` e `answersTheRemovedBindingWithoutWritingAgain`) esperavam 3 versões guardadas no falso, mas o cenário guarda só a versão 2 (o falso conta as versões que recebeu, e não a numeração); a remoção gravou a 3, e o falso tinha 2.
- **Opções**: (1) acertar a expectativa dos três testes novos (a segunda versão guardada é a inativa; 2 versões no falso); o código de produção está certo (a versão 3 inativa foi gravada uma vez, e a repetição não gravou outra), e o erro era da conta no teste; (2) guardar também a versão 1 no cenário: muda o cenário só para caber na expectativa.
- **Escolhida**: 1. Não é teste existente mudado para passar: os três nasceram nesta sessão com a conta errada.
- **Fonte**: `/tmp/claude-1000/s/543096109970/scratchpad/m6b/val1.log` (linhas 26, 78 e 81); `InMemoryBindings.versions`.

#### V10: Falha da rodada dos specs do painel: a expectativa errada de um caso novo (11/12, 07:20)

- **O que falhou**: o caso novo "mostra a recusa do serviço, mantém o vínculo e tenta de novo com a mesma chave" procurava o botão "Remover" depois da recusa; enquanto a confirmação está aberta, "Remover" fica escondido de propósito (V7: uma ação por vez), e a confirmação continua à vista com o alerta.
- **Opções**: (1) conferir que o vínculo continua na lista pelo selo da versão ("Vínculo na versão 1"), que é o que o caso quer dizer; (2) mostrar "Remover" também com a confirmação aberta: muda a regra da tela só para caber no teste.
- **Escolhida**: 1; o código da tela fica como está. O caso nasceu nesta sessão.
- **Fonte**: `/tmp/claude-1000/s/543096109970/scratchpad/m6b/panel-test.log`; `process-bindings-field.tsx` (`idle`).

#### V11: O evento HTTP da rota nova no `serverless.yml` do `board` (11/12, 07:25)

- **Questão**: na conferência final, a rota `DELETE .../bindings/{bindingKey}` existia no Quarkus e no OpenAPI, mas não no `serverless.yml`, que declara um evento `httpApi` por rota (o 03.22 tirou 6 deles pelo mesmo motivo); sem ele, o API Gateway do Floci não leva o pedido à função.
- **Opções**: (1) acrescentar o evento `httpApi` (`delete`, mesmo caminho do `put`) no `serverless.yml` do `board`, que é meu; ganha a rota no ar na próxima implantação (03.23); perde nada. (2) deixar para o 03.23: perde, porque a entrega da rota ficaria incompleta e o teste pela tela no Floci falharia.
- **Escolhida**: 1; `biome check` do arquivo ok. Não implantei (a implantação é do 03.23).
- **Fonte**: `apps/backend/board/serverless.yml` (eventos dos vínculos); retorno do 03.13c e 03.22 ("do `serverless.yml` (6 eventos HTTP)").

#### Resoluções do orquestrador sobre o retorno do 03.6b e do 03.13d

Registradas em 11/12/2026, 07:15, logo depois da leitura do retorno.

- **BFF (pendência 1)**: a rota `DELETE` do vínculo já tinha sido acrescentada pelo orquestrador (resoluções da segunda parte do `run`), com o `go test ./...` do BFF inteiro passando.
- **`interrupting` do lado do `run` (pendência 2)**: o worker passa a mandar `interrupting` em cada exceção do `task.dispatched.v1` e a não mandar `task.withdrawn.v1` para a exceção não interruptiva acionada; vai ao agente do 03.23 e do 03.24, que é dono do `run-worker` a seguir. O 03.13d fecha com isso.
- **Tela de tarefas (pendência 5) e a seção de vínculos (achados)**: o agente da segunda parte do painel recebe, por mensagem, a liberação de `quadro/bindings/**` e `shared/api/binding-*` e três itens: mostrar o `rejection` da tarefa e a marca de interruptiva de cada exceção na janela de decisão; a seção "Processos vinculados" reler os vínculos depois do `412` (o texto diz que a tela mostra a versão atual, e hoje ela não relê), um defeito desta entrega; e separar a `BindingsList` do `process-bindings-field.tsx` (303 linhas).
- **Riscos aceitos e registrados para o mantenedor**: a ordem entre `run.closed.v1` e `task.decided.v1` da mesma etapa (filas diferentes não garantem ordem; no pior caso, o filho perde o elo e não vai à conclusão pela decisão tardia); o filho delegado posto sob outro pai não é achado pelo fim da execução; a recusa do workflow a uma exceção não interruptiva não chega à tarefa que continuou aberta; recibos antigos do vínculo, sem efeito.
- **ADR 0037**: conferido, sem duplicata (`StepReleased` uma vez no catálogo e uma vez nas regras).

### 03.23 e 03.24: agente da implantação e da recuperação

- **Escolhida** (11/12/2026, 07:17): um agente com o fim do 03.13d (`interrupting` no worker), o 03.23 (implantação no Floci na ordem `access`, `process`, `run` com `run-consumer` e o worker com Worker Versioning, `task` com `task-consumer`, `board` com `board-consumer`, BFF; smoke do percurso no `run`) e o 03.24 (reentregas, worker reiniciado no meio do percurso e cancelamento de execução que nunca começou), dono do backend; o `flociTest` de cada serviço roda depois da implantação. Opções consideradas: separar implantação e recuperação em dois agentes; perde, porque os dois usam o mesmo ambiente implantado e disputariam o Floci.

### 03.27, 03.28 (`run`) e 03.29: escolhas da segunda parte do painel, do retorno do agente

Origem: retorno do agente do painel (segunda parte), lido em 11/12/2026, 08:13; retorno completo em `/tmp/claude-1000/s/543096109970/scratchpad/03-painel-b-retorno.md`. As escolhas PB1 a PB22 foram adotadas pelo orquestrador no momento da leitura, antes do passo seguinte; a recomendação de cada uma é do agente (as notas do próprio agente sobre as horas de PB7 a PB12 e PB18 a PB20 vêm junto). As resoluções do orquestrador vêm depois delas.

#### PB1. Em que ordem as telas novas e a retirada entram (11/12, 07:17)

- **Questão**: o pedido manda fazer 03.27, a parte do `run` do 03.28 e depois o 03.29; as telas de hoje (seção do cartão, lista e diagrama de execuções) são escritas sobre o motor do navegador, que o 03.29 apaga.
- **Opções**: 1) escrever as telas novas já sobre a API, no lugar das antigas (arquivo a arquivo, com os mesmos nomes quando o papel é o mesmo), e no 03.29 apagar o que ficou sem importador e o que só servia ao motor; ganha não escrever duas vezes a mesma tela e a retirada vira limpeza do que sobrou; perde: entre o 03.27 e o 03.29 o painel não compila inteiro (a validação de cada passo roda só os specs das telas novas). 2) escrever as telas novas ao lado das antigas, com nomes novos, e apagar as antigas no 03.29; ganha o painel compilando a cada passo; perde dois conjuntos de arquivos com o mesmo papel durante a entrega e renomeações no fim.
- **Escolhida**: 1, com o `tsc` e a suíte inteira no fim do 03.29.
- **Por quê**: relatório da 03, L7 ("a troca do painel para a API e a retirada do motor acontecem uma vez, no fim"); o agente é o mesmo nos três passos, e o pedido manda a retirada logo depois das telas.
- **Fonte**: briefing; relatório da 03, L7 e L4.

#### PB2. Os estados da proposta (seção 1) na seção de processo do cartão (11/12, 07:17)

- **Questão**: o plano cita "os estados da proposta (seção 1): movimento salvo, início do processo pendente, aguardando sua decisão, falha ao executar, cada um com causa, última mudança e próxima ação", mas a proposta (`docs/proposals/proposta-backend-kanban-processos-v0.md`, citada no `plans/backend/README.md`) não existe no repositório (`docs/proposals/` vazio e sem arquivo no git).
- **Opções**: 1) tirar cada estado dos dados que a API dá e completar com os que a API também distingue: "Movimento salvo" (nenhum processo em curso nem pedido: o último movimento foi gravado sem efeito de processo; com a última execução encerrada, o desfecho dela), "Início do processo pendente" (`startPending` no cartão e `404` do `run`), "Aguardando sua decisão" (etapa ativa que espera pessoa, com a tarefa), "Falha ao executar" (execução encerrada com `cause` `failed`), mais "Processo em andamento", "Pausado" e "Cancelamento pedido"; cada um com causa, última mudança (o registro mais recente da linha do tempo da execução, ou o encerramento) e próxima ação (o botão, quando a pessoa tem a permissão, ou o texto do que fazer); ganha os quatro nomes do plano sem inventar dado; perde a leitura literal da proposta, que não está à vista. 2) parar e perguntar o texto da proposta: perde, porque o pedido é seguir pelo caminho recomendado e os quatro nomes bastam para a tela.
- **Escolhida**: 1. **Lacuna para o mantenedor**: conferir os textos contra a proposta, que não está no repositório.
- **Fonte**: plano 03, seção "Painel" e passo 03.27; `plans/backend/README.md`, linha 7; `ls docs/proposals` vazio; OpenAPI do `run` (`RunResponse`, `lifecycle`, `activations`, `closing`) e do `board` (`runId`, `startPending`, `delegatedTaskId`).

#### PB3. O selo do processo na face do cartão e na lista (11/12, 07:22)

- **Questão**: o selo de hoje mostra o nome do processo, as etapas feitas do total, o atraso e a pausa, calculados pelo motor do navegador sobre as execuções em memória (`process-summaries.ts`, `use-process-board.tsx`); sem o motor, o quadro só tem, de cada cartão, o que o `board` devolve (`runId`, `startPending`, `delegatedTaskId`).
- **Opções**: 1) o selo sai só do cartão: "Processo em curso" com a reserva, "Início pendente" com `startPending`, "Etapa delegada" no filho; o resto (nome, etapa, pausa, desfecho) fica na seção de processo do cartão, que lê o `run`; ganha nenhuma chamada a mais por cartão e nenhum relógio no quadro; perde o nome do processo, o progresso e o atraso na face do cartão. 2) ler `GET .../runs/{runId}` de cada cartão com reserva visível; ganha o nome e a pausa no selo; perde uma leitura por cartão em cada página do quadro (N+1, rule `performance`). 3) ler a lista do workspace (`GET .../runs?state=active`) e cruzar pelo cartão; perde, porque a lista é por workspace e paginada, sem filtro por quadro.
- **Escolhida**: 1. O progresso "etapas feitas do total" e o atraso não existem no contrato do `run` (o temporizador real é da 06; o prazo da tarefa, da 04).
- **Fonte**: OpenAPI do `board` (`CardResponse`: `runId`, `startPending`, `delegatedTaskId`); rule `performance` da raiz ("evite N+1"); plano 03, "Fora de escopo" (04 e 06).

#### PB4. De onde a seção de processo do cartão tira o quadro e o workspace (11/12, 07:22)

- **Questão**: a seção precisa do workspace (todas as rotas) e do quadro (vínculos, para o início à mão); o `CardDetails` não recebe nenhum dos dois, e o `ProcessBoardProvider` (resumos do motor) sai.
- **Opções**: 1) um contexto pequeno no lugar do `ProcessBoardProvider`, montado no `KanbanBoardLayout` com o `boardId` que ele já recebe, e o workspace da sessão (`useOptionalSession()?.activeWorkspace?.id`, como a primeira parte fez); ganha nada de prop passando por cinco camadas; perde um contexto a mais. 2) passar `boardId` por props do layout até o `CardDetails`; perde: muda `BoardOverlays`, o painel do cartão e os specs que montam cada um. 3) `useRelationsScope()?.boardId`: perde, pelo mesmo motivo da PA6 (o contexto é das relações).
- **Escolhida**: 1 (`quadro/card-process-scope.tsx`).
- **Fonte**: `kanban-board-layout.tsx` (prop `boardId`, `ProcessBoardProvider`); relatório da 03, PA6.

#### PB5. A leitura paginada da lista de execuções (11/12, 07:28)

- **Questão**: a tela "Execuções" lê `GET .../runs?state=&cursor=` página a página, como a lista de tarefas (`useOpenTasks`) e o quadro (`useReadPages`) já fazem; a primeira parte deixou como achado que as duas leituras repetem o mesmo laço.
- **Opções**: 1) um gancho genérico `usePagedList` em `shared/hooks` (primeira página, "carregar mais", releitura ao voltar para a aba, resposta atrasada descartada), usado pela lista de execuções e pelo `useOpenTasks`, que passa a ser uma linha sobre ele, com a mesma interface; ganha uma leitura paginada só para as duas telas de processo, sem copiar o laço uma terceira vez (rule `typescript`: "problema igual, solução igual"); perde: o `useOpenTasks` muda por dentro. 2) copiar o `useOpenTasks` para as execuções; perde: três cópias do mesmo laço. 3) trocar também o `useReadPages` do quadro; perde: mexe em 5 arquivos do quadro fora do pedido (fica como achado).
- **Escolhida**: 1.
- **Fonte**: `shared/process/use-open-tasks.ts`; retorno da primeira parte do painel, achado 7 (Escoteiro); rule `typescript` da raiz.

#### PB6. Os nomes de cartão, quadro e processo na tela "Execuções" (11/12, 07:28)

- **Questão**: a execução traz só ids (`cardId`, `boardId`, `processId`) e o `processName`; a tela "Tarefas" já resolve os mesmos nomes por `useTaskSubjects` (PA13).
- **Opções**: 1) subir o gancho para `processos/use-card-subjects.ts` (`useCardSubjects`, com as linhas como `{ cardId }`), usado pelas duas telas; ganha a mesma leitura e o mesmo texto; perde: renomear o gancho nos 4 arquivos de tarefas. 2) importar de `processos/tarefas` na tela de execuções; perde a colocalização (rule `file-organization`: dois consumidores em pastas diferentes sobem para a pasta comum). 3) só os ids: perde a tabela legível.
- **Escolhida**: 1. O arquivo antigo foi para a lixeira (cópia em `/tmp/claude-backups/20261211_072804/`).
- **Fonte**: `processos/tarefas/use-task-subjects.ts`; relatório da 03, PA13; rule `file-organization`.

#### Nota sobre as entradas PB7 a PB12

As escolhas PB7 a PB12 foram feitas entre 07:28 e 07:39 de 11/12, enquanto o código delas era escrito, e só registradas às 07:39, em lote: falha minha contra a rule `decision-report` (registro no exato momento). A hora de cada uma abaixo é a do registro; as opções e o porquê são os da hora da escolha.

#### PB7. Onde ficam os pedidos de pausar, retomar e cancelar (registrada 11/12, 07:39)

- **Questão**: a seção do cartão (`quadro`) e o diagrama (`processos/execucao`) oferecem os mesmos três pedidos ao `run`, e `quadro` e `processos` não se importam.
- **Opções**: 1) um componente só, `shared/process/run-controls.tsx`, usado pelas duas telas; ganha um texto e uma regra de chave da intenção; perde: `shared/process` ganha mais um componente de tela (como a janela de decisão da PA10). 2) uma cópia em cada tela; perde duas cópias do mesmo pedido.
- **Escolhida**: 1.
- **Fonte**: `apps/frontend/backoffice/AGENTS.md` ("O que os dois dividem mora em `src/shared/process`"); rule `file-organization`; relatório da 03, PA10.

#### PB8. O que o diagrama da execução marca, lido do `run` (registrada 11/12, 07:39)

- **Questão**: o diagrama (ADR 0017) marcava as etapas pelo motor do navegador (`stepStates`: fichas, junções, etapas atravessadas); o `run` devolve as etapas em curso (`activations`) e a linha do tempo, onde a etapa resolvida é o fato `run.step-decided.v1` com `step` e `exits`.
- **Opções**: 1) marcar concluída a etapa de cada `run.step-decided.v1`, com as saídas dele percorridas (a chave da saída é o `sourceHandle` da ligação, como o visualizador já faz), e ativa a de cada `activation`; o painel do bloco mostra, das etapas tocadas, os registros de resolução; a linha do tempo é lida até 10 páginas (200 fatos); ganha o diagrama inteiro sem regra de execução no painel; perde as marcas das etapas atravessadas sozinhas (início, junção, decisão automática) e da espera numa junção, que o `run` não devolve. 2) pedir ao `run` uma rota com o estado de cada etapa; perde: muda o backend, fora dos arquivos deste agente.
- **Escolhida**: 1. **Lacuna para o mantenedor**: sem as etapas atravessadas e as esperas em junção no contrato do `run`, o diagrama da execução mostra menos que o da simulação; uma consulta do estado por etapa no `run` fecharia isso.
- **Fonte**: OpenAPI do `run` (`RunResponse.activations`, `TimelineEntryResponse`); `packages/run-persistence/.../EventBodies.java` (corpo do `run.step-decided.v1`); `processos/viewer/run-marks.ts` (`sourceHandleOf`); relatório da 03, L4.

#### PB9. A simulação do editor sem o roteiro compilado (L4) (registrada 11/12, 07:39)

- **Questão**: a simulação (`simulation-run.tsx`, `simulation-step-details.ts`) compilava o desenho no roteiro do motor (`planOfDocument`, `compilePlan`, `allPlaces`) só para ter, de cada etapa, o endereço, o nome e o tipo.
- **Opções**: 1) uma leitura do desenho só para a tela, `processos/viewer/document-steps.ts`: percorre os blocos do desenho publicado e os de dentro dos subprocessos (`data.process`, onde a versão chamada também vem copiada), sem anotação nem exceção; os tipos de apresentação (`StepRef`, `ExitKey`, `StepState`, `StepStates`, `RunEvent`, `DataEntry`, `stepRefOf`, `stepRefPath`, `exitKey`) passam para `shared/process/step-marks.ts`; ganha a saída de `plan.ts`, `plan-compile.ts`, `engine-places.ts`, `engine-states.ts`, `run.ts` e `run-data-view.ts` sem quebrar a simulação; perde nada que a tela usasse. 2) manter `plan-compile.ts` só para a simulação; perde, contra a regra L4 ("sai toda lógica de execução").
- **Escolhida**: 1.
- **Fonte**: relatório da 03, L4; inventário, achado 3; `processos/model/blocks.ts` (`CalledProcess`: "o desenho dela vai copiado em `process`").

#### PB10. A releitura dos vínculos depois do `412` (pedido do orquestrador) (registrada 11/12, 07:39)

- **Questão**: o texto do `412` diz "A tela já mostra a versão atual; faça a mudança de novo", mas a seção "Processos vinculados" não relia; e o rascunho aberto carrega a versão antiga no `If-Match`, então tentar de novo falharia outra vez.
- **Opções**: 1) no `412` da ativação ou da remoção, fechar a edição ou a confirmação, mostrar o aviso do `412` e reler os vínculos sem tirar a lista da tela (`reread` no `useBoardBindings`); ganha o texto verdadeiro e a próxima tentativa sobre a versão nova; perde o rascunho que a pessoa montou. 2) reler e manter o formulário aberto; perde, porque o rascunho seguiria com a versão antiga e o `If-Match` falharia de novo. 3) reler pelo `retry`, que mostra o carregamento; perde a lista da tela durante a leitura.
- **Escolhida**: 1, com os ganchos `useBindingActivation` e `useBindingRemoval` recebendo `{ on, onStale }`.
- **Fonte**: mensagem do orquestrador; `shared/api/board-errors.ts` (`precondition_failed`); `bindings/use-binding-activation.ts` e `use-binding-removal.ts`.

#### PB11. A `BindingsList` em arquivo próprio (pedido do orquestrador) (registrada 11/12, 07:39)

- **Escolhida**: `quadro/bindings/bindings-list.tsx`, com a `BindingsList` (agora exportada), o `NothingPublished`, o `activatedText` e o texto da remoção; o `process-bindings-field.tsx` ficou com a leitura e os estados (139 linhas); a lista tem 196. Opções: 1) só a lista e o que ela usa; 2) também o `ReadingFailure`; perde, porque ele é da seção (falha de leitura), e não da lista. Escolhida 1.
- **Fonte**: mensagem do orquestrador; rule `file-size-limits`.

#### PB12. A recusa do processo e a marca `interrupting` na decisão (pedido do orquestrador) (registrada 11/12, 07:39)

- **Questão**: o `task` passou a devolver `rejection` na tarefa, `interrupting` em cada exceção e `state` (`decided` ou `open`) no recibo.
- **Opções**: 1) na janela de decisão (a mesma das tarefas, da visão "Etapas", da seção do cartão e do filho): o motivo da recusa em alerta no topo; cada exceção com o efeito ao lado do nome ("interrompe a etapa" ou "abre um caminho a mais, e a etapa continua"); o aviso depois da decisão pelo `state` do recibo ("Exceção acionada. A etapa continua aberta…" ou "Decisão gravada…", em `shared/process/use-task-to-decide.ts`, `decidedText`); a exceção sem a marca vale como interruptiva; ganha a mesma leitura nas quatro telas; perde nada. 2) só na tela de tarefas; perde as outras três.
- **Escolhida**: 1. A seção do filho também mostra a recusa.
- **Fonte**: mensagem do orquestrador; OpenAPI do `task` (`StepException.interrupting`, `TaskResponse.rejection`, `DecisionReceiptResponse.state`).

#### PB13. Como conferir as telas novas antes da retirada (11/12, 07:39)

- **Questão**: pelo PB1, o painel não compila inteiro entre o 03.27 e o 03.29; o pedido manda o `test` filtrado nos passos 1 e 2.
- **Opções**: 1) rodar só os specs novos e os que mudaram por causa deles (o Vitest compila arquivo a arquivo, sem checar tipos), pela trava e pelo `heavy-run`, e deixar o `tsc` e o `lint` para o fim do 03.29, quando o painel volta a compilar; ganha a conferência do comportamento a cada passo; perde a checagem de tipos até o fim. 2) rodar o `tsc` a cada passo; perde, porque acusaria centenas de erros dos arquivos que a retirada apaga.
- **Escolhida**: 1. Rodadas: 11/12, 07:30 (6 arquivos, 27 de 42 testes; 15 falhas de `toBeInTheDocument`, que o projeto não tem: troquei pelas asserções do projeto) e 07:37 (6 arquivos, 62 testes, todos passando).
- **Fonte**: briefing ("filtrado nos passos 1 e 2"); `apps/frontend/backoffice/AGENTS.md`, "Testes" (sem `jest-dom`); logs em `/tmp/claude-1000/s/543096109970/scratchpad/b-test1.log` e `b-test2.log`.

#### PB14. O que sai na retirada (D2) e como a lista foi feita (11/12, 07:41)

- **Questão**: a lista do inventário (seção 3, mais os 8 de fora da lista, seção 4.4 e 7.3), a da primeira parte do painel e a do retorno do 03.22, com as regras L4 e L5 para os arquivos `sai (?)`.
- **Opções**: 1) montar a lista pelo grafo de imports do `src` (o mesmo método do inventário): os arquivos de execução, leitura de execuções, vínculo e marcos no navegador; os de transição (`legacy-api.ts`, intenções, leitores); os que ficaram sem importador de produção por causa deles (`model/activity.ts`, `history.ts`, `child-inherit.ts`, `activity-process.ts`, `shared/process/run-data-list.tsx`); os specs dedicados a cada um (mesmo nome, variantes `engine-*`, `plan-compile-*`, `board-runs-*`, `kanban-process-*`); e as telas antigas de execuções (`remote-run-diagram`, `use-remote-run`, `run-unavailable`, `use-board-runs`, `run-links`, os kits e os specs delas); os specs do visualizador (`process-run-viewer`, `run-marks`, `run-step-panel`) e o `catalog-label-requests.spec.ts` ficam e mudam só os imports; ganha uma lista conferível, sem arquivo vivo apagado; perde nada. 2) apagar só a lista do plano e corrigir o resto à mão; perde, porque os 8 arquivos de fora da lista (inventário, achado 2) impedem o painel de compilar.
- **Escolhida**: 1: 211 arquivos rastreados para a lixeira (105 de produção e de apoio de teste, 106 specs), lista em `/tmp/claude-1000/s/543096109970/scratchpad/b-trash-list.txt`; nenhum não rastreado entre eles (conferido com `git ls-files --error-unmatch`). Depois, o `service-process-commands.spec.ts` (testava o motor nos comandos do quadro).
- **Fonte**: `plans/backend/03-inventario.md`, seções 3, 4 e 7.3; retorno da primeira parte do painel ("Arquivos antigos que deixaram de ser usados"); retorno do 03.22 ("O que o painel precisa tirar"); grafo de imports em `/tmp/claude-1000/s/543096109970/scratchpad/b-graph.json`.

#### PB15. Os construtores de quadro de teste de `process-test-data.ts` (11/12, 07:42)

- **Questão**: `quadro/model/process-test-data.ts` sai (inventário, 3.3), mas 20 specs que não são de processo usam dele só construtores de quadro (`processBoard`, `cardOf`, `laneCardIds`, `DONE_LANE`, `CHANGED_AT`).
- **Opções**: 1) o arquivo vira `model/board-test-data.ts` (pelo `git mv`), sem os construtores de processo (`boardProcess`, `runningCard`, `delegatedPair`, `runOf`), e o `processBoard` vira `testBoard`; ganha o nome do que ele é; perde 20 imports trocados. 2) manter o nome antigo; perde: arquivo de "processo" sem processo. 3) copiar os construtores em cada spec; perde, por duplicar.
- **Escolhida**: 1.
- **Fonte**: inventário, 3.3 (`process-test-data.ts`, 47 specs); `grep` dos imports.

#### PB16. O `@bufbuild/cel` do editor e as expressões (regra L5) (11/12, 07:44)

- **Questão**: o editor ainda importava `cel-expressions.ts` e `expression.ts` por `validation-data.ts` (`expressionFinding`, `dataIssues`, `declaredInputs`) e as raízes das expressões por `condition-builder.ts`, `available-data.tsx` e `data-fields.tsx`.
- **Fatos conferidos**: `dataIssues` e `expressionFinding` não têm consumidor de produção (só o próprio spec e o `data-flow-test-kit.tsx`); a validação do editor em produção é a do `process` (`use-document-validation.ts`); `declaredInputs` é lido do desenho, sem CEL; as raízes (`etapas`, `entrada`) são duas constantes de texto.
- **Opções**: 1) pela L5: `dataIssues` e `expressionFinding` saem com o `validation-data.ts` e o spec dele; `declaredInputs` vai para `processos/model/declared-inputs.ts` (com spec), as raízes para `processos/model/expression-roots.ts` (só o editor as usa: colocalização), e `shared/process/expression.ts` e `cel-expressions.ts` saem; o kit dos testes de dados do painel de propriedades passa a receber os problemas que a validação do serviço devolveria (`issues`), e os três testes que dependiam da checagem local passam o problema com a chave que o painel procura; ganha nenhum CEL no navegador e o `@bufbuild/cel` e o `@bufbuild/protobuf` fora do catálogo; perde os testes da regra de dados no painel, que já são do `process` (`ValidationParityTest`). 2) manter `dataIssues` só para os testes; perde, porque manteria a biblioteca no `package.json` por código sem uso.
- **Escolhida**: 1. A paridade TypeScript do `cel-expressions.conformance.spec.ts` sai junto; o `packages/contracts/README.md`, que o cita, é de outro escopo (pendência para quem orquestra).
- **Fonte**: relatório da 03, L5; inventário, seção 5; `processos/properties/expression-input.tsx` (`itemIssue`: `${code}:${nodeId}:${itemId}`); `data-mappings-editor.tsx` (código `data-input-expression`).

#### PB17. Os testes do histórico e da leitura do armazenamento no navegador (11/12, 07:49)

- **Questão**: `model/activity.ts` (`withActivity`, o histórico gravado no navegador) e `model/stored-items.ts` (`toLanes`, `toConfig`, leitura do `localStorage`) já não tinham importador de produção antes desta entrega (inventário, 4.2: "código morto", "resto da 01"; só `board-change.ts` usava o `activity.ts`) e dependem do motor (`activity-process.ts` e os leitores de processo). Seis specs que testam outras coisas também usavam os dois em alguns casos.
- **Opções**: 1) os dois arquivos saem (PB14), e saem dos specs só os casos que exercitam esse código: o `wip-limit.spec.ts` inteiro (os três casos são do histórico e da leitura gravada), "lê o recurso de limite gravado na coluna" (`board-settings-limit.spec.ts`), "registra a troca de tipo no histórico do card" e "lê o tipo gravado no card e o catálogo" (`card-types.spec.ts`) e o bloco "histórico de responsável e anexos" (`card-extras.spec.ts`); ganha nenhum teste de comportamento que o painel não tem mais (o histórico vem do `board` desde a 01, e o quadro não lê mais o navegador); perde nada. 2) manter `activity.ts` e `stored-items.ts` sem o processo só para os testes; perde, porque manteria código morto vivo pelos testes.
- **Escolhida**: 1. Não é teste apagado por falhar: o código que eles descrevem sai (mesmo critério da M12).
- **Fonte**: inventário, 4.2 (`board-change.ts`, `stored-items.ts`) e achado 2; relatório da 03, M12; `AGENTS.md` da raiz ("Se o teste estiver errado, explique por quê antes").

#### Nota sobre as entradas PB18 a PB20

As escolhas PB18 a PB20 foram feitas entre 07:49 e 07:54 e registradas juntas às 07:54 (a hora abaixo é a do registro).

#### PB18. O critério "rg não acha engine, board-run, legacy" e o `legacy` do editor (11/12, 07:54)

- **Questão**: depois da retirada, `rg -i 'engine|board-run|legacy' apps/frontend/backoffice/src` ainda acha `legacyDuration`, `LEGACY_UNITS`, `LEGACY_CHANNELS`, `LEGACY_OUTCOMES` e `LEGACY_MESSAGING_APP_CHANNEL` em `processos/model/draft-fields.ts` (e nos specs dele e do `draft.spec.ts`): é a leitura que o editor faz do formato antigo do desenho (duração escrita como "48 horas", canal e desfecho antigos), e não o motor do navegador.
- **Opções**: 1) manter os nomes e dizer no retorno que esses acertos não são do motor; ganha nenhuma mudança fora do pedido; perde o `rg` limpo ao pé da letra. 2) renomear os identificadores do editor para o `rg` ficar vazio; ganha o critério literal; perde: mexe no editor sem motivo de comportamento (rule "faça o que foi pedido").
- **Escolhida**: 1. Nenhum outro acerto: os campos `legacyBindings` que restavam em dois specs saíram.
- **Fonte**: saída do `rg`; `processos/model/draft-fields.ts`, linhas 48 a 174.

#### PB19. A prop `author` do quadro (11/12, 07:54)

- **Questão**: a prop `author` ("Nome de quem age nos processos dos cards") descia de `service-board-workspace.tsx` até o `CardDetails` só para o motor do navegador gravar quem agiu; sem ele, ficou sem leitor.
- **Opções**: 1) tirar a prop dos 6 arquivos (`service-board-workspace`, `service-kanban-board`, `kanban-board-layout`, `board-overlays`, `card-details-panel`, `card-details`); ganha nenhum dado sem uso descendo pela árvore; perde nada (o autor das decisões é o do token, no servidor). 2) deixar a prop sem uso; perde, porque é "o que ficou sem uso" do pedido.
- **Escolhida**: 1.
- **Fonte**: `grep` da prop; pedido ("saem o motor do navegador e o que ficou sem uso").

#### PB20. `@bufbuild/cel` e `@bufbuild/protobuf` fora do catálogo (11/12, 07:54)

- **Escolhida**: com nenhum import no painel (conferido com `rg`), as duas saem do catálogo (`pnpm-workspace.yaml`) e do `package.json` do backoffice; o lockfile foi atualizado só pelo `pnpm install --offline` (4 pacotes a menos, 42 linhas a menos no `pnpm-lock.yaml`). Opções: 1) `--offline`, sem rede, porque só sai pacote; 2) `pnpm install` com rede; perde nada a mais, mas não precisa. Escolhida 1.
- **Fonte**: `rg bufbuild`; saída do `pnpm install` ("Packages: -4"); relatório da 03, L5.

#### PB21. Destino de cada arquivo das regras L4 e L5 (11/12, 07:58)

Regra L4: sai toda lógica de execução; os tipos e as funções de desenho que a tela ainda usa vêm do contrato da API ou ficam num módulo só de apresentação. Regra L5: o que o editor calculava com CEL vem da validação do `process`; o que é só leitura de texto fica como função simples.

| Arquivo                                                                                                                                     | Destino                              | Para onde foi o que a tela usava                                                                                                                                                                              | Fonte    |
| ------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | -------- |
| `shared/process/plan.ts`                                                                                                                    | sai                                  | `StepRef`, `ExitKey`, `STEP_REF_SEPARATOR`, `stepRefOf`, `stepRefPath` e `exitKey` para `shared/process/step-marks.ts` (apresentação); `StepKind`, `PlanStep`, `ProcessPlan` e o resto, sem uso fora do motor | L4; PB9  |
| `shared/process/run.ts`                                                                                                                     | sai                                  | `RunEvent` e `RunEventKind` (registros do painel do diagrama) para `step-marks.ts`; `ProcessRun` e afins vêm do contrato do `run` (`shared/api/run-contract.ts`)                                              | L4       |
| `shared/process/engine-states.ts`                                                                                                           | sai                                  | `StepState` e `StepStates` para `step-marks.ts`; o cálculo (`stepStates`) sai: o estado vem do `run` (PB8) e, na simulação, da resposta do `process`                                                          | L4; PB8  |
| `shared/process/engine-places.ts`                                                                                                           | sai                                  | `allPlaces` virou `processos/viewer/document-steps.ts` (leitura do desenho, sem roteiro)                                                                                                                      | L4; PB9  |
| `shared/process/run-data.ts`                                                                                                                | sai                                  | `DataValue` e `StepValues` para `shared/process/fields.ts`, o único que os usava                                                                                                                              | L4       |
| `shared/process/run-data-view.ts`                                                                                                           | sai                                  | `DataEntry` para `step-marks.ts`                                                                                                                                                                              | L4       |
| `processos/model/plan-compile.ts` (e o kit)                                                                                                 | sai                                  | nada: a simulação e o diagrama leem o desenho (`document-steps.ts`)                                                                                                                                           | L4; PB9  |
| `processos/version-plan.ts`, `shared/process/version-plan.ts`, `plan-of-document-context.tsx`, `app/(painel)/plan-of-document-boundary.tsx` | saem                                 | nada: o início à mão escolhe o vínculo, e não a versão (o `board` resolve a versão do vínculo)                                                                                                                | L4       |
| `shared/process/catalog.ts`                                                                                                                 | sai                                  | `ProcessVersion` com o roteiro, sem uso                                                                                                                                                                       | L4       |
| `shared/process/expression.ts`                                                                                                              | sai                                  | `STEPS_ROOT` e `INPUT_ROOT` para `processos/model/expression-roots.ts` (só o editor os usa); a porta `ExpressionEngine` e a avaliação saem                                                                    | L5; PB16 |
| `shared/process/cel-expressions.ts`                                                                                                         | sai                                  | nada: a CEL roda só no backend                                                                                                                                                                                | L5; PB16 |
| `shared/process/field-initials.ts`                                                                                                          | sai                                  | nada: o valor inicial é calculado no workflow                                                                                                                                                                 | L5       |
| `processos/model/validation-data.ts`                                                                                                        | sai                                  | `declaredInputs` para `processos/model/declared-inputs.ts`; `dataIssues` e `expressionFinding` saem (a validação é do `process`)                                                                              | L5; PB16 |
| `@bufbuild/cel`, `@bufbuild/protobuf`                                                                                                       | saem do catálogo e do `package.json` | nada                                                                                                                                                                                                          | L5; PB20 |

#### PB22. As falhas da rodada inteira e o que mudou por causa delas (11/12, 08:06)

- **Fatos**: a suíte inteira (343 arquivos, 2.811 testes, 201,65 s, load em torno de 4) deu 5 falhas em 2 arquivos: 4 em `layout/app-sidebar.spec.tsx` (o menu de teste não achava "Execuções") e 1 em `quadro/details/process-section.spec.tsx` ("aguardando a decisão ...", que esperou o aviso além de 1 s; o teste levou 1.061 ms).
- **Opções e escolhida**: o `app-sidebar.spec.tsx` mudou de propósito: a sessão de teste ganhou `executions:read`, porque o item "Execuções" passou a pedir a permissão (03.28) e os quatro casos descrevem o grupo com as execuções; não é teste ajustado para passar (a regra mudou, como na PA17). O `process-section.spec.tsx` não mudou: pela rule `resource-safety`, rodei só ele (com o sidebar) uma vez, com o load em 3,4: 14 testes em 352 ms, todos passando; a falha foi a disputa de CPU da rodada inteira. Alternativa descartada: aumentar o tempo de espera do teste (a rule `testing-conventions` proíbe esconder lentidão com timeout).
- **Fonte**: `/tmp/claude-1000/s/543096109970/scratchpad/b-test-full.log` e `b-test3.log`.

#### Resoluções do orquestrador sobre o retorno da segunda parte do painel

Registradas em 11/12/2026, 08:15, logo depois da leitura do retorno.

- **Diagrama com menos marcas que a simulação (PB8)**: o diagrama da execução (ADR 0017) não marca as etapas atravessadas sozinhas nem a espera numa junção, porque o `run` não devolve o estado de cada etapa. Opções: 1) passo novo 03.28b, depois do agente do 03.23 (dono do `run` agora): a projeção da execução guarda o estado de cada etapa a partir do estado do interpretador (as classes `RunOpenSteps` e `RunStepStates` já estão na `process-graph`, R8), o `GET .../runs/{runId}` o devolve, e o diagrama marca como a simulação; ganha a paridade do diagrama. 2) aceitar a lacuna: perde marcas que o painel mostra hoje, contra a D2. Escolhida: 1.
- **Selo do processo na face do cartão (PB3)**: o selo diz só "Processo em curso", "Início do processo pendente" ou "Etapa delegada"; nome, progresso e atraso saíram, porque ler o `run` cartão a cartão seria uma consulta por cartão. Opções: 1) aceitar até a entrega 08 (projeções e tempo real), que é a dona de uma projeção da execução nos cartões; a seção do cartão mostra tudo ao abrir; ganha nenhuma consulta em massa agora. 2) uma consulta em lote no `run` por quadro: perde, porque antecipa a projeção da 08. Escolhida: 1, destacada ao mantenedor no fechamento.
- **Textos dos estados (PB2)**: derivados do plano e da API, sem a proposta; destacados ao mantenedor para conferência.
- **Critério do `rg` (PB18)**: o `legacy*` de `processos/model/draft-fields.ts` é a leitura do formato antigo do desenho no editor, e não o motor; o critério do 03.29 vale para os nomes do motor (`engine`, `board-run`) e dos campos de transição.
- **README do `contracts`**: a linha do painel na tabela de conformidade saiu, e o texto diz que só o backend avalia CEL. O comentário do `ValidationParityTest.java` que cita o `@bufbuild/cel` fica para o Escoteiro do fechamento (arquivo do `process`, com o agente do 03.23 agora).
- **e2e**: o 03.30 começa agora, com a seção "O que o e2e (03.30) vai precisar" do retorno.

### 03.30: agente do e2e

- **Escolhida** (11/12/2026, 08:16): o e2e começa agora, em paralelo ao agente da implantação, porque simula o BFF e os serviços no navegador (P05) e só toca `apps/frontend/backoffice-e2e/**`; o painel fica fechado para ele (defeito de tela vira relato, e o orquestrador decide a correção). Opções consideradas: esperar a implantação; perde tempo sem ganho, porque o e2e não usa o Floci.

### 03.13d (fim), 03.23 e 03.24: escolhas da implantação e da recuperação, do retorno do agente

Origem: retorno do agente do 03.23 e do 03.24, lido em 11/12/2026, 08:42; retorno completo em `/tmp/claude-1000/s/543096109970/scratchpad/03-23-24-retorno.md`. As escolhas Y1 a Y13 foram registradas pelo agente com a hora lida no relógio e adotadas pelo orquestrador no momento da leitura, antes do passo seguinte. As resoluções do orquestrador vêm depois delas.

#### Y1. Cópia de segurança antes de editar o que não está no git (11/12, 07:15)

- **Questão**: boa parte dos arquivos da minha lista está fora do git (`??`), e a rule global `deletion-policy` e o pedido mandam copiar antes de editar.
- **Opções**: 1) copiar de uma vez todos os não versionados da minha lista e o diff dos versionados, antes da primeira edição; ganha a cópia completa, sem edição esquecida; perde nada. 2) copiar arquivo a arquivo antes de cada edição; perde, porque é fácil esquecer um (O14, R1 e S1 do relatório).
- **Escolhida**: 1. Em `/tmp/claude-backups/20261211_071512/`: 540 arquivos não versionados (lista em `/tmp/claude-1000/s/543096109970/scratchpad/me/untracked.txt`), mais `tracked-uncommitted.diff` e `tracked-staged.diff`.
- **Fonte**: rule global `deletion-policy.md`; `git ls-files --others --exclude-standard`; R1 e S1 do relatório.

#### Y2. 03.13d: como a marca `interrupting` chega ao `task.dispatched.v1` (11/12, 07:17)

- **Questão**: o `run` montava as exceções do formulário com o mesmo `TaskForm.Option` (id e nome) das saídas, sem a marca de interruptiva; o esquema já aceita `interrupting` opcional em cada exceção (X4).
- **Opções**: 1) tipo próprio para a exceção nos dois lados do worker e no núcleo: `TaskForm.ExceptionOption(id, name, interrupting)` no `run-core` (o mesmo nome e a mesma regra do `task-core`, X4) e `EffectView.ExceptionView` na forma serializável do workflow, preenchidos pelo `RunStep.Boundary.interrupting()` da `RunOpenStep`; o `EventBodies` escreve `interrupting` em cada exceção, sempre. Ganha: a marca só onde ela tem sentido e o mesmo modelo do `task`. Perde: a assinatura do `TaskForm` muda (4 arquivos de teste ajustados: `RunSamples`, `EventBodiesTest`, `EngineActivitiesTest` e `EffectViewsTest`). 2) `interrupting` no `Option` comum: perde, porque as saídas da escolha passariam a carregar uma marca sem sentido. 3) mandar a marca só quando falsa: perde a leitura direta do corpo; o esquema aceita os dois.
- **Escolhida**: 1. Determinismo: o workflow monta a forma do mesmo jeito, só com um campo a mais na entrada da atividade `project`; a ordem dos comandos não muda (o replay dos históricos gravados confere).
- **A segunda metade do pedido** (não mandar `task.withdrawn.v1` para a exceção não interruptiva acionada): conferido no código antes de mexer: o interpretador mantém a ficha quando a exceção não interrompe (`RunActions.raise`, `moveOn` com `consume` falso), e o `closedSteps` do workflow só avisa as fichas que saíram; não precisou de mudança de código, só do teste que a prova (`raisingANonInterruptingExceptionKeepsTheStepOpenWithoutWithdrawal`).
- **Fonte**: `packages/contracts/schemas/task.dispatched.v1.json` (X4); `apps/backend/task/core/.../TaskForm.java` (`ExceptionOption`); `packages/process-graph/.../RunActions.java` (`raise`, `moveOn`); `InterpreterWorkflow.closedSteps`.

#### Y3. 03.24 (lacuna 4b): cancelar uma execução cujo workflow nunca começou (11/12, 07:22)

- **Fato conferido**: o `TemporalExecutionEngine.cancel` trata o `WorkflowNotFoundException` como "workflow encerrado, nada a fazer", tanto para o encerrado quanto para o que nunca começou; o `ForwardIntervention` devolve sucesso, a mensagem sai da fila e a projeção fica `cancelling` para sempre. O reconciliador só olha workflows encerrados (S2). E o `RecordRunStart` reentregue (da fila ou da DLQ) iniciaria o workflow de uma execução em cancelamento, sem ninguém para cancelá-lo.
- **Opções**: 1) a porta `ExecutionEngine.cancel` passa a dizer se o motor conhecia a execução (`Uni<Boolean>`; o adaptador, no "não encontrado", confere pelo `describe` se o workflow existe); quando não conhecia, o caso de uso fecha a projeção como cancelada pelo mesmo `ProcessRun.reconcile(Closed(CANCELLED))` que o reconciliador usa (o fato sai em nome de quem pediu, com o motivo dele, e o `run.closed.v1` libera o cartão); e o `RecordRunStart` de uma execução em cancelamento não inicia o workflow: segue o mesmo caminho (cancela no motor, se ele a conhece, ou fecha a projeção). A regra fica num auxiliar do pacote (`Cancellations`) usado pelos dois casos de uso. Ganha: as duas ordens de chegada (cancelamento antes do início, início antes do cancelamento, e o início que volta da DLQ) acabam numa execução cancelada, sem workflow órfão; nenhum estado novo no núcleo. Perde: uma assinatura da porta muda (fake e adaptador), e o `ForwardIntervention` passa a receber o contexto da mensagem e o relógio. 2) estado novo `NotStarted` no `EngineState` e o `describe` antes do cancelamento: perde, porque o `ProcessRun.reconcile` e o reconciliador teriam de tratar um estado que só o cancelamento usa. 3) o reconciliador olhar também as projeções em `cancelling` sem workflow: perde, porque exige o `Scan` que a S2 descartou. 4) iniciar o workflow e cancelá-lo em seguida: perde, porque roda o carregamento do grafo e a projeção de uma execução que a pessoa já cancelou.
- **Escolhida**: 1. **Risco que fica**: uma entrega do início que leu a projeção ativa antes do pedido de cancelamento e chama o motor depois de o cancelamento ter fechado a projeção (janela de milissegundos entre a leitura e o `start` da mesma entrega) deixaria um workflow aberto com a projeção fechada; registrado como lacuna.
- **Fonte**: `TemporalExecutionEngine.onOpenWorkflow` e `cancel`; `ForwardIntervention`, `RecordRunStart`, `ReconcileRun` e `ProcessRun.close` (assinatura em nome de quem pediu o cancelamento); S2 do relatório; resolução do orquestrador sobre a lacuna 4b.

#### Y4. 03.23 (R9): como o worker liga o Worker Versioning e quem marca a versão corrente (11/12, 07:25)

- **Questão**: a R9 manda ligar o Worker Versioning na implantação do percurso, com o build id pela tag da imagem, `PINNED` e a versão corrente marcada depois do `apply`; falta onde o worker lê o build id, o que acontece sem ele e quem marca a corrente.
- **Evidência**: `javap` do `temporal-sdk-1.42.0.jar` (`WorkerOptions.Builder.setDeploymentOptions`, `WorkerDeploymentOptions.Builder.setUseVersioning/setVersion/setDefaultVersioningBehavior`, `WorkerDeploymentVersion(String, String)`, `VersioningBehavior.PINNED`); Context7 `/temporalio/documentation` (worker Java com `setUseVersioning(true)` e `PINNED`; "When a Version is current, Workers of that Deployment Version will receive tasks from new Workflows"); `temporal worker deployment set-current-version --help` no container do Temporal local (CLI 1.10.1, Server 1.32.2).
- **Opções para o build id**: 1) configuração própria do worker (`run-worker.versioning.*`, `RUN_WORKER_BUILD_ID`), que o Terraform do ECS preenche com a mesma tag da imagem por um campo novo do registro de serviços (`image_tag_variable`); sem o valor, o worker não é versionado (o `docker:run` e os testes). Ganha: a tag sai de um lugar só (a mesma do `image`), e o worker de desenvolvimento e os testes não dependem de marcar versão. Perde: o worker na AWS sem a variável subiria sem versionamento em silêncio (mitigado: o registro do ECS sempre a declara). 2) a tag gravada na imagem pelo `Dockerfile` (`ARG`/`ENV`): perde, porque a tag é calculada antes do build e muda o contexto de cache, e o `image.sh` não passa `build-arg`. 3) versionamento obrigatório em todo perfil: perde, porque o `docker:run` e o `flociTest` precisariam marcar uma versão a cada partida.
- **Opções para a versão corrente**: 1) target `promote` do `run-worker` (script `scripts/promote-version.sh`), que espera a versão da tag aparecer na deployment (o worker novo já buscando tarefas) e roda `temporal worker deployment set-current-version` pela CLI do container do Temporal local, conferindo depois a corrente; passo explícito da implantação, depois do `apply`. Ganha: o passo que a R9 descreve, visível e repetível, sem o worker se promover sozinho. Perde: um comando a mais na sequência de implantação. 2) o worker marca a própria versão na partida: perde, porque uma imagem com defeito viraria a corrente sem ninguém decidir. 3) `local-exec` no Terraform: perde, porque põe a CLI do Temporal dentro do `apply` e não há provedor do Temporal no repositório (ADR 0029).
- **Escolhidas**: 1 e 1. Nome da deployment: `run-worker` (o da aplicação e da fila de tarefas).
- **Consequência registrada para o mantenedor**: com `PINNED`, cada execução aberta fica presa à versão em que começou; a troca da imagem no ECS (um serviço, uma task) tira do ar a versão antiga, e as execuções abertas nela param até essa versão voltar a ter worker ou até serem movidas de versão (`temporal workflow update-options`). No Floci isso é aceitável (dados locais); na AWS, a implantação precisará manter a versão anterior no ar até drenar, ou trocar para `AUTO_UPGRADE` com `getVersion`.
- **Fonte**: R9 e a resolução do orquestrador; ADR 0029 ("o código do interpretador é versionado pelo Worker Versioning"); `infra/terraform/envs/local/services/main.tf` (a tag da imagem); `apps/backend/run/worker/scripts/smoke-local.sh` (a CLI pelo `docker compose exec temporal`).

#### Y5. Falha da segunda rodada do `run-worker`: um teste que estourou a espera (11/12, 07:29)

- **O que falhou**: `TemporalExecutionEngineTest.confirmsTheMilestoneOnceAndIgnoresAClosedWorkflow`, "o workflow não chamou a atividade a tempo" (a espera de 10 s do `FakeActivities` pelo resultado do cancelamento), na rodada de `run-core` e `run-worker` juntos (log `/tmp/claude-1000/s/543096109970/scratchpad/me/val2.log`). O `run-core` passou inteiro (102 testes).
- **Conferência**: a classe sozinha, uma vez, pela trava: 6 testes, 0 falha, o caso em 0,8 s (`val3.log`); carga medida logo depois: load 1,83 (8 CPUs).
- **Opções**: 1) tratar como espera estourada da rodada (o caso só mudou na segunda chamada de cancelamento, que vem depois da linha que falhou, e a primeira chamada segue o mesmo caminho de antes: `stub.cancel()` sem exceção) e conferir de novo na rodada final do `run-worker`, que é obrigatória depois dos testes de recuperação; ganha nenhuma rodada inteira repetida agora; perde: a confirmação fica para a rodada final. 2) repetir já a suíte inteira: perde, pela rule `resource-safety` (não repetir a suíte por um teste que estourou o tempo).
- **Escolhida**: 1.
- **Fonte**: relatórios XML do `run-worker`; `FakeActivities.WAIT_SECONDS` (10 s); rule global `resource-safety.md`.

#### Y6. 03.24: forma dos testes de recuperação (11/12, 07:33)

- **Questão**: onde e como provar, contra o Floci e o Temporal local, que o início, o pedido de marco, a confirmação do marco e a decisão entregues de novo, e o worker reiniciado no meio do percurso, produzem um efeito só.
- **Fatos conferidos**: o pedido de marco reentregue ao `board-consumer` já tem prova no `FlociCommandsTest.movesTheCardToTheMilestoneColumnOnceEvenWithTheMessageRepeated` (K21: uma resposta só, o cartão uma vez na coluna); o workflow descarta a resposta de marco repetida pelo `eventId` (`InterpreterWorkflow.milestoneAnswered`) e o `ConfirmMilestone` só a entrega enquanto a execução espera o marco; a decisão vai como update com o `eventId` como id.
- **Opções**: 1) um arquivo novo no `run-worker`, `FlociRecoveryTest` (tag `floci`, perfil `FlociProfile`, rodado pelo `prove-start.sh`), com as mensagens entregues direto à rota de cada tipo (como o driver da fila), conferindo a revisão da projeção e a contagem de cada fato na linha do tempo; o pedido de marco fica com o teste do `board-consumer` que já existe; o reinício com um worker próprio do teste numa fila de tarefas só dele (`run-worker-floci-restart`), desligado com a execução esperando a etapa, a decisão entregue com o worker fora do ar e um worker novo ligado em seguida (o novo refaz o histórico); a lacuna 4b nas duas ordens de chegada. Ganha: nada no barramento compartilhado, o worker da aplicação intacto para as outras classes do mesmo Quarkus, e o reinício determinístico. Perde: o reinício é de um worker do processo de teste, e não da task do ECS. 2) reiniciar a task do ECS no meio do smoke do percurso: ganha o reinício real; perde o determinismo (a hora do reinício contra a hora das mensagens) e não é `flociTest`. 3) parar o `WorkerFactory` da aplicação: perde, porque a fábrica parada não volta, e as outras classes do mesmo perfil ficariam sem worker.
- **Escolhida**: 1. Para a versão 1 da prova ter um marco, a segunda etapa do documento do `prove-start.sh` ganhou `milestone: "Em conferência"`; os testes que já existiam mandam a lista de marcos vazia, e o workflow só espera o marco que a lista traz (efeito nenhum neles). A execução que nunca chega ao motor nasce pelo `RecordRunStart` com o `FakeExecutionEngine` dos test fixtures do `run-core` (a projeção gravada, o início perdido).
- **Fonte**: rule `testing-conventions` e `services-java` ("Teste de integração contra o Floci"); `FlociInterventionsTest` e `FlociRunStartTest` (o molde); `FlociCommandsTest` do `board-consumer`; `InterpreterWorkflow.milestoneAnswered`; `ProcessRun.awaitsMilestone`.

#### Y7. 03.23 (E23): forma do smoke do percurso (11/12, 07:34)

- **Questão**: o que o target de smoke do percurso no projeto `run` (E23) publica, como espera cada salto assíncrono e o que confere.
- **Opções para o processo**: 1) Início, uma tarefa (`Analisar pedido`) e o Fim com o marco `Concluído` ligado à coluna de mesmo nome; ganha o percurso pedido inteiro (tarefa humana, marco ligado a coluna, encerramento) com o menor desenho, e o cartão termina na coluna do marco pelo `board-consumer`; perde: o marco fica no último nó, e o "processo seguindo depois do marco" é só o encerramento. 2) duas tarefas com o marco na segunda: ganha o marco no meio; perde uma decisão a mais e não acrescenta salto novo (o marco no meio já é provado no `FlociRecoveryTest` e no 03.14).
- **Opções para a espera**: 1) laço com prazo (`JOURNEY_WAIT_SECONDS`, 90 s) lendo a API de cada serviço (a tarefa aberta no `task` pelo quadro, o cartão no `board`, a execução no `run`), pela mesma sessão de uma pessoa descartável; ganha o percurso visto como o painel o vê, pelo BFF de cada dono, sem ler tabela; perde nada. 2) ler as tabelas e as filas pelo SDK: perde, porque não prova as rotas de leitura.
- **Escolhidas**: 1 e 1; o target `smoke:journey` do `run` (`scripts/smoke-journey.sh`), no molde do `prove-start.sh` (pessoa, workspace e limpeza direta nas tabelas e no bucket na saída), imprimindo o tempo de cada trecho (movimento até a tarefa, decisão até o cartão na coluna e até o encerramento, e o total). Cartão criado em `Entrada` e movido para `Triagem` (a coluna de gatilho), como o pedido descreve.
- **Fonte**: E23; plano 03, 03.23; `apps/backend/run/worker/scripts/prove-start.sh` e `apps/backend/board/scripts/smoke-local.sh` (molde); OpenAPI do `board` (`BindingRequest`, `CardResponse.runId`), do `task` (`DecisionRequest`) e do `run` (`RunResponse.closing`).

#### Y8. Implantação do `process`: o grafo do Gradle estourou os 120 s do Nx (11/12, 07:39)

- **Fato**: `pnpm nx deploy process` falhou antes de qualquer tarefa, com "Gradle project graph generation timed out after 120 seconds" (log `/tmp/claude-1000/s/543096109970/scratchpad/me/deploy-process.log`); o `access` tinha implantado 4 min antes. Logo depois, o load estava em 2,75 e outro agente esperava a trava para rodar os testes do painel.
- **Opções**: 1) repetir o mesmo comando com `NX_GRADLE_PROJECT_GRAPH_TIMEOUT=300` (a saída que o próprio Nx sugere, e não um limite do `heavy-run`); ganha a implantação sem mudar o que ela faz; perde nada. 2) `NX_GRADLE_DISABLE=true`: perde, porque o `deploy` depende do `build` do Gradle, que vem do plugin. 3) `gradlew --stop` e `clean`: perde, porque não há daemon (`GRADLE_OPTS=-Dorg.gradle.daemon=false`) e o `clean` jogaria fora o build de todos os projetos.
- **Escolhida**: 1, para esta e as próximas implantações pelo Nx.
- **Fonte**: mensagem do Nx no log; rule `agent-orchestration` (os limites que não se mudam são os do `heavy-run`).

#### Y9. 03.23: a tag da imagem fixada do build ao `promote` (11/12, 07:42)

- **Questão**: a tag sai do conteúdo de `apps/backend` e `packages` (`tools/container/image-tag.sh`), e o `apply` a recalcula pelo `data.external`; qualquer edição entre o `docker:build` e o `apply` faria o Terraform pedir ao ECR uma tag que não foi publicada.
- **Opções**: 1) calcular a tag uma vez e passá-la explícita a todos os passos (`IMAGE_TAG` no `docker:push-floci` e no `promote`, `TF_VAR_image_tag` no `plan` e no `apply`); ganha os quatro passos com a mesma tag, mesmo que um script mude no meio; perde nada. 2) confiar no recálculo: perde, porque o próprio `promote-version.sh` foi corrigido depois do `apply` (Y10), e a tag recalculada já seria outra.
- **Escolhida**: 1. Tag `sha-c811b41-dirty-1540e7380971`.
- **Fonte**: `tools/container/image-tag.sh` (`IMAGE_TAG` tem precedência); `infra/terraform/envs/local/services/main.tf` (`var.image_tag` antes do `data.external`).

#### Y10. Correção no `promote-version.sh`: o nome do campo da versão corrente (11/12, 07:44)

- **Fato**: a primeira rodada do `promote` marcou a versão (o `describe` mostra a corrente), mas a conferência leu um campo que não existe e falhou ("a versão corrente de run-worker é nenhuma"). O CLI 1.10.1 devolve `routingConfig.currentVersionBuildID`.
- **Opções**: 1) ler o campo que o CLI devolve, conferido na saída real; ganha a conferência certa; perde nada. 2) tirar a conferência: perde a prova de que a marca valeu.
- **Escolhida**: 1; a segunda rodada passou (`set-current-version` de novo na mesma versão não falha).
- **Fonte**: `temporal worker deployment describe --name run-worker -o json` no container do Temporal local; `/tmp/claude-1000/s/543096109970/scratchpad/me/promote.log`.
- **Nota sobre as horas de Y9 e Y10**: as duas entradas foram gravadas às 07:56; a hora do título é a do relógio no momento da escolha, lida na saída de `date` dos comandos da etapa (07:42:01 no cálculo da tag; 07:44:28 na segunda rodada do `promote`).

#### Y11. Os smokes do `run` e do `task` esperavam a rota mínima (11/12, 07:58)

- **Fato**: `pnpm nx smoke run` e `pnpm nx smoke task` falharam em 2 de 5 verificações cada: a lista de `/v1/workspaces/smoke-workspace/...` com o token de uma pessoa sem workspace esperava `200` e `[]`, e veio `403`. O smoke é da época da rota mínima (sem consulta de permissão); hoje as rotas consultam o `access` (03.21), e o `403` é o certo para quem não é membro. Os outros smokes (`access` 37, `process` 114, `board` 47, `backoffice-bff` 65 verificações) passaram.
- **Opções**: 1) reescrever os dois smokes no molde do `board`: a pessoa descartável no grupo `platform-admins`, o `403 forbidden` no workspace alheio, e um workspace novo no `access` com a pessoa como Administrador, onde a lista responde `200` com `[]`; na saída, apagam a pessoa e o workspace no `access`. Ganha o que a rota faz hoje provado, inclusive a recusa. Perde nada. 2) só trocar o esperado para `403`: perde a prova da lista de verdade com token.
- **Escolhida**: 1, nos dois arquivos (`apps/backend/run/scripts/smoke-local.sh` e `apps/backend/task/scripts/smoke-local.sh`, versionados).
- **Fonte**: `/tmp/claude-1000/s/543096109970/scratchpad/me/smoke-run.log` e `smoke-task.log`; `apps/backend/board/scripts/smoke-local.sh` (molde); 03.21 no plano.

#### Y12. Falha da 1ª rodada do `flociTest` do `run-worker`: o estado do workflow lido cedo demais (11/12, 08:07)

- **O que falhou**: `FlociRecoveryTest.aWorkerRestartedInTheMiddleOfTheRunPicksItUpWithOneEffectEach`: "expected WORKFLOW_EXECUTION_STATUS_COMPLETED but was RUNNING", lido logo depois de a projeção fechar como concluída. Os outros 5 casos do arquivo e os 8 testes que já existiam passaram (log `/tmp/claude-1000/s/543096109970/scratchpad/me/floci-run-worker.log`).
- **Causa**: a última atividade do workflow fecha a projeção, e o workflow conclui um instante depois; o teste leu o estado do motor sem esperar. O erro era do teste que nasceu nesta sessão, e não do worker: a projeção estava `completed` e as contagens ainda não tinham sido conferidas.
- **Opções**: 1) esperar o workflow sair de `RUNNING`, com o mesmo prazo e a mesma pausa das outras esperas (como o `statusOf` do `FlociInterventionsTest`); ganha a leitura do estado final; perde nada. 2) tirar a asserção do estado do motor: perde a prova de que o workflow terminou depois do reinício.
- **Escolhida**: 1 (`finalStatusOf`).
- **Fonte**: relatório XML do `flociTest`; `FlociInterventionsTest.statusOf`.

#### Y13. Falha do `flociTest` do `board-consumer` com `-Pdeployed=true`: reportada, não corrigida (11/12, 08:41)

- **O que falhou**: `FlociFollowChildrenTest.theDeployedConsumerMovesTheParentFromTheStream` (só roda com `-Pdeployed=true`), "expected 1 but was 0" no `causedBy(eventId)` (linha 192), com o pai já na coluna de conclusão (a linha 189 passou). Repetido sozinho uma vez (08:38, load 0,79): a mesma falha. Os outros 6 testes do `board-consumer` passaram.
- **O que achei**: o log da Lambda implantada (`board-consumer-local-stream`, código de hoje) mostra "Parent card followed its children to the done column eventId=2c750787-... childId=card-65da1a73-... parentId=card-a5f5fa57-..."; o item da outbox do movimento do pai (`WS#w-floci-...#OUTBOX#d597df5d`) está na tabela, com `actor` `system` e `causationId` `2c750787-...`, o `eventId` do fato do filho. Ou seja, a Lambda fez o efeito certo, uma vez, com a causa certa; o teste não o achou na leitura feita logo depois de ver o pai na coluna. É o mesmo sintoma da O21 (o `causedBy` igual a 0 com o pai já movido pela Lambda), que já existia antes desta sessão. Hipótese, não provada: o Floci deixa ver os itens de uma `TransactWriteItems` um a um, e o cartão aparece antes do item da outbox.
- **Opções**: 1) reportar com a evidência e deixar o teste como está; ganha não mudar um teste existente sem a causa provada (rule `testing-conventions` e `AGENTS.md`: teste só muda quando está errado, explicado antes); perde o `flociTest` com `-Pdeployed` vermelho até a decisão. 2) o teste esperar o item da outbox com prazo, como faz com a coluna do pai: ganha o verde; perde, porque muda um teste de outro passo por uma hipótese sobre o Floci. 3) rodar sem `-Pdeployed`: perde a prova da Lambda implantada, que o pedido quer depois da implantação.
- **Escolhida**: 1. Recomendação a quem orquestra: provar a hipótese com uma sonda pequena (uma `TransactWriteItems` de dois itens e uma leitura em laço) e, se ela se confirmar, a opção 2 no teste, com o `WORKAROUND(floci-2.6.0)` registrado na tabela do que o Floci suporta.
- **Fonte**: `apps/backend/board/consumer/build/test-results/flociTest`; `/tmp/claude-1000/s/543096109970/scratchpad/me/floci-board-consumer.log` e `floci-board-consumer-2.log`; `docker logs` do container da Lambda; `aws dynamodb scan` da tabela do `board`; O21 do relatório.

#### Resoluções do orquestrador sobre o retorno da implantação e da recuperação

Registradas em 11/12/2026, 08:44, logo depois da leitura do retorno.

- **Documentação (pendência 1)**: o ADR 0029 descreve o Worker Versioning em operação (build id pela tag da imagem, `PINNED`, o alvo `promote`) e a consequência na troca de imagem; o ADR 0040 ganhou o cancelamento antes do início. Feito.
- **`PINNED` na AWS (pendência 2)**: decisão do mantenedor na entrega que levar o motor para a AWS (manter a versão anterior até drenar ou passar a `AUTO_UPGRADE`); registrada no ADR 0029 e destacada no fechamento.
- **Execuções antigas sem versão (pendência 3)**: dados locais de antes do Worker Versioning ficam parados; aceito (os dados locais podem ser recriados, decisão anterior do programa).
- **Decisão reentregue depois do encerramento (pendência 4)**: opções: 1) corrigir agora, com teste: a decisão cuja entrega já foi aplicada (mesmo `eventId`) não grava recusa nova quando a execução já fechou; ganha a mensagem que não aconteceu fora do barramento. 2) registrar como lacuna: perde, porque é um efeito em dobro, contra a regra de idempotência do ADR 0032. Escolhida: 1, no próximo agente do `run` (03.28b).
- **Janela de milissegundos entre o início e o cancelamento (pendência 5)**: aceita e registrada; o reconciliador corrige a projeção se o workflow abrir depois do fechamento.
- **Tag da imagem (pendência 7)**: antes de qualquer `apply` novo do `infra-local-services`, `docker:push-floci` e `promote` da tag calculada; vale para o 03.28b e para a conferência pela tela.
- **`flociTest` do `board-consumer` com `-Pdeployed=true` (pendência 8)**: opções: 1) investigar no próximo agente, com uma sonda no Floci (leitura logo depois da gravação feita pela Lambda implantada), e corrigir a causa (no código, se for defeito; no teste, se a leitura do teste estiver errada, com o motivo); ganha o teste verde pela causa. 2) aceitar o vermelho: perde, porque teste vermelho não fecha a entrega. Escolhida: 1.

### 03.28b: agente do estado por etapa e das duas correções

- **Escolhida** (11/12/2026, 08:46): um agente com o 03.28b (estado de cada etapa na projeção, no `GET .../runs/{runId}` como campo opcional, para não quebrar os falsos do e2e em curso, e no diagrama), a correção da decisão reentregue depois do encerramento e a investigação do `flociTest` do `board-consumer` com `-Pdeployed=true`; dono do `run`, da `process-graph`, do `board-consumer`, do Terraform de serviços e, no painel, só da tela "Execuções" e do visualizador. Opções consideradas: três agentes separados; perde, porque os itens 1 e 2 mexem no mesmo `run` e o limite é de 3 agentes, com o e2e em curso.

### 03.30: escolhas do e2e, do retorno do agente

Origem: retorno do agente do e2e, lido em 11/12/2026, 08:56; retorno completo em `/tmp/claude-1000/s/543096109970/scratchpad/03-30-retorno.md`. O agente numerou as escolhas como E1 a E15; aqui viram EE1 a EE15, para não colidir com as do realinhamento. Todas foram adotadas pelo orquestrador no momento da leitura, antes do passo seguinte (EE1 a EE3 com a hora marcada pelo próprio agente como "entre as leituras de 08:21 e 08:34"). As resoluções do orquestrador vêm depois delas.

#### EE1: Onde moram os falsos do `run` e do `task` e como eles conversam com o `board` (11/12, gravada entre as leituras de 08:21 e 08:34)

- **Questão**: o `run` e o `task` mudam juntos (a decisão de uma tarefa faz a execução andar), e o `board` reserva a execução (movimento e início à mão), delega a etapa e recebe o fim da execução; os três falsos precisam de um estado em comum, sem ciclo de import (o Biome tem `noImportCycles` como erro).
- **Opções**: (1) uma pasta por serviço, no padrão das que existem (`support/run-service/` e `support/task-service/`, cada uma com o handler por operação e o `fake-*-service.ts` conferido contra o OpenAPI do serviço), e o motor simulado (`support/execution/`) com o estado das execuções e das tarefas; o `board` chega ao motor por uma porta declarada em `board-service/` (o motor a implementa), então nenhuma pasta do `board` importa o motor; ganha a separação por contrato (cada falso confere o próprio OpenAPI) e nenhum ciclo; perde mais arquivos. (2) um falso só para `run` e `task`: perde a conferência separada por serviço e mistura dois contratos num handler. (3) a execução gravada dentro do mundo do `board`: perde, porque o `board` passaria a saber da linha do tempo e das tarefas, que são de outros serviços.
- **Escolhida**: 1.
- **Por quê**: segue o padrão de `board-service/` e `process-service/` (`AGENTS.md` do e2e: "um handler por operação, no arquivo da área") e a separação do backend (ADR 0040: o `board` não lê o estado do `run`).
- **Fonte**: `apps/frontend/backoffice-e2e/AGENTS.md`; `biome.json` (`noImportCycles`); `apps/backend/backoffice-bff/cmd/backoffice-bff/run_routes.go` e `task_routes.go`.

#### EE2: Como a execução simulada anda (11/12, gravada entre as leituras de 08:21 e 08:34)

- **Questão**: depois de cada pedido (início, decisão, pausa, retomada, cancelamento, delegação), o falso do `run` precisa mostrar a próxima situação "como o motor faria" (retorno da segunda parte do painel), mas o e2e não pode repetir o interpretador do `run`.
- **Opções**: (1) roteiro do teste: o teste diz, por processo, as etapas em que a execução para, em ordem (cada parada com uma ou mais etapas abertas, e o fim com o desfecho); o motor simulado abre a parada seguinte quando todas as etapas da atual foram decididas, e tira o nome, o tipo e o formulário de cada etapa do desenho da versão publicada no `process` simulado; ganha o padrão da validação e da simulação do `process` simulado ("respondem o que o teste manda", `AGENTS.md` do e2e) e nenhum interpretador no e2e; perde: o caminho não depende da escolha feita na tela (o teste que escolhe o caminho escreve o roteiro dele). (2) um interpretador do grafo no e2e: perde, porque repete a regra do `run` (e a do CEL, que só o backend avalia). (3) o teste muda o estado à mão depois de cada clique: perde, porque cada teste repetiria o motor.
- **Escolhida**: 1.
- **Por quê**: é o mesmo critério do `process` simulado (a regra do serviço tem teste no backend) e deixa cada teste dizer o caminho que ele percorre.
- **Fonte**: `apps/frontend/backoffice-e2e/AGENTS.md` ("A validação, a simulação e a comparação não repetem a regra do serviço"); retorno da segunda parte do painel, "O que o e2e (03.30) vai precisar".

#### EE3: De quem é cada chamada no caminho `/panel-api/v1/workspaces/{id}/...` (11/12, gravada entre as leituras de 08:21 e 08:34)

- **Questão**: o `board`, o `run` e o `task` dividem o mesmo prefixo, e o mesmo caminho tem dono diferente por método (`GET .../cards/{id}/runs` é do `run`; `POST` do mesmo caminho é do `board`).
- **Opções**: (1) o dono decide pelo método e pelo caminho, como o BFF (`run_routes.go`): cada falso diz se a chamada é dele e devolve a vez (`route.fallback()`) quando não é; ganha a mesma divisão do BFF, sem lista duplicada de caminhos; perde uma mudança pequena no `installServiceFake` (o `owns` passa a receber o método). (2) decidir só pela URL e fazer o `board` repassar ao `run` o `GET .../cards/{id}/runs`: perde, porque o `board` conferiria contra o OpenAPI errado.
- **Escolhida**: 1.
- **Fonte**: `apps/backend/backoffice-bff/cmd/backoffice-bff/run_routes.go` (comentário "`GET .../cards/{cardId}/runs` é do run, e o `POST` do mesmo caminho é do board"); `support/mock-scenario.ts` (o cenário já usa `fallback`).

#### EE4: A sessão padrão e o fixture do `run` e do `task` (11/12, 08:34)

- **Questão**: a sessão padrão precisa das permissões de tarefas e execuções; os falsos novos precisam ligar em todo teste, como os do `board` e do `process`.
- **Opções**: (1) `TASK_PERMISSIONS` e `EXECUTION_PERMISSIONS` exportadas ao lado das do quadro e dos processos e somadas ao `SIGNED_IN_ADMIN`; um fixture automático `runs` (depende de `board` e `processes`), que liga o `board` ao motor pela porta, instala os dois falsos e falha o teste com os desvios do contrato de cada um, já com o roteiro do processo da base e do "Pedido de compra"; ganha o mesmo uso dos fixtures que existem e nenhum teste precisa lembrar de ligar o motor; perde: todo teste paga a leitura dos dois OpenAPI (uma vez por processo de teste, como os outros dois). (2) fixture não automático, pedido só pelos specs de processo: perde, porque uma tela que lê execuções num spec que não pediu o fixture cairia no servidor do painel, fora de qualquer contrato.
- **Escolhida**: 1. A conferência de desvios dos quatro falsos passou para uma função só (`requireContract`), no lugar das duas cópias que havia.
- **Fonte**: `src/support/session-test.ts`; retornos das duas partes do painel ("Sessão padrão").

#### EE5: O e2e passa a depender do `run` e do `task` no grafo do Nx (11/12, 08:34)

- **Questão**: o e2e lê o OpenAPI do `run` e do `task`; sem a dependência, uma mudança no contrato deles não marca o e2e como afetado.
- **Opções**: (1) `run` e `task` em `nx.implicitDependencies` do `package.json` do e2e, ao lado de `board` e `process`; ganha o `affected` certo; perde nada. (2) deixar como está: perde, porque o CI não rodaria o e2e numa mudança de contrato desses dois.
- **Escolhida**: 1.
- **Fonte**: `apps/frontend/backoffice-e2e/package.json` (já lista `board` e `process` pelo mesmo motivo).

#### EE6: O que o `board` simulado guarda da reserva e o `startPending` (11/12, 08:34)

- **Questão**: o falso do `board` precisa da execução reservada no card para a guarda das colunas e para o início à mão.
- **Opções**: (1) o card guarda `run` (`runId`, a chave e a versão do vínculo fixado na reserva) e `delegatedTaskId`; o `startPending` não é guardado e só vale `true` na resposta do comando que reservou, como o `CardResponse` do `board` documenta; o fim da execução libera a reserva e grava a revisão seguinte do card (o `CloseCardRun` grava o card); ganha a mesma semântica do serviço; perde: o teste que edita o card depois do fim do processo precisa da tela relida, como no serviço real. (2) guardar `startPending` no card: perde, porque toda leitura devolveria o início pendente, e o serviço não faz isso.
- **Escolhida**: 1.
- **Fonte**: `apps/backend/board/src/main/java/dev/processplatform/board/adapters/in/rest/CardResponse.java` (comentário de `startPending`); `CloseCardRun.java`.

#### EE7: O que o `board` simulado faz com o processo (11/12, 08:34)

- **Questão**: quanto das regras do `board` sobre execuções o falso repete.
- **Opções**: (1) o mínimo que as telas usam, com as mensagens do serviço: vínculos (`GET` só os em uso, `PUT` com a versão seguinte ou "nada mudou", `DELETE` com a versão inativa, `If-Match` com o removido contando como `0`, `404` da chave que nunca existiu, `422 binding_invalid` da coluna de início que não existe); reserva no movimento para a coluna de início e no início à mão (`409 card_has_active_run`, `422 binding_invalid`); guarda das colunas (`409 card_guarded_column` com `allowedActions`, durante e fora da execução, e o movimento bloqueado pelo vínculo); barreiras da conclusão (filho com etapa que pede dados: `409 card_blocked`; pausada: `409 run_paused`; `doneWaitsProcess`); delegação (`404`, `409 run_paused`, `task_closed`, `task_delegated`, filho no fim da coluna do dono com o nome da etapa); as reações ao `run` (marco leva o card, fim da execução libera a reserva, move com `processEndMovesCard` e desfaz o elo dos filhos; decisão da etapa delegada leva o filho à conclusão); ganha cada recusa que as telas mostram; perde: a criação de card na coluna de início não reserva execução (nenhuma tela do e2e cria card ali), e a validação do vínculo contra o `process` (versão publicada, marcos) não é repetida. (2) repetir todas as regras do `board`: perde, porque elas têm teste no backend e o e2e confere a tela.
- **Escolhida**: 1.
- **Fonte**: `ColumnGuard.java`, `DoneEntry.java`, `CardDelegating.java`, `FinishDelegatedCard.java`, `CloseCardRun.java`, `BindingResponse.java` do `board`; retorno do 03.6b (V1 a V3).

#### EE8: O marco no roteiro e o início segurado (11/12, 08:34)

- **Questão**: como o roteiro trata a espera do marco e como o teste vê o "Início do processo pendente".
- **Opções**: (1) a etapa de marco do roteiro (`{ step, milestone }`) grava `card.milestone-requested.v1`, o `board` simulado leva o card na hora pelo vínculo fixado e o `run` grava `run.milestone-settled.v1` (`applied` ou `refused`) e segue; o início pendente é o `runs.holdStarts()`, que deixa o card reservado e o `run` respondendo `404` até `runs.releaseStarts()`; ganha os dois estados da tela sem relógio; perde a espera visível do marco (a tela não mostra "Esperando o quadro levar o cartão ao marco"), que dependeria de segurar o `board`. (2) segurar também o marco: perde, porque nenhuma tela age sobre a espera do marco, e o teste ficaria mais longo.
- **Escolhida**: 1.
- **Fonte**: retorno da segunda parte do painel (situações "Início do processo pendente" e o `404` do início pendente); `RunFact.java` do `run` (`MilestoneRequested`, `MilestoneSettled`).

#### EE9: Como os specs que usavam o motor do navegador foram reescritos (11/12, 08:47)

- **Questão**: dez specs usavam a escolha de processo no card, os botões "Concluir etapa" na própria etapa, a trilha e o campo de transição (`savedProcessStatus`); o painel novo lê a execução do `run`, decide pela janela do `task` e inicia pelo vínculo do quadro.
- **Opções**: (1) cada teste mantém a intenção e troca o caminho pelo do contrato novo: o vínculo é semeado (`seedBinding`) ou feito pela tela quando é o que o teste confere; a execução pronta antes do `goto` vem de `runs.startOnCard` (a reserva do `board` sem a tela); a decisão passa pela janela "Decidir: <etapa>"; a espera do efeito lê o estado dos falsos (`runs.openStepNames`, `runs.lifecycleOf`, `board.cardTitles`) com `expect.poll`; ganha testes curtos, cada um conferindo a sua tela; perde a passagem pela tela em cada preparo. (2) preparar tudo pela tela (vincular, mover, decidir): perde, porque cada teste repetiria o fluxo de outro e ficaria mais lento e frágil.
- **Escolhida**: 1. O vínculo pela tela fica nos testes do vínculo (`board-process.spec.ts`, `board-bindings.spec.ts`, `process-publication.spec.ts`).
- **Fonte**: `apps/frontend/backoffice-e2e/AGENTS.md` ("Semeie e leia o quadro pela fixture `board`... com `expect.poll` para esperar o comando do painel").

#### EE10: Os testes cujo comportamento saiu do painel (11/12, 08:47)

- **Questão**: "Ver diagrama espera a gravação" e "com a gravação falhando, Ver diagrama fica no quadro" testavam a gravação do quadro antes do diagrama (some com o motor, inventário 6.1); "a decisão segue sozinha pela condição" e "a etapa seguinte abre com o valor calculado e o card lista os dados" testavam o CEL e os dados no navegador (só o backend avalia CEL, PB16; os valores iniciais calculados não chegam ao `task`, D8 do relatório, "Decisão pendente do orquestrador"; a lista "Dados do processo" saiu da seção do card).
- **Opções**: (1) reescrever cada um sobre o que a tela ainda faz: o diagrama abre direto pelo link, mostra o `404` do início pendente e a falha com "Tentar de novo"; a condição montada no construtor é publicada, e o valor do pedido chega ao `task` (o `run` simulado segue pelo caminho que o teste diz); a etapa seguinte pede o campo e a decisão leva o valor; e relatar a lacuna dos valores iniciais e da lista de dados; ganha a cobertura do que existe sem fingir o que saiu; perde a conferência do valor calculado (que depende da decisão pendente). (2) apagar os testes: perde, contra a rule `testing-conventions` ("não apague teste que falha"). (3) manter as expectativas antigas: perde, porque falhariam pela mudança de contrato, e não por defeito.
- **Escolhida**: 1.
- **Fonte**: `plans/backend/03-inventario.md` (6.1, C08, C09); relatório da 03 (D8, PB16); `.agents/rules/testing-conventions.md`.

#### EE11: Textos de tela que os testes antigos conferiam e mudaram (11/12, 08:47)

- **Questão**: o `card_blocked` do `board-errors.ts` passou a citar a etapa delegada ("...bloqueios, filhos pendentes ou a etapa delegada ainda pedir dados."), e o teste "Conclusão espera as dependências" de `board-rules.spec.ts` conferia o texto antigo.
- **Opções**: (1) atualizar a expectativa para o texto novo, numa constante do spec (usada também pelo teste de "Conclusão espera o processo"); ganha o teste conferindo o texto em vigor; perde nada: a mudança do texto foi decisão da segunda parte do painel, e não defeito. (2) deixar o teste antigo: perde, porque falharia por um texto que mudou de propósito.
- **Escolhida**: 1. Não é teste ajustado para passar: a regra (o texto) mudou.
- **Fonte**: `apps/frontend/backoffice/src/shared/api/board-errors.ts` (diff do 03.27); retorno da segunda parte do painel ("Textos de tela que os e2e antigos procuravam e mudaram").

#### EE12: Como conferir os tipos do e2e antes da rodada (11/12, 08:47)

- **Questão**: o Playwright transpila sem conferir tipos, o `lint` do e2e só tem as fronteiras do Nx, e o projeto não tem alvo `typecheck`; um erro de tipo nos falsos novos só apareceria como falha de execução.
- **Opções**: (1) um `tsc --noEmit -p apps/frontend/backoffice-e2e/tsconfig.json` pela trava e pelo `heavy-run`, antes da rodada do e2e; ganha os erros de tipo apontados no arquivo e na linha; perde uns segundos de CPU. (2) só o e2e: perde, porque o erro de tipo viraria falha difusa no meio da rodada.
- **Escolhida**: 1.
- **Fonte**: `apps/frontend/backoffice-e2e/package.json` e `tsconfig.json` (sem alvo `typecheck`); `~/.claude/rules/resource-safety.md` (`tsc` pelo `heavy-run`).

#### EE13: A documentação do e2e (11/12, 08:49)

- **Questão**: o `AGENTS.md` do e2e descreve os falsos do `board` e do `process`, a sessão padrão e os specs de permissão; com os falsos novos, ele ficaria desatualizado (rule `process-enforcement`: a documentação muda na mesma entrega).
- **Opções**: (1) atualizar o `AGENTS.md` do e2e (o arquivo é deste agente): permissões da sessão, o spec das permissões novas, a divisão das chamadas por serviço, o que o `board` simulado faz do processo, o `run` e o `task` simulados com o roteiro e os ajudantes; e relatar ao orquestrador o que fica fora dos meus arquivos (`.agents/rules/login-required.md` cita só as permissões do quadro e de processo na sessão padrão; o `docs/guides/backoffice-api.md` fala dos dois falsos); ganha a instrução certa no escopo do e2e; perde nada. (2) deixar a documentação para o 03.29 ou para o fechamento: perde, porque o próximo agente do e2e leria o modelo antigo.
- **Escolhida**: 1.
- **Fonte**: `.agents/rules/process-enforcement.md`; `apps/frontend/backoffice-e2e/AGENTS.md`.

#### EE14: A rodada do e2e e o que fazer com as falhas (11/12, 08:49)

- **Questão**: o pedido é uma rodada do e2e no fim; com 9 specs reescritos e 6 novos escritos sem rodar, é provável que a primeira rodada mostre falhas de seletor ou de falso.
- **Opções**: (1) uma rodada inteira (Chromium) pela trava e pelo `heavy-run`, em segundo plano; depois, para cada falha causada por este trabalho, corrigir e rodar de novo só os arquivos que falharam, num comando só (`pnpm nx e2e backoffice-e2e -- <arquivos>`), sem repetir a suíte; falha de tempo com a máquina carregada: o arquivo sozinho, uma vez, com a carga medida; ganha a suíte inteira conferida uma vez e as correções conferidas no menor alcance; perde: a suíte inteira não roda de novo depois das correções (a conferência final de quem orquestra cobre). (2) repetir a suíte inteira depois de cada correção: perde, contra a rule `resource-safety` e a `agent-orchestration`.
- **Escolhida**: 1.
- **Fonte**: pedido do orquestrador ("Validação (uma vez, no fim)"); `~/.claude/rules/resource-safety.md`; `.agents/rules/agent-orchestration.md`.

#### EE15: A falha da rodada inteira: a ordem das recusas da janela de decisão (11/12, 08:54)

- **Fatos**: a rodada inteira (152 testes, 4,4 min, load em torno de 0,4 antes de começar) deu 151 passando e 1 falha: "a aprovação rejeitada encerra o processo com o desfecho \"Recusado\"" esperava "Escolha o caminho por onde o processo segue." ao confirmar sem caminho e sem parecer, e a janela mostrou "Preencha: Parecer.".
- **Opções**: (1) corrigir o teste: a janela confere os campos antes do caminho (`use-task-decision.ts`, `validateValues` antes de `exits`), então o teste confere as duas recusas na ordem da tela (sem parecer, depois sem caminho); ganha as duas recusas conferidas; perde nada. (2) relatar como defeito do painel: perde, porque a ordem é escolha da tela e as duas mensagens são verdadeiras.
- **Escolhida**: 1. A expectativa estava errada (suposição minha sobre a ordem), e não o painel.
- **Fonte**: `/tmp/claude-1000/s/543096109970/scratchpad/03-30-e2e.log`; `apps/frontend/backoffice/src/shared/process/use-task-decision.ts`.

#### Resoluções do orquestrador sobre o retorno do e2e

Registradas em 11/12/2026, 08:58, logo depois da leitura do retorno.

- **Dados do processo e valores iniciais calculados (lacuna 1, D8 do 03.4)**: a seção do cartão não lista mais os "Dados do processo", e a janela de decisão não traz os valores iniciais que o interpretador calcula; o painel mostrava os dois. Opções: 1) passo novo 03.28c, depois do agente do 03.28b (dono do `run` agora): o `GET .../runs/{runId}` devolve os dados do processo (do estado do interpretador), o `task.dispatched.v1` ganha os valores iniciais calculados como campo opcional (a D8 previa o acréscimo compatível), o `task` os guarda e devolve, a janela de decisão os preenche, a seção do cartão volta a listar os dados, e o e2e volta a conferir o "Total" calculado; ganha a paridade da P07 e da D2. 2) aceitar a lacuna até a 04: perde função que o painel tem hoje. Escolhida: 1.
- **Inconsistências de tela (observações 1 e 2)**: a seção diz "Inicie outro aqui" depois do fim, mas o início à mão só aparece quando o quadro relê o cartão; e o selo "Início do processo pendente" fica até a releitura. Opções: 1) no 03.28c, a seção do cartão pede a releitura do cartão ao quadro quando vê a execução mudar de estado (começada ou encerrada); ganha a tela coerente sem tempo real (que é da 08). 2) deixar até a 08: perde, porque a primeira é uma instrução que a tela não deixa cumprir. Escolhida: 1.
- **Documentação (pendência 2)**: a rule `login-required` (sessão padrão e os quatro serviços simulados, com o dono pela rota) e o guia da API do backoffice (os falsos do `run` e do `task`) atualizados; `check-instructions` ok.
- **`world.ts` com 344 linhas (pendência 3)**: a divisão proposta (as leituras dos vínculos num módulo próprio do `board-service`) entra no 03.28c, que mexe no e2e de novo; é coesa (os vínculos são um assunto à parte), e não uma divisão por tamanho.
- **Ruído `ECONNREFUSED` no fim dos testes (pendência 4)**: não falha teste; fica para o Escoteiro do fechamento.

### Quarta interrupção pelo limite de uso

- **Fato**: o limite de uso da API parou o agente do 03.28b por volta das 09:15 de 11/12/2026, quando ia escrever os testes de tela do diagrama; o limite voltou às 12:00, e o mantenedor confirmou a meta da entrega às 13:19.
- **Escolhida**: retomar o mesmo agente por mensagem (11/12/2026, 13:20), como nas interrupções anteriores; nenhum build estava rodando.

### 03.28b, a decisão reentregue e o `flociTest` do `board-consumer`: escolhas do retorno do agente

Origem: retorno do agente do 03.28b, lido em 11/12/2026, 14:00; retorno completo em `/tmp/claude-1000/s/543096109970/scratchpad/03-28b-retorno.md`. As escolhas Z1 a Z16 foram registradas pelo agente com a hora lida no relógio (a Z9, como ele mesmo diz, registrada depois da escolha) e adotadas pelo orquestrador no momento da leitura, antes do passo seguinte. As resoluções do orquestrador vêm depois delas.

#### Z1. Cópia de segurança antes de editar o que não está no git (11/12, 08:44)

- **Questão**: parte dos arquivos da minha lista está fora do git, e a rule global `deletion-policy` e o pedido mandam copiar antes de editar.
- **Opções**: 1) copiar de uma vez todos os não versionados da minha lista e o diff dos versionados, antes da primeira edição; ganha a cópia completa, sem edição esquecida; perde nada. 2) copiar arquivo a arquivo antes de cada edição; perde, porque é fácil esquecer um (O14 do relatório).
- **Escolhida**: 1. Em `/tmp/claude-backups/20261211_084452/`: 326 arquivos não versionados (lista em `/tmp/claude-1000/s/543096109970/scratchpad/28b/untracked.txt`) e `tracked-uncommitted.diff`.
- **Fonte**: rule global `deletion-policy.md`; `git ls-files --others --exclude-standard`; Y1 do relatório.

#### Z2. 03.28b: a forma do campo novo no `GET .../runs/{runId}` (11/12, 08:51)

- **Questão**: o pedido quer o estado de cada etapa num campo novo e opcional da execução, para os falsos do e2e (que não o mandam) continuarem válidos contra o OpenAPI.
- **Opções**: 1) um campo só, `stepStates`, objeto com os dois nomes da simulação do `process` (`states`: endereço da etapa para `active`, `waiting` ou `done`; `takenExits`: as chaves `<endereço>:<saída>` percorridas), `null` quando a projeção ainda não recebeu o estado do interpretador (execução gravada antes desta mudança, ou antes do primeiro passo do workflow); ganha: a mesma forma do `SimulationResponse` e do tipo `StepStates` do painel, um campo só, e a ausência distinguível do "nada alcançado"; perde: um nível de aninhamento. 2) dois campos no topo, `states` e `takenExits`, como a simulação; perde: dois campos (o pedido fala de um) e `states` fica ambíguo ao lado de `lifecycle`. 3) uma lista de `{step, state}`; perde: forma diferente da simulação, e o painel teria de converter.
- **Escolhida**: 1. O schema não entra em `required` (o OpenAPI do `run` não marca nenhum campo como obrigatório), então os falsos sem o campo continuam válidos.
- **Fonte**: `apps/backend/process/src/main/java/.../SimulationResponse.java` (`states`, `takenExits`); `apps/frontend/backoffice/src/shared/process/step-marks.ts` (`StepStates`); `apps/backend/run/openapi/openapi.yaml` (`RunResponse` sem `required`).

#### Z3. 03.28b: de onde vem o estado e em que gravação ele entra (11/12, 08:51)

- **Questão**: o workflow conhece o estado do interpretador (`RunState`); a projeção só recebe efeitos, e um passo com marco ligado a coluna é projetado em trechos (até o marco, espera a resposta do `board`, depois o resto).
- **Opções**: 1) o workflow calcula, depois de cada passo do interpretador, `RunStepStates.of(plan, state)` e `state.takenExits()` (as classes já na `process-graph`, R8) e manda o resultado num campo novo da `Projection`; a atividade o passa ao `ProjectRunEffects`, que o grava no item da execução junto dos fatos do trecho, na mesma transação; todo trecho leva o estado do passo inteiro, como a simulação; ganha: a mesma regra da simulação, nenhuma gravação a mais, e o trecho repetido (sem fatos) continua sem gravar; perde: durante a espera de um marco, o diagrama já mostra a etapa depois do marco (a ativação do marco segue marcada pela tela). 2) só o último trecho do passo leva o estado; perde: durante a espera, o diagrama fica para trás (a etapa decidida ainda ativa) e o workflow teria de distinguir os trechos. 3) uma atividade ou gravação própria para o estado; perde: uma transação a mais por passo e uma gravação sem fato, contra o `Change` ("sem fatos, nada mudou e nada é gravado").
- **Escolhida**: 1. Determinismo: o cálculo é puro (sem relógio nem I/O) e só acrescenta um campo à entrada da atividade `project`; a ordem dos comandos não muda (o replay dos históricos gravados confere, como na Y2). Com o `PINNED` (Y4), as execuções abertas seguem na versão antiga do worker.
- **Fonte**: `InterpreterWorkflow.advance` e `project`; `ProjectRunEffects`; `Change` do `run-core`; `RunStepStates` e `RunState` da `process-graph`; Y2 e Y4 do relatório.

#### Z4. 03.28b: o estado das etapas no núcleo e no encerramento (11/12, 08:51)

- **Questão**: onde o estado mora no `run-core` e o que acontece com ele quando a execução encerra (cancelada, com falha, concluída).
- **Opções**: 1) value object próprio do `run-core`, `StepStates` (estado por endereço e saídas percorridas), como componente opcional do `ProcessRun`; o `close` tira as marcas `active` e `waiting` e mantém as `done` e as saídas, pela mesma regra que já esvazia as `activations` ("encerra a execução, sem etapas em curso"); ganha: o núcleo na língua dele, sem depender da `process-graph` (o worker já traduz, como no `TaskForm` e no `EffectView`), e a execução encerrada sem etapa "em curso" no diagrama; perde: a cancelada não mostra no diagrama a etapa em que parou (a linha do tempo mostra o cancelamento). 2) manter as marcas como o motor deixou; perde: o diagrama diria "em curso" numa execução encerrada. 3) usar o `RunStepStates.State` da `process-graph` no `run-core`; perde: dependência nova do núcleo na lib do interpretador.
- **Escolhida**: 1.
- **Fonte**: `ProcessRun.close` (activations vazias); `apps/backend/run/core/build.gradle` (sem a `process-graph`); `EffectTranslation` (o worker traduz).

#### Z5. 03.28b: como o estado fica gravado no item da execução (11/12, 08:51)

- **Opções**: 1) atributo `steps` em texto JSON, pelo `RunParts`, fora do item quando ausente, como as `activations`, o `pending` e o `closing`; ganha: o mesmo padrão das partes aninhadas; perde: nada. 2) um mapa nativo do DynamoDB; perde: padrão diferente do resto do item.
- **Escolhida**: 1.
- **Fonte**: `RunParts`, `RunItem` da `run-persistence`.

#### Z6. Pendência 4: como saber que a decisão reentregue já foi aplicada (11/12, 08:51)

- **Fato conferido**: a projeção grava o recibo com o autor `system` e a chave igual ao `eventId` da decisão (`EngineActivities.context`); a reentrega, na execução encerrada, chega ao `RejectDecision` com o contexto da mensagem (autor = a pessoa que decidiu), o recibo `(pessoa, eventId)` não existe, e a recusa nova é gravada.
- **Opções**: 1) na execução encerrada, antes de gravar a recusa, procurar na linha do tempo da execução (do mais recente ao mais antigo, páginas de 100, pela porta `RunTimeline` que já existe) um fato causado pelo `eventId` da entrega (o `run.step-decided.v1` da aplicação ou a recusa já gravada); achado, a entrega devolve o mesmo veredito (`run_closed`) sem gravar nada; ganha: a linha do tempo não expira (S6), então vale também para a reentrega que volta da DLQ dias depois, e nenhuma porta nova no núcleo; perde: o worker passa a ler a linha do tempo (permissão `dynamodb:Query` na role da task, no Terraform de serviços) e a recusa legítima de uma decisão tardia custa uma leitura a mais. 2) procurar o recibo `(system, eventId)` da projeção; perde: o recibo vive 24 h (`RECEIPT_LIFETIME`), e a reentrega depois disso gravaria a recusa falsa; precisaria de uma porta nova para os recibos. 3) gravar a recusa com o autor `system`, para o recibo colidir com o da projeção; perde: a colisão com outro pedido sob a mesma chave dá `idempotency_key_reused` (hash diferente), a mensagem falha e vai para a DLQ.
- **Escolhida**: 1.
- **Fonte**: `CommandRecords` (recibo por autor, chave e execução; 24 h); `DeliverDecision`, `RejectDecision`, `TaskDecidedRoute`, `InboxMessage`; S6 do relatório (linha do tempo sem TTL); `infra/terraform/envs/local/services/services.auto.tfvars` (a role do `run-worker` tem `GetItem`, `PutItem` e `ConditionCheckItem`).

#### Z7. Pendência 8: como investigar o `flociTest` vermelho, e a causa (11/12, 09:07)

- **Questão**: a O21 e a Y13 viram o `causedBy(eventId)` igual a 0 com o pai já na coluna de conclusão, e o item da outbox do movimento do pai na tabela depois; a hipótese da Y13 (o Floci mostra os itens de uma `TransactWriteItems` um a um) não estava provada.
- **Opções**: 1) sondas pequenas no Floci, fora do código do repositório (scripts Python com boto3 em `/tmp/claude-1000/s/543096109970/scratchpad/28b/probe/`), mais a leitura do stream da tabela do `board` durante duas rodadas do teste; ganha a causa provada sem mudar código; perde duas rodadas do `flociTest` (cerca de 2 min cada, pela trava). 2) mudar o teste direto pela hipótese; perde, porque a rule `testing-conventions` manda investigar o instável, e a Y13 recusou isso sem prova.
- **Escolhida**: 1. O que as sondas mostraram:
  1. Reproduzi a falha duas vezes (08:56 e 09:02, a classe inteira e só o caso implantado; logs `probe/floci-follow-1.log` e `floci-follow-2.log`).
  2. O stream da tabela (`probe/history-7ac4f1e1.log`) mostra a transação da Lambda aplicada item a item, na ordem do pedido: cartão do pai (sequência 5671), colunas (5672 e 5673), recibo (5674), outbox (5675) e atividade (5676), e só depois a limpeza do teste (o primeiro `REMOVE`, 5677). A limpeza, que lê pelo `Scan` logo depois da falha, apagou o recibo e deixou a outbox: o `Scan` dela rodou entre os dois. Na rodada das 08:56 (`probe/history-0bf4975d.log`), a limpeza levou a atividade e deixou o recibo e a outbox, que continuam na tabela.
  3. Um leitor concorrente (`probe/probe_partial_transaction.py`, 20 rodadas): na tabela do `board`, que tem duas Lambdas ligadas ao stream, cada `TransactWriteItems` de 4 itens levou de 1,3 s a 1,7 s, e em **20 de 20** rodadas o leitor viu o cartão já mudado com o último item da transação ainda ausente (cerca de 130 leituras por rodada); numa tabela igual sem Lambda no stream (`probe-28b`), a mesma transação levou até 13 ms e o leitor nunca a viu pela metade (`probe/partial-board.log` e `partial-probe-table.log`).
  4. Depois de aplicados, os itens aparecem para todas as leituras do teste (GetItem, Scan sem filtro, o `Scan` do `causedBy` e o da limpeza): `probe/read-modes.log`, `probe/scan-pages-probe.log` e `probe/update-remove-probe.log` (a marcação do publicador não esconde o item).
- **Causa**: o Floci 2.6.0 aplica a `TransactWriteItems` de uma tabela com Lambdas no stream item a item, devagar, e quem lê ao mesmo tempo vê a transação pela metade. O teste espera só o primeiro item do efeito da Lambda (a coluna do pai, `columnWithin`) e lê o resto uma vez só, logo depois (`causedBy` e `systemMoves`); a leitura cai no meio da transação. A Lambda fez o efeito certo, uma vez e com a causa certa (log da Lambda e o item que ficou na tabela). Não é defeito do código: a leitura do teste supõe que o efeito de outro processo aparece de uma vez, o que o Floci não dá e que o DynamoDB também não garante para leituras separadas (isolamento _read-committed_ entre a transação e duas leituras, na seção "Isolation levels for DynamoDB transactions" do guia do DynamoDB).
- **Fonte**: os logs e scripts acima; `docker logs` do Floci e o grupo `/aws/lambda/board-consumer-local-stream` (`Parent card followed its children ... eventId=ec4badae-...` às 11:57:27 UTC); `CommandRecords.commit` da `board-persistence` (ordem: agregado, recibo, outbox, atividade); guia do DynamoDB, isolamento das transações (pesquisa na documentação da AWS).

#### Z8. Pendência 8: a correção, no teste (11/12, 09:08)

- **Questão**: com a causa da Z7, onde corrigir.
- **Opções**: 1) no teste: depois de ver o pai na coluna, esperar o efeito inteiro da transação (a outbox causada pelo fato do filho e a atividade do movimento do sistema), com o mesmo prazo e a mesma pausa do `columnWithin`, antes de conferir as contagens e de entregar o registro de novo ao handler; e o mesmo no `movesTheParentAfterTheLastChildOnceEvenWithTheRecordRepeated`, em que a Lambda implantada (sempre ligada ao stream no Floci desde o 03.23) disputa o registro com o handler e pode ser ela a gravar (o sintoma da O21); ganha a leitura certa de um efeito assíncrono de outro processo, e a limpeza do teste deixa de rodar no meio da transação (que deixava recibos e outboxes órfãos na tabela); perde: um auxiliar a mais no teste. 2) mudar a ordem dos itens no `CommandRecords` do `board` (outbox e atividade antes do agregado), para o cartão aparecer por último; perde, porque depende da ordem interna em que o Floci aplica a transação, que não é contrato, e muda toda gravação do `board` por causa de um teste. 3) marcar a espera como `WORKAROUND(floci-2.6.0)`; perde, porque a leitura também não é garantida no DynamoDB (Z7): é a forma certa de ler, e não um contorno do emulador; o comentário fica `WHY:`, acima da declaração do auxiliar.
- **Escolhida**: 1. A espera para quando as duas contagens chegam a 1 ou mais (o teste confere a igualdade a 1 logo depois, então um efeito em dobro ainda falha). O `leavesTheParentWhileAChildIsPending` não muda: ele confere que nada acontece, e a Lambda também não move o pai ali.
- **Fonte**: Z7; `FlociFollowChildrenTest.columnWithin` (o molde da espera); rule `testing-conventions` ("teste instável se investiga"); `AGENTS.md` da raiz (teste só muda quando está errado, com o motivo).

#### Interrupção pelo limite de uso (11/12, entre cerca de 09:15 e 13:20)

- O limite de uso da API parou o trabalho logo depois de escrever os specs do painel (o teste de tela no `run-diagram.spec.tsx`, o `run-step-states.spec.ts` e o `run-steps-contract.spec.ts`). Na retomada (13:20, pela mensagem de quem orquestra), conferi com `git status` e leitura direta que todas as edições anteriores estavam gravadas e completas (núcleo, persistência, worker, aplicação, Terraform, teste do `board-consumer` e painel); nenhuma validação estava rodando. Nada foi refeito. Acrescentei em seguida dois casos ao `run-api.spec.ts` (a leitura do `stepStates` pelo `viewRun` e a execução sem ele).

#### Z9. 03.28b: o diagrama com o estado do `run` e as etapas sem fato (11/12, 09:12; registrada 13:21, na retomada)

- **Questão**: com o `stepStates`, o diagrama passa a marcar etapas que não têm fato na linha do tempo (início, junção, decisão automática); o painel do bloco precisa do nome delas, e os falsos do e2e (sem o campo) precisam continuar funcionando.
- **Opções**: 1) o `runMarks` usa o `stepStates` quando ele vem, no lugar das marcas tiradas dos fatos `run.step-decided.v1` (que seguem dando os registros do painel do bloco), mantém por cima as etapas em curso (`activations`, inclusive a espera de um marco) e tira o nome das etapas sem fato do desenho da versão (`documentSteps`, a mesma leitura que a simulação usa); sem o campo, o caminho de hoje (fatos e `activations`) continua; ganha: a paridade com a simulação e os falsos sem o campo intactos; perde: o `RunData` ganha um campo (o `fakeRun` o põe `null`). 2) trocar tudo pelo `stepStates`, sem o caminho dos fatos; perde: as execuções antigas e os falsos do e2e ficariam sem marca nenhuma. 3) nomes só do `run`; perde: o `run` não guarda o nome das etapas atravessadas.
- **Escolhida**: 1. A leitura do campo mora num arquivo próprio, `shared/api/run-steps-contract.ts`, para o `run-contract.ts` não passar das ~300 linhas (rule `file-size-limits`).
- **Fonte**: `processos/simulation-run.tsx` e `simulation-step-details.ts` (o molde da simulação); `processos/viewer/document-steps.ts`; ADR 0017; Z2 e Z3.
- **Nota**: esta escolha foi feita às 09:12, enquanto o código era escrito, e só registrada na retomada, depois da interrupção: falha minha contra a rule `decision-report` (registro no exato momento).

#### Z10. Falha da 1ª rodada do `run-core`: o auxiliar do meu teste novo (11/12, 13:21)

- **O que falhou**: os 3 casos novos do `WorkerDeliveriesTest` (a decisão reentregue depois do encerramento), com "só a execução concluída tem desfecho: completed": o auxiliar `closedRun` encerrava como `COMPLETED` sem desfecho, o que o `Closing` recusa. Os outros 114 testes passaram (log `/tmp/claude-1000/s/543096109970/scratchpad/28b/val-core-persistence.log`).
- **Opções**: 1) encerrar o auxiliar como `FAILED`, sem desfecho, como o caso que já existia (`aDecisionOnAClosedRunIsRejectedWithoutTheEngine`); ganha o mesmo estado de execução encerrada que a regra precisa; perde nada. 2) `COMPLETED` com um desfecho; ganha nada a mais para a regra, que só olha se a execução está encerrada.
- **Escolhida**: 1. O erro era do teste que nasceu nesta sessão, e não do código.
- **Fonte**: `Closing` (o desfecho só na concluída); `WorkerDeliveriesTest`.

#### Z11. Reimplantar o `run` e o worker no Floci, e como conferir (11/12, 13:27)

- **Questão**: o pedido deixa a reimplantação a critério ("se reimplantar..."); os itens 1 e 2 mudam a API do `run` (o campo novo), o worker (o estado das etapas na projeção e a decisão reentregue) e a role da task do worker (`dynamodb:Query`, Z6). Sem reimplantar, o Floci segue com o código anterior e a tela "Execuções" não recebe o campo.
- **Opções**: 1) reimplantar o `run` (`pnpm nx deploy run`) e o worker na ordem do retorno do 03.23 (`docker:push-floci` com a tag calculada uma vez, `plan` revisado, `apply` do `infra-local-services` com `NX_GRADLE_DISABLE=true` e `TF_VAR_image_tag`, `promote`), e conferir com o smoke do percurso (`smoke:journey`), que ganha duas verificações do `stepStates` (com a tarefa aberta: início concluído e a tarefa em curso; encerrada: as três etapas concluídas); ganha o ambiente igual ao código e a prova do item 1 no Floci, pelo mesmo caminho do painel; perde cerca de 10 minutos e uma imagem nova (as execuções abertas na versão anterior do worker ficam presas a ela, pelo `PINNED`, Y4: dados locais). 2) não reimplantar; perde: o Floci diverge do código, e a role do worker continuaria sem a leitura que o item 2 precisa. 3) reimplantar também o `board-consumer`; perde: o código dele não mudou (só o teste).
- **Escolhida**: 1. O `run-consumer` não muda de comportamento (lê só a outbox) e fica como está.
- **Fonte**: retorno do 03.23 (`/tmp/claude-1000/s/543096109970/scratchpad/03-23-24-retorno.md`, ordem e alvos da implantação, Y8, Y9 e pendência 7); rule `frontend-delivery` (conferir pelo caminho da tela); `apps/backend/run/scripts/smoke-journey.sh`.

#### Z12. Falhas das rodadas do painel: o nome de um auxiliar e o desenho do meu teste de tela (11/12, 13:31)

- **O que falhou**: 1) o Biome recusou o auxiliar `useStepStates` do `run-step-states.ts` (`lint/correctness/useHookAtTopLevel`: o prefixo `use` é de hook do React); 2) o caso novo do `run-diagram.spec.tsx` não achou o bloco "Juntar": o desenho do teste tinha a abertura paralela sem `branches` e a junção sem `pairId`, o documento não era lido e o diagrama não saía (14 de 15 arquivos e 136 de 137 testes passaram; log `/tmp/claude-1000/s/543096109970/scratchpad/28b/val-specs.log` e a saída do Nx).
- **Opções**: 1) renomear para `applyStepStates` e completar o desenho do teste como os outros specs fazem (`decisionBranches` e `pairId`, as saídas da abertura pelos ids dos ramos); ganha: os dois erros eram meus, de código e de teste nascidos nesta sessão; perde nada. 2) desligar a regra do Biome na linha; perde, porque o nome é que estava errado.
- **Escolhida**: 1.
- **Fonte**: saída do Biome; `properties/block-properties-flow.spec.tsx` e `model/test-graph.ts` (o molde do desenho paralelo).
- **Acréscimo (13:32)**: com o desenho lido, o caso ainda falhou pelo nome acessível: o bloco que não é tarefa leva o nome do tipo antes do título ("Sincronização paralela: Juntar", "Abertura paralela: Dividir"), e o Início, com título igual ao tipo, só "Início" (`process-graph.ts`, `displayNodes`). Corrigi as consultas do meu caso; a rodada seguinte do arquivo passou (6 de 6).

#### Z13. Pendência 4: a prova contra o Floci e o Temporal local (11/12, 13:39)

- **Questão**: o pedido quer o teste de unidade e, se couber, um `flociTest` da decisão reentregue depois do encerramento.
- **Opções**: 1) um caso novo no `FlociRecoveryTest` do `run-worker` (o molde da Y6: as mensagens entregues direto à rota, contra o Floci e o Temporal local, rodado pelo `prove-start.sh`): as duas etapas decididas, a execução encerrada, a última decisão entregue de novo; confere que a revisão não muda, nenhum `run.decision-rejected.v1`, dois `run.step-decided.v1` e um `run.closed.v1`; ganha a prova com o `DynamoRunTimeline` de verdade, ligado no worker, e com o workflow do Temporal; perde a rodada do `flociTest` do worker (cerca de 5 min, 15 casos). 2) só os testes de unidade (`WorkerDeliveriesTest`); perde a prova da ligação do worker com a linha do tempo no DynamoDB.
- **Escolhida**: 1. O `prove-start.sh` roda o `flociTest` inteiro do worker (sem filtro), o que também confere os outros 14 casos com as mudanças do 03.28b.
- **Fonte**: Y6 e Y12 do relatório; `FlociRecoveryTest.theDecisionDeliveredAgainIsAppliedOnce` (o molde); `prove-start.sh`.

#### Z14. Um daemon do Gradle deixado no ar pela minha rodada dos specs do painel (11/12, 13:42)

- **Fato**: a rodada do `run-worker` esperou memória ("3117MB available, waiting for 3500MB"). O maior processo era um daemon do Gradle (1,8 GB), iniciado às 13:30:12, junto da minha chamada `pnpm nx run backoffice:test` sem `GRADLE_OPTS=-Dorg.gradle.daemon=false` (o `@nx/gradle` montou o grafo e subiu o daemon); o log dele (`~/.gradle/daemon/9.7.0/daemon-27154.out.log`) mostra as minhas chamadas seguintes. Falha minha contra a rule `agent-orchestration` (comando `nx` com o daemon do Gradle desligado).
- **Opções**: 1) parar esse daemon (era o único no ar) com `SIGTERM` e passar a pôr `GRADLE_OPTS=-Dorg.gradle.daemon=false` também nas chamadas `nx` do painel; ganha os 1,8 GB de volta sem mexer no limite do `heavy-run`; perde nada. 2) esperar a memória voltar sozinha; perde: o daemon fica até 3 h ocioso. 3) baixar o `HEAVY_RUN_MIN_AVAIL_MB`; proibido pela rule.
- **Escolhida**: 1. Memória disponível depois: 5,5 GB.
- **Fonte**: `ps`, `free -m`, o log do daemon; rule `agent-orchestration`.

#### Z15. Falha do caso novo do `FlociRecoveryTest`: a reentrega lida no meio da transação do encerramento (11/12, 13:50)

- **O que falhou**: `theDecisionDeliveredAgainAfterItClosedTheRunRecordsNothing`, "expected Revision 4 but was 5" (linha da revisão), na rodada das 13:43 (15 casos, 14 passaram; log `/tmp/claude-1000/s/543096109970/scratchpad/28b/floci-run-worker.log`). Os itens da execução já tinham sido apagados pela limpeza do `prove-start.sh`.
- **Causa provável**: a mesma da Z7. A tabela do `run` também tem Lambdas no stream (`run-consumer`), e a projeção que encerra grava, numa transação, o item da execução primeiro e os registros da linha do tempo por último. O teste espera só o item da execução encerrada (`waitFor(... isClosed)`) e entrega a decisão de novo na hora; o `DeliverDecision` lê a linha do tempo antes de os fatos causados pela decisão aparecerem e grava a recusa (a revisão 5). Na AWS, a reentrega vem depois do tempo de visibilidade da fila (60 s ou mais), muito depois de a transação aparecer inteira.
- **Opções**: 1) o teste espera o encerramento inteiro na linha do tempo (o `run.closed.v1`, o último fato da transação) antes de entregar de novo, como a reentrega real chega; ganha a leitura certa do efeito assíncrono, e a rodada seguinte confirma ou derruba a causa; perde nada. 2) o `DeliverDecision` tentar de novo a leitura da linha do tempo com espera; perde: põe espera no caso de uso por causa de um comportamento do emulador. 3) ler o recibo da projeção em vez da linha do tempo; perde a vantagem da Z6 (o recibo vence em 24 h) e não resolve, porque o recibo também é um item da mesma transação.
- **Escolhida**: 1. **Risco que fica**: na AWS, uma reentrega que chegue nos milissegundos da própria gravação do encerramento poderia gravar a recusa; a fila não entrega a mesma mensagem nesse intervalo (tempo de visibilidade).
- **Fonte**: Z7; o relatório XML do `flociTest` do worker; `CommandRecords.commit` da `run-persistence` (ordem: execução, recibo, outbox, linha do tempo).

#### Z16. A mesma leitura em três casos do `FlociRecoveryTest` que já existiam (11/12, 13:56)

- **O que falhou**: na rodada das 13:50 (com a Z15), o meu caso passou, e o `theDecisionDeliveredAgainIsAppliedOnce` (da Y6) falhou com "expected 1 but was 0" no `run.step-decided.v1` (14 de 15; log `/tmp/claude-1000/s/543096109970/scratchpad/28b/floci-run-worker-2.log`; load 0,9 a 1,2). Ele tinha passado na rodada das 13:43 e nas da Y6.
- **Causa**: a mesma da Z7 e da Z15. Os três casos de reentrega (`theStartDeliveredAgainAddsNothing`, `theDecisionDeliveredAgainIsAppliedOnce` e `theMilestoneAnswerDeliveredAgainSettlesTheMilestoneOnce`) esperam só o item da execução (a etapa aberta) e contam os fatos da linha do tempo, que vêm por último na transação, depois de um `settle` de 2 s; quando o Floci leva mais que isso para aplicar a transação, a contagem sai baixa. É intermitente e não nasce da minha mudança (a reentrega na execução aberta não mudou).
- **Opções**: 1) um auxiliar só, `awaitFacts(run, tipo, quantos)`, que espera o último fato da primeira entrega (o `task.dispatched.v1` que ela abre, ou o `run.closed.v1`) com o prazo das outras esperas, antes de entregar de novo, nos três casos e no meu; ganha: problema igual, solução igual (rule `typescript`/`skill-clean-code`, e a mesma correção da Z8), e o `flociTest` do worker deixa de depender do tempo do Floci; perde: muda três casos de outro passo (Y6), o que registro aqui com o motivo. 2) só relatar a falha como anterior; perde: o `flociTest` do worker fica vermelho de vez em quando pela mesma causa já provada. 3) aumentar o `settle`; proibido pela rule `testing-conventions` (não esconder corrida com tempo).
- **Escolhida**: 1. O auxiliar da Z15 virou este, com o comentário `WHY:` acima da declaração.
- **Fonte**: Z7 e Z15; `FlociRecoveryTest`; `AGENTS.md` da raiz (teste muda quando está errado, com o motivo).

#### Resoluções do orquestrador sobre o retorno do 03.28b

Registradas em 11/12/2026, 14:02, logo depois da leitura do retorno.

- **Documentação (pendência 1)**: o ADR 0017 descreve o `stepStates` como fonte das marcas do diagrama (com o caminho anterior só para a execução gravada antes do campo), e a tabela "O que o Floci suporta" do README do Terraform ganhou a transação aplicada item a item nas tabelas com Lambda no stream (Z7). Feito; o README e o guia do backoffice entram na conferência do fechamento.
- **Itens órfãos na tabela do `board` (pendência 4) e a limpeza dos `flociTest` do `board-consumer` (Escoteiro)**: dados locais de teste, sem efeito no percurso; a limpeza que espera a reação dos serviços implantados fica para o Escoteiro do fechamento.
- **Tag do worker (pendência 3)**: antes da conferência pela tela, a imagem com a tag do momento é publicada e promovida, porque o 03.28c ainda muda o `run`.
- **Conferência pela tela (pendência 6)**: a tela "Execuções" é conferida no 03.32, com o Floci e as execuções novas.

### 03.28c: agente dos dados do processo

- **Escolhida** (11/12/2026, 14:03): um agente só com o 03.28c inteiro (contratos, `run`, `task`, painel e e2e), porque os quatro itens atravessam as mesmas camadas e nenhum outro agente está rodando; o 03.31 (nativo) e o 03.32 (tela) vêm depois, com o código parado. Opções consideradas: começar o nativo em paralelo; perde, porque o 03.28c muda o `run` e o `task`, e o nativo feito antes ficaria velho.

### 03.28c: escolhas dos dados do processo e da coerência da seção do cartão, do retorno do agente

Origem: retorno do agente do 03.28c, lido em 11/12/2026, 14:53; retorno completo em `/tmp/claude-1000/s/543096109970/scratchpad/03-28c-retorno.md`. As escolhas DP1 a DP17 foram registradas pelo agente com a hora lida no relógio e adotadas pelo orquestrador no momento da leitura, antes do passo seguinte. As resoluções do orquestrador vêm depois delas.

#### DP1. Cópia de segurança antes de editar o que não está no git (11/12, 14:02)

- **Questão**: parte dos arquivos da minha lista está fora do git, e a rule global `deletion-policy` e o pedido mandam copiar antes de editar.
- **Opções**: 1) copiar de uma vez todos os não versionados da minha lista (inclusive o `terraform.tfstate` do `infra-local-services`, ignorado pelo git) e o diff dos versionados, antes da primeira edição; ganha a cópia completa, sem edição esquecida; perde nada. 2) copiar arquivo a arquivo antes de cada edição; perde, porque é fácil esquecer um (O14 do relatório).
- **Escolhida**: 1. Em `/tmp/claude-backups/20261211_140230/`: 645 arquivos não versionados (lista em `/tmp/claude-1000/s/543096109970/scratchpad/28c/untracked.txt`), os dois `terraform.tfstate*` do `infra-local-services`, `tracked-uncommitted.diff` e `tracked-staged.diff`.
- **Fonte**: rule global `deletion-policy.md`; `git ls-files --others --exclude-standard`; Y1 e Z1 do relatório.

#### DP2. Item 1: a forma dos dados do processo no `GET .../runs/{runId}` (11/12, 14:09)

- **Questão**: o pedido quer os dados do processo (o que cada etapa deixou no estado do interpretador, `RunState.data`) num campo novo e opcional da execução, "como a simulação do `process` mostra".
- **Opções**: 1) campo novo no topo, `data`, com a forma do `SimulationResponse.data`: objeto pelo endereço da etapa, cada uma com `values` (pela chave do dado), `exit` (nome da saída seguida, ou `null`), `note` (ou `null`) e `inputs` (as entradas do subprocesso); `null` quando a projeção ainda não recebeu o estado do interpretador; fora de `required`; ganha a mesma forma da simulação, um campo só, os falsos do e2e sem o campo seguem válidos; perde: os nomes das etapas e os rótulos dos campos não vêm junto (o cliente lê do desenho da versão, como o diagrama faz). 2) o mesmo, com o nome da etapa e o rótulo de cada valor; ganha um cliente que não lê o desenho; perde: forma diferente da simulação e campo moldado pela tela (rule `services-bff`: formato novo nasce do domínio). 3) dentro do `stepStates` (`stepStates.data`); perde: o nome lido fica "estado das etapas, dados", e o pedido fala de campo novo.
- **Escolhida**: 1. A lista de execuções (`GET runs?state=` e `GET cards/{id}/runs`) usa a mesma `RunResponse` e passa a trazer o campo também, como o `stepStates` (a seção do cartão lê a última execução pela lista quando o cartão não tem reserva). Os números saem como o Jackson os escreve (o `double` inteiro como `500.0`, que o JSON lê como número); não repeti o ajuste da simulação (`SimulationValues`), que mora no `process`.
- **Fonte**: `apps/backend/process/.../SimulationResponse.java` (`StepData`); `packages/process-graph/.../RunState.java` e `RunStepData.java`; `apps/backend/run/.../RunResponse.java` (`stepStates`, Z2); rule `services-bff`.

#### DP3. Item 1: onde os dados ficam no `run-core`, na projeção e no item (11/12, 14:09)

- **Questão**: o estado de cada etapa (03.28b) já vem do workflow depois de cada passo (`StepStatesView` na `Projection`, `ProcessRun.markSteps`, atributo `steps` do item). Os dados vêm do mesmo `RunState`, no mesmo momento.
- **Opções**: 1) os dados entram no mesmo retrato do passo: `StepStates` ganha `data` (pelo endereço, um `StepData` com `values`, `exit`, `note` e `inputs`), o `StepStatesView` do worker ganha `data` tirado de `state.data()`, o `RunParts` grava no mesmo JSON do atributo `steps` (o JSON antigo, sem `data`, lê como vazio), e o encerramento (`settled`) mantém os dados; ganha nenhum componente novo no `ProcessRun` (já com 17 e quatro cópias à mão, Escoteiro da 03.28b), nenhuma gravação nova e a mesma regra de gravação (só com os fatos do passo); perde: o `StepStates` passa a dizer também o que cada etapa produziu. 2) componente novo `Optional<ProcessData>` no `ProcessRun`, com `markData` e atributo próprio; ganha a separação dos nomes; perde: o 18º componente e mais uma cópia em cada um dos quatro métodos que copiam a execução, para um dado que chega sempre junto do estado das etapas. 3) uma atividade própria para os dados; perde: transação a mais por passo (como a opção 3 da Z3).
- **Escolhida**: 1. Determinismo: o retrato é puro e só acrescenta um campo à entrada da atividade `project`, como a Z3; a ordem dos comandos não muda. As execuções presas à versão anterior do worker (`PINNED`) seguem sem dados (dados locais, como na Z11).
- **Fonte**: `StepStates.java`, `ProcessRun.markSteps`, `RunParts.steps`, `StepStatesView.of`, `InterpreterWorkflow` (linha 266); Z3 a Z5 do relatório; Escoteiro do retorno da 03.28b.

#### DP4. Item 2: a forma dos valores iniciais no `task.dispatched.v1` e no `task` (11/12, 14:09)

- **Questão**: o interpretador já calcula os valores iniciais (`RunOpenStep.initialValues`, pelo id do campo, só texto ou marca: o número vem como o texto dele, `RunOpenSteps.formValue`), e o workflow já chama o `RunOpenSteps.of`; falta levá-los à mensagem, ao `task` e à tela.
- **Opções**: 1) `initialValues` no topo do corpo, objeto pelo id do campo com texto ou booleano (o nome da D8, a forma do `RunOpenStep` e do `SimulationOpenStepResponse.initialValues`, que a simulação do painel já usa para começar o formulário); no `run-core` e no `task-core`, `TaskForm.initialValues` (mapa), que recusa chave que não é campo e valor que não é texto nem booleano; a resposta do `task` devolve `initialValues` (`{}` sem valor calculado); ganha a mesma forma em toda a cadeia e o mesmo leitor do painel; perde nada. 2) `initial` dentro de cada campo; ganha o valor ao lado do campo; perde: forma diferente do interpretador e da simulação, e o painel precisaria de um leitor novo. 3) número como número; perde, porque o campo da tela guarda texto e o interpretador já entrega o texto.
- **Escolhida**: 1. O esquema não entra em `required` (a mensagem antiga, sem o campo, segue válida, e o consumidor a lê como vazia).
- **Fonte**: D8 do 03.4 ("acrescentar campo opcional é compatível"); `RunOpenSteps.initialValues` e `formValue`; `SimulationOpenStepResponse.java`; `apps/frontend/backoffice/src/shared/api/process-simulation-readers.ts` (`toInitialValues`) e `processos/simulation-step.tsx` (`useState(open.initialValues)`).

#### DP5. Item 3: de onde a seção do cartão tira o nome das etapas e o rótulo dos dados (11/12, 14:09)

- **Questão**: os dados vêm pelo endereço da etapa e pela chave do campo (`key` ou, sem ela, o id, como `f-valor`); a lista antiga ("Dados do processo") mostrava o nome da etapa e o rótulo do campo, tirados do roteiro compilado no navegador, que saiu (PB21).
- **Opções**: 1) a seção lê o desenho da versão da execução (`processes.readVersion`, o mesmo que a tela dos vínculos já faz para os marcos, `quadro/bindings/use-version-milestones.ts`) e tira dele, por um leitor pequeno ao lado da seção (como o `version-milestones.ts`), o nome de cada etapa, o tipo do bloco e os campos pela chave; sem o desenho (falha ou sem a permissão de ver processos), a lista mostra o endereço e a chave; ganha a lista como era, sem campo de tela na API; perde: uma leitura a mais ao abrir o card com dados. 2) o `run` devolver nomes e rótulos (opção 2 da DP2); perde pela rule `services-bff`. 3) mostrar só endereço e chave; perde: "f-valor" não diz nada a quem lê.
- **Escolhida**: 1. O texto de cada valor segue a regra da lista antiga (`run-data-view.ts` do `HEAD`): caixa como "Sim" ou "Não", data como `DD/MM/AAAA`, "Entrada: " antes das entradas do subprocesso, "Caminho seguido" e "Parecer" (aprovação) ou "Observação". A lista e o leitor moram em `quadro/details` (só a seção os usa; rule `file-organization`, colocalização), e não mais em `shared/process`.
- **Fonte**: `git show HEAD:apps/frontend/backoffice/src/shared/process/run-data-view.ts` e `run-data-list.tsx`; `quadro/bindings/use-version-milestones.ts` e `version-milestones.ts`; `shared/process/fields.ts` (`fieldKey`, `parseFields`).

#### DP6. Item 3: como a seção pede a releitura do cartão (11/12, 14:09)

- **Questão**: a seção lê a execução do `run`, mas o cartão (a reserva `card.run`, com o `startPending`) é do quadro e só muda quando o quadro relê o cartão; o pedido quer a releitura quando a seção vê a execução começada ou encerrada.
- **Opções**: 1) comando novo do quadro, `rereadCard(cardId)`, que relê só aquele cartão pela leitura que o quadro já tem (`BoardReads.readKnownCard`, a mesma da releitura depois de um comando); a seção, a cada leitura da execução que mostra o cartão atrasado (reserva com `startPending` e a execução já lida, ou reserva de uma execução já encerrada), pede uma releitura, uma vez por leitura (guarda pela própria leitura, para a releitura do cartão não pedir outra); ganha a tela coerente sem tempo real e sem laço; perde: se o `board` ainda não reagiu ao fim (`run.closed.v1`), o cartão segue atrasado até a leitura seguinte da execução (foco, ação ou "Ler de novo"). 2) reler o quadro inteiro (`store.refresh`); perde: lê todas as colunas por um cartão. 3) a seção esconder a contradição (tirar o "Inicie outro aqui" enquanto a reserva não sai); perde, porque o selo da face do cartão continuaria errado.
- **Escolhida**: 1.
- **Fonte**: `quadro/store/board-reads.ts` (`readKnownCard`), `store/command-board-store.ts`, `service-process-commands.ts`; resoluções do orquestrador sobre o retorno do e2e (observações 1 e 2); retorno do e2e (defeitos 1 e 2).

#### DP7. Item 4: como o `run` e o `task` simulados do e2e chegam aos dados e aos valores iniciais (11/12, 14:19)

- **Questão**: o `run` simulado não interpreta o desenho nem avalia CEL (EE2: o teste escreve o roteiro); o "Total" calculado (`etapas.pedido.valor * 2`) e o caminho da decisão automática ("Baixo") têm de vir de algum lugar.
- **Opções**: 1) o roteiro diz o que o interpretador calcularia: a etapa do roteiro (`ScriptStep`) ganha `initialValues` (pelo id do campo, vão à tarefa simulada) e `passedThrough` (as etapas que o `run` resolveu sozinho no caminho até ela, com o que cada uma deixou, como a decisão automática e a saída seguida); a decisão de uma tarefa grava os dados da etapa como o motor guarda (os valores pelo id do campo, porque nenhum desenho do e2e tem `key`, o nome da saída escolhida e a observação); o `GET .../runs/{id}` e as listas devolvem `data`, e o `task` devolve `initialValues`; ganha o mesmo critério da EE2 (o teste diz, o e2e não repete a regra do serviço) e nenhum interpretador no e2e; perde: o teste que quer o valor calculado escreve o valor no roteiro. 2) avaliar a expressão no e2e; perde, porque repete a CEL, que só o backend avalia (PB16). 3) o teste gravar os dados à mão no mundo do `run`; perde: cada teste repetiria a gravação que a decisão já faz.
- **Escolhida**: 1. A gravação dos dados fica num módulo próprio do motor simulado (`execution/step-data.ts`), porque o `run-flow.ts` está com 295 linhas.
- **Fonte**: EE2 e EE10 do relatório; `apps/frontend/backoffice-e2e/AGENTS.md` ("A validação, a simulação e a comparação não repetem a regra do serviço"); `support/execution/run-flow.ts`, `run-scripts.ts`, `task-decisions.ts`; `git show HEAD:apps/frontend/backoffice-e2e/src/process-data-flow.spec.ts` (o teste antigo: "Total" com 1000, "Dados do processo (2 etapas)", "Caminho seguido", "Baixo" e "500").

#### DP8. Item 4: a divisão do `world.ts` do `board-service` (11/12, 14:19)

- **Questão**: o pedido manda separar as leituras dos vínculos (`bindingHeads`, `currentBindings`, `bindingVersion`, `addBindingVersion`) do `world.ts` (344 linhas) num módulo próprio do `board-service`.
- **Opções**: 1) módulo `board-service/bindings.ts` com funções que recebem o quadro (`bindingHeads(board)`, `currentBindings(board)`, `bindingVersion({ board, bindingKey, version })`) e, para gravar, o mundo (`addBindingVersion({ world, board, binding })`, que chama o `saveBoard`), com os tipos `NewBindingVersion` e `BindingVersionKey`; os 8 chamadores importam do módulo; ganha o `world.ts` só com o estado e as leituras do quadro e dos cards, e as três leituras sem depender do mundo (são do quadro); perde: os chamadores mudam de `world.x(...)` para `x(...)`. 2) uma classe `BindingWorld` dentro do `BoardWorld`; perde: estado nenhum a guardar, só funções sobre o quadro. 3) métodos no `world.ts` repassando ao módulo; perde: o `world.ts` continuaria com os quatro nomes.
- **Escolhida**: 1.
- **Fonte**: resoluções do orquestrador sobre o retorno do e2e (pendência 3); retorno do e2e (pendência 3); `grep` dos chamadores (`board-setup.ts`, `execution/process-runs.ts`, `card-runs.ts`, `run-guards.ts`, `binding-handlers.ts`, `card-process-handlers.ts`, `run-reactions.ts`).

#### DP9. Item 2: o leitor dos valores iniciais no painel (11/12, 14:27)

- **Questão**: a simulação já lia `initialValues` com um leitor privado (`toInitialValues` em `shared/api/process-simulation-readers.ts`); a tarefa do `task` passa a trazer o mesmo campo, na mesma forma.
- **Opções**: 1) o leitor sai do arquivo da simulação para um módulo próprio de `shared/api` (`field-values-contract.ts`, `toFieldValues`), usado pela simulação e pelo contrato do `task`, com spec; ganha a mesma leitura nos dois contratos (rule `typescript`: problema igual, solução igual); perde: muda um arquivo da simulação. 2) uma cópia no `task-contract.ts`; perde, por duplicar. 3) importar o leitor do arquivo da simulação no contrato do `task`; perde: o contrato do `task` dependeria do da simulação.
- **Escolhida**: 1. A janela de decisão começa o formulário com `task.initialValues` (`useTaskDecision`), como a simulação começa com `open.initialValues`.
- **Fonte**: `shared/api/process-simulation-readers.ts` (`toInitialValues`), `processos/simulation-step.tsx`, `shared/process/use-task-decision.ts`; rule `typescript`.

#### DP10. Item 4: os dois testes do e2e que recarregavam a página e o selo pendente (11/12, 14:27)

- **Questão**: "a execução encerrada libera o card, que vai pelo marco" e "depois do fim do processo, inicia outro processo vinculado no card" (`board-process.spec.ts`) recarregavam a página para o quadro reler o card; o pedido quer que deixem de precisar disso.
- **Opções**: 1) tirar o `page.reload()` e conferir na mesma tela: o card na coluna do marco sem o selo "Processo em curso", e o início à mão na mesma seção, sem reabrir o painel; e, no teste do vínculo pela tela, conferir que o selo do card vira "Processo em curso" e o "Início do processo pendente" sai quando a seção lê a execução começada; ganha a prova da releitura pela tela; perde nada. 2) manter o recarregamento e acrescentar um teste novo; perde, porque o recarregamento esconderia a releitura.
- **Escolhida**: 1. Não é teste ajustado para passar: o comportamento da tela mudou (a seção pede a releitura), e a expectativa nova é a do pedido.
- **Fonte**: resoluções do orquestrador sobre o retorno do e2e (observações 1 e 2); `apps/frontend/backoffice-e2e/src/board-process.spec.ts`.

#### DP11. Item 3: onde ficam os testes de tela novos da seção do cartão (11/12, 14:27)

- **Questão**: `quadro/details/process-section.spec.tsx` tem 340 linhas; os casos novos (lista dos dados e releitura do cartão) passariam de 450.
- **Opções**: 1) spec próprio, `process-section-data.spec.tsx`, sobre o mesmo kit (`process-section-test-kit.tsx`, que ganha o `processes` opcional para semear a versão e o `rereadCard` nos comandos simulados), mais os specs das peças (`process-data.spec.ts`, `process-data-list.spec.tsx`, `version-steps.spec.ts`, `use-card-reread.spec.ts`); ganha arquivos no assunto deles; perde: o ajudante `section()` repetido em dois specs (6 linhas). 2) tudo no spec que existe; perde pelo tamanho.
- **Escolhida**: 1.
- **Fonte**: rule `file-size-limits`; `process-section.spec.tsx`.

#### DP12. Falha da 1ª rodada do `run-worker`: a chave dos dados não é o id do campo (11/12, 14:30)

- **O que falhou**: o meu caso novo do `InterpreterWorkflowTest` esperava os dados da etapa pelo id do campo (`f`) e recebeu `campo_f` (log `/tmp/claude-1000/s/543096109970/scratchpad/28c/val-worker.log`; 112 de 113 passaram). O interpretador guarda os valores pela chave do campo: a escrita, ou, sem ela, a sugerida pelo nome ("Campo f" vira `campo_f`), única no bloco e sem `saida` e `parecer` (`OfferedStep.fieldKeys`, ADR 0019). A minha leitura do `RunStepData` ("pela chave") estava certa; a suposição de que, sem chave, valia o id (como diz o `fieldKey` do painel) estava errada.
- **Consequências e opções**: 1) corrigir a expectativa do meu teste (`campo_f`); na seção do cartão, achar o rótulo pela mesma regra de chave do backend, que o painel já tem em `processos/model/data-catalog.ts` (`fieldKeys`, com `stepFieldName` de `processos/model/step-fields.ts`), promovida para `shared/process/field-keys.ts` porque o quadro passa a usá-la (rule `file-organization`: dois consumidores de pastas diferentes; o quadro não importa `processos`), com o spec dela movido junto; e, no e2e, o motor simulado grava os dados pela chave que o nome do campo dá (a mesma regra, escrita no apoio do e2e, que não importa código do painel); ganha os rótulos certos nos dados reais; perde: mexe em quatro arquivos do editor (só imports e a mudança de lugar). 2) usar o `fieldKey` do painel (chave escrita ou id); perde: nenhum dado real seria achado pelo rótulo. 3) copiar a regra no quadro; perde, por duplicar a do editor.
- **Escolhida**: 1. O erro era do teste que nasceu nesta sessão, e não do código.
- **Fonte**: `packages/process-graph/.../OfferedStep.java` (`fieldKeys`), `DataKeys.java`; ADR 0019 ("Etapas e campos têm uma chave estável"); `processos/model/data-catalog.ts`, `step-fields.ts`; rule `file-organization`.

#### DP13. Item 4: a chave dos dados que o `run` simulado grava (11/12, 14:31)

- **Questão**: com a DP12, os dados reais vêm pela chave do campo (sem chave escrita, a sugerida pelo nome); a DP7 tinha escolhido o id do campo no motor simulado, o que faria a tela do e2e mostrar `f-valor` no lugar de "Valor".
- **Opções**: 1) o motor simulado grava pela chave como o `run`: a escrita (nenhum desenho do e2e tem) ou a sugerida pelo nome do campo ("Campo N" sem nome), sem acento, em minúsculas e com `_`, única no bloco e sem `saida` e `parecer`, num ajudante do `step-data.ts` (o apoio do e2e não importa o painel); ganha o e2e conferindo o rótulo pela regra real; perde: a regra da chave escrita também no apoio do e2e, como a forma da tarefa já é (`step-forms.ts`), sem o limite de 40 caracteres e as palavras reservadas, que nenhum desenho do e2e alcança. 2) gravar pelo id e conferir só os valores; perde: a tela do e2e mostraria a chave errada, e o teste não pegaria um erro de rótulo.
- **Escolhida**: 1. Revisa a parte da DP7 que dizia "pelo id do campo".
- **Fonte**: DP12; `OfferedStep.fieldKeys`; `support/execution/step-forms.ts` (o mesmo critério de espelhar o que o motor faria).

#### DP14. Falha da rodada do `contracts:test`: a contagem dos exemplos (11/12, 14:36)

- **O que falhou**: "aceita cada esquema com os exemplos válidos e recusa os inválidos" e "resume o que conferiu e termina com 0" fixam a contagem dos exemplos do projeto (143); com os 3 exemplos novos do `task.dispatched.v1` (DP4), são 146 (o `contracts:validate` passou: "ok: 13 esquemas e 146 exemplos conferidos"; log `/tmp/claude-1000/s/543096109970/scratchpad/28c/contracts.log`).
- **Opções**: 1) atualizar as duas contagens para 146; ganha o teste conferindo o conjunto em vigor; perde nada: os exemplos mudaram de propósito. 2) tirar a contagem do teste; perde a conferência de que nenhum exemplo some sem querer.
- **Escolhida**: 1. Não é teste ajustado para passar: o conjunto de exemplos mudou.
- **Fonte**: `packages/contracts/src/check-contracts.spec.ts` (linhas 112 e 326).

#### DP15. O que reimplantar no Floci (11/12, 14:37)

- **Questão**: o pedido manda reimplantar o worker (imagem, `plan`, `apply` e `promote`), o `run`, o `task` e o `task-consumer` se mudaram, e rodar o `smoke:journey`. O `run-consumer` não mudou de código, mas o publicador dele confere cada mensagem contra os esquemas de `packages/contracts`, empacotados no jar pela lib `outbox` (`packages/outbox/build.gradle`), e o esquema do `task.dispatched.v1` mudou.
- **Opções**: 1) reimplantar, nesta ordem, o `run` (API com `data`), a imagem do `run-worker` com a tag calculada uma vez, `plan` revisado, `apply` e `promote` (o worker manda os dados e os valores iniciais), o `run-consumer` (o esquema novo no publicador), o `task` (a resposta com `initialValues`) e o `task-consumer` (lê `initialValues`), e conferir com o `smoke:journey`, que ganhou as verificações do valor inicial na tarefa e dos dados da execução encerrada; ganha o Floci igual ao código e a prova dos itens 1 e 2 pelo caminho real; perde cerca de 10 minutos. 2) sem o `run-consumer`; perde pouco (o esquema é aberto e aceitaria o campo), mas o publicador seguiria conferindo pelo esquema antigo, sem o tipo de `initialValues`.
- **Escolhida**: 1. O `board`, o `board-consumer` e o BFF não mudaram e ficam como estão.
- **Fonte**: pedido; retorno do 03.23 (ordem e alvos) e Z11; `packages/outbox/build.gradle` (os esquemas no jar).

#### DP16. Falha da 1ª rodada do `smoke:journey`: a comparação do número no meu script (11/12, 14:49)

- **O que falhou**: a última verificação, "os dados do processo da execução encerrada são {\"review\":{\"values\":{\"total\":1500.0},\"exit\":null,\"note\":\"Conferido\",\"inputs\":{}}}" (log `/tmp/claude-1000/s/543096109970/scratchpad/28c/smoke-journey.log`); as 10 anteriores passaram, inclusive o valor inicial `{"f-total":"1000"}` na tarefa. O dado estava certo; a minha conferência transformava o número em texto (`tostring`), e o jq 1.8 mantém a forma do número lido (`1500.0`).
- **Opções**: 1) comparar o número como número (`jq -e '.data.review.values.total == 1500 and .data.review.note == "Conferido"'`); ganha a conferência do valor, e não da forma do texto; perde nada. 2) normalizar o número na API (o ajuste da simulação); perde: muda a API por causa de um script, contra a DP2.
- **Escolhida**: 1. O erro era do script que escrevi nesta sessão, e não do código.
- **Fonte**: `smoke-journey.log`; `jq --version`; DP2.

#### DP17. A tag do worker depois da correção do script do smoke (11/12, 14:51)

- **Fato**: a correção da DP16 mudou `apps/backend/run/scripts/smoke-journey.sh`, que entra no hash do `image-tag.sh` (as entradas do build são `apps/backend` e `packages`, sem os `.md`); a tag calculada passou de `sha-c811b41-dirty-f60c142c8226` (a implantada e promovida) para `sha-c811b41-dirty-9cf82f23d326`, sem mudança no código que vai à imagem.
- **Opções**: 1) deixar a imagem implantada e relatar a tag dela, para o próximo `apply` usar `TF_VAR_image_tag` com ela ou publicar e promover a tag nova antes; ganha nenhuma versão nova do worker sem código novo (as execuções abertas ficariam presas à versão anterior pelo `PINNED`); perde: a tag calculada difere da implantada até a próxima publicação. 2) publicar, aplicar e promover a tag nova; perde cerca de 3 minutos e uma versão do worker igual à anterior.
- **Escolhida**: 1.
- **Fonte**: `tools/container/image-tag.sh` (`BUILD_INPUTS`); pendência 3 do retorno da 03.28b; Y4 do relatório (`PINNED`).

#### Resoluções do orquestrador sobre o retorno do 03.28c

Registradas em 11/12/2026, 14:55, logo depois da leitura do retorno.

- **Documentação**: o ADR 0040 (linha do `task.dispatched.v1` com os `initialValues`) e o ADR 0019 (o valor inicial calculado chega à tarefa, e os dados das etapas voltam no `GET .../runs/{runId}`) atualizados; o guia da API do backoffice já cita os falsos do `run` e do `task` (atualização do e2e).
- **Número na API (`1500.0` contra `1500` da simulação)**: opções: 1) manter; o JSON trata os dois como o mesmo número, o painel já mostra "1500", e mudar só a serialização do `run` não muda contrato nem tela; ganha nada mexido no fim da entrega. 2) normalizar no `RunResponse`: ganha a forma idêntica à da simulação; perde uma mudança a mais no `run`, com reimplantação, sem efeito visível. Escolhida: 1, registrada para o Escoteiro do fechamento.
- **Tag do worker (pendência)**: a conferência pela tela e o fechamento usam a tag implantada (`sha-c811b41-dirty-f60c142c8226`) com `TF_VAR_image_tag` em qualquer `apply`, ou publicam e promovem a nova antes.
- **Execuções antigas presas à versão anterior do worker**: dados locais; aceito, como nas resoluções da implantação.

### 03.31: build nativo

- **Quem e como** (11/12/2026, 14:56): opções: 1) o orquestrador, com um script em segundo plano que roda os builds um depois do outro, cada um pela trava e pelo `heavy-run`, com o Gradle sem daemon; ganha o controle da fila e nenhum agente a mais para um trabalho mecânico. 2) um agente; perde, porque o trabalho é só rodar e medir, e o agente gastaria contexto esperando. Escolhida: 1.
- **Quais aplicações** (11/12/2026, 14:56): o plano cita `run`, `task`, `board` e os `*-consumer`. O `process` mudou muito nesta entrega (libs `process-graph`, `process-cel` e `process-document`, autorização pelo escopo), e o `access` mudou uma propriedade (o buffer de saída). Opções: 1) as oito Lambdas Java (`run`, `run-consumer`, `task`, `task-consumer`, `board`, `board-consumer`, `process` e `access`); ganha a prova de que toda aplicação alterada compila em nativo; perde cerca de 16 min a mais. 2) só as seis do texto do plano; perde a prova das duas alteradas. Escolhida: 1, porque o critério do passo é "novas ou alteradas".
- **Como conferir os esquemas da outbox no executável (O20)** (11/12/2026, 14:56): procurar, no `bootstrap` de cada zip das aplicações que declaram `quarkus.native.resources.includes=contracts/schemas/*.json` (`board`, `board-consumer`, `run-consumer` e `task-consumer`), os nomes dos esquemas guardados no executável. Opções: 1) leitura do binário (`strings`); ganha a prova sem implantar o nativo; perde a prova de leitura em execução, que só um stage da AWS daria. 2) rodar o executável localmente contra o Floci; perde, porque o `bootstrap` espera o runtime da Lambda. Escolhida: 1.
- **Resultado da primeira rodada** (11/12/2026, 15:40; resumo em `/tmp/claude-1000/s/543096109970/scratchpad/native/summary.txt`, um log por aplicação na mesma pasta): `run-consumer` (229 s, zip de 23,3 MB, `bootstrap` de 67,8 MB), `task-consumer` (248 s, 23,7 MB, 69,3 MB) e `process` (308 s, 34,2 MB, 99,9 MB) saíram; `run`, `task`, `board`, `board-consumer` e `access` pararam com `OutOfMemoryError: Java heap space` no `native-image` (Mandrel 25.0.5.1, `-Xmx2g`). Os dois consumers levam os 13 esquemas da outbox no executável (os nomes `contracts/schemas/<tipo>.json` estão no `bootstrap`; a contagem do script deu 0 porque o `grep` desta máquina é uma função de shell que não lê o padrão como o GNU, e a conferência foi refeita à mão). O20 confirmada.
- **O estouro do heap no nativo** (11/12/2026, 15:42): o `access` só mudou uma propriedade de execução nesta entrega (o buffer de saída, que não pesa na análise do nativo), e o build da raiz e o Quarkus não mudaram (`gradle.properties` sem alteração); o estouro, portanto, não é desta entrega: o teto de 2g, medido no guia com outra imagem do Mandrel, não basta para a imagem de hoje (Mandrel 25). Opções: 1) subir para 3g e 4g (o teto que o `process` já usa, medido) nas quatro aplicações desta entrega que falharam (`run`, `task`, `board`, `board-consumer`), refazer uma por vez e atualizar o guia; o `access` e o template do gerador ficam como falha anterior relatada ao mantenedor, porque correção de falha anterior pede pedido (rule `comportamento`); ganha os nativos da entrega sem mexer no que é de fora. 2) subir também o `access` e o template; ganha a consistência; perde, porque corrige falha anterior sem pedido. 3) deixar o nativo para a entrega que levar os serviços à AWS; perde o critério do passo. Escolhida: 1. O pico de memória fica dentro do que a máquina já aguentou no `process` (container de 4g e o Gradle com 1,5g).
- **Resultado da segunda rodada** (11/12/2026, 16:00; `/tmp/claude-1000/s/543096109970/scratchpad/native/summary-2.txt`): com 3g e 4g, as quatro saíram: `run` (238 s, zip de 30,2 MB, `bootstrap` de 87,5 MB), `task` (258 s, 30,0 MB, 86,6 MB), `board` (352 s, 34,6 MB, 104,7 MB, com os 13 esquemas) e `board-consumer` (196 s, 24,9 MB, 73,5 MB, com os 13 esquemas). As APIs do `run` e do `task` não usam a lib `outbox` nem declaram os esquemas (o publicador é o consumer de cada uma), como a O20 previa. Nenhum daemon do Gradle nem container do builder ficou no ar. O `access` (falha anterior, sem correção) e o template do gerador, ainda com 2g, vão para a nota final ao mantenedor.

### 03.32: conferência pela tela

- **Como conduzir** (11/12/2026, 16:01): opções: 1) o orquestrador, com o navegador do serviço compartilhado do Playwright (MCP), o painel em `pnpm nx dev backoffice` e o BFF em `pnpm nx serve backoffice-bff` contra os serviços implantados no Floci, como na conferência da 02 (02.24); ganha a conferência feita por quem responde pela entrega e o registro de cada passo na hora. 2) um agente; perde, porque o que se vê na tela decide se a entrega fecha, e o relato de outro agente seria a fonte em vez da tela. Escolhida: 1.
- **Roteiro** (11/12/2026, 16:01): a proposta citada pelo plano não existe (achado registrado); o roteiro sai do escopo do plano e dos critérios de aceite: entrar como Ana; publicar um processo com tarefa humana e marco; vincular ao quadro; mover o cartão para a coluna vinculada e ver o início pendente e depois a execução; ver a tarefa em "Tarefas" e na seção do cartão; publicar uma versão nova durante a espera e conferir que o cartão segue na anterior; decidir pela janela (com os valores iniciais); ver o marco mover o cartão, a linha do tempo, os dados do processo e o diagrama em "Execuções" com as etapas marcadas; a visão "Etapas"; pausar, retomar e cancelar outra execução; remover o vínculo. Opções não registradas na fonte além desta, porque a fonte é o próprio plano.
- **Pessoa da conferência** (11/12/2026, 16:07): a Ana entrou, mas o `access` a devolveu sem administração da plataforma e sem espaço (`/sem-acesso`): ninguém está no grupo `platform-admins` do Cognito do Floci, e o espaço da conferência da 02 não existe mais. Opções: 1) pôr a Ana no grupo pela CLI, como o smoke do BFF faz com a pessoa descartável, e criar o espaço, os papéis e os membros pela tela de administração; ganha a conferência a partir do estado que uma instalação nova teria. 2) usar o smoke do BFF para criar a pessoa; perde, porque a pessoa dele é apagada no fim. Escolhida: 1. Preparar o grupo pela CLI é dado de teste; o uso dos recursos é todo pela tela.
- **Achado da conferência: falha passageira do `access` vira 500** (11/12/2026, 16:15): na abertura de um cartão, o `run` e o `board` responderam 500 porque o `GET /me` do `access` estourou o prazo de 5 s (instâncias novas da Lambda JVM no Floci); repetida, a mesma leitura deu 200, e o painel mostrou o erro com "Tentar de novo", que funcionou. A tradução da falha do `access` em 500 é do `AccessGrants` do `board`, anterior a esta entrega, e o `run` e o `task` a repetiram. Opções: 1) registrar como achado para o mantenedor, com a recomendação de traduzir a indisponibilidade da dependência em 503 (com `Retry-After`) nos três serviços, numa mudança própria; ganha a entrega fechada sem mexer na tradução de erros dos três serviços no fim; perde a correção agora. 2) corrigir agora nos três serviços e na lib `rest-errors`; perde, porque muda o contrato de erro de três serviços e a falha é anterior à entrega (rule `comportamento`: falha anterior se relata e se corrige com pedido). Escolhida: 1. A conferência segue.
- **Resultado da conferência pela tela** (11/12/2026, 16:22; anotações passo a passo em `/tmp/claude-1000/s/543096109970/scratchpad/03-32-registro.md`, resumidas no Registro do plano): o roteiro inteiro passou pela tela, com a Ana no Floci: publicação com marco e valor inicial, quadro, vínculo, início pela criação, pelo movimento e à mão, marco, tarefa em "Tarefas" e na visão "Etapas", versão nova publicada durante a espera com a execução seguindo na anterior, decisão com o valor inicial calculado, dados do processo, linha do tempo, diagrama com as etapas marcadas, lista de execuções, pausa, retomada e cancelamento, delegação a um cartão filho, coluna de início barrada e remoção do vínculo com a execução em curso terminando na versão dela.
- **Achado da conferência: anúncio otimista da exclusão de coluna** (11/12/2026, 16:22): ao excluir a coluna de início do vínculo, o servidor recusou e a tela mostrou o motivo, mas o aviso para leitor de tela já tinha anunciado "Coluna Entrada excluída."; o `use-board-dialogs.ts` anuncia sem esperar o resultado e não mudou nesta entrega. Opções: 1) relatar ao mantenedor como falha anterior, para corrigir à parte (anunciar só depois da resposta); 2) corrigir agora; perde, porque é falha anterior (rule `comportamento`). Escolhida: 1.

### Validação de fechamento

- **Como rodar** (11/12/2026, 16:24): opções: 1) um script em segundo plano, um alvo por vez, cada um pela trava e pelo `heavy-run`, com o Gradle sem daemon e a base `origin/main` (a do `pnpm check`): `sync:check`, `format:check`, `affected -t lint`, `-t fmt`, `-t validate`, `-t typecheck`, `-t test`, `-t build`, `spotlessCheck` dos projetos Java, `affected -t e2e` (Chromium; o cache do Nx responde se nada mudou desde a rodada do 03.28c), `check-instructions`, `lint-actions.sh` (o `.github/labeler.yml` mudou), `validate infra-local` e `release:dry`, registrando o código de saída de cada um sem parar no primeiro erro; ganha a lista completa de falhas numa rodada só e segue a rule `process-enforcement` (nada em paralelo). 2) parar no primeiro erro; perde, porque cada falha pediria uma rodada inteira de novo. Escolhida: 1. Os `flociTest` já rodaram nos agentes depois da última mudança de cada projeto (03.28b e 03.28c) e não entram de novo.
- **Resultado da validação de fechamento** (11/12/2026, 16:44; `/tmp/claude-1000/s/543096109970/scratchpad/val/summary.txt`, um log por alvo): `sync:check`, `affected -t lint` (11 projetos), `-t fmt`, `-t validate`, `-t typecheck` (3), `-t test` (31 projetos e 211 tarefas), `-t build` (25), `spotlessCheck` dos 23 projetos Java, `affected -t e2e` (`backoffice-e2e`, Chromium), `check-instructions`, `lint-actions.sh` e `release:dry` passaram; o `format:check` acusou 9 arquivos de documentação e configuração desta entrega fora do formato do Biome (tabelas e quebras: os ADRs 0040 e o índice, o guia `servico-serverless`, o `docker-compose.yml` do `infra/local`, o README do Terraform e os quatro arquivos da 03 em `plans/backend`). Opções: 1) aplicar o Biome só nesses 9 arquivos (`biome format --write`) e repetir o `format:check`; ganha a correção mecânica sem tocar em outros arquivos. 2) `pnpm format` no repositório inteiro; perde, porque pode reformatar arquivo fora da entrega. Escolhida: 1.
- **Erro de tipo do `use-bff-session.spec.tsx` (como confirmar que é anterior)** (11/12/2026, 16:44): os agentes relataram o `TS2322` em `use-bff-session.spec.tsx(55,26)` como anterior. Opções: 1) conferir pelo git que o arquivo e os tipos que ele usa (`SessionCheck` e `SessionAccess`, em `shared/api/session-api.ts`) não mudaram nesta branch; ganha a prova sem mexer na árvore de trabalho. 2) `git stash` dos mais de 1.300 arquivos, rodar o `tsc` e voltar; perde, porque arrisca a árvore inteira por uma prova que o histórico já dá. Escolhida: 1: o spec não muda desde 01/12/2026 (`d94db9e8`), e o `session-api.ts` não tem alteração. Relatado como falha anterior.
- **Fechamento da entrega** (11/12/2026, 16:44): os 40+ passos do plano estão `[x]`, com o Registro de cada um; o relatório foi conferido contra as escolhas da sessão e os retornos dos agentes (arquitetura, inventário, contratos, libs, Terraform L2, núcleos, `board` em três levas, BFF, persistência, outbox, worker, `task` em duas levas, `run` em três levas, painel em duas levas, implantação e recuperação, e2e, 03.28b e 03.28c), cada retorno transcrito com a origem e seguido das resoluções. Ficam para o mantenedor: commit, push e PR (pedido explícito), o status update do Project e o relato na issue, que vêm com o PR e o merge.

### Commit, push e PR

- **Pedido do mantenedor** (11/12/2026, 17:12): commit, push e PR agora; revisão de idiomas pulada.
- **Como dividir os commits** (11/12/2026, por volta de 17:20, sem a hora lida no momento; registrada depois da escolha, ao fim da sequência de commits): opções: 1) um commit por tema e projeto, na ordem das dependências (registro no Gradle e no pnpm, ambiente local, Terraform, contratos, extração das libs do `process`, `process`, `outbox`, persistência e serviço de cada domínio, BFF, gerador, painel, e2e, documentação, CI e planos), com a extração das libs num commit só, para o git manter as 87 renomeações; ganha um histórico que se lê por parte do sistema e fica bem abaixo do limite de 100 commits do merge por rebase. 2) um commit por passo do plano; perde, porque os passos cruzam os mesmos arquivos e a divisão exigiria quebrar arquivos entre commits. Escolhida: 1: 24 commits novos (25 com o da 02), sem atribuição, cada um pelo `commitlint` e pelo `pre-commit`.
- **Push e PR** (11/12/2026, 17:24): o push passou pela trava e pelo `heavy-run`, com o `pre-push` (259 tarefas, 255 do cache); o PR #32 foi aberto pelo `pr-create.mjs` (dry-run antes), com a milestone "03 Execução e vínculo", as labels da issue e o Project em "In Progress". O corpo não cita os planos (higiene de referências efêmeras).

### Correção dos achados do PR #32

- **Pedido do mantenedor** (11/12/2026, 17:38): "com CI ok, pode fazer merge".
- **Resultado do CI** (11/12/2026, 17:42): todos os checks passaram, menos a "Análise" do SonarQube: o quality gate falhou na confiabilidade do código novo (nota D, por causa do `java:S8912` CRITICAL no `MachineSecret` do worker), com segurança A, manutenibilidade A, cobertura de 93,8%, duplicação de 1,2% e nenhum hotspot; o PR tem 159 achados abertos em 31 regras. O merge espera, porque o gate é obrigatório e todo achado se corrige na causa antes do merge (rules `github-tracking` e `ci-quality`).
- **Achados `docker:S8431` no `Dockerfile` do worker (2)** (11/12/2026, 17:44): pedem tag ou digest, e não os dois; a rule `security` exige `tag@digest`, a documentação do Renovate recomenda essa forma (o tag fica para a leitura e para as atualizações de versão), e a rule `ci-quality` proíbe desligar ou suprimir regra. É contradição entre convenções do repositório: vai ao mantenedor com a recomendação, e os dois achados esperam a decisão (rule `conventions-first`).
- **Achado `java:S5960` no `RunDriver` (1)** (11/12/2026, 17:44): o `RunDriver` mora em `src/testFixtures` da `process-graph`, o conjunto de fontes do Gradle só para testes, mas o `sonar-project.properties` classifica como teste só `src/test`; o Sonar o leu como código de produção. Opções: 1) classificar `**/src/testFixtures/**` como teste, junto de `**/src/test/**` (em `sonar.test.inclusions` e em `sonar.exclusions`, como já se faz com `src/test`); ganha a causa: o arquivo é de teste, e a asserção é o propósito dele. 2) tirar a asserção do auxiliar de teste; perde, porque muda um auxiliar de teste para caber numa classificação errada. Escolhida: 1. Não esconde achado: o arquivo continua analisado, agora como teste.
- **Divisão das correções** (11/12/2026, 17:44): três agentes com listas exclusivas, a partir do levantamento dos 159 achados (`/tmp/claude-1000/s/543096109970/scratchpad/sonar-pr32.json`): A, o `run-worker` e a `outbox` (62); B, o resto do `run` e a `run-persistence` (42); C, o `task`, o `board`, as persistências deles, a `process-document`, o painel e a sonda do `infra/local` (52). Cada um corrige na causa, sem `NOSONAR` nem supressão, valida só os projetos que mudou e devolve cada correção com as opções; os commits por tema, o push e a nova análise ficam com o orquestrador. Opções consideradas: um agente só; perde, porque são 156 achados em 20 projetos.
- **Decisão do mantenedor sobre o `docker:S8431`** (11/12/2026, 17:56, pelo menu, na opção recomendada): manter `tag@digest` nas imagens (rule `security` e recomendação do Renovate) e abrir uma exceção documentada: a regra `docker:S8431` fica desativada num perfil de qualidade próprio do SonarCloud para Docker, criado pelo mantenedor, com o registro no ADR 0015 e na rule `ci-quality`. Os dois achados do `Dockerfile` do worker se fecham na próxima análise com o perfil novo; o código não muda.

#### Agente B (resto do `run` e `run-persistence`): escolhas do retorno

Origem: retorno do agente B, lido em 11/12/2026, 17:56; retorno completo em `/tmp/claude-1000/s/543096109970/scratchpad/sonar/retorno-b.md`. O agente numerou as escolhas D1 a D10; aqui viram SB1 a SB10. Os 42 achados foram corrigidos na causa, sem supressão; adotadas pelo orquestrador no momento da leitura. As recomendações fora do escopo (o `Uni<Boolean>` da porta `ExecutionEngine.cancel` e o `WHY:` do `InMemoryRuns`) vão para o Escoteiro do fechamento.

#### SB1 (17:50) `java:S5411` em `Cancellations.forward`: o que fazer com o `Boolean` nulo vindo da porta

- **Questão**: `engine.cancel(run)` devolve `Uni<Boolean>` (porta `ExecutionEngine`, implementada no `run-worker`, fora do meu escopo). O `if (known)` desembrulha o `Boolean` e lança NPE se vier nulo.
- **Opções**:
  1. Trocar o tipo da porta por um tipo do domínio (enum ou `boolean` num record). Ganha: elimina o `Boolean` na causa. Perde: muda a porta e o adaptador `TemporalExecutionEngine` e os testes do `run-worker`, que são do agente A; fora da minha lista.
  2. `Boolean.TRUE.equals(known)` (a solução da própria regra). Ganha: correção local. Perde: o nulo cairia no caminho do fechamento local (fecha a execução como cancelada sem o motor).
  3. `Boolean.FALSE.equals(known)` com os ramos invertidos. Ganha: correção local; só o "falso" explícito que o contrato da porta descreve ("emite falso quando o motor não conhece a execução") fecha a execução aqui; um nulo (contrato quebrado) não fecha nada localmente e o reconciliador segue responsável. Perde: nada em relação à 2, além de inverter a ordem dos ramos.
- **Escolhida**: 3.
- **Por quê**: fechar a execução sem o motor é o caminho de exceção; ele só deve acontecer com a resposta explícita que o contrato define. A opção 1 seria a mais limpa, mas exige mexer no `run-worker`; fica como recomendação.
- **Fonte**: `apps/backend/run/core/src/main/java/dev/processplatform/run/core/domain/port/out/ExecutionEngine.java` (javadoc do `cancel`); descrição da regra `java:S5411` (MCP do SonarQube, `show_rule`).

#### SB2 (17:50) `java:S5411` em `DeliverDecision.onClosedRun`

- **Questão**: `handledBefore` é privado e devolve `Uni<Boolean>` que só emite `true` ou `false`; o `handled ? ... : ...` desembrulha o `Boolean`.
- **Opções**:
  1. `Boolean.TRUE.equals(handled)`. Ganha: mudança de uma linha, a solução da regra. Perde: nada; o método nunca emite nulo.
  2. Reescrever `handledBefore` para devolver a ação (gravar a recusa ou não) em vez do `Boolean`. Ganha: some o `Boolean`. Perde: mistura busca e efeito num método só, e mexe mais no fluxo.
- **Escolhida**: 1.
- **Por quê**: menor mudança que trata o nulo explicitamente e mantém a busca separada do efeito.
- **Fonte**: `DeliverDecision.java`, linhas 84 a 107.

#### SB3 (17:50) `java:S1192` em `InterpreterEffect`: onde pôr os literais repetidos

- **Questão**: `"activation"`, `"a etapa"` e `"o nome da etapa"` se repetem nos construtores compactos dos records aninhados na interface selada. Interface não tem campo privado: uma constante nela é `public static final` e vira API pública do modelo.
- **Opções**:
  1. Constantes na interface. Ganha: o que a regra sugere ao pé da letra. Perde: expõe textos de validação como API pública do domínio.
  2. Constantes numa classe nova do pacote. Ganha: privadas ao pacote. Perde: arquivo novo só para três textos, longe de quem usa.
  3. Métodos estáticos privados na interface (`requireActivation`, `requireStep`), com cada literal uma vez só. Ganha: nomes que dizem a regra ("toda etapa tem endereço e nome"), privados, perto de quem usa. Perde: um nível de indireção.
- **Escolhida**: 3.
- **Por quê**: mantém a visibilidade mínima e remove a repetição na causa (a mesma conferência escrita cinco vezes), e não só o literal.
- **Fonte**: `InterpreterEffect.java`; padrão do repositório de constantes privadas perto de quem usa (`board/core/.../CardFieldsSchema.java`).

#### SB4 (17:50) `java:S6213`: nomes no lugar de `record`

- **Questão**: variáveis, parâmetros e métodos chamados `record` (identificador restrito).
- **Opções**: para o registro do stream, `change`, `streamRecord` ou `entry`; para os fakes, `store` ou `put` (recibos) e `append` ou `add` (linha do tempo).
- **Escolhida**: `change` para o `ChangeRecord` (o nome que o próprio tipo e a interface `Changes` usam); `streamRecord` para o nó JSON do evento em `ChangeRecord.allOf` e para o método de teste que monta o registro (o `change` já nomeia o nó `dynamodb` ali); `store` no `InMemoryReceipts` (o mesmo nome do fake de recibos do `board`); `append` no `InMemoryRunTimeline` (acrescenta o fato mais recente).
- **Por quê**: seguir o vocabulário que já existe (`Changes.apply`, `board` `InMemoryReceipts.store`).
- **Fonte**: `apps/backend/board/src/test/java/dev/processplatform/board/adapters/out/persistence/InMemoryReceipts.java` (método `store`).

#### SB5 (17:50) `java:S1135` em `EventBodies`, linha 78: o "TODO" é a palavra portuguesa "todo"

- **Questão**: o comentário é `O corpo com a execução, o campo que todo evento do serviço leva.`; a regra casa "todo" sem diferenciar maiúsculas. Não há tarefa pendente.
- **Opções**:
  1. Marcar como falso positivo. Proibido (rule `ci-quality`).
  2. Reescrever a frase com "cada", sem mudar o sentido.
  3. Apagar o comentário. Perde a explicação de por que o método existe.
- **Escolhida**: 2.
- **Por quê**: única opção permitida que preserva a informação; "cada evento" diz o mesmo.
- **Fonte**: `packages/run-persistence/src/main/java/dev/processplatform/run/persistence/EventBodies.java:78`.

#### SB6 (17:50) `java:S5976` em `RunItemTest`: forma do teste parametrizado

- **Questão**: os três testes de recusa (`refusesAStoredValueItDoesNotKnow`, `refusesAStepStateItDoesNotKnow`, `refusesStepsStoredOutsideJson`) diferem só no atributo e no valor gravado.
- **Opções**:
  1. `@CsvSource` com delimitador `|`. Perde: JSON com aspas e vírgulas dentro do CSV, difícil de ler.
  2. `@MethodSource` com `Arguments.of(atributo, valor)`. Ganha: valores legíveis, no padrão já usado no `run` (`ErrorMapperTest`).
- **Escolhida**: 2.
- **Fonte**: `apps/backend/run/src/test/java/dev/processplatform/run/adapters/in/rest/ErrorMapperTest.java`.

#### SB7 (17:50) `java:S5778`: como deixar uma só chamada na lambda do `assertThrows`

- **Questão**: as lambdas montam argumentos (`List.of("a")`, `Optional.of(...)`, `new ProcessRef(...)`, acessores do `run`) junto da chamada testada.
- **Opções**:
  1. Variáveis locais com nome antes do `assertThrows`, e na lambda só a chamada testada.
  2. Helper de teste que monta o objeto. Ganha: menos linhas no `ProcessRunStartTest`. Perde: a lambda ainda chamaria o helper e os acessores.
- **Escolhida**: 1, e no `ProcessRunStartTest` um helper privado que reconstrói a execução com o ciclo, o pedido e o encerramento dados (`withState`), chamado na lambda só com variáveis já prontas.
- **Por quê**: Arrange antes do Act (rule `testing-conventions`), sem mudar o que cada teste confere. O `Uni` montado antes da lambda continua preguiçoso (o `InMemoryRuns` e o `MockedDynamo` só falham na assinatura ou devolvem o futuro falho), então a falha continua saindo no `await` dentro da lambda.
- **Fonte**: `InMemoryRuns.java` (fixture), `MockedDynamo.refusesWrites`, `CommandRecords.commit` (`Uni.createFrom().completionStage(() -> ...)`, preguiçoso), `RunSamples.assertFails`.
- **Detalhe**: chamadas sem argumento (`Optional.empty()`, `List.of()`, `Map.of()`) ficaram na lambda quando já estavam lá, porque a própria análise não as conta (as lambdas vizinhas com só elas não foram apontadas, por exemplo `RunValuesTest` linha 85 e 148); no `ProcessRunStepStatesTest` e no `ProcessRunStartTest` elas viraram variáveis (`absent`, `none`, `notClosed`) só para a chamada testada ficar sozinha e legível.

#### SB8 (17:54) `java:S9068` nos fakes `InMemoryReceipts` e `InMemoryRunTimeline` da aplicação `run`

- **Questão**: `@Singleton` ou `@ApplicationScoped`.
- **Opções**:
  1. `@ApplicationScoped`. Ganha: o escopo que os serviços usam (`board` `UseCases`, fakes do `access`). Exige tipo com proxy: classe não final, construtor sem argumentos, sem método final; os dois fakes cumprem (o `InMemoryRunTimeline` herda da fixture do núcleo, que também cumpre).
  2. Manter `@Singleton` com `WHY:`. Só se justifica quando o tipo não admite proxy, como o `InMemoryRuns` da mesma pasta, que recebe os recibos no construtor e já tem o `WHY:`.
- **Escolhida**: 1.
- **Por quê**: os dois tipos admitem proxy; o `WHY:` seria justificativa sem causa. O `InMemoryRuns` passa a receber o proxy do `InMemoryReceipts` no construtor, o que o CDI aceita.
- **Fonte**: `apps/backend/run/src/test/java/dev/processplatform/run/adapters/out/persistence/InMemoryRuns.java` (o `WHY:` do caso que não admite proxy); `apps/backend/access/src/test/.../InMemoryWorkspaces.java` (`@Mock @ApplicationScoped`).

#### SB9 (17:54) `shell:S7679` em `smoke-journey.sh`: só o `ssm_value` ou também `ok` e `fail`

- **Questão**: `ok()` e `fail()` também usam `$1` direto, mas a análise não os apontou.
- **Opções**: 1. corrigir só o apontado (`ssm_value`); 2. corrigir as três funções.
- **Escolhida**: 1.
- **Por quê**: o escopo é a lista de achados; `ok` e `fail` são funções de uma linha de mensagem, e a análise não os acusou. Fica relatado como observação.
- **Fonte**: `agent-b.json` (só a linha 38); `apps/backend/run/scripts/smoke-journey.sh`.

#### SB10 (17:54, registrado às 17:56) Como validar

- **Questão**: o comando pedido roda `spotlessCheck`, e as edições à mão podiam não bater com o formatador; uma falha de formato obrigaria a segunda rodada inteira.
- **Opções**: 1. só o comando pedido; 2. o mesmo comando precedido de `spotlessApply` dos quatro projetos, numa única chamada do `heavy-run`, pela trava.
- **Escolhida**: 2, com `run_in_background` e espera pela notificação da tarefa.
- **Por quê**: uma rodada só, sem repetir a suíte por causa de quebra de linha; o `spotlessApply` só alcança `src/**/*.java` de cada projeto (`build.gradle` da raiz, `target 'src/**/*.java'`), então não toca o `run-worker`.
- **Resultado do formatador**: o único ajuste foi no `case Closed(...)` do `ProcessRun.reconcile`, que o Eclipse 4.41 deixou numa linha só de 94 colunas (o formatador não quebra record pattern; o `SimulationEffectResponse` do `process` tem o mesmo formato). O `spotlessCheck` passa.

- **Registro da exceção** (11/12/2026, 17:57): o ADR 0015 ganhou a "Exceção documentada" da `docker:S8431` na seção de decisão, e a rule `ci-quality` cita a exceção ao lado da proibição; `check-instructions` ok. O perfil de qualidade próprio para Docker é criado pelo mantenedor no SonarCloud (documentação do SonarQube Cloud, "Editing a quality profile": a desativação de regra vale em qualquer perfil próprio); os dois achados se fecham na análise seguinte.

#### Agente A (`run-worker` e `outbox`): escolhas do retorno

Origem: retorno do agente A, lido em 11/12/2026, 18:12; retorno completo em `/tmp/claude-1000/s/543096109970/scratchpad/sonar/retorno-a.md`. O agente numerou as escolhas E1 a E12; aqui viram SA1 a SA12 (SA8 e SA9 registradas depois da escolha, como o agente indica). Os 62 achados foram corrigidos na causa, sem supressão; adotadas pelo orquestrador no momento da leitura. A falha de tempo do Floci no `flociTest` (SA12) foi repetida só naquela classe, uma vez, com carga baixa, e passou. A troca de escopo da `outbox` é provada pelos `OutboxWiringTest` dos três consumers, que entram no `affected -t test` do lote. A Awaitility, sugerida pela regra `S2925`, seria dependência nova e não entra: o ajudante `FlociRuns.polled` usa o Mutiny, que o repositório já tem.

#### SA1 (2026-12-11 17:48:15) `java:S1845` em `InterpreterWorkflow`: qual membro renomear

- **Questão**: o campo `activities` (stub das atividades) colide com a constante `ACTIVITIES` (as `ActivityOptions`).
- **Opções**: (a) renomear a constante para `ACTIVITY_OPTIONS`: ganha um nome que diz o tipo (opções, e não atividades), muda só uma linha privada, nenhum nome registrado no Temporal; perde nada. (b) renomear o campo `activities`: mexe em dezenas de chamadas `activities.x(...)` no workflow, sem ganho de clareza.
- **Escolhida**: (a).
- **Por quê**: a constante é `private static`, só usada na linha do stub; o Temporal não conhece o nome do campo nem da constante (o tipo da atividade vem da interface `RunActivities`), então não há efeito no replay nem no Worker Versioning.
- **Fonte**: `grep -rn ACTIVITIES apps/backend/run/worker/src` (só `InterpreterWorkflow.java:64,73`; o `ACTIVITIES` de `EngineWorkerTest` é outra constante, de teste).

#### SA2 (2026-12-11 17:48:15) `java:S108` em `InterpreterWorkflow.advance`: o `default -> {}` vazio

- **Questão**: o `default` vazio do `switch` significa "os demais efeitos não aparecem na projeção". A regra aceita um comentário dentro do bloco, mas o `AGENTS.md` da raiz (seção Código, OBRIGATÓRIO) e a `~/.claude/rules/higiene.md` proíbem comentário dentro do corpo.
- **Opções**: (a) comentário dentro do bloco: cala o Sonar, mas viola a convenção do repositório. (b) `default -> { break; }` ou chamada a método vazio: contorno que só cala a ferramenta (e o método vazio cai no `S1186`). (c) extrair o "o que o efeito vira na projeção" para um método `viewsOf(effect, open)` que devolve `List<EffectView>` (vazia para os efeitos que a projeção não mostra) e deixar no laço só o marco ligado a coluna, que divide o trecho: ganha o nome que explica o vazio, sem comentário; perde um pouco de proximidade entre os casos.
- **Escolhida**: (c).
- **Por quê**: é a correção na causa (o significado do vazio vira código com nome), segue a convenção de "o que pede comentário no meio do corpo vira função com nome" e não muda a sequência de comandos do workflow (mesmas atividades, na mesma ordem), logo não afeta o replay.
- **Fonte**: `AGENTS.md` da raiz, seção "Código"; `RunEffect.java` de `packages/process-graph` (12 tipos, só 4 projetados).

#### SA3 (2026-12-11 17:48:52) `java:S1845` em `RunWorkflow`: método `decide` x constante `DECIDE`

- **Questão**: qual dos dois renomear sem mexer no contrato do Temporal.
- **Opções**: (a) renomear a constante para `DECIDE_UPDATE`, mantendo o valor `"decide"`: o nome do update registrado no Temporal continua `decide`, as execuções gravadas (Worker Versioning `PINNED`) e os históricos do `RecordedHistoriesReplayTest` não mudam; muda o uso em `TemporalExecutionEngine`. (b) renomear o método `decide`: o nome do update vem do `name = DECIDE` e não mudaria, mas o método é a API do stub, citado no NOTE do Javadoc e no `validateDecide`; mexe em mais lugares sem ganho.
- **Escolhida**: (a).
- **Por quê**: troca só o identificador Java da constante, sem tocar no nome registrado; os 4 usos estão todos no `run-worker` (dentro da minha lista).
- **Fonte**: `rg -n '\bDECIDE\b' --type java apps packages` (`RunWorkflow.java:25,30,33` e `TemporalExecutionEngine.java:153`).

#### SA4 (2026-12-11 17:51:25) `java:S9068`: quais produtores viram `@ApplicationScoped` e quais ficam `@Singleton`

- **Questão**: 17 produtores `@Singleton` (worker: `UseCases`, `InterventionRoutes`, `TemporalConnection`, `TestTemporal`; `outbox`: `OutboxProducers`). A regra aceita trocar o escopo ou explicar o `@Singleton` num comentário acima da declaração.
- **Opções**: (a) trocar tudo para `@ApplicationScoped`: segue o padrão do `board`, mas para a `WorkerFactory` (classe `final` do SDK do Temporal com construtor `private`) o proxy só existiria se o ArC reescrevesse o bytecode da classe do SDK. (b) manter tudo `@Singleton` com comentário: cala a regra sem motivo real onde o tipo aceita proxy (contorno). (c) trocar onde o tipo aceita proxy (interfaces `InboxRoute`, `WorkflowServiceStubs`, `WorkflowClient`, `ScheduleClient`; classes do `run-core` e da `outbox`, que o ArC já torna proxiáveis, como faz com as classes `final` do `board-core`) e manter `@Singleton` só na `WorkerFactory` (produção e teste), com `WHY:` acima da declaração.
- **Escolhida**: (c).
- **Por quê**: é o que o briefing pede e o que o `board` faz (`apps/backend/board/src/main/java/dev/processplatform/board/config/UseCases.java`: casos de uso `final` do `board-core` produzidos como `@ApplicationScoped`); o ArC acrescenta o construtor sem argumentos e tira o `final` das classes da aplicação (`quarkus.arc.transform-unproxyable-classes`, padrão `true`). Conferi que o SDK não faz `cast` do cliente para a implementação: a `WorkerFactory` usa `WorkflowClient.getInternal()` (método da interface, que o proxy delega) e nem `WorkflowClientInternalImpl` nem `ScheduleClientImpl` fazem `checkcast` dos stubs (`javap -c` do `temporal-sdk-1.42.0`). O `WHY:` fica num Javadoc acima de `@Produces`, a mesma forma do `NOTE` do `TableName` e do `Clock`, que o Sonar aceitou (não há achado nessas linhas).
- **Fonte**: Quarkus CDI reference (Context7 `/quarkusio/quarkus`, "Ability to handle final classes and methods" e "Constructor Injection"); `javap` de `io.temporal.worker.WorkerFactory` (`public final class`, construtor `private`); `OutboxPublisher` e `OutboxSweep` são `public class` com construtor com argumentos, o caso que o ArC resolve.

#### SA5 (2026-12-11 17:52:54) `java:S8912` em `MachineSecret`: como manter o provedor de credenciais no container

- **Questão**: o `CredentialsProvider` só é achado pelo nome (`quarkus.oidc-client.credentials.client-secret.provider.name=run-machine-client`), sem ponto de injeção; o ArC pode removê-lo como bean sem uso.
- **Opções**: (a) `@Unremovable` na classe: o que a documentação do Quarkus pede para provedor de credenciais próprio; uma anotação, sem configuração espalhada. (b) `quarkus.arc.unremovable-types` no `application.properties`: mesmo efeito, mas longe da classe e fácil de perder num renome.
- **Escolhida**: (a).
- **Por quê**: guia de credenciais do Quarkus: o provedor "Must be @ApplicationScoped and @Unremovable"; é também a solução que a regra mostra.
- **Fonte**: Context7 `/quarkusio/quarkus` (guia `credentials-provider`); `apps/backend/run/worker/src/main/resources/application.properties:96`.

#### SA6 (2026-12-11 17:56:18) `java:S2925` (`Thread.sleep` em `FlociRuns` e `FlociRunStartTest`): como esperar nos testes contra o Floci

- **Questão**: os dois `pause()` com `Thread.sleep(500)` servem a 7 laços escritos à mão (condição mais prazo) e ao `settle()` do `FlociRecoveryTest` (janela fixa de 2 s). A regra recomenda a espera por condição de uma biblioteca de polling (Awaitility).
- **Opções**: (a) Awaitility: a ferramenta que a regra cita; dependência nova de teste, que pede a escolha do mantenedor (rule `process-enforcement`, "o que o repositório não oferece, pesquise e apresente") e o `gradle/verification-metadata.xml` da raiz, fora da minha lista. (b) trocar só o corpo do `pause()` por `Uni...delayIt().by(...).await()`, como o `FlociFollowChildrenTest` do `board-consumer` faz: diff mínimo, mas continua sendo uma pausa fixa com outro nome, contorno que só cala a ferramenta. (c) um único ajudante de polling em `FlociRuns` (`polled(leitura, condição, prazo)`), sobre o `repeat().withDelay(...).whilst(...)` e o `select().first(prazo)` do Mutiny, que já é dependência: a espera passa a ser por condição, num lugar só, e os 7 laços somem; o `settle()` vira "vigiar a revisão da projeção durante a janela", que termina cedo se a reentrega mudar algo. Perde: diff maior em 5 arquivos de teste do Floci, que só rodam no `flociTest`.
- **Escolhida**: (c).
- **Por quê**: corrige a causa (espera por condição, e não por tempo) com a biblioteca que o repositório já tem (ordem da rule `process-enforcement`: repositório antes de dependência nova), sem dependência nova nem arquivo fora da lista. Recomendação ao mantenedor: se quiser a Awaitility, ela substitui o `polled` num lugar só.
- **Fonte**: Context7 `/smallrye/smallrye-mutiny` (`whilst` propaga o item que falha no teste e para; `withDelay` entre repetições); `javap` do `mutiny-3.3.0` (`UniRepeat.withDelay/whilst`, `MultiSelect.first(Duration)`); `grep awaitility` no lockfile do worker e no `gradle/verification-metadata.xml` (0 ocorrências).

#### SA7 (2026-12-11 17:59:13) `java:S1186` em `FakeSqs.close()` vazio

- **Questão**: a regra aceita comentário dentro do corpo, `UnsupportedOperationException` ou implementar; o comentário dentro do corpo é proibido pela convenção do repositório.
- **Opções**: (a) comentário dentro do corpo: viola o `AGENTS.md` da raiz (seção Código). (b) `throw new UnsupportedOperationException()`: ninguém chama `close()` hoje (`rg 'close\(\)'` no pacote), mas muda o sentido de "fechar não tem efeito" para "fechar é proibido" e quebraria um teste futuro com `try-with-resources`. (c) implementar como o cliente de verdade: fechar cancela os recebimentos em long polling que ainda esperam e descarta os lotes programados, como o `close()` do fake de `MachineSecretTest`, que limpa o estado.
- **Escolhida**: (c).
- **Por quê**: completa o fake com o comportamento do `SqsAsyncClient` (fechar aborta as chamadas em curso), sem comentário no corpo e sem contrato artificial.
- **Fonte**: `FakeSqs.java` (campos `waiting` e `batches`); `MachineSecretTest.java:49` (precedente de fake com `close()` que limpa o estado).

#### SA8 (17:52, registrado às 2026-12-11 18:01:34) `java:S1192` em `OutboxItem`: quais nomes viram constante

- **Questão**: a regra apontou 8 literais (os de 5 letras ou mais); `"type"`, `"body"` e `"aggregateVersion"` (2 vezes) não foram apontados, mas são da mesma lista de atributos do item.
- **Opções**: (a) constante só para os 8 apontados: diff mínimo, mas a lista `TEXTS` ficaria metade constante, metade literal. (b) constante para os 11 atributos do envelope no item: a lista e os `put`/`get` ficam uniformes. (c) uma constante compartilhada com `OutboxEvent`: os nomes coincidem, mas um é atributo do item do DynamoDB e o outro, campo da mensagem JSON; acoplaria dois contratos.
- **Escolhida**: (b), `private static final` em `OutboxItem`.
- **Por quê**: corrige a duplicação na causa (o nome do atributo num lugar só) sem acoplar ao formato da mensagem; o `OutboxEvent` não tem achado (cada literal aparece 2 vezes lá).
- **Fonte**: `rg` dos literais em `packages/outbox/src/main`.
- **Nota**: o registro desta entrada saiu depois da edição (às 17:52 a escolha foi feita junto da edição); fica a hora real do registro.

#### SA9 (17:47, registrado às 2026-12-11 18:01:34) `java:S6878`: forma do record pattern

- **Questão**: tipos explícitos ou `var` nos componentes do record pattern.
- **Opções**: (a) tipos explícitos: o tipo à vista, mas o formatador Eclipse 4.41 não quebra o pattern e as linhas passam muito de 80 colunas. (b) `var`: linhas menores, e é a forma que o repositório já usa (`InterpreterResult.Refused(var refused)` no próprio `InterpreterWorkflow`).
- **Escolhida**: (b) (troquei de (a) para (b) depois de ver o resultado do `spotlessApply`).
- **Por quê**: segue o precedente do arquivo; os tipos estão no record `EffectView`, ao lado.
- **Fonte**: `InterpreterWorkflow.java` (`instanceof InterpreterResult.Refused(var refused)`); saída do `spotlessApply`.

#### SA10 (2026-12-11 18:01:34) `java:S6213` em `HandlersTest`: nome do ajudante `record(...)`

- **Opções**: (a) `streamRecord`: colide no olho com a variável local `streamRecord` do próprio método. (b) `streamRecordOf`: no padrão `xOf` do repositório (`eventOf`, `credentialsOf`) e sem ambiguidade.
- **Escolhida**: (b).

#### SA11 (2026-12-11 18:01:34) Validação

- **Questão**: além do comando pedido, rodar o `flociTest`?
- **Opções**: (a) só o comando pedido: não exercita os testes do Floci que mudei (5 arquivos, a espera por condição) nem os produtores do Temporal com o servidor de verdade (o perfil do Floci tira o `TestTemporal`). (b) também o `flociTest`, pelo `scripts/prove-start.sh` (que também mudei), pela trava e pelo `heavy-run`, depois do primeiro.
- **Escolhida**: (b), um depois do outro.
- **Por quê**: o briefing pede o `flociTest` quando muda o que o worker executa no Temporal (mudei o `InterpreterWorkflow` e o escopo dos clientes do Temporal), e a rule `agent-orchestration` manda rodar os testes dos arquivos alterados.

#### SA12 (2026-12-11 18:08:49) Falha de tempo no `flociTest`: como confirmar

- **Questão**: o `flociTest` (15 testes) terminou com 1 falha, `FlociInterventionsTest.cancelsARunWaitingForATask`, em 5,04 s, com `ApiCallTimeoutException` do SDK (duas tentativas de 2 s ao DynamoDB do Floci sem resposta) já no início do teste (`start.deliver(...)`, antes de qualquer espera do `polled`); às 18:03:43, no teste anterior, uma atividade `ApplyResult` teve o mesmo tempo esgotado. Carga medida às 18:06:32: load 1,52/1,46/1,05, 4,3 GB livres, Floci a 40% de CPU.
- **Opções**: (a) rodar o `flociTest` inteiro de novo: proibido pela `resource-safety.md` para falha de tempo sob carga. (b) rodar só a classe que falhou, uma vez, com a mesma preparação do `prove-start.sh`, e relatar carga e tempo. (c) declarar como ambiental sem reexecutar: sem prova.
- **Escolhida**: (b), com uma cópia do `prove-start.sh` no scratchpad (`prove-start-interventions.sh`), igual ao original exceto pela raiz fixa e pelo `--tests '*FlociInterventionsTest'` no Gradle; o script do repositório não aceita filtro.
- **Fonte**: `build/test-results/flociTest/TEST-...FlociInterventionsTest.xml`; `a-floci.log`; `~/.claude/rules/resource-safety.md` ("Teste que estourou o tempo: rodar só aquele arquivo, uma vez").

#### Agente C (`task`, `board`, painel e sonda do Floci): escolhas do retorno

Origem: retorno do agente C, lido em 11/12/2026, 18:25; retorno completo em `/tmp/claude-1000/s/543096109970/scratchpad/sonar/retorno-c.md`. As escolhas do agente viram SC1 em diante. Os 52 achados foram corrigidos na causa, sem supressão; adotadas pelo orquestrador no momento da leitura. A falha intermitente de `process-section.spec.tsx` (a mesma da PB22) passou sozinha com carga baixa; o `useTaskDecision` com 95 linhas vai para o Escoteiro.

#### SC1 (2026-12-11 17:46) Forma da promessa nos test kits sem `await` (`typescript:S7503`)

- **Questão**: as funções `async` dos falsos não esperam nada; como devolver a promessa.
- **Opções**: (a) tirar o `async` e devolver `Promise.resolve(...)`: ganha o padrão que o painel já usa (`access-test-kit.tsx`, `use-process-catalog.ts`, `use-simulation.spec.tsx`), perde nada; (b) manter `async` e inserir um `await` artificial: cala a regra sem motivo, é contorno.
- **Escolhida**: (a).
- **Por quê**: o código só precisa devolver uma promessa resolvida; o `await` não teria o que esperar.
- **Fonte**: `rg 'Promise.resolve(succeeded'` em `apps/frontend/backoffice/src` (11 ocorrências).

#### SC2 (2026-12-11 17:47) Aliases primitivos `StepRef` e `ExitKey` (`typescript:S6564`)

- **Questão**: `export type StepRef = string` e `export type ExitKey = string` em `shared/process/step-marks.ts` são usados em cerca de 60 lugares de 15 arquivos.
- **Opções**: (a) remover os dois e trocar as ocorrências por `string`, levando o significado para a documentação de `stepRefOf` e `exitKey` e para os nomes dos campos: é a correção que a regra descreve, sem cast; perde o nome do conceito no tipo; (b) tipo marcado (`string & { __brand }`): o tipo passa a proteger, mas exige cast em cada fronteira de contrato e muda o desenho dos tipos do painel; (c) `ExitKey` como template literal (`${string}:${string}`) e `StepRef` removido: mistura duas soluções para o mesmo problema (rule `typescript`, "problema igual, solução igual").
- **Escolhida**: (a).
- **Por quê**: os dois aliases só renomeiam `string` (não há outro alias primitivo no painel) e nenhuma convenção do repositório pede alias de primitivo; a rule `typescript` exige nome só em tipo de objeto. O formato de cada um continua documentado na função que o monta.
- **Fonte**: `mcp__sonarqube__show_rule typescript:S6564`; `.agents/rules/typescript.md` (seção Estilo); `rg -c '\bStepRef\b'`.

#### SC3 (2026-12-11 17:50) Nomes dos setters em `useTaskDecision` (`typescript:S6754`)

- **Questão**: os setters de `mode`, `exception` e `note` se chamavam `setModeState`, `setExceptionState` e `setNoteState`, porque o hook devolve `setMode`, `setException` e `setNote` que também limpam a chave da intenção.
- **Opções**: (a) setters no par `[x, setX]` e os embrulhos como funções nomeadas `changeMode`, `changeException` e `changeNote`, devolvidas nas mesmas chaves do contrato: mantém a interface `TaskDecisionForm` e segue o `setExit` já declarado como função; (b) `useReducer` para o formulário inteiro: mexe no hook todo sem ganho pedido; (c) mudar as chaves do contrato: quebra as telas que usam o hook.
- **Escolhida**: (a).
- **Por quê**: corrige o nome na causa, sem mudar o contrato nem o comportamento (cada mudança continua chamando `changed()`).
- **Fonte**: `apps/frontend/backoffice/src/shared/process/use-task-decision.ts`.

#### SC4 (2026-12-11 17:51) Aviso de carregamento do `ProcessStart` (`typescript:S6819`)

- **Questão**: o `<p role="status">` de "Lendo os processos vinculados ao quadro…".
- **Opções**: (a) `<output className="d-block ...">`, que tem o papel `status` implícito (aria-query 5.3.0, `statusRole.js`), no padrão que o painel já usa (`shared/ui/states.tsx`, `run-diagram.tsx`, `task-inbox.tsx`); (b) `<div role="status">`: a regra acusa do mesmo jeito.
- **Escolhida**: (a).
- **Por quê**: o componente só avisa; o papel acessível continua `status`, e nenhum spec consulta esse texto por papel (`rg "Lendo os processos"` só acha o componente), então os specs não mudam.
- **Fonte**: `node_modules/.pnpm/aria-query@5.3.0/.../statusRole.js`; `rg '<output' apps/frontend/backoffice/src`.

#### SC5 (2026-12-11 17:52) Formatação dos arquivos tocados

- **Questão**: a troca dos aliases deixou imports fora do formato.
- **Opções**: (a) `pnpm exec biome format --write` só nos 23 arquivos alterados do painel; (b) `pnpm format` no repositório inteiro: mexeria em arquivos de outros agentes.
- **Escolhida**: (a).
- **Por quê**: escopo exclusivo da lista do agente.
- **Fonte**: briefing (lista de arquivos) e `.agents/rules/agent-orchestration.md`.

#### SC6 (2026-12-11 17:58) Nome no lugar de `record` (`java:S6213`)

- **Questão**: variáveis, parâmetros e o método de teste chamados `record` (identificador restrito) no `task-consumer`.
- **Opções**: (a) os nomes que o `board-consumer` e o `run-consumer` já usam: `change` para o `ChangeRecord`, `streamRecord` para o registro do stream e para o método de teste, e `queueRecord` para o registro da fila SQS; (b) nomes novos (`entry`, `item`): uma terceira variação para o mesmo caso.
- **Escolhida**: (a), com `queueRecord` como o par de `streamRecord` no adaptador de fila (o `board-consumer` também tem um `record` de fila, achado `AaJm1xuuSJoaCRd1GVE3`, que recebe o mesmo nome).
- **Por quê**: "problema igual, solução igual"; o `StreamHandlerTest` do `task-consumer` fica idêntico ao do `board-consumer` (`diff` vazio nas linhas 20 a 125).
- **Fonte**: `apps/backend/board/consumer/.../stream/StreamHandler.java:57`, `ChangeRecord.java:28`, `StreamHandlerTest.java:43`; `apps/backend/run/consumer/...` (leitura).

#### SC7 (2026-12-11 17:59) Literal `"taskId"` repetido em `InboxMessages` (`java:S1192`)

- **Questão**: `new TaskId(message.text("taskId"))` repetido três vezes.
- **Opções**: (a) função `taskOf(message)`, igual à `runOf(message)` que a classe já tem: some a repetição da expressão inteira; (b) constante `TASK_ID = "taskId"`: fica a repetição da construção do `TaskId`.
- **Escolhida**: (a).
- **Por quê**: segue o padrão da própria classe (`runOf`, `reasonOf`, `refusalOf`, `withdrawalOf`).
- **Fonte**: `apps/backend/task/consumer/.../queue/InboxMessages.java`.

#### SC8 (2026-12-11 18:00) Uma só chamada que lança no `assertThrows` (`java:S5778`)

- **Questão**: lambdas do `assertThrows` com mais de uma chamada que pode lançar.
- **Opções**: (a) tirar os argumentos para variáveis locais antes do `assertThrows` e, no caso do `Uni`, montar o `Uni` fora e deixar só o `await` na lambda: é o padrão da correção do `board` (commit `750d996b`, `BoardRuleCommandsTest`, `BoardTest`, `CardArchiveTest`); (b) função auxiliar que monta o objeto inválido: esconde a chamada que lança atrás de outro nome.
- **Escolhida**: (a). No `HumanTaskTest.aDecidedTaskKeepsItsDecision`, as 13 leituras de uma tarefa aberta viraram as constantes do `TaskSamples` com que ela é aberta (`TASK`, `WORKSPACE`, `RUN`, `TOKEN_1`, `CARD`, `BOARD`, `PROCESS`, `"n-approve"`, `"Aprovar compra"`, `NOW`) e 4 locais (`form`, `unknownPause`, `noDecision`, `unsaved`), os mesmos valores que o `opensForTheDecisionWithTheDispatchedStep` confere na tarefa aberta.
- **Por quê**: o teste continua provando a mesma regra (tarefa `DECIDED` sem decisão é recusada) e a lambda fica só com o construtor.
- **Fonte**: `git show 750d996b`; `TaskSamples.dispatch` e `openTask`.
- **Nota**: o `InMemoryTasks` do núcleo grava pela interferência dentro do `Uni.createFrom().item(...)`, então montar o `Uni` fora da lambda não dispara a falha antes do `assertThrows` (`core/src/testFixtures/.../InMemoryTasks.java:107-167`).

#### SC9 (2026-12-11 18:00) `null` como lista em `TaskResponse.optionsOf` (`java:S1168`)

- **Questão**: `optionsOf` devolvia `null` para o campo que não é de lista, e o `@JsonInclude(NON_NULL)` da classe tirava `options` do JSON. O contrato diz que `options` só existe no campo de lista (`TasksResourceTest`: `fields[0]` sem a chave `options`).
- **Opções**: (a) passar `field.options()` direto e pôr `@JsonInclude(NON_EMPTY)` só no componente `options`: o núcleo já garante que só o campo de lista tem opções (`TaskForm.FormField`), então a lista vazia fica fora do JSON como antes; muda só o campo de lista sem opções, que passa a sair sem `options` em vez de `[]`, e o painel lê os dois do mesmo jeito (`task-contract.ts:165`, `value.options ?? []`); (b) `@JsonInclude(NON_EMPTY)` na classe inteira: tiraria também o `label` vazio, que o núcleo aceita ("a tela mostra Campo N"); (c) `Optional<List<String>>` com `NON_ABSENT`: `Optional` como componente de record só para serializar.
- **Escolhida**: (a).
- **Por quê**: tira o `null` na causa sem mudar o formato do contrato para quem lê, e remove o método que só existia para devolver `null`.
- **Fonte**: `apps/backend/task/openapi/openapi.yaml` (`StepField`), `TaskForm.java:127-151`, `apps/frontend/backoffice/src/shared/api/task-contract.ts:165-171`.

#### SC10 (2026-12-11 18:01) Escopo e nome do fake `InMemoryReceipts` do `task` (`java:S9068`, `java:S6213`)

- **Questão**: `@Singleton` sem motivo escrito e o método `record`.
- **Opções**: (a) `@ApplicationScoped` e o método `store`, como o `InMemoryReceipts` do `board`: o fake não tem construtor com argumento, então o proxy do escopo normal funciona; (b) manter `@Singleton` com um `WHY:`: não há motivo real (o `WHY:` do `InMemoryTasks` vale para ele porque recebe os recibos no construtor).
- **Escolhida**: (a); o `InMemoryTasks` do `task` passa a chamar `receipts.store(...)`.
- **Por quê**: segue o fake equivalente do `board`, e o `@Singleton` do `InMemoryTasks` continua com o motivo dele.
- **Fonte**: `apps/backend/board/src/test/.../InMemoryReceipts.java`; `apps/backend/task/src/test/.../InMemoryTasks.java:15-23`.

#### SC11 (2026-12-11 18:02) Os três `java:S1135` não são TODO

- **Questão**: o briefing tratou os achados de `Card.java:98`, `WipAdmission.java:4` e `EventBodies.java:47` como TODO de tarefa. Nenhum dos três tem TODO: a regra casou a palavra portuguesa "todo" ("todo cartão", "todo movimento", "todo evento"), sem diferenciar maiúscula.
- **Opções**: (a) trocar a palavra por um sinônimo de mesmo sentido ("qualquer", "cada"), como o PR #20 fez nos mesmos achados do `board` (commit `750d996b`: `CardSearch` "todo cartão" virou "cada cartão", `CardFieldsSchema` "Todo o resto" virou "Cada uma das demais"); (b) marcar como falso positivo: proibido pela rule `ci-quality`; (c) reescrever como `NOTE:` (o que o briefing sugeriu para TODO de entrega futura): não se aplica, não há trabalho pendente.
- **Escolhida**: (a): `Card.java` "qualquer cartão", `WipAdmission.java` "como qualquer movimento", `EventBodies.java` "o campo que cada evento do serviço leva".
- **Por quê**: segue o precedente aceito pelo mantenedor no PR #20; o sentido dos três comentários fica o mesmo.
- **Fonte**: `rg -n -i '\btodo\b'` nos três arquivos; `git show 750d996b`.
- **Divergência com o briefing**: registrada aqui para quem orquestra; não houve TODO a resolver nem `NOTE:` a escrever.

#### SC12 (2026-12-11 18:03) Valor de `ApplyMilestone.POLICY` igual ao literal `"milestone"` (`java:S1192`)

- **Questão**: a regra pede usar a constante `POLICY` (`"milestone"`) no `Objects.requireNonNull(milestone, "milestone")`, mas ali o literal é o nome do componente do `Command`, e a constante é o nome da política no pedido de idempotência (`POLICY + "#" + cartão + "#" + marco`).
- **Opções**: (a) usar `POLICY` na mensagem do `requireNonNull`: cala a regra misturando dois sentidos; (b) renomear o valor da política para `"milestone-requested"`, o fato que a dispara (`card.milestone-requested.v1`), como as políticas irmãs se chamam pelo gatilho (`CloseCardRun` "run-closed", `FinishDelegatedCard` "delegated-step-decided", `ReleaseDelegatedSteps` "run-closed-step"); muda o texto do pedido gravado no recibo, mas o `ApplyMilestone` nasceu nesta branch (`git cat-file -e origin/main:...` falha), então não há recibo gravado em ambiente nenhum além do Floci local, e nenhum teste nem documento cita `milestone#`; (c) renomear o componente `milestone` do `Command`: quebra o nome que o código inteiro usa para o texto do marco (`RunEffect.MilestoneReached.milestone`, `BoardMilestoneLane.milestone`, relatório 03).
- **Escolhida**: (b).
- **Por quê**: a coincidência some na origem, e o nome da política passa a seguir o das irmãs.
- **Fonte**: `apps/backend/board/core/.../application/service/{ApplyMilestone,CloseCardRun,FinishDelegatedCard,ReleaseDelegatedSteps,FollowDoneChildren}.java`; `rg 'milestone#'` vazio em `apps`, `packages`, `docs` e `plans`.

#### SC13 (2026-12-11 18:03) Prefixo `"O cartão "` em `DoneEntry` (`java:S1192`)

- **Opções**: (a) a constante `Card.THE_CARD`, que o pacote já usa em 9 lugares (`RelationChange`, `CardDelegating`, `ColumnGuard`, `CardNesting`, `CardRunning`, `CardArchiving`) e o próprio `DoneEntry` na linha 55; (b) constante nova: duplicaria a existente.
- **Escolhida**: (a).
- **Fonte**: `rg 'THE_CARD' apps/backend/board/core`.

#### SC14 (2026-12-11 18:04) Constante `MILESTONES` que colide com o campo `milestones` (`java:S1845`)

- **Opções**: (a) renomear a constante para `MILESTONE_ENTRIES` (o `TypeReference` da lista de `Milestone` que o código lê em `entries`); (b) renomear o campo: o `@DynamoDbBean` mapeia o atributo pelo getter, e o nome do atributo gravado na tabela mudaria.
- **Escolhida**: (a).
- **Fonte**: `packages/board-persistence/.../BindingItem.java`; as libs irmãs usam `ENTRIES` (`LabelsJson`, `ChecklistJson`).

#### SC15 (2026-12-11 18:04) Registro da fila no `board-consumer` e lambda do `CardDelegationsResourceTest`

- `CommandsHandler` do `board-consumer`: `record` vira `queueRecord`, o mesmo nome do `task-consumer` (D6).
- `CardDelegationsResourceTest:302` (`java:S1612`): `TaskCompletionRequested.class::isInstance`, a forma que a própria regra indica.

#### SC16 (2026-12-11 18:06) Oito parâmetros nos construtores de `CreateCard` e `MoveCard` (`java:S107`)

- **Questão**: os dois casos de uso passaram de 7 para 8 dependências nesta branch, com o `Bindings` e o `Supplier<RunId>` que iniciam a execução do vínculo quando o cartão nasce ou entra na coluna de gatilho (`BoardBindings#startingOnBirth` e `#startingOnEntry`).
- **Opções**: (a) um record público `RunStarts(Bindings bindings, Supplier<RunId> runs)` em `application/service`, recebido pelos dois construtores no lugar dos dois parâmetros, no padrão do `ActivateBinding.Reads` (record de portas que o caso de uso recebe); o construtor desembrulha nos mesmos campos, e o corpo dos casos de uso não muda; os chamadores mudam (a raiz de composição `CardUseCases`, 10 testes do `board-core` e 3 testes Floci do `board-consumer`); (b) um record aninhado em cada caso de uso: duplica o mesmo par em dois lugares (rule `file-organization`: promover quando dois usam); (c) receber o `CardMoving` pronto no `MoveCard`: a classe é do pacote do núcleo e a raiz de composição, em outro pacote, não a monta; não resolve o `CreateCard`.
- **Escolhida**: (a).
- **Por quê**: agrupa o par que só existe junto (o vínculo e o id da execução que ele reserva), segue o padrão do mesmo serviço e deixa os dois construtores com 7 parâmetros, o limite da regra. `CopyCard` e `DelegateTask` têm 7 e não foram tocados.
- **Fonte**: `apps/backend/board/core/.../application/service/ActivateBinding.java:63-74`; `.agents/rules/file-organization.md`; `rg 'new (CreateCard|MoveCard)\('`.

#### SC17 (2026-12-11 18:07) Três testes de documento recusado (`java:S5976`)

- **Opções**: (a) um `@ParameterizedTest(name = "{1}")` com `@MethodSource` de `Stream<Arguments>` (documento, caminho do erro), no padrão dos `ErrorMapperTest` dos serviços; (b) `@CsvSource`: o JSON com vírgulas e aspas fica ilegível; (c) com um argumento só de nome para a exibição: o parâmetro ficaria sem uso no corpo.
- **Escolhida**: (a), `refusesADocumentOutOfShapeNamingWhereItIs(String document, String path)`; o caminho (`version`, `graph.nodes[0].data.dueIn`, `graph.nodes[0].data.label`) nomeia cada caso. O `junit-jupiter-params` já está no `gradle.lockfile` da lib.
- **Fonte**: `apps/backend/board/src/test/.../ErrorMapperTest.java`; `packages/process-document/gradle.lockfile:18`.

#### SC18 (2026-12-11 18:08) Literal `'executa'` na sonda do Floci (`shell:S1192`)

- **Questão**: `"executa"` aparece 29 vezes como resultado do `record`; o `"falha"` aparece 48 vezes nas chamadas e 1 vez dentro do próprio `record`, que conta as falhas comparando o texto.
- **Opções**: (a) constantes `OUTCOME_EXECUTES` e `OUTCOME_FAILS` acima do `record`, usadas nas 77 chamadas e na comparação: o vocabulário do resultado fica num lugar, e um erro de digitação em "falha" deixa de passar sem contar a falha; (b) só `OUTCOME_EXECUTES`: corrige o achado, mas deixa o outro resultado do mesmo `record` como literal, duas soluções para o mesmo problema.
- **Escolhida**: (a). O "só responde" do comentário não tem chamada no script, então não ganhou constante.
- **Por quê**: o contrato do `record` depende do texto exato; com as constantes, quem chama e quem compara usam o mesmo valor. Escopo: o mesmo arquivo da lista do agente.
- **Fonte**: `infra/local/scripts/probe-orchestration.sh:132-140`; contagem com `rg -c`.

- **Validação do lote de correções** (11/12/2026, 18:26): o mantenedor pediu commit e push o mais rápido possível, porque precisa trocar de conta. Opções: 1) commitar por projeto e deixar a validação dos afetados com o `pre-push` (lint, typecheck e test dos afetados, obrigatório), depois de cada agente ter validado os próprios projetos; ganha o tempo pedido sem pular hook. 2) rodar antes a validação completa do lote; perde, porque o `pre-push` roda os mesmos alvos e o tempo dobraria. Escolhida: 1. O `format:check` fica com o `pre-commit` (Biome nos arquivos do commit) e com o job `Format` do CI.
- **Falha do `pre-push` no `process-section.spec.tsx`** (11/12/2026, 18:36): o push dos 13 commits de correção parou em 1 teste de 2.847 ("aguardando a decisão... decide a etapa pelo task"), o mesmo intermitente da PB22 e do agente C: o `waitFor` de 1 s não viu o anúncio da decisão com a máquina carregada pelo `pre-push`; sozinho, ele passa. Opções: 1) repetir o push agora, com o resto do `pre-push` no cache e a máquina mais leve, e investigar a corrida do teste como pendência, para não atrasar a troca de conta que o mantenedor pediu; perde: o teste segue instável até a investigação. 2) investigar e corrigir antes do push; perde o prazo pedido. Escolhida: 1; a investigação (rule `testing-conventions`: teste instável se investiga, sem aumentar o tempo limite) fica registrada para a próxima sessão.
- **Push das correções** (11/12/2026, 18:40): na segunda tentativa, o `pre-push` passou (259 tarefas, 255 do cache) e os 13 commits de correção subiram para o PR #32; falta a nova análise do SonarCloud e o perfil de qualidade de Docker do mantenedor.
- **Falha do job "Análise" do SonarQube no `67b3c5a2`** (11/12/2026, 19:45): o passo "Testes TypeScript com cobertura" parou no mesmo teste do `process-section.spec.tsx`, e a análise não rodou. O DOM do log mostra o modal "Decidir: Revisar contrato" aberto, com "Concluir etapa" habilitado, sem spinner e sem alerta: o clique não chegou ao `handleConfirm` do `ConfirmModal`. Causa provável: o `CModal` do CoreUI 5.13.1 passa pelo `CConditionalPortal`, que renderiza o modal no lugar e só no `useEffect` seguinte o leva ao `document.body`, recriando os nós; neste teste o modal abre depois do `viewTask` assíncrono, fora do `act`, e o `findByRole` pode devolver o botão da primeira renderização, que sai do documento antes do `fireEvent.click`. O `delegated-step-section.spec.tsx` tem o mesmo padrão. O job "E2E" do mesmo commit estourou os 20 minutos montando o grafo do `@nx/gradle` (o job "Checks" montou o mesmo grafo em cerca de 20 s); causa não conhecida.
- **Decisão do mantenedor sobre a corrida** (11/12/2026, 19:47, pelo menu, na opção recomendada): corrigir a corrida nas duas specs, rodar só esses testes e commitar e subir, o que dispara o CI inteiro de novo, inclusive o E2E. Opções apresentadas: 1) essa; 2) só rodar de novo os jobs que falharam, sem mexer no código; perde, porque o teste seguiria instável.
- **Forma da correção** (11/12/2026, 19:47): opções: 1) abrir a decisão dentro de `await act(async () => ...)`, que espera o `viewTask` do falso (resolvido em microtarefa) e esvazia o trabalho do React, inclusive a ida ao portal, e só então buscar o botão com `getByRole`; ganha determinismo sem mexer no código de produção nem no tempo limite. 2) esperar, num `waitFor`, que o modal esteja no `document.body`; perde, porque prende o teste a um detalhe interno do CoreUI. 3) desligar o portal no `ConfirmModal` (`portal={false}`); perde, porque muda o DOM de produção (empilhamento do modal) para resolver um problema só do teste. 4) aumentar o tempo limite; proibido pela rule `testing-conventions`. Escolhida: 1. O código de produção não tem defeito: uma pessoa não consegue clicar entre as duas renderizações.
- **Fonte**: log do job 150324680944 (run 48881689972); `node_modules/@coreui/react/dist/esm/components/conditional-portal/CConditionalPortal.js` e `modal/CModal.js`; `asyncWrapper` de `@testing-library/react` 16.3.0; `apps/frontend/backoffice/src/shared/ui/confirm-modal.tsx`; `apps/frontend/backoffice/src/shared/process/use-task-to-decide.ts`; log do job 150324720261 (run 48881690069).
- **Falha do `PR rules` no `e541b9d1`** (11/12/2026, 20:10): o `check-pr.mjs` parou porque o commitlint do título lê o grafo do Nx, e o `@nx/gradle` estourou os 600 s montando o grafo do Gradle, o mesmo travamento do E2E do `67b3c5a2`. Nenhum arquivo do Gradle, do Nx, do pnpm ou dos workflows mudou desde o `8ac5c374`, e o job `Checks` do mesmo commit montou o grafo em cerca de 25 s; causa não conhecida. No mesmo commit, o quality gate do PR passou (confiabilidade A, cobertura de 96,3%), com 3 achados abertos: o `typescript:S7503` do `openDecision` no `process-section-test-kit.tsx` (a função `async` dada ao `act` sem `await`, que a SC1 resolve devolvendo `Promise.resolve()`) e os 2 `docker:S8431` do `Dockerfile` do `run-worker`, que esperam o perfil de Docker do SonarCloud.
- **Decisão do mantenedor sobre o merge** (11/12/2026, 20:33): "Fazer o merge local preciso seguir depois corrigir esses itens menores". Os achados abertos ficam para depois do merge, como exceção do mantenedor para o PR #32 à rule `github-tracking` (achado corrigido antes do merge). O ruleset da `main` exige o `PR rules` e só deixa a deploy key passar por cima, então o merge depende do job verde; o orquestrador rodou de novo só o job que falhou (run 48893141496).
- **Merge do PR #32** (11/12/2026, 20:36): o `PR rules` rodado de novo passou, e o PR entrou na `main` por rebase (`129ceeab`, 23:36 UTC), com os 42 commits (`git cherry` sem nenhum `+`); a issue #6 fechou pelo `Closes #6`. Não havia worktree: o trabalho estava no checkout principal. A branch local `feat/GH-6-execution-and-binding` foi apagada (era `e541b9d1`), e a remota saiu no merge.
- **Issue das pendências do PR #32: milestone e issue mãe** (11/12/2026, 20:38): opções: 1) milestone `03 Execução e vínculo` e sub-issue da #6; ganha o vínculo com a entrega de origem, perde porque a #6 já fechou e a milestone 03, que fecha com ela, ficaria aberta por causa de 3 achados menores. 2) milestone da entrega em andamento, `04 Tarefas humanas`, sem issue mãe, como trabalho transversal; ganha a regra da rule `github-tracking` para o que não é escopo de uma entrega e deixa a 03 fechar; perde o vínculo direto com a 03, que fica no corpo da issue (PR #32 e issue #6). Escolhida: 2.
- **Issue das pendências do PR #32: tipo, áreas, prioridade e estimativa** (11/12/2026, 20:38): tipo `Chore` (manutenção que junta um teste e a configuração do SonarCloud; `Tests` e `CI` cobririam só metade cada um); áreas `area:backoffice` (test kit), `area:run` (`Dockerfile` do worker) e `area:ci` (perfil de qualidade); prioridade `P1` (o mantenedor quer a correção logo depois do merge, mas nada bloqueia a próxima entrega); estimativa 1 (uma linha de teste e uma configuração na interface do SonarCloud); `Status` `Todo`. Opções não comparadas além dessas.
- **Issue das pendências criada** (11/12/2026, 20:39): #33, "Achados do SonarCloud pendentes do PR #32", pelo `issue-create.mjs`, com os campos das duas entradas acima. As entradas do relatório escritas depois do merge ficam sem commit na `main`, que só recebe PR, e entram no commit do trabalho da #33.
- **Decisão do mantenedor sobre o fechamento da entrega** (11/12/2026, 20:43, pelo menu, na opção recomendada): fechar a milestone 03, publicar o status update no Project e marcar a 03 como concluída no README do plano agora; o README e este relatório entram no PR da #33, na branch `chore/GH-33-pending-sonar-findings`, criada a partir da `main` atualizada.
- **Status update do fechamento da 03** (11/12/2026, 20:47): status `ON_TRACK`, início `2026-12-01` e alvo `2026-12-31`, os mesmos do último status update (09/12); a 03 fechou em 11/12, um dia antes do prazo do Project (12/12). Opções: 1) manter o cronograma (a 04 de 13/12 a 14/12); 2) antecipar a 04 e as seguintes em um dia. Escolhida: 1, porque antecipar o cronograma foi decisão do mantenedor na vez anterior (09/12, depois da 02); fica com ele. Riscos citados: o travamento intermitente do grafo do `@nx/gradle` no CI (2 vezes em 11/12, causa não conhecida) e os achados pendentes da #33.
- **Fechamento da entrega 03 feito** (11/12/2026, 20:50): milestone `03 Execução e vínculo` fechada (2 itens fechados, nenhum aberto); status update `ON_TRACK` publicado no Project 6 (01/12 a 31/12), com "Feito", "Próximos marcos" e "Riscos" citando a #6, o PR #32, a #33 e a #7; README do plano com a 03 `concluída` na tabela, `11/12 (concluída)` no cronograma e a linha de 11/12 no histórico.
- **Ordem das issues restantes** (20/12/2026, 10:27): o mantenedor pediu para iniciar as issues restantes na ordem; abertas, só as transversais #33 (`P1`), #38 e #39 (`P2`). Opções: 1) pelo número; 2) pela prioridade do Project. As duas dão a #33 e depois a #39. A #38 sai da fila nas duas: é a issue fixa que o workflow `engineering-metrics.yml` reescreve toda segunda-feira (`docs/guides/github.md`, seção "Métricas de engenharia"), e não trabalho a fazer. Escolhida: a #33 primeiro; o plano da #39 vem depois dela.
- **Situação dos 3 achados na `main`** (20/12/2026, 10:28): o `typescript:S7503` do `openDecision` está fechado no SonarCloud: a entrega 05 o corrigiu, devolvendo `Promise.resolve()` ao `act` (relatório da 05, "Fechamento (12/12 22:21)"; `process-section-test-kit.tsx:150-157`). As 2 `docker:S8431` do `Dockerfile` do `run-worker` (linhas 10 e 30) estão aceitas pela decisão do mantenedor de 15/12 (relatório da 08, entradas da `docker:S8431`), porque o plano gratuito do SonarQube Cloud recusou ligar ao projeto um perfil de qualidade próprio (ADR 0015, "Exceção documentada"). A `main` (`7071262c`) tem o quality gate `OK`, nenhum achado aberto e nenhum hotspot a revisar. Fonte: MCP do SonarQube (`get_project_quality_gate_status`, `search_sonar_issues_in_projects` e `search_security_hotspots`, com `branch: main`).
- **Critério do perfil de Docker** (20/12/2026, 10:29): o critério "o perfil de Docker do SonarCloud criado e associado ao projeto" não tem como ser cumprido como foi escrito; a decisão de 15/12 o substituiu pela aceitação dos achados da `docker:S8431`. Opções: 1) fechar a #33 pelo PR, com este registro e o corpo do PR dizendo que o critério foi substituído e por qual decisão; ganha: a issue guarda o texto original e o relato fica no PR, como pede a rule `github-tracking`; perde: quem lê só a issue vê o critério sem a marca de feito. 2) reescrever os critérios no corpo da issue antes de fechar; ganha: a issue fica coerente sozinha; perde: apaga o critério original, e a razão da troca fica fora do relatório. Escolhida: 1.
- **Registro levado para a `main`** (20/12/2026, 10:31): a worktree da #33, sem commit próprio, avançou para a `main` (`7071262c`); o relatório entrou sem conflito, e o README, alterado na `main` desde 11/12, foi refeito sobre a versão atual com as três mudanças do registro de 11/12 (a 03 `concluída` na tabela, `11/12 (concluída)` no cronograma e a linha de 11/12 no histórico, entre a de 10/12 e a de 12/12, na ordem das datas).
- **Mensagem do commit** (20/12/2026, 10:40): a skill `nx-commit` carregada na sessão vem de outro repositório e pede a descrição em PT-BR. Opções: 1) seguir o `AGENTS.md` da raiz, com o commit em inglês, só ASCII e o `commitlint` do `commit-msg`; 2) seguir a skill. Escolhida: 1. O `AGENTS.md` deste repositório é a fonte mais específica, e o `commitlint` recusaria a mensagem. Da skill ficaram o commit por grupo de arquivos e a mensagem sem trailer.
- **Esteira local antes do PR** (20/12/2026, 10:38 a 10:43): o `pnpm format:check` falhou uma vez no README, porque, com a 03 concluída, nenhuma linha da tabela tem mais "em andamento" e a última coluna estreitou; o `pnpm format` corrigiu só o espaçamento. Depois: `check-instructions` ok, `nx sync:check` ok e os quatro `nx affected` sem tarefa (o único projeto afetado, o `process-platform` do Gradle, não tem esses alvos); o `pr-create.mjs --dry-run` aceitou o título, as labels herdadas da #33 (`Chore`, `area:backoffice`, `area:ci` e `area:run`) e a milestone `Transversal`. O push passou no `pre-push`, e o PR [#52](https://github.com/mateusmacedo/process-platform/pull/52) nasceu em rascunho.
- **Corpo do PR com caminhos de `plans/`** (20/12/2026, 10:42): o hook de higiene do plugin global marcou como efêmeras as citações a `plans/` no corpo do PR. Opções: 1) manter, porque os arquivos citados são o que o PR muda e o corpo do PR não é documentação durável; 2) tirar os caminhos; perde: o resumo deixa de dizer o que mudou. Escolhida: 1.
- **Forma da análise local do Sonar** (20/12/2026, 10:45): a worktree acabara de receber o `pnpm install` e não tinha relatórios de cobertura. Opções: 1) a análise completa (`analyze-branch.sh --pull-request 52`), com os testes e a cobertura de todos os projetos; ganha: confere o commit do PR como o CI; perde: leva mais tempo. 2) `--analysis-only`, com os relatórios copiados do checkout principal; perde, porque os relatórios não são deste checkout, e o modo só vale quando o código testado não mudou depois deles, o que ninguém conferiu. Escolhida: 1.
- **Falha da análise local na worktree** (20/12/2026, 10:51): os testes com cobertura passaram (Java e Go com `BUILD SUCCESSFUL` e os pacotes `ok`, TypeScript com 6 de 6 tarefas), mas o `analyze-branch.sh` parou no `refresh_main`, antes de enviar a análise: o `git fetch origin main:main` é recusado ("refusing to fetch into branch 'refs/heads/main' checked out at ...") porque a `main` está aberta no checkout principal. O script não roda a partir de uma worktree, o lugar de trabalho que a rule global de worktrees exige; a `main` local já estava igual à `origin/main` (`7071262c`), e o fetch não mudaria nada.
- **Decisão do mantenedor sobre a falha** (20/12/2026, 12:07, pelo menu, na opção recomendada): corrigir o script no PR #52, num commit próprio. Opções apresentadas: 1) essa; ganha: a análise local passa a rodar de qualquer worktree; perde: o PR junta documentação e tooling. 2) issue e PR próprios para o script, com o #52 parado em rascunho até ele entrar; perde: um ciclo inteiro de PR e CI antes. 3) parar a #33 com o #52 em rascunho, sem análise.
- **Forma da correção do `refresh_main`** (20/12/2026, 12:09): opções: 1) quando a `main` está aberta em outra worktree (`git worktree list --porcelain`), não buscar para ela e só conferir que a `main` local é igual à `origin/main`, parando com uma mensagem que diz como atualizá-la; ganha: o script nunca mexe noutro checkout, e a `main` desatualizada não passa calada. 2) atualizar a `main` do outro checkout com `git -C <caminho> merge --ff-only origin/main`; perde: o script altera um checkout que não é o dele, onde pode haver trabalho do mantenedor. 3) `git fetch --update-head-ok`; perde: atualiza a ref de um checkout sem atualizar a árvore dele, o que deixa aquele checkout com a árvore e o `HEAD` divergentes. Escolhida: 1. A análise volta com `--analysis-only`, porque os relatórios de cobertura são deste commit e só o script e a documentação mudam depois deles.
- **Correção validada e análise do PR** (20/12/2026, 12:10 a 12:14): `bash -n` e `shellcheck` do script sem aviso; nos commits novos, `format:check`, `check-instructions` e os quatro `nx affected` (sem tarefa) de novo. A análise `--analysis-only --pull-request 52`, rodada da worktree, passou pelo `refresh_main` corrigido e conferiu o `767f1475`: quality gate `OK`, notas A, duplicação nova 0%, nenhum achado e nenhum hotspot.
- **Corpo do PR: troca de caminho depois de uma falha** (20/12/2026, 12:16): o `gh pr edit --body-file` parou num erro da API GraphQL (os Projects clássicos, descontinuados, que o `gh` ainda consulta) e não mudou o corpo. Opções: 1) o `PATCH` da API REST do PR (`gh api -X PATCH repos/.../pulls/52`), que só altera o texto do PR que já existe; a proibição da rule `github-tracking` vale para criar issue ou PR fora dos scripts; 2) deixar o corpo sem a correção do script e a análise; perde: o PR não descreve o que entrega. Escolhida: 1.
- **PR pronto e CI** (20/12/2026, 12:16 a 12:21): com todos os itens do quadro da rule `local-ci-first` verdes no último commit, `gh pr ready 52` disparou a esteira, que passou de primeira nos 12 checks (Format, Checks, E2E, Análise, PR rules, actionlint, Labels, CodeQL e as quatro análises dele: actions, Go, Java e TypeScript). O SonarQube Cloud do PR #52 ficou com o quality gate `OK` e nenhum achado aberto, e o PR ficou `CLEAN`, à espera do merge, que é do mantenedor.
