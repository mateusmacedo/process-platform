# Entrega 13, parte 3 (#158): eventos de início e instanciação do processo

Primeiro passo da parte: conferência dos requisitos na `main` (commit `8adf06af9`), decisões, desenho e divisão em fatias. Nenhum arquivo versionado foi alterado. As linhas "L" são do texto da especificação (`tmp/bpmn-13/bpmn-spec/bpmn-2.0-formal-2011-01-03.txt`).

Parte da [entrega 13](../13-catalogo-de-nos-bpmn.md). **Decisões**: em 24/12/2026 foi adotada a opção recomendada em todos os pontos da seção 3, inclusive nos marcados como decisão do mantenedor, pela meta que o mantenedor gravou às 11:10 (seguir pelo caminho recomendado, registrando tudo); o registro está no [relatório de decisões](../13-relatorio-de-decisoes.md).

## 1. Resumo

- 105 requisitos da parte: 15 atendidos, 21 parciais, 69 ausentes. A conferência na `main` confirmou os 105 estados do levantamento.
- Início por evento não existe: "Por mensagem" e "Por agendamento" são só dados gravados (`PG/NodeTypes.java:127` `fields(TRIGGER, OPTIONAL, SCHEDULE, CONDITIONAL, TRIGGER_MESSAGE,`) que nenhum serviço consome, e toda execução nasce de um cartão (`RC/domain/model/StartRequest.java:15`).
- O início por evento passa a ser ativado por um vínculo do quadro "por evento do processo", que cria o cartão e a execução a cada ocorrência (D03, D04, D05).
- 10 fatias, 136 pontos (o registro estimava 13), com 30 casos novos na suíte de conformidade.
- Decisões que só o mantenedor fecha: D03, D04, D09, D10, D12, D15, D20, D21, D24 e D25.
- Dependências fora da parte: parte 1 (F1 a F5), parte 7 (Event-Based Gateway), parte 11 (contêiner do Event Sub-Process) e parte 13 (Compensation). O plano registra hoje só a dependência da parte 1.

| Fatia     | Título                                               | Requisitos | Execução (suíte) | Pontos  | Depende de                                                                                       |
| --------- | ---------------------------------------------------- | ---------- | ---------------- | ------- | ------------------------------------------------------------------------------------------------ |
| F1        | Vários Inícios, Início implícito e escolha do Início | 24         | 8                | 13      | P1-F1 (#179)                                                                                     |
| F2        | Ativação por vínculo de evento e Início por tempo    | 8          | 2                | 21      | F1, P1-F1 (#179)                                                                                 |
| F3        | Início por sinal                                     | 6          | 1                | 8       | F2, P1-F3 (#181)                                                                                 |
| F4        | Início por mensagem e Conversation                   | 13         | 2                | 21      | F2, P1-F4 (#182), P1-F5 (#183)                                                                   |
| F5        | Receive Task instanciadora                           | 7          | 2                | 5       | F4, P1-F4 (#182)                                                                                 |
| F6        | Início condicional e variáveis de ambiente           | 7          | 0                | 21      | F2                                                                                               |
| F7        | Multiple e Parallel Multiple Start                   | 13         | 5                | 13      | F2, F3, F4, F6                                                                                   |
| F8        | Event-Based Gateway instanciador exclusivo           | 11         | 5                | 13      | F3, F4, F6, fatia do Event-Based Gateway da parte 7                                              |
| F9        | Event-Based Gateway instanciador paralelo            | 9          | 3                | 8       | F8                                                                                               |
| F10       | Início do Event Sub-Process                          | 7          | 2                | 13      | F2, F3, F4, F6, P1-F1 (#179), P1-F2 (#180), contêiner da parte 11 (e parte 13 para Compensation) |
| **Total** |                                                      | **105**    | **30**           | **136** |                                                                                                  |

P1-Fn é a fatia Fn da parte 1. Abreviaturas dos caminhos:

| Sigla | Caminho                                                                                 |
| ----- | --------------------------------------------------------------------------------------- |
| PG    | `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model`   |
| PD    | `packages/process-document/src/main/java/dev/processplatform/process/document`          |
| PC    | `apps/backend/process/core/src/main/java/dev/processplatform/process/core`              |
| PA    | `apps/backend/process/src/main/java/dev/processplatform/process/adapters`               |
| RC    | `apps/backend/run/core/src/main/java/dev/processplatform/run/core`                      |
| RA    | `apps/backend/run/src/main/java/dev/processplatform/run/adapters`                       |
| RW    | `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker`                  |
| RP    | `packages/run-persistence/src/main/java/dev/processplatform/run/persistence`            |
| BC    | `apps/backend/board/core/src/main/java/dev/processplatform/board/core`                  |
| BA    | `apps/backend/board/src/main/java/dev/processplatform/board/adapters`                   |
| BW    | `apps/backend/board/consumer/src/main/java/dev/processplatform/board/consumer/adapters` |
| BP    | `packages/board-persistence/src/main/java/dev/processplatform/board/persistence`        |
| IC    | `apps/backend/integration/core/src/main/java/dev/processplatform/integration/core`      |
| BFF   | `apps/backend/backoffice-bff/cmd/backoffice-bff`                                        |
| CT    | `packages/contracts`                                                                    |
| CF    | `packages/process-graph/src/test/java/dev/processplatform/process/graph/conformance`    |
| FE    | `apps/frontend/backoffice/src/app/(painel)/processos`                                   |
| QB    | `apps/frontend/backoffice/src/app/(painel)/quadro/bindings`                             |
| API   | `apps/frontend/backoffice/src/shared/api`                                               |
| E2E   | `apps/frontend/backoffice-e2e/src`                                                      |
| TF    | `infra/terraform/envs/local/data/main.tf`                                               |

## 2. Conferência do estado na `main`

Como foi feito, em `8adf06af9`:

- `git log b1bde5205..HEAD` (commit do levantamento): 14 commits, de documentação, plano, ferramentas, casos de conformidade e uma refatoração da busca no painel; nenhum Java de produção mudou.
- As 261 citações das 105 linhas (56 distintas) foram comparadas por programa com os arquivos: nenhuma divergência.
- Os mecanismos do início foram relidos: compilador, interpretador, validador, pedido de início, vínculo do quadro, outbox e contratos.

Resultado: os 105 estados estão confirmados, nenhum corrigido. Dois atendidos precisam ser preservados quando o Início implícito entrar: 10:10-059 (End Event exige Start Event), hoje garantido porque o validador sempre exige Início (`PC/domain/model/GraphValidator.java:128`), e 10:10-057, que passa a ser aviso.

| Grupo parcial           | Requisitos                           | O que existe                                                                         | Citação                                                                                                                                                                                       |
| ----------------------- | ------------------------------------ | ------------------------------------------------------------------------------------ | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Início por mensagem     | 01:01-114, 117, 376 a 379; 10:10-073 | texto livre validado, sem consumo                                                    | `PG/NodeField.java:23` `TRIGGER_MESSAGE("triggerMessage", FieldType.TEXT, "Mensagem que inicia",`; `PC/domain/model/FieldRules.java:245` `if ("message".equals(trigger) && noMessage) {`      |
| Início por tempo        | 01:01-122, 125; 10:10-076; 11:11-078 | agendamento próprio (uma vez, diário, semanal, mensal), sem ISO-8601 e sem agendador | `PG/Schedule.java:14` `public record Schedule(String recurrence, String time, String date,`; `PG/NodeField.java:22` `SCHEDULE("schedule", FieldType.SCHEDULE, "Agendamento", "agendamento"),` |
| Uma saída por Início    | 10:10-067, 10:10-312                 | o editor recusa a segunda ligação e o compilador leva um alvo                        | `PC/domain/model/ConnectionProblem.java:97` `return Optional.of(OUTPUT_TAKEN);`; `PG/RunCompiler.java:150` `private static String targetOf(Graph graph, String sourceId,`                     |
| Um só Início            | 01:01-578                            | o validador recusa o segundo                                                         | `PC/domain/model/GraphValidator.java:136` `issues.add(ValidationIssue.ofNode("multiple-starts", start.id(),`                                                                                  |
| Instanciação por evento | 10:10-303, 316; 11:11-086            | instância só por coluna, manual ou automação                                         | `RC/domain/model/Trigger.java:8` `COLUMN("column"),` e `:10` `AUTOMATION("automation");`                                                                                                      |
| Tipos e atributos       | 01:01-597; 10:10-068, 069, 125       | None, Message e Timer oferecidos; só None executa; sem atributos de CatchEvent       | `PG/NodeTypes.java:125` e `:127`; `PG/NodeField.java:21` `"manual", "message", "schedule"),`                                                                                                  |

01:01-578 fala também de coreografia, que o plano trata nas partes 17 e 18 (pendência P13-02): a F1 fecha o lado do processo, e o da coreografia fecha com aquelas partes.

## 3. Decisões

Pendências do plano que tocam a parte: P13-03 é a D03; P13-04 (contradições do texto) está em 3.1 e nas fontes de cada decisão; P13-05 (perguntas em aberto) está em 3.3; P13-06 (base 2.0, e não 2.0.2) está em "O que não foi conferido".

### 3.1 Pontos em que o texto pede decisão

#### D01. 07:07-192: tipos de gatilho do Start Event do Event Sub-Process

- **Opções:**
  - A. Adotar a lista da Table 10.86, com Timer e Parallel Multiple. Ganha: atende 10.4.2 e a tabela dos eventos; nada é podado. Perde: contraria a frase de 10.2.5.
  - B. Adotar a lista de 10.2.5. Ganha: literal nessa seção. Perde: tira Timer e Parallel Multiple, que L11237-11242 admite.
- **Recomendada:** A.
- **Por quê:** A própria frase de 10.2.5 remete à seção dos eventos para os detalhes (L8567), e é lá que os nove gatilhos são listados.
- **Fonte:** L8566-8567; L11237-11242; L11244-11367.

#### D02. 11:11-096: notação da Figura 10.99 (sincronização de Inícios)

- **Opções:**
  - A. Tratar como o Parallel Start Event de 10.4.6: um Início com `parallelMultiple` agrupa os gatilhos disjuntos e o painel desenha o marcador de Parallel Multiple. Ganha: usa o texto que acompanha a figura. Perde: a figura não foi vista.
  - B. Esperar a conferência da figura no PDF. Ganha: nada é decidido sem a figura. Perde: o PDF não está no material do levantamento (`tmp/bpmn-13/bpmn-spec/` só tem texto).
- **Recomendada:** A, com a figura conferida no PDF antes de fechar a F7.
- **Por quê:** L12762-12763 descreve o comportamento sem depender do desenho.
- **Fonte:** L12751-12763.

### 3.2 Perguntas em aberto e escolhas de desenho

#### D03. P13-03: a instância iniciada por evento precisa de cartão?

**Precisa da resposta do mantenedor antes da fatia que depende dela.**

- **Opções:**
  - A. Toda instância iniciada por evento cria um cartão na coluna de um vínculo "por evento do processo". Ganha: o caminho de criação, a tarefa, os marcos, o responsável do cartão e a lista de execuções seguem como são; a pessoa vê a instância no quadro. Perde: processo com Início por evento só reage quando há vínculo num quadro.
  - B. Execução sem cartão (cartão, quadro e vínculo opcionais, contratos v2). Ganha: processo só de sistema, sem quadro. Perde: muda `run` (12 arquivos do núcleo e 8 da persistência citam cartão ou quadro), `task` (12), os consumidores do `board` e do `integration` e o painel; o responsável "do cartão" e os marcos deixam de valer.
  - C. Híbrido (o vínculo diz se cria cartão). Ganha: os dois usos. Perde: todo o custo de B mais dois caminhos para testar.
- **Recomendada:** A.
- **Por quê:** O BPMN não fala em cartão e exige só uma instância por ocorrência (L19849-19850); o ADR 0030 dá ao `board` os vínculos e o início. O contrato de hoje exige cartão e quadro: RC/domain/model/StartRequest.java:15 `public record StartRequest(WorkspaceId workspace, RunId run, CardId card,`; RC/domain/model/ProcessRun.java:129 `Objects.requireNonNull(card, "card");`; CT/schemas/run.start-requested.v1.json:89 `"cardId",`.
- **Fonte:** L19849-19853; ADR 0030; BC/application/service/CreateCardFromIntegration.java:70 `CommandContext context = request.by(Actor.system());` (precedente de cartão criado pelo sistema).

#### D04. Quem ativa o início por evento e qual versão recebe o gatilho

**Precisa da resposta do mantenedor antes da fatia que depende dela.**

- **Opções:**
  - A. O vínculo ativo do quadro, com o gatilho "por evento do processo": ele fixa a versão; ativar cria as inscrições, atualizar troca, remover apaga; um processo tem no máximo um vínculo por evento ativo no workspace. Ganha: explícito e versionado, sobre fatos que já existem. Perde: publicar uma versão nova não move as inscrições até o vínculo ser atualizado.
  - B. A publicação ativa (a versão nova substitui as inscrições da anterior, como o Camunda 8 faz com timer e mensagem de início). Ganha: comportamento conhecido do mercado. Perde: o `process` não tem outbox e ainda faltaria o quadro e a coluna do cartão (D03).
  - C. Toda versão ativa recebe. Ganha: nenhuma versão ativa fica sem gatilho. Perde: uma ocorrência cria uma instância por versão.
- **Recomendada:** A.
- **Por quê:** O `board` já grava os fatos de ativação e remoção e só falta o esquema para eles irem ao barramento: BC/domain/model/BindingFact.java:20 `return "binding.activated.v1";` e :33 `return "binding.removed.v1";`; packages/outbox/README.md:17 (só a mensagem com esquema em `packages/contracts` é publicada). Dois vínculos por evento do mesmo processo criariam duas instâncias por ocorrência, contra L19849-19850. A versão desativada é conferida na hora do disparo: a ocorrência é recusada e fica visível no vínculo.
- **Fonte:** L19849-19850; BindingFact.java; BC/application/service/ActivateBinding.java:47 `public static final BoardPermission REQUIRED = BoardPermission.UPDATE;`; documentação do Camunda 8 (timer e mensagem de início trocam na implantação), só como referência externa.

#### D05. Onde o gatilho é detectado e como chega ao quadro

- **Opções:**
  - A. O `run-worker` consome os fatos do vínculo, guarda as inscrições na tabela do `run` (mensagem, sinal, condição) e um workflow de tempo (timer); na ocorrência, grava o comando `card.start-requested.v1` para o `board`, que cria o cartão, reserva a execução e emite `run.start-requested.v1` com o ponto de início. Ganha: só o worker fala com o Temporal; casa com as inscrições da parte 1 (D27). Perde: dois saltos no barramento.
  - B. O `board` detecta (como as automações agendadas). Ganha: um salto a menos até o cartão. Perde: o `board` teria de interpretar o grafo e a correlação.
  - C. Um serviço novo de gatilhos. Ganha: o gatilho fica isolado do motor e do quadro. Perde: mais um serviço sem dado próprio.
- **Recomendada:** A.
- **Por quê:** ADR 0040 (só o worker comanda o motor; o `board` inicia) e ADR 0024 (entre serviços, operação só por mensagem).
- **Fonte:** ADR 0024; ADR 0040; RW/adapters/in/queue/StartRequestedRoute.java:33 `return "run.start-requested.v1";`.

#### D06. Representação do gatilho no documento e os campos de hoje

- **Opções:**
  - A. O Início ganha `eventDefinitions`/`eventDefinitionRefs` (parte 1), `parallelMultiple` e `interrupting`; `trigger`, `schedule` e `triggerMessage` continuam lidos nas versões publicadas e o editor os converte no rascunho. Ganha: um só modelo para todos os eventos. Perde: leitura dupla no documento.
  - B. Acrescentar valores a `trigger` (sinal, condição, múltiplo). Ganha: mudança pequena no documento. Perde: não expressa várias definições, referências às declarações nem `parallelMultiple`.
- **Recomendada:** A.
- **Por quê:** A parte 1 já define `EventDefinition` e as declarações; hoje o gatilho é um campo solto: PG/NodeField.java:21 `"manual", "message", "schedule"),`. A publicação é imutável, então a leitura antiga fica.
- **Fonte:** Desenho da parte 1, 4.2 e D30; PG/NodeField.java:20-23; ADR 0039.

#### D07. Formatos do Início por tempo, o agendamento de hoje e o fuso

- **Opções:**
  - A. No Início de topo, `timeDate` ou `timeCycle` em ISO-8601, literal ou expressão CEL que resulte em ISO-8601 (a forma do E10 da parte 2), avaliada na ativação e lendo só atributos estáticos e, depois da F6, `ambiente.*`; `timeDuration` só no Início do Event Sub-Process, contado da ativação do escopo; intervalo mínimo de 1 minuto (como o E13 da parte 2). O agendamento de hoje vira `timeDate`/`timeCycle`; o "último dia do mês", que o ISO-8601 não expressa, fica como extensão "calendário" da própria definição. A definição guarda o fuso IANA, com o do navegador de quem edita como padrão, porque o início é um horário de parede (o E10 da parte 2 calcula duração de borda em UTC, o que não muda). Ganha: cumpre Table 10.84 e Table 10.101 sem tirar o que a tela já oferece. Perde: duas formas de agendamento.
  - B. Só ISO-8601. Ganha: uma só forma de agendamento. Perde: some o "último dia do mês" (PG/Schedule.java:15 `Double weekday, Double monthDay, boolean lastDayOfMonth) {`).
  - C. Aceitar `timeDuration` também no topo, contado da publicação. Ganha: um terceiro modo de agendar. Perde: nenhum texto define a origem da contagem no topo.
- **Recomendada:** A.
- **Por quê:** A descrição do Timer Start fala em data e hora específica ou ciclo específico (L11167-11172), e os três atributos são exclusivos e em ISO-8601 num processo executável (L12665-12679).
- **Fonte:** L11167-11172; L12662-12679; PG/Schedule.java:14-32.

#### D08. Mecanismo do timer de início

- **Opções:**
  - A. Um workflow por inscrição no `run-worker`, com timer durável até a próxima ocorrência, calculada por função pura (`java.time`) sobre o `timeDate`/`timeCycle`, e `continueAsNew`. Ganha: cobre qualquer ISO-8601 (meses, anos, período composto, número de repetições), serve também ao Event Sub-Process e se testa com salto de tempo. Perde: não aparece na lista de Schedules do Temporal.
  - B. Temporal Schedules, como o reconciliador, convertendo o ISO-8601 em intervalo ou calendário. Ganha: pausa, sobreposição e recuperação nativas. Perde: o intervalo é um `java.time.Duration`, que não expressa mês nem ano (RW/adapters/out/engine/MigrationReconcileSchedule.java:111 `List.of(new ScheduleIntervalSpec(migration.reconcileEvery())))`).
- **Recomendada:** A.
- **Por quê:** A conversão de B perde expressões que o texto admite.
- **Fonte:** L12670-12674; RW/adapters/out/engine/MigrationReconcileSchedule.java:104-117.

#### D09. Disparos perdidos e sobrepostos

**Precisa da resposta do mantenedor antes da fatia que depende dela.**

- **Opções:**
  - A. Cada ocorrência perdida durante uma parada é disparada na volta, em ordem, e cada ocorrência cria a sua instância, com as anteriores ainda abertas ou não. Ganha: é a regra literal de uma instância por ocorrência. Perde: rajada de cartões depois de uma parada longa de um ciclo curto.
  - B. Disparar só a ocorrência perdida mais recente e registrar as demais como puladas. Ganha: sem rajada. Perde: ocorrências sem instância.
  - C. Descartar as perdidas. Ganha: o mais simples, sem rajada. Perde: o disparo some.
- **Recomendada:** A.
- **Por quê:** O texto diz que cada ocorrência cria uma instância (L19849-19850) e não trata disparo perdido nem sobreposto (busca por "missed", "misfire" e "overlapping" no texto só acha figuras de Message Flow). Um `timeDate` que já passou quando o vínculo é ativado pela primeira vez dispara em seguida, uma vez (a regra do E11 da parte 2), e atualizar o vínculo não o repete.
- **Fonte:** L19849-19850; L20477-20478.

#### D10. Ambiente que a condição do Início pode ler

**Precisa da resposta do mantenedor antes da fatia que depende dela.**

- **Opções:**
  - A. Variáveis de ambiente do workspace (nome, tipo, valor), no `run`, editadas numa tela nova e pela entrada externa; a condição CEL lê `ambiente.<nome>` e atributos estáticos do processo, e é reavaliada a cada mudança. Ganha: atende o texto e é operável. Perde: recurso novo com tela e permissão.
  - B. Condição sobre o último dado publicado pela integração, sem variável guardada. Ganha: sem recurso novo nem tela. Perde: nada para a pessoa operar.
  - C. Condição só sobre o relógio. Ganha: sem estado novo. Perde: repete o Timer e não cobre o exemplo do texto.
  - D. Deixar o Início condicional sem execução. Ganha: a fatia F6 sai. Perde: contraria a definição de que todo elemento executa.
- **Recomendada:** A.
- **Por quê:** A condição não pode ler dados nem atributos da instância e pode ler atributos estáticos e estados do ambiente; o mecanismo de acesso fica fora da norma (L11184-11189), então a plataforma precisa escolher um.
- **Fonte:** L11180-11189.

#### D11. Condição já verdadeira quando o vínculo é ativado

- **Opções:**
  - A. Na primeira ativação, o valor anterior conta como falso: a condição já verdadeira dispara uma vez; ao atualizar o vínculo, o último valor é levado para a versão nova. Ganha: a mesma regra do E14 da parte 2, sem instância nova a cada vez que se salva. Perde: ativar um vínculo pode criar uma instância na hora.
  - B. Registrar o valor na ativação e disparar só na transição observada depois. Ganha: ativar nunca cria instância. Perde: regra diferente da borda, e a condição já verdadeira precisa voltar a falsa.
  - C. Disparar em toda ativação em que já for verdadeira. Ganha: sem estado levado entre versões. Perde: cada atualização do vínculo cria outra instância, contra "falso e depois verdadeiro".
- **Recomendada:** A, seguindo a resposta que o mantenedor der ao E14 da parte 2.
- **Por quê:** O texto descreve o gatilho como a condição passar a ser verdadeira, exige falso e depois verdadeiro para disparar de novo e não diz o valor anterior à primeira avaliação.
- **Fonte:** L11180-11183; `tmp/bpmn-13/partes/02-eventos-de-borda.md`, E14.

#### D12. Destino de uma mensagem de início

**Precisa da resposta do mantenedor antes da fatia que depende dela.**

- **Opções:**
  - A. Um processo por nome de mensagem entre os vínculos por evento ativos do workspace; a ativação em conflito é recusada dizendo qual vínculo já usa o nome; o Início de topo por mensagem exige a Message declarada, porque sem nome não há inscrição. Ganha: destino único e previsível. Perde: dois processos não começam pela mesma mensagem (usam Signal).
  - B. Todo processo inscrito cria instância. Ganha: sem conflito na ativação. Perde: vira difusão, que é o papel do Signal.
  - C. A publicação indica o processo. Ganha: vários processos com o mesmo nome de mensagem. Perde: a mensagem lançada por outro processo não tem como indicar sem extensão do desenho.
- **Recomendada:** A.
- **Por quê:** O texto distingue o Signal da Message porque a Message tem um alvo específico.
- **Fonte:** L11196-11197.

#### D13. Conversation: identificação e uma instância por conversa

- **Opções:**
  - A. Inícios cujas mensagens usam a mesma CorrelationKey (declarações da parte 1, F5) são a mesma Conversation; a primeira ocorrência reserva, com escrita condicional, o par processo e valor da chave para a execução, e as seguintes vão para ela; a reserva sai quando a instância encerra. Ganha: atende L19849-19853 sem elemento novo. Perde: depende da F5 da parte 1.
  - B. Exigir o elemento Conversation modelado (parte de colaboração). Ganha: a conversa fica desenhada no diagrama. Perde: bloqueia esta parte.
  - C. Correlacionar pelo conteúdo inteiro da mensagem. Ganha: dispensa declarar chave. Perde: sem base no texto.
- **Recomendada:** A.
- **Por quê:** O texto identifica a Conversation pela informação de correlação; "já existe" uma instância só enquanto ela está ativa, que é também a regra do Camunda 8.
- **Fonte:** L19849-19853; L20480-20482; L12746-12749.

#### D14. Mensagem que serve a uma instância aberta e também a um Início

- **Opções:**
  - A. A instância cuja correlação casa recebe; sem ela, o Início por mensagem cria; sem Início, a mensagem fica guardada pelo prazo da parte 1 (D18). Ganha: um destino por mensagem. Perde: ordem de precedência que o texto não escreve por extenso.
  - B. Entregar aos dois. Ganha: não precisa de precedência. Perde: uma mensagem de alvo específico gera duas reações.
- **Recomendada:** A.
- **Por quê:** Os Start Events seguintes com a mesma correlação vão para a instância que já existe.
- **Fonte:** L19851-19853; desenho da parte 1, D18.

#### D15. Parallel Multiple Start: onde fica o que já chegou

**Precisa da resposta do mantenedor antes da fatia que depende dela.**

- **Opções:**
  - A. Item pendente na tabela do `run` por vínculo, Início e valor de correlação (um por Início quando não há mensagem), com os dados de cada gatilho; a instância nasce quando o último chega; o pendente vence no prazo de retenção de mensagem da parte 1 e aparece na tela, com descarte. Gatilho repetido conta uma vez, com o último dado, e condição que ficou verdadeira conta mesmo que volte a falsa (como o E20 da parte 2). Com duas ou mais mensagens, a CorrelationKey é exigida na publicação. Ganha: respeita "todos antes de instanciar". Perde: estado novo com prazo a definir.
  - B. Criar a instância no primeiro gatilho e esperar os demais. Ganha: reusa as esperas do motor, sem item pendente. Perde: contraria L11002-11004.
  - C. Pendente sem vencimento. Ganha: nenhum gatilho recebido se perde. Perde: acúmulo sem fim.
- **Recomendada:** A.
- **Por quê:** O texto exige todos os gatilhos antes da instanciação e não define prazo.
- **Fonte:** L11002-11004; L11208-11215.

#### D16. Vários None Start e o início por coluna, manual ou automação

- **Opções:**
  - A. O vínculo escolhe o Início sem gatilho quando há mais de um. Ganha: só um dispara, apontado por quem chama, como o texto prevê para o processo chamado. Perde: um campo a mais no formulário.
  - B. Recusar mais de um None Start. Ganha: o vínculo não muda. Perde: contraria 10:10-064.
  - C. Disparar todos. Ganha: nenhum campo novo no formulário. Perde: cada Start Event é um evento independente (L11106-11108).
- **Recomendada:** A.
- **Por quê:** A escolha pelo chamador é o que o texto descreve para a Call Activity (10:10-065, de outra parte, que reusa o mecanismo).
- **Fonte:** L11106-11113; PG/RunCompiler.java:56 `Node start = firstStart(level.graph());`.

#### D17. Processo sem Start Event

- **Opções:**
  - A. Aceitar quando também não há End Event: o Início implícito não tem gatilho, todo nó sem entrada recebe uma ficha (fora compensação, link de captura e Event Sub-Process), e a saída solta vira fim implícito; aviso não bloqueante. Ganha: cumpre 10:10-055/058/060/134. Perde: validação mais permissiva.
  - B. Manter o Início obrigatório. Ganha: a validação fica como hoje. Perde: quatro requisitos ficam abertos.
- **Recomendada:** A.
- **Por quê:** O Start Event é opcional, e com End Event continua obrigatório.
- **Fonte:** L11083-11104; L11398-11400; PC/domain/model/GraphValidator.java:128 `return List.of(ValidationIssue.ofProcess("missing-start",`.

#### D18. Várias saídas de um Início (sobreposição com a parte 6)

- **Opções:**
  - A. Esta parte libera várias saídas no Início, uma ficha por fluxo, e o compilador leva todos os alvos; a parte 6 generaliza para atividades. Ganha: a parte 3 fecha sozinha. Perde: a parte 6 parte de código já mudado.
  - B. Esperar a parte 6. Ganha: o compilador muda uma vez só. Perde: 10:10-067 e 10:10-312 ficam abertos.
- **Recomendada:** A.
- **Por quê:** Cada fluxo de saída do Início recebe a sua ficha.
- **Fonte:** L11119-11120; PC/domain/model/ConnectionProblem.java:97 `return Optional.of(OUTPUT_TAKEN);`; PG/RunCompiler.java:150 `private static String targetOf(Graph graph, String sourceId,`.

#### D19. Várias Receive Tasks instanciadoras

- **Opções:**
  - A. Cada uma é um Início alternativo; com a mesma correlação, as mensagens seguintes vão à instância aberta. Ganha: mesma regra dos Start Events. Perde: nada do texto.
  - B. Ao instanciar, ativar também as outras como espera. Ganha: a instância passa a esperar as demais mensagens sem o autor modelar capturas. Perde: transforma alternativa em sincronização que o texto não pede.
- **Recomendada:** A.
- **Por quê:** A Receive Task instanciadora é um mecanismo de instanciação, e várias podem tê-lo.
- **Fonte:** L7960-7963; L19857-19858; L19849-19853.

#### D20. Início por Event-Based Gateway e a parte 7

**Precisa da resposta do mantenedor antes da fatia que depende dela.**

- **Opções:**
  - A. F8 e F9 esperam a fatia da parte 7 que cria o Event-Based Gateway e acrescentam `instantiate` e `eventGatewayType`. Ganha: o elemento é construído uma vez. Perde: a parte 3 só fecha depois das partes 4, 6 e 7, de que a 7 depende.
  - B. Criar nesta parte o gateway restrito ao Início e a parte 7 estender. Ganha: a parte 3 não espera as partes 4, 6 e 7. Perde: duas passagens pelo mesmo elemento.
  - C. Mover os requisitos de instanciação para a parte 7. Ganha: a parte 3 fecha antes. Perde: muda o escopo registrado.
- **Recomendada:** A.
- **Por quê:** O gateway base e a semântica fora do Início são da parte 7 (01:01-169, 01:01-623, 10:10-307, 10:10-308).
- **Fonte:** Plano da entrega, dependências das partes; `tmp/bpmn-13/rtm/` (parte `gateways`).

#### D21. Início do Event Sub-Process e as partes 11 e 13

**Precisa da resposta do mantenedor antes da fatia que depende dela.**

- **Opções:**
  - A. F10 nesta parte, feita depois do contêiner de Event Sub-Process da parte 11; o gatilho Compensation fecha quando a parte 13 (Compensação e transação) entregar (mesma regra do D33 da parte 1). Ganha: cada elemento num lugar só. Perde: a parte 3 fecha depois da 11.
  - B. Criar o contêiner aqui. Ganha: a parte 3 não espera a 11. Perde: invade a parte 11.
  - C. Mover os requisitos para a parte 11. Ganha: a parte 3 fecha sem depender da 11. Perde: muda o registro.
- **Recomendada:** A.
- **Por quê:** O contêiner é de outra parte (07:07-185, 07:07-188, 10:10-063, 10:10-092 estão em `subprocessos`). No plano, a parte 11 depende de 2, 3 e 5: lida por parte inteira, haveria ciclo com a F10, então o plano precisa registrar que a 11 depende das fatias F1 a F9 e que a F10 vem depois do contêiner.
- **Fonte:** Plano da entrega; `tmp/bpmn-13/rtm/07-atividades-a.json` e `10-eventos-a.json`.

#### D22. Semântica das versões publicadas

- **Opções:**
  - A. Sem número novo: vale a semântica 4 da parte 1; os construtos desta parte não existem em versão publicada antes. No workflow, o caminho só muda quando a entrada traz ponto de início novo, protegido por `getVersion` com histórias de replay. O vínculo por evento recusa versão sem definição no Início ("publique uma versão nova"). Ganha: não cria um número sem comportamento antigo para preservar. Perde: o que é da parte 1 e o que é desta parte se separam só pelas marcas do workflow.
  - B. Semântica 5. Ganha: separação explícita. Perde: nada há para preservar entre 4 e 5.
- **Recomendada:** A.
- **Por quê:** Várias saídas, definições no Início e `instantiate` eram recusados ou não existiam (PC/domain/model/ConnectionProblem.java:97; PC/domain/model/GraphValidator.java:136 `issues.add(ValidationIssue.ofNode("multiple-starts", start.id(),`).
- **Fonte:** Desenho da parte 1, D29; ADR 0043.

#### D23. Coluna cheia ou recusa ao criar o cartão da ocorrência

- **Opções:**
  - A. Seguir o `atCapacity` do vínculo: "exceder" cria mesmo com o limite cheio; "esperar" segura o pedido até haver vaga; outra recusa fica registrada no vínculo, com nova tentativa pela tela. Ganha: nenhuma ocorrência se perde. Perde: cartões acima do limite quando a opção é exceder.
  - B. Recusar sempre. Ganha: o limite da coluna nunca é ultrapassado. Perde: a ocorrência fica sem instância.
- **Recomendada:** A.
- **Por quê:** O vínculo já tem essa política para o marco em coluna cheia.
- **Fonte:** BC/domain/model/BindingTerms.java:19-21 `AutomatedMoveAtCapacity atCapacity`; L19849-19850.

#### D24. Laço entre processos que se disparam por sinal ou mensagem

**Precisa da resposta do mantenedor antes da fatia que depende dela.**

- **Opções:**
  - A. Levar o `chainDepth` do envelope e recusar a instância acima do máximo das automações (5), com a recusa visível no vínculo. Ganha: protege a plataforma com o que já existe. Perde: cadeia legítima acima de 5 é cortada.
  - B. Sem limite. Ganha: literal. Perde: dois processos podem se chamar sem fim.
  - C. Limite próprio por vínculo. Ganha: cada processo ajusta o seu. Perde: mais uma opção para configurar.
- **Recomendada:** A.
- **Por quê:** O limite existe para as automações (BC/domain/model/ChainGuard.java:16 `public static final int MAX_DEPTH = 5;`); o BPMN não limita, então o corte é uma escolha da plataforma.
- **Fonte:** ADR 0047; ChainGuard.java.

#### D25. Estimativa da parte

**Precisa da resposta do mantenedor antes da fatia que depende dela.**

- **Opções:**
  - A. Registrar 136 (soma das fatias) e rever o prazo da milestone quando a F1 da parte 1 fechar. Ganha: tamanho medido. Perde: o número do registro (13) fica muito abaixo.
  - B. Manter 13. Ganha: o registro não muda. Perde: cronograma irreal.
- **Recomendada:** A.
- **Por quê:** As 105 linhas exigem ativação nova entre quadro e execução, um recurso novo (variáveis de ambiente) e dependem de quatro fatias da parte 1.
- **Fonte:** Plano da entrega (estimativa 13 da parte 3); a parte 1 mediu 128 contra 34.

### 3.3 Onde cada pergunta em aberto que toca a parte é respondida

| Pergunta                                                                                                                   | Resposta                                             |
| -------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------- |
| Um StartEvent de mensagem cria uma instância nova para cada mensagem, mesmo com instância já ativa?                        | D13 e D14                                            |
| Uma execução iniciada por tempo precisa de cartão? (P13-03)                                                                | D03                                                  |
| Formas de instanciação do início sem EventDefinition (10-326, 11-205)                                                      | D16 e D17                                            |
| Como a mensagem é correlacionada ao criar a instância (10-327, 11-206)                                                     | D12, D13 e D14                                       |
| Quais de timeDate, timeCycle e timeDuration valem num início e o formato (10-329, 11-208)                                  | D07                                                  |
| Disparos perdidos, sobrepostos e versão que recebe o disparo (10-330)                                                      | D09 e D04                                            |
| Com que frequência a condição é reavaliada (10-332)                                                                        | D10 (a cada mudança de variável) e D11               |
| Que definições se combinam e o que parallelMultiple exige (10-341, 10-342, 11-211, 11-212)                                 | D15 e validação (4.3)                                |
| Event Sub-Process: correlação, contagem do timer, reavaliação da condição (10-348/349, 10-352/353, 10-356/357, 11-217/218) | D13, D07 (contagem da ativação do escopo) e D11; F10 |
| Event Sub-Process: casamento de errorRef e escalationRef (10-364/365, 10-368/369, 11-229/230, 11-233/234)                  | parte 1 (D09, D16 e D24 dela); F10 reusa             |
| Definições válidas no Start Event de Event Sub-Process (11-295)                                                            | D01                                                  |

## 4. Desenho

Base: o desenho da parte 1 (`tmp/bpmn-13/partes/01-mensagens-sinais-erros.md`), que já define `declarations` no documento, `EventDefinition` nos nós, a semântica 4, os acontecimentos e efeitos novos, as inscrições `WS#<w>#SUB#<tipo>#<nome>` (D27), a retenção de mensagem (D18), a correlação (F5) e as entradas `PUBLISH_MESSAGE` e `PUBLISH_SIGNAL`. Aqui vai só o que o início acrescenta.

### 4.1 Definições no documento e no grafo

- No Início: `eventDefinitions`/`eventDefinitionRefs` (parte 1), `parallelMultiple`, `interrupting` (o `isInterrupting` do texto, só no Event Sub-Process; mesmo nome de campo da borda, E26 da parte 2) e saída de dados para os campos da etapa, como a captura da parte 1.
- Definições escritas no próprio evento, com os nomes do desenho da parte 2: `PG/TimerDefinition.java` (`timeDate`, `timeCycle`, `timeDuration`, da B2), que aqui ganha o fuso e a extensão "calendário" (D07), e `PG/ConditionalDefinition.java` (condição CEL, da B6). A fatia que entrar primeiro cria a classe e a outra reusa.
- Campos de hoje (`PG/NodeField.java:20-23`): lidos nas versões publicadas; no rascunho, o editor converte (`FE/model/draft-legacy.ts`): `manual` vira Início sem definição, `message` vira `MessageEventDefinition` de uma Message com o nome do texto, `schedule` vira `TimerEventDefinition`.

### 4.2 Catálogo de nós

| Tipo                          | Hoje                                                                                               | Passa a ter                                                                                                                                      |
| ----------------------------- | -------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------ |
| `start`                       | `trigger`, `schedule`, `triggerMessage`; sem entrada, uma saída (`PG/NodeTypes.java:125` e `:127`) | `eventDefinitions`, `parallelMultiple`, `interrupting` (padrão verdadeiro, só no Event Sub-Process, L11373-11385), saída de dados, várias saídas |
| `receive-task` (parte 1, F4)  | não existe                                                                                         | `instantiate`                                                                                                                                    |
| Event-Based Gateway (parte 7) | não existe                                                                                         | `instantiate`, `eventGatewayType`                                                                                                                |

A versão do catálogo (`PG/NodeTypes.java`) sobe na fatia que muda campos, na sequência das fatias já mescladas.

### 4.3 Validação e publicação

- `PC/domain/model/GraphValidator.java`: `missing-start` (linha 128) só quando há End Event; `multiple-starts` (linha 136) sai; avisos (`Severity.WARNING`) para mais de um Início (10:10-066) e processo complexo sem Início (10:10-057).
- `PC/domain/model/NodeRules.java`: `no-input` (linha 74) e saída solta relaxados no Início implícito.
- `PC/domain/model/ConnectionProblem.java`: `OUTPUT_TAKEN` (linha 97) não vale para o Início.
- `EventRules` (parte 1): por posição, no topo None, Message, Timer, Conditional, Signal, Multiple e Parallel Multiple (L11142-11215); em Sub-Process embutido só None (L11217-11235); no Event Sub-Process a Table 10.86, com um único Start Event (L8568, L11244-11367).
- Condição de Início: só `ambiente.*` e atributos estáticos do processo (L11184-11189).
- No topo, Message e Signal exigem a referência à declaração (sem nome não há inscrição); o casamento é pelo nome (parte 1, D09).
- Instanciadores: Receive Task e gateway com `instantiate` sem entrada (L7919-7920, L13793); Parallel exige `instantiate` e só mensagens com a mesma CorrelationKey (L13801-13804, L20362-20365).
- Ativação do vínculo por evento (`BC/domain/model/BindingActivation.java`): a versão tem gatilho de início; nome de mensagem livre (D12); um vínculo por evento por processo (D04); a coluna não é a de conclusão. O vínculo de coluna ou manual exige None Start ou Início implícito.

### 4.4 Interpretador puro

- `PG/StartPoint.java` (novo, selado): sem gatilho (nó ou implícito), evento (nó, definição, valores), Receive Task, gateway (gateway, alvo, valores).
- `PG/RunCompiler.java:55-78` passa a registrar todos os pontos de início de cada nível, e `targetOf` (linha 150) devolve todos os alvos.
- `PG/Interpreter.java:27` `RunPlace start = RunPlace.in(plan, null, plan.startId());` vira `start(plan, ponto)`: põe as fichas do ponto; no gateway paralelo arma as demais capturas como esperas; com vários grupos, arma os outros gateways.
- Acontecimento novo `StartOccurred`: ficha nova num Início ou captura de instância aberta (D13).
- Efeitos: `ProcessStarted` passa a levar o ponto de início; as capturas armadas e os Inícios da Conversation usam `SubscriptionOpened` e `SubscriptionClosed` da parte 1.
- Conclusão: as esperas armadas seguram a instância até todos os eventos do gateway paralelo (L19877-19878).
- `PG/TimerCycle.java`: função pura "próxima ocorrência depois de um instante"; a lib continua sem relógio.

### 4.5 Worker, ativação e entrega dos gatilhos

- Ativação: `binding.activated.v1` e `binding.removed.v1` ganham esquema e vão para a `run-inbox`; a rota nova lê o grafo da versão (`RW/adapters/in/engine/VersionDocuments.java`) e grava as inscrições, com o tipo "início" ao lado das inscrições de ativação da parte 1, e o item do vínculo que a tela lê.
- Timer: um workflow por inscrição, com id `start-timer#<ws>#<quadro>#<vínculo>#<nó>` e o `workspaceId` como atributo de busca (ADR 0033), encerrado na troca ou remoção do vínculo e em `workspace.deleted.v1`.
- Ocorrência: item idempotente (`occurrenceId` do sinal ou mensagem com a inscrição, ou do instante do timer), `runId` derivado dele, e o comando `card.start-requested.v1` pela outbox.
- `board`: cria o cartão na coluna do vínculo, reserva a execução (`BC/domain/model/CardRunning.java:56` `RunStartRequested requested = new RunStartRequested(`) e emite `run.start-requested.v1` com ponto de início, valores e `occurrenceId`.
- Mensagem: precedência de D14; a que chega antes de a execução existir é reentregue pela fila (`TF:243` `run_inbox_visibility_timeout_seconds = 60`). Sinal: difusão às esperas e aos Inícios. Condição: `run.environment-changed.v1` reavalia as inscrições condicionais, com o último valor guardado.

### 4.6 Serviços

| Serviço           | Mudança                                                                                                                                                 |
| ----------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `process`         | validação, simulação com escolha do Início, catálogo, descrição dos Inícios para o `board` (versão publicada)                                           |
| `board`           | gatilho "por evento" no vínculo, cartão por ocorrência, unicidade, capacidade                                                                           |
| `run`             | inscrições, ocorrências, Conversation, pendências, variáveis de ambiente, rotas de consulta; o ponto de início e o tipo de gatilho gravados na execução |
| `task`            | nada: a tarefa continua ligada ao cartão                                                                                                                |
| `integration`     | as entradas da parte 1 e, na F6, a que altera variável de ambiente                                                                                      |
| `activity-worker` | nada                                                                                                                                                    |
| `backoffice-bff`  | rotas novas do `run` na tabela (`BFF/run_routes.go:12` `"GET /panel-api/v1/workspaces/{workspaceId}/runs",`)                                            |

### 4.7 Contratos e infraestrutura

- `packages/contracts/schemas`: novos `binding.activated.v1`, `binding.removed.v1`, `card.start-requested.v1` e `run.environment-changed.v1`; `run.start-requested.v1` ganha ponto de início, valores, `occurrenceId` e o valor `event` em `trigger` (hoje `run.start-requested.v1.json:146` `"enum": ["column", "manual", "automation"]`). Campo opcional é compatível (`packages/contracts/README.md:115`); o valor novo de enumeração não é citado lá e precisa ser decidido no PR da F2.
- Terraform: `message_destinations` (`TF:246`) ganha `binding.activated.v1` e `binding.removed.v1` para o `run`, `card.start-requested.v1` para o `board` e `run.environment-changed.v1` para o `run`. Nenhuma tabela nova.
- OpenAPI: `board` (vínculo por evento), `run` (inscrições, pendências, variáveis), `process` (problemas e simulação).

### 4.8 Semântica e versões publicadas

- D22: semântica 4, sem número novo. Versão publicada com `trigger` antigo não ganha vínculo por evento, e o início por coluna ou manual dela continua igual.
- Workflow: cada mudança com o próprio `Workflow.getVersion` e história de replay em `apps/backend/run/worker/src/test/resources/histories/`, como na parte 1.

### 4.9 ADRs

- ADR novo (próximo número livre no PR): instanciação por evento (ativação pelo vínculo, inscrições, ocorrências, Conversation, disparos perdidos, variáveis de ambiente).
- Revisões: `0030` (vínculo por evento), `0037` (fatos do vínculo passam a ser publicados), `0040` (`card.start-requested.v1`), `0043` (vários Inícios e ponto de início).

### 4.10 Telas

| Tela                                                                                                                                 | Rota e menu                                  | Permissão                                                   | Carregando            | Vazio                                                   | Erro                                                                         |
| ------------------------------------------------------------------------------------------------------------------------------------ | -------------------------------------------- | ----------------------------------------------------------- | --------------------- | ------------------------------------------------------- | ---------------------------------------------------------------------------- |
| Propriedades do Início e do instanciador (definições, "Exigir todos", "Instancia o processo", dados)                                 | editor em `/processos`                       | `processes:update` (publicar: `processes:publish`)          | o do editor           | "Sem gatilho: início manual ou por coluna"              | problema no painel, no campo                                                 |
| Vínculo por evento: coluna, tipo de cartão, capacidade, Inícios com estado, próximo disparo, última ocorrência, recusas e pendências | `/quadro`, configurações do quadro, vínculos | `boards:read` para ver, `boards:update` para editar         | "Carregando vínculos" | "Sem vínculo por evento: o processo não inicia sozinho" | recusa por campo (`binding_invalid`) e falha de leitura com "Tentar de novo" |
| Variáveis de ambiente (F6)                                                                                                           | `/processos/ambiente`, menu Processos        | `executions:read` para ver, `executions:manage` para editar | esqueleto da tabela   | "Nenhuma variável: crie a primeira"                     | mensagem com "Tentar de novo"                                                |
| Simulação com escolha do Início e valores do gatilho                                                                                 | diálogo do editor                            | `processes:read`                                            | o do diálogo          | "Nenhum Início para simular"                            | problema da validação                                                        |
| Execução: "Iniciada por tempo, mensagem, sinal ou condição" e o Início usado                                                         | `/processos/execucao`                        | `executions:read`                                           | o da lista            | o da lista                                              | o da lista                                                                   |

### 4.11 Arquivo que serve de modelo para cada escolha

| Escolha                                               | Modelo                                                                                      |
| ----------------------------------------------------- | ------------------------------------------------------------------------------------------- |
| Gatilho "por evento" no vínculo e recusas na ativação | `BC/domain/model/BindingTrigger.java`, `BC/domain/model/BindingActivation.java`             |
| Unicidade por escrita condicional                     | `BP/DynamoBindings.java`                                                                    |
| Fatos do vínculo no barramento e comando novo         | `CT/schemas/card.create-requested.v1.json`; `TF:246`                                        |
| Comando do `run` para o `board`                       | `BW/in/queue/CommandsHandler.java`, `BC/application/service/CreateCardFromIntegration.java` |
| Rotas de entrada no worker                            | `RW/adapters/in/queue/StartRequestedRoute.java`, `ExternalSignalRequestedRoute.java`        |
| Inscrições e ocorrências na tabela                    | `RP/RunTable.java`; desenho da parte 1, D27                                                 |
| Workflow de timer                                     | `RW/adapters/in/engine/ReconcilerWorkflow.java`                                             |
| Entrega a uma instância aberta                        | os updates de `RW/adapters/in/engine/InterpreterWorkflow.java`                              |
| API de variáveis e de inscrições                      | `RA/in/rest/RunsResource.java`, `RunSignalsResource.java`                                   |
| Tela de variáveis                                     | `apps/frontend/backoffice/src/app/(painel)/administracao/conexoes/`                         |
| Rotas no BFF                                          | `BFF/run_routes.go`                                                                         |
| Casos da suíte                                        | `CF/EventCases.java`, `CF/ConformanceCases.java`                                            |

### 4.12 Observabilidade

O que cada coisa nova da parte precisa mostrar quando roda. Valem as [regras das linhas e das medidas](./01-mensagens-sinais-erros.md#regras-das-linhas-e-das-medidas-valem-para-as-partes-1-a-5) da seção 4.11 da parte 1, e as mesmas fontes: o guia `docs/guides/observabilidade-de-recurso-novo.md`, os ADRs 0051, 0052, 0055 e 0056 e o código citado.

O início por evento acontece sem ninguém na tela. Entre a ocorrência e a execução há dois saltos no barramento (`run` para `board`, `board` para `run`), e uma ocorrência que não vira instância não deixa execução para abrir: o log, a medida e o vínculo são os únicos lugares em que ela aparece.

#### O que a parte cria, contra o checklist do guia

| O que a parte cria                                                                              | Tipo no checklist            | Vem sozinho (mecanismo)                                                                                                                                                           | Tem de ser escrito                                                                                                                                                                           | Onde (fatia)                                                                          |
| ----------------------------------------------------------------------------------------------- | ---------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------- |
| Fatos `binding.activated.v1` e `binding.removed.v1` no barramento                               | mensagem no barramento       | o fato já é gravado na outbox do `board` (BC/domain/model/BindingFact.java); com esquema, span `publish <tipo>` com link, varredura e `ERROR` da recusa pelo esquema              | os dois esquemas com `traceparent`, o exemplo `with-traceparent.json`, o destino em `message_destinations` e a linha no runbook da DLQ                                                       | CT/schemas, CT/examples, TF, `docs/runbooks/reprocessar-dlq-e-falhas-de-lote.md` (F2) |
| Comando `card.start-requested.v1`                                                               | mensagem no barramento       | o mesmo                                                                                                                                                                           | o mesmo                                                                                                                                                                                      | CT, TF, runbook (F2; sinal, mensagem e valores na F3 e na F4)                         |
| Mensagem `run.environment-changed.v1`                                                           | mensagem no barramento       | o mesmo                                                                                                                                                                           | o mesmo; o corpo leva o **nome** da variável, e o valor fica na tabela                                                                                                                       | CT, TF, runbook (F6)                                                                  |
| `run.start-requested.v1` com ponto de início, valores, `occurrenceId` e `trigger: event`        | mensagem que já existe       | publicação, `MessageAge`, `process run.start-requested.v1`, a linha "Workflow iniciado" com as chaves (`RW/adapters/out/engine/TemporalExecutionEngine.java:215`)                 | os campos novos no exemplo; os valores fora de qualquer linha                                                                                                                                | CT (F1, F2, F4)                                                                       |
| Rotas `BindingActivatedRoute`, `BindingRemovedRoute` e `EnvironmentChangedRoute`                | consumidor                   | chaves no MDC, `MessageAge`, span `process <tipo>` com link, `WARN` da falha, linha do lote (`InboxPoller`)                                                                       | a linha do resultado de cada uma, com as contagens                                                                                                                                           | RW/adapters/in/queue (F2 e F6)                                                        |
| `card.start-requested.v1` no `CommandsHandler` do `board`                                       | consumidor de fila em Lambda | span, chaves, `MessageAge` e a linha `Inbox message handled` com `result` e `detail` (`BW/in/queue/CommandsHandler.java:131`), porque o handler é comum aos comandos              | o resultado do comando novo como `Handling`: criado, repetido, à espera de vaga, recusado e por quê (D23)                                                                                    | BC/application/service/CreateCardForEventStart.java, BW (F2)                          |
| Ocorrência (`FireStartOccurrence`)                                                              | caso de uso no núcleo        | nada no núcleo; o contexto de trace de quem chama                                                                                                                                 | o resultado como valor, com a linha na rota ou na atividade que chama, e a medida `StartOccurrences` (proposta)                                                                              | RC/application/service, RW (F2 a F4, F6 a F9)                                         |
| `TimerStartWorkflow` e `TimerStartActivities`                                                   | workflow, atividade e timer  | `StartWorkflow:` dentro do `process binding.activated.v1`; `RunActivity:` de cada atividade; falha de atividade em `WARN` pelo SDK. O timer em si não aparece em trace nem em log | as linhas das ocorrências perdidas, da data passada e do encerramento; `TimerFireDelay`; a história nas duas listas de replay; o teste do trace ao longo das ocorrências (ponto em aberto 2) | RW/adapters/in/engine (F2)                                                            |
| Update `startOccurred` numa execução aberta                                                     | update do Temporal           | span `UpdateWorkflow:`                                                                                                                                                            | as linhas da repetição e da recusa; história nas duas listas; texto do fato na linha do tempo                                                                                                | InterpreterWorkflow.java (F4)                                                         |
| Item do vínculo que a tela lê (estado, próximo disparo, última ocorrência, recusas, pendências) | registro de quem opera       | nada                                                                                                                                                                              | a recusa gravada com código estável, e o texto dela no painel                                                                                                                                | RP/DynamoStartSubscriptions.java, QB/binding-item.tsx (F2)                            |
| Conversation (reserva por valor de correlação)                                                  | tabela                       | nada                                                                                                                                                                              | a linha da reserva perdida na corrida, com o **nome** da chave                                                                                                                               | RP, RW (F4)                                                                           |
| `PendingStart`                                                                                  | tabela                       | nada                                                                                                                                                                              | as linhas de criada, completada, repetida, vencida e descartada                                                                                                                              | RC, RP, RW (F7)                                                                       |
| Rotas `StartSubscriptionsResource` e `VariablesResource`                                        | rota HTTP em serviço Java    | `request_completed`, `requestId`, trace, medidas por rota, `workspaceId` no MDC (`RequestCapture` do `run`)                                                                       | as rotas em `BFF/run_routes.go`, com `{workspaceId}`; os códigos de recusa e os textos. O quadro e o vínculo não são chaves do MDC (lacuna 18 do guia) e vão no texto da linha               | RA/in/rest, BFF (F2, F6 e F7)                                                         |
| Entrada externa que altera variável                                                             | rota HTTP que já existe      | `request_completed` e trace                                                                                                                                                       | o código da recusa; sem `workspaceId` no log do `integration` (lacuna 4)                                                                                                                     | IC (F6)                                                                               |
| Execução com o ponto de início e o tipo de gatilho                                              | fato que já existe           | `run.started.v1` na linha do tempo                                                                                                                                                | o texto: "Iniciada por tempo, mensagem, sinal ou condição" e o Início usado                                                                                                                  | RC, RP, `shared/process/timeline-text.ts`, FE/execucao (F1 a F4, F6)                  |
| Validação, catálogo, simulação com escolha do Início                                            | erro novo                    | `request_completed` das rotas do `process` e do `board`                                                                                                                           | o texto de cada código novo; recusa de regra não é logada (lacuna 12)                                                                                                                        | PC, BC, FE, QB (F1 a F10)                                                             |

#### Recusas, descartes e decisões que levam linha de log

"Chaves" são as do MDC. O vínculo, o quadro e o nó de Início vão sempre no texto, porque ainda não existe execução.

| Caso, com a decisão do desenho                                                       | Nível           | Campos da linha                                                                                    | Quem escreve                    | Fatia  |
| ------------------------------------------------------------------------------------ | --------------- | -------------------------------------------------------------------------------------------------- | ------------------------------- | ------ |
| Vínculo ativado ou atualizado (D04)                                                  | `INFO`          | chaves, vínculo, processo, versão, inscrições gravadas por tipo e inscrições trocadas; zero também | `BindingActivatedRoute`         | F2     |
| Vínculo removido                                                                     | `INFO`          | chaves, vínculo, inscrições removidas, timers encerrados                                           | `BindingRemovedRoute`           | F2     |
| Workspace excluído: timers de início encerrados                                      | `INFO`          | a contagem, na linha que a `WorkspaceDeletedRoute` já escreve                                      | `WorkspaceDeletedRoute`         | F2     |
| Resultado de uma ocorrência                                                          | `INFO`          | chaves, vínculo, nó, tipo de gatilho, `occurrenceId`, resultado, `runId` derivado                  | a rota ou a atividade que chama | F2     |
| Ocorrência repetida, pelo `occurrenceId`                                             | `INFO`          | a mesma linha, com o resultado `repeated`                                                          | idem                            | F2     |
| Versão desativada na hora do disparo (D04)                                           | `WARN`          | a mesma linha, com `refused` e o código; e a recusa no vínculo                                     | idem                            | F2     |
| Disparos perdidos numa parada, recuperados em ordem (D09, risco 4)                   | `WARN`          | vínculo, nó, quantos, o primeiro e o último instante; uma linha por recuperação, e não por disparo | `TimerStartWorkflow`            | F2     |
| `timeDate` já passado na primeira ativação: dispara uma vez (D09)                    | `INFO`          | vínculo, nó, instante previsto                                                                     | `TimerStartWorkflow`            | F2     |
| Timer de início encerrado                                                            | `INFO`          | vínculo, nó, motivo (ciclo esgotado, vínculo trocado ou removido, workspace excluído)              | `TimerStartWorkflow`            | F2     |
| Cartão da ocorrência: criado, repetido, à espera de vaga ou recusado (D23)           | `INFO`          | a linha `Inbox message handled` que já existe, com `result` e `detail`                             | `CommandsHandler` do `board`    | F2     |
| Cadeia acima do máximo (`chainDepth` maior que 5, D24)                               | `WARN`          | chaves, vínculo, nó, profundidade, nome do sinal ou da mensagem; e a recusa no vínculo             | a rota                          | F3, F4 |
| Sinal que não acha execução nem Início à escuta                                      | `INFO`          | a linha da difusão da parte 1, com a contagem de Inícios disparados ao lado da de execuções        | as rotas do sinal               | F3     |
| Destino da mensagem: instância aberta, Início ou guardada (D14)                      | `INFO`          | a linha do resultado da parte 1, com o resultado novo `started`                                    | a rota da mensagem              | F4     |
| Reserva da Conversation perdida para outra ocorrência: segue para a que ganhou (D13) | `INFO`          | chaves, vínculo, `occurrenceId`, execução que ganhou, **nome** da chave de correlação              | a rota da mensagem              | F4     |
| `startOccurred` repetido, ou recusado pelo interpretador                             | `INFO` e `WARN` | `run`, `operationId`, nó, `occurrenceId`                                                           | workflow                        | F4     |
| Variável alterada: condições reavaliadas                                             | `INFO`          | chaves, **nome** da variável, inscrições avaliadas, disparadas e que falharam; zero também         | `EnvironmentChangedRoute`       | F6     |
| Condição que falha ao ser avaliada                                                   | `WARN`          | vínculo, nó, código do erro, sem o valor nem o texto da condição (ponto em aberto 5)               | `EnvironmentChangedRoute`       | F6     |
| Pendência criada, e gatilho que ainda não basta                                      | `INFO`          | chaves, vínculo, nó, gatilho, quantos faltam, quando vence                                         | a rota ou a atividade que chama | F7     |
| Gatilho repetido numa pendência: conta uma vez, com o último dado (D15)              | `INFO`          | vínculo, nó, gatilho                                                                               | idem                            | F7     |
| Pendência vencida sem todos os gatilhos (D15)                                        | `WARN`          | vínculo, nó, gatilhos que chegaram, desde quando                                                   | ponto em aberto 1               | F7     |
| Pendência descartada pela tela                                                       | `INFO`          | chaves, vínculo, nó, quantos gatilhos tinha                                                        | `StartSubscriptionsResource`    | F7     |

Sem linha nova, e por quê:

- **Nome de mensagem em uso (D12)** e as outras recusas na ativação: saem como `4xx` na hora, com o código no corpo e o texto na tela.
- **Condição que continua falsa ou continua verdadeira**: entra na contagem da linha da reavaliação.
- **Próxima ocorrência calculada**: é passo a passo; a tela do vínculo a mostra.
- **Início escolhido pelo vínculo ou implícito** (F1): está em `run.started.v1`.
- **Evento que o gateway paralelo ainda espera** (F9): é uma espera aberta da execução, com a ativação na tela.

#### Medidas

| Medida                 | Situação                | Unidade e valor                                                                                                                    | Quando conta                                                 | Propriedades                                                                                                                                | Onde (fatia)                                             |
| ---------------------- | ----------------------- | ---------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------ | ------------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------- |
| `StartOccurrences`     | proposta                | `Count`: 1 por ocorrência e inscrição                                                                                              | quando a ocorrência é resolvida, junto da linha do resultado | `trigger` (`timer`, `signal`, `message` ou `condition`) e `result` (`fired`, `delivered`, `pending`, `repeated` ou `refused`)               | `run-worker` (F2; os outros gatilhos na F3, F4, F6 e F7) |
| `TimerFireDelay`       | da parte 2 (proposta)   | `Milliseconds`: do instante previsto até o disparo; numa parada, o atraso é o verdadeiro                                           | a cada disparo do timer de início                            | `timerKind` igual a `start`; na F10, `event-subprocess`                                                                                     | `TimerStartActivities` (F2); gravação do fato (F10)      |
| `SignalBroadcastReach` | da parte 1 (M5)         | conta também as instâncias que o sinal cria: uma instância criada é uma execução que recebeu o sinal, e o laço da D24 passa por aí | como na parte 1                                              | as de lá                                                                                                                                    | rotas do sinal (F3)                                      |
| `MessageDeliveries`    | da parte 1 (proposta)   | como na parte 1                                                                                                                    | como na parte 1                                              | `result` ganha `started`                                                                                                                    | rota da mensagem (F4)                                    |
| `MessageAge`           | já existe; nada a fazer | as de hoje                                                                                                                         | em cada um dos dois saltos                                   | `messageType` igual a `card.start-requested.v1` no `board` e a `run.start-requested.v1` no `run`: a soma é a demora entre ocorrer e iniciar | `CommandsHandler` e `InboxPoller` (F2)                   |

#### Rastro

- A cadeia da ocorrência atravessa três traces, ligados por link (ADR 0055): o de quem lançou o sinal, a mensagem ou a variável; o do `process card.start-requested.v1` no `board`; e o do `process run.start-requested.v1`, onde nasce o trace da execução. A consulta `{ link:traceID = "<id>" }` dá um salto por vez.
- O `occurrenceId` e o `runId` derivado dele vão nas linhas dos dois serviços: com eles a cadeia inteira se acha no Loki, sem depender dos links.
- O workflow de tempo é iniciado dentro do `process binding.activated.v1`. Pela regra do ADR 0056 (tudo fica no trace do início), as ocorrências de meses cairiam no trace da ativação do vínculo, ao contrário das agendas do Temporal, que ficam sem trace. O `continueAsNew` leva o contexto adiante (`StartContinueAsNewWorkflow`, lido no `temporal-opentracing` 1.42.0). Nenhum teste cobre isso: ponto em aberto 2.

#### O que não vai para log nem para medida

Os valores que o gatilho traz (carga do sinal e da mensagem, dados da saída do Início e da pendência); o **valor** da variável de ambiente e o texto da condição; o valor da chave da Conversation, inclusive dentro de uma chave de tabela citada em mensagem de erro; o título e os campos do cartão criado. Vão o vínculo, o quadro, o processo, a versão, o nó, o nome da variável, da mensagem e da chave, o `occurrenceId` e as contagens.

#### Painel local

Quadros novos no painel "Execução", da parte 1, sem alarme (M1): ocorrências por `trigger` e `result`, em que uma recusa que se repete e uma rajada depois de uma parada aparecem (F2); atraso dos timers de início, no quadro da parte 2 (F2).

#### Como conferir na pilha local, no fechamento

| Processo de prova                                                            | O que conferir                                                                                                                                                                                                        |
| ---------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Vínculo por evento com Início por data e por ciclo curto                     | linha da ativação com as inscrições; por ocorrência, a linha do resultado, `StartOccurrences` com `timer` e `fired`, `TimerFireDelay` com `start` e `Inbox message handled` no `board`; execução "Iniciada por tempo" |
| Parar o `run-worker` por três ocorrências e subir de novo                    | uma linha `WARN` com a quantidade recuperada; três instâncias; o atraso verdadeiro na medida                                                                                                                          |
| Versão desativada com o vínculo ativo; coluna cheia com "esperar"            | `WARN` e `refused`, com a recusa na tela do vínculo; `result` da espera no `board`                                                                                                                                    |
| Sinal com dois processos inscritos, e dois processos que se disparam em laço | duas ocorrências e `SignalBroadcastReach` igual a 2; no laço, o `WARN` da cadeia na sexta volta                                                                                                                       |
| Mensagem que cria a instância, e a segunda da mesma Conversation             | `started` e depois `delivered`, sem o valor da chave em lugar nenhum                                                                                                                                                  |
| Variável que torna a condição verdadeira, mantém e volta                     | três linhas de reavaliação, com uma disparada só                                                                                                                                                                      |
| Parallel Multiple completo, incompleto e descartado                          | linhas da pendência; a vencida com `WARN`                                                                                                                                                                             |

A busca no Loki é pelo `occurrenceId` da linha. No fim, as DLQs da `run-inbox` e da `board-inbox` estão vazias (passo 1 do runbook).

#### Pontos em aberto de observabilidade

1. **Quem percebe a pendência que vence** (F7): é o mesmo vazio da mensagem guardada da parte 1. Se for só o TTL, o vencimento some sem linha e sem aviso no vínculo.
2. **Trace do workflow de tempo** (F2): ficar no trace da ativação do vínculo, por toda a vida dele, ou cada ocorrência começar sem trace, como as agendas. A escolha entra no ADR novo desta parte ou no 0056.
3. **`correlationId` da ocorrência de tempo** (F2): não há pedido HTTP de onde tirá-lo. Proposta: o `occurrenceId`, para o `operationId` das linhas achar a cadeia.
4. **Mensagem que chega antes de a execução existir** (F4): a seção 4.5 conta com a reentrega da fila. Para o `InboxPoller`, isso é uma falha: um `WARN` a cada volta e a DLQ no fim das tentativas. Falta decidir se o caso esperado ganha tratamento próprio.
5. **Condição que falha ao ser avaliada** (F6): o desenho não diz se conta como falsa e se aparece no vínculo.
6. **Quem mudou uma variável de ambiente, e quando** (F6): não há linha do tempo fora da execução, e o desenho não diz se a tela mostra o histórico.
7. **Onde fica a recusa que vem do `board`** (F2, D23): o item que a tela lê é do `run`, e a coluna cheia é percebida no `board`; falta dizer como a recusa chega ao vínculo.

## 5. Fatias

Ordem: F1, F2, depois F3, F4 e F6 (independentes entre si), F5, F7, F8, F9 e F10. A cobertura foi conferida por programa: cada um dos 105 requisitos está em exatamente uma fatia, e os 30 do índice `requirements.tsv` desta parte têm um caso em exatamente uma fatia. Cada fatia é um PR com menos de 100 commits.

### F1. Vários Inícios, Início implícito e escolha do Início

- **Objetivo:** mais de um Início por nível, processo sem Start Event e várias saídas de um Início, com o vínculo de coluna ou manual escolhendo o Início sem gatilho.
- **Depende de:** P1-F1 (#179).
- **Estimativa:** 13.
- **Requisitos (24: 11 atendidos, 3 parciais, 10 ausentes):** 01:01-108, 01:01-109, 01:01-110, 01:01-321, 01:01-322, 01:01-323, 01:01-578, 01:01-599, 10:10-033, 10:10-055, 10:10-057, 10:10-058, 10:10-059, 10:10-060, 10:10-064, 10:10-066, 10:10-067, 10:10-071, 10:10-134, 10:10-310, 10:10-312, 11:11-087, 11:11-088, 11:11-089.
- **Ordem dentro da fatia:** grafo e compilador; interpretador e casos; validação e simulação; execução e vínculo; contratos; painel; e2e.
- **Casos da suíte de conformidade (8):** 10:10-060, 10:10-067, 10:10-134, 10:10-310, 10:10-312, 11:11-087, 11:11-088, 11:11-089.
- **Arquivos por camada:**
  - Catálogo e interpretador: PG/RunCompiler.java, PG/RunLevel.java, PG/Interpreter.java, PG/RunSettle.java, PG/StartPoint.java (novo); CF/ProcessCases.java, CF/EventCases.java.
  - Validação: PC/domain/model/GraphValidator.java, NodeRules.java, ConnectionProblem.java, Simulation.java; PA/in/rest/SimulationReader.java; apps/backend/process/openapi/openapi.yaml.
  - Execução e quadro: RC/domain/model/ProcessRun.java, StartRequest.java; RW/adapters/in/engine/RunInput.java, InterpreterWorkflow.java; RW/adapters/in/queue/StartRequestedRoute.java; BC/domain/model/BindingTerms.java, BindingActivation.java, CardRunning.java; BA/in/rest/BindingRequest.java, BindingResponse.java; BP/BindingItem.java; CT/schemas/run.start-requested.v1.json; apps/backend/board/openapi/openapi.yaml.
  - Painel: FE/model/connections.ts, conversion.ts, block-specs.ts; FE/simulation-dialog.tsx, use-simulation.ts; QB/binding-form.tsx, binding-choice-fields.tsx, binding-draft.ts; API/binding-api.ts, binding-api-fake.ts.
  - E2E: E2E/process-service/start-multiple.spec.ts (novo); E2E/support/binding-screen.ts.
  - Observabilidade: nenhuma linha de log nem medida nova: a escolha do Início é um campo da execução. Entram o ponto de início em `run.started.v1`, com o texto em `shared/process/timeline-text.ts`, os textos dos códigos novos de validação e a história do caminho novo do workflow nas duas listas de replay.
- **Critério de aceite de observabilidade:**
  - A linha do tempo diz por qual Início a execução começou, ou que ele é implícito, com teste do texto.
  - Cada código novo de validação e de recusa do vínculo tem texto no painel, com teste.
  - A história do ponto de início novo está em `RecordedHistoriesReplayTest` e em `WorkflowTracingReplayTest`.

### F2. Ativação por vínculo de evento e Início por tempo

- **Objetivo:** um vínculo "por evento do processo" que cria cartão e execução quando o Início por tempo dispara, com o caminho inteiro (inscrição, ocorrência, cartão, execução) que as outras fatias reusam.
- **Depende de:** F1, P1-F1 (#179).
- **Estimativa:** 21.
- **Requisitos (8: 2 atendidos, 6 parciais):** 01:01-122, 01:01-123, 01:01-124, 01:01-125, 10:10-076, 10:10-316, 11:11-078, 11:11-086.
- **Ordem dentro da fatia:** definição de timer e próxima ocorrência; vínculo por evento; inscrições e workflow de tempo; comando card.start-requested e início no ponto escolhido; telas; e2e.
- **Casos da suíte de conformidade (2):** 10:10-316, 11:11-086.
- **Arquivos por camada:**
  - Catálogo e interpretador: PG/TimerDefinition.java (da B2 da parte 2; novo se a F2 entrar antes), PG/TimerCycle.java (novo), PG/NodeTypes.java, PG/NodeField.java; PD/DocumentReader.java, PD/DocumentWriter.java; CF/EventCases.java.
  - Validação: PC/domain/model/FieldRules.java, EventRules.java (criada em P1-F1).
  - Quadro: BC/domain/model/BindingTrigger.java (vira interface selada: coluna ou evento), BindingActivation.java, RunTrigger.java (EVENT); BC/application/service/ActivateBinding.java, CreateCardForEventStart.java (novo, modelo CreateCardFromIntegration.java); BP/BindingItem.java, DynamoBindings.java; BW/in/queue/CommandsHandler.java.
  - Execução: RC/domain/model/Trigger.java (EVENT), StartSubscription.java (novo); RC/application/service/ActivateStartSubscriptions.java, RemoveStartSubscriptions.java, FireStartOccurrence.java (novos); RA/in/rest/StartSubscriptionsResource.java (novo); RP/RunTable.java, DynamoStartSubscriptions.java (novo); RW/adapters/in/queue/BindingActivatedRoute.java, BindingRemovedRoute.java (novos, modelo StartRequestedRoute.java), WorkspaceDeletedRoute.java; RW/adapters/in/engine/TimerStartWorkflow.java, TimerStartActivities.java (novos, modelo ReconcilerWorkflow.java).
  - Contratos e infraestrutura: CT/schemas/binding.activated.v1.json, binding.removed.v1.json, card.start-requested.v1.json (novos), run.start-requested.v1.json; TF (message_destinations); apps/backend/run/openapi/openapi.yaml, board/openapi/openapi.yaml; BFF/run_routes.go.
  - Painel: FE/properties/event-fields.tsx, time-inputs.tsx; FE/model/draft-legacy.ts, block-notation.ts; QB/binding-form.tsx, binding-item.tsx, binding-choice-fields.tsx; API/binding-api.ts, run-api.ts (e os falsos); FE/execucao/run-texts.ts, run-situation.tsx.
  - E2E: E2E/process-service/start-timer.spec.ts, E2E/run-service/event-binding.spec.ts (novos).
  - Observabilidade: linhas do resultado em RW/adapters/in/queue/BindingActivatedRoute.java e BindingRemovedRoute.java, da ocorrência em RW/adapters/in/engine/TimerStartActivities.java e das perdidas, da data passada e do encerramento em TimerStartWorkflow.java; timers encerrados na linha da WorkspaceDeletedRoute.java; resultado do comando novo como `Handling` no `board`; medidas `StartOccurrences` (proposta) e `TimerFireDelay` com `start`; `traceparent` e exemplo nos três esquemas novos; as três mensagens no runbook da DLQ; quadros no painel "Execução".
- **Critério de aceite de observabilidade:**
  - Ativar, atualizar e remover o vínculo escrevem cada um uma linha `INFO` com o vínculo, a versão e as contagens de inscrições, inclusive zero, provadas por teste com `CapturedLog.assertCorrelated`.
  - Cada ocorrência escreve uma linha com vínculo, nó, gatilho, `occurrenceId`, resultado e `runId`, e conta uma vez em `StartOccurrences` com `trigger` e `result`; o teste cobre `fired`, `repeated` e `refused`.
  - A versão desativada na hora do disparo escreve `WARN` e aparece no vínculo com texto.
  - Os disparos perdidos escrevem uma linha `WARN` por recuperação, com a quantidade e os instantes, provada por teste com salto de tempo.
  - Cada disparo conta em `TimerFireDelay` com `timerKind` igual a `start`.
  - O `board` escreve `Inbox message handled` para `card.start-requested.v1` com o resultado certo em cada caso (criado, repetido, à espera de vaga, recusado), provado por teste.
  - `binding.activated.v1`, `binding.removed.v1` e `card.start-requested.v1` têm esquema com `traceparent`, exemplo `with-traceparent.json`, destino em `message_destinations` e linha no runbook da DLQ.
  - Os pontos em aberto 2 e 3 da seção 4.12 estão decididos, e um teste prova em que trace cai uma ocorrência depois de um `continueAsNew`.
  - A história do workflow de tempo está nas duas listas de replay; o painel mostra as ocorrências por resultado e o atraso dos timers de início.

### F3. Início por sinal

- **Objetivo:** um sinal (interno ou da entrada externa) cria uma instância em cada processo com Início por sinal inscrito.
- **Depende de:** F2, P1-F3 (#181).
- **Estimativa:** 8.
- **Requisitos (6: 6 ausentes):** 01:01-177, 01:01-178, 01:01-179, 01:01-180, 10:10-082, 10:10-083.
- **Ordem dentro da fatia:** validação; inscrição de sinal no vínculo; entrega na rota de sinal da parte 1; painel; e2e.
- **Casos da suíte de conformidade (1):** 10:10-083.
- **Arquivos por camada:**
  - Catálogo e interpretador: PG/NodeTypes.java (sinal no Início); CF/ConformanceCases.java (10:10-083 em withoutCase, com o motivo: a distribuição entre processos é do serviço run).
  - Validação: PC/domain/model/EventRules.java.
  - Execução: RW/adapters/in/queue/SignalThrownRoute.java, SignalPublicationRequestedRoute.java (criadas em P1-F3); RC/application/service/ActivateStartSubscriptions.java, FireStartOccurrence.java; RP/DynamoStartSubscriptions.java; teste do worker com dois processos inscritos no mesmo sinal.
  - Painel: FE/properties/event-fields.tsx, FE/model/block-notation.ts (marcador de triângulo); QB/binding-item.tsx.
  - E2E: E2E/process-service/start-signal.spec.ts (novo).
  - Observabilidade: contagem de Inícios disparados na linha da difusão das duas rotas do sinal; instâncias criadas em `SignalBroadcastReach`; `StartOccurrences` com `signal`; `WARN` da cadeia acima do máximo.
- **Critério de aceite de observabilidade:**
  - A linha da difusão traz execuções alcançadas e Inícios disparados, e `SignalBroadcastReach` soma os dois, provado por teste com dois processos inscritos e com nenhum.
  - A cadeia acima do máximo escreve `WARN` com a profundidade e o nome do sinal, conta como `refused` e aparece no vínculo com texto, provado por teste.
  - Os valores do sinal não aparecem em linha nem em medida, provado por teste.

### F4. Início por mensagem e Conversation

- **Objetivo:** uma mensagem cria a instância ou segue para a instância da mesma Conversation, com os dados da mensagem na saída do Início.
- **Depende de:** F2, P1-F4 (#182), P1-F5 (#183).
- **Estimativa:** 21.
- **Requisitos (13: 2 atendidos, 8 parciais, 3 ausentes):** 01:01-114, 01:01-115, 01:01-116, 01:01-117, 01:01-376, 01:01-377, 01:01-378, 01:01-379, 01:01-380, 01:01-381, 10:10-073, 10:10-303, 10:10-304.
- **Ordem dentro da fatia:** definição no Início e saída de dados; inscrição de mensagem e unicidade; Conversation; entrega pelo update; painel; e2e.
- **Casos da suíte de conformidade (2):** 10:10-303, 10:10-304.
- **Arquivos por camada:**
  - Catálogo e interpretador: PG/RunEvent.java (StartOccurred), PG/Interpreter.java, PG/RunActions.java, PG/NodeTypes.java (saída de dados do Início); CF/EventCases.java.
  - Validação: PC/domain/model/EventRules.java, CorrelationRules.java (criada em P1-F5).
  - Execução e quadro: RC/domain/model/Conversation.java (novo); RC/application/service/FireStartOccurrence.java; RP/RunTable.java (chave CONV), DynamoStartSubscriptions.java; rota de mensagem criada em P1-F4 em RW/adapters/in/queue/; RW/adapters/in/engine/InterpreterWorkflow.java (update startOccurred, marcador próprio e história de replay); RW/adapters/out/engine/TemporalExecutionEngine.java; BC/domain/model/BindingActivation.java (nome de mensagem único, D12); BP/DynamoBindings.java.
  - Contratos: CT/schemas/card.start-requested.v1.json, run.start-requested.v1.json; apps/backend/run/openapi/openapi.yaml.
  - Painel: FE/properties/event-fields.tsx (Message das Definições, correlação, dados); FE/execucao/run-situation.tsx ("Iniciada pela mensagem"); QB/binding-item.tsx (recusa por nome em uso).
  - E2E: E2E/process-service/start-message.spec.ts (novo); E2E/integration-service (publicação de mensagem que cria instância).
  - Observabilidade: resultado `started` na linha da mensagem e em `MessageDeliveries`; `StartOccurrences` com `message`; linha da reserva perdida da Conversation; linhas do `startOccurred` repetido e recusado em RW/adapters/in/engine/InterpreterWorkflow.java, com a história nas duas listas de replay; `WARN` da cadeia acima do máximo.
- **Critério de aceite de observabilidade:**
  - A mesma mensagem cai em `started`, `delivered` ou `retained` conforme a D14, com uma linha e uma medida por caso, provado por teste.
  - A reserva perdida na corrida escreve `INFO` com a execução que ganhou e o **nome** da chave; um teste procura o valor da chave em todas as linhas e medidas e não o acha.
  - `startOccurred` repetido escreve `INFO` e o recusado escreve `WARN`, com `run`, `operationId`, nó e `occurrenceId`.
  - A mensagem que chega antes de a execução existir tem comportamento decidido (ponto em aberto 4 da seção 4.12), sem encher o log de `WARN` nem terminar na DLQ no caso esperado.
  - A recusa do nome de mensagem em uso (D12) tem texto na tela e diz qual vínculo o usa.
  - A execução mostra "Iniciada pela mensagem" com o nome, sem a carga.

### F5. Receive Task instanciadora

- **Objetivo:** Receive Task com instantiate inicia o processo como um Início por mensagem.
- **Depende de:** F4, P1-F4 (#182).
- **Estimativa:** 5.
- **Requisitos (7: 7 ausentes):** 07:07-107, 07:07-108, 07:07-110, 07:07-119, 07:07-120, 07:07-238, 08:08-198.
- **Ordem dentro da fatia:** catálogo; validação; inscrição; painel; e2e.
- **Casos da suíte de conformidade (2):** 07:07-238, 08:08-198.
- **Arquivos por camada:**
  - Catálogo e interpretador: PG/NodeTypes.java (instantiate no receive-task), PG/RunCompiler.java, PG/StartPoint.java; CF/TaskCases.java.
  - Validação: PC/domain/model/NodeRules.java (instantiate exige nó sem entrada), EventRules.java.
  - Execução e quadro: RC/application/service/ActivateStartSubscriptions.java; BC/domain/model/BindingActivation.java (aceita versão só com Receive Task instanciadora).
  - Painel: FE/properties (campo "Instancia o processo"), FE/model/block-specs.ts, block-notation.ts (envelope com o contorno de Início).
  - E2E: E2E/process-service/start-receive-task.spec.ts (novo).
  - Observabilidade: nenhuma linha nem medida nova: a Receive Task instanciadora usa a inscrição, a ocorrência e a mensagem da F2 e da F4, e entra nelas como mais um nó de Início.
- **Critério de aceite de observabilidade:**
  - A ocorrência de uma Receive Task instanciadora escreve a linha e conta em `StartOccurrences` com `message`, com o nó dela, provado por teste.
  - Cada código novo de validação tem texto no painel, com teste.

### F6. Início condicional e variáveis de ambiente

- **Objetivo:** variáveis de ambiente do workspace, operadas pela tela e pela entrada externa, e o Início condicional que dispara na transição de falso para verdadeiro.
- **Depende de:** F2.
- **Estimativa:** 21.
- **Requisitos (7: 7 ausentes):** 01:01-261, 01:01-262, 01:01-263, 01:01-264, 10:10-078, 10:10-079, 10:10-080.
- **Ordem dentro da fatia:** variáveis (API, BFF e tela); avaliação e inscrição; definição no Início; e2e.
- **Casos da suíte de conformidade (0):** nenhum requisito da fatia está no índice `requirements.tsv`; a prova é por teste do núcleo do `run` e do worker.
- **Arquivos por camada:**
  - Catálogo e interpretador: PG/ConditionalDefinition.java (da B6 da parte 2; novo se a F6 entrar antes), PG/NodeTypes.java; packages/process-cel (escopo ambiente).
  - Validação: PC/domain/model/EventRules.java, ExpressionFinding.java (recusa de dado de instância); PA/in/rest/SimulationReader.java (resposta de condição).
  - Execução: RC/domain/model/EnvironmentVariable.java (novo); RC/application/service/SetVariable.java, DeleteVariable.java, ListVariables.java, EvaluateConditionalStarts.java (novos); RA/in/rest/VariablesResource.java (novo); RP/DynamoVariables.java (novo); RW/adapters/in/queue/EnvironmentChangedRoute.java (novo).
  - Contratos e infraestrutura: CT/schemas/run.environment-changed.v1.json (novo); TF; apps/backend/run/openapi/openapi.yaml; BFF/run_routes.go; IC/domain/model/InboundKind.java (entrada externa que altera variável).
  - Painel: FE/ambiente/page.tsx e tela (novos), menu em apps/frontend/backoffice/src/layout/nav.ts e routes.ts; FE/properties/event-fields.tsx (condição); apps/frontend/backoffice/src/app/(painel)/administracao/integracoes (tipo de entrada).
  - E2E: E2E/run-service/environment-variables.spec.ts, E2E/process-service/start-conditional.spec.ts (novos).
  - Observabilidade: linha da reavaliação em RW/adapters/in/queue/EnvironmentChangedRoute.java, com as contagens, e `WARN` da condição que falha; `StartOccurrences` com `condition`; `traceparent` e exemplo em `run.environment-changed.v1`, destino e linha no runbook da DLQ; rotas de variáveis em `BFF/run_routes.go`.
- **Critério de aceite de observabilidade:**
  - Cada mudança de variável escreve uma linha `INFO` com o nome dela e quantas condições foram avaliadas, dispararam e falharam, inclusive zero, provada por teste.
  - O valor da variável e o texto da condição não aparecem em log, em medida nem no corpo de `run.environment-changed.v1`, provado por teste.
  - A condição que falha tem comportamento decidido (ponto em aberto 5 da seção 4.12) e linha `WARN` com vínculo, nó e código.
  - O disparo conta em `StartOccurrences` com `condition`; a condição que continua verdadeira não conta, provado por teste.
  - As rotas de variáveis saem na `request_completed` do BFF e do `run` com o modelo da rota; a recusa tem código e texto.

### F7. Multiple e Parallel Multiple Start

- **Objetivo:** Início com várias definições, em que basta uma (Multiple) ou são todas exigidas (Parallel Multiple).
- **Depende de:** F2, F3, F4, F6.
- **Estimativa:** 13.
- **Requisitos (13: 2 parciais, 11 ausentes):** 01:01-597, 10:10-038, 10:10-039, 10:10-069, 10:10-085, 10:10-087, 10:10-309, 11:11-054, 11:11-065, 11:11-066, 11:11-090, 11:11-096, 11:11-098.
- **Ordem dentro da fatia:** catálogo e validação; pendências; painel; e2e.
- **Casos da suíte de conformidade (5):** 01:01-597, 10:10-309, 11:11-054, 11:11-065, 11:11-090.
- **Arquivos por camada:**
  - Catálogo e interpretador: PG/NodeTypes.java (parallelMultiple), PG/RunCompiler.java, PG/StartPoint.java; CF/EventCases.java.
  - Validação: PC/domain/model/EventRules.java (parallelMultiple só com 2 ou mais definições; CorrelationKey quando houver 2 ou mais mensagens).
  - Execução: RC/domain/model/PendingStart.java (novo); RC/application/service/FireStartOccurrence.java; RP/DynamoStartSubscriptions.java (pendências); RA/in/rest/StartSubscriptionsResource.java (descartar pendência).
  - Contratos: apps/backend/run/openapi/openapi.yaml; BFF/run_routes.go.
  - Painel: FE/properties/event-fields.tsx (lista de definições e "Exigir todos"), FE/model/block-notation.ts (pentágono e cruz); QB/binding-item.tsx (pendências).
  - E2E: E2E/process-service/start-multiple-definitions.spec.ts (novo).
  - Observabilidade: linhas da pendência (criada, incompleta, repetida, descartada) onde a ocorrência é resolvida e em RA/in/rest/StartSubscriptionsResource.java; registro do vencimento, pelo mecanismo que fechar o ponto em aberto 1; `StartOccurrences` com `pending`.
- **Critério de aceite de observabilidade:**
  - O gatilho que não completa o conjunto escreve `INFO` com quantos faltam e quando vence, e conta como `pending`; o que completa conta como `fired`; os dois provados por teste.
  - O gatilho repetido escreve `INFO` e não conta de novo como disparo.
  - O ponto em aberto 1 da seção 4.12 está decidido antes do código, e a pendência vencida deixa `WARN` e aparece no vínculo, provado por teste.
  - O descarte pela tela escreve `INFO`, tem código e texto na recusa, e a rota está em `BFF/run_routes.go`.
  - Os dados guardados na pendência não aparecem em log, provado por teste.

### F8. Event-Based Gateway instanciador exclusivo

- **Objetivo:** Event-Based Gateway exclusivo sem entrada instancia o processo pelo primeiro evento, inclusive com vários grupos na mesma Conversation.
- **Depende de:** F3, F4, F6, fatia do Event-Based Gateway da parte 7.
- **Estimativa:** 13.
- **Requisitos (11: 11 ausentes):** 10:10-306, 11:11-091, 11:11-092, 11:11-093, 11:11-094, 11:11-095, 12:12-123, 12:12-124, 12:12-126, 12:12-133, 12:12-135.
- **Ordem dentro da fatia:** catálogo; interpretador; inscrições por alvo; painel; e2e.
- **Casos da suíte de conformidade (5):** 10:10-306, 11:11-092, 11:11-095, 12:12-124, 12:12-135.
- **Arquivos por camada:**
  - Catálogo e interpretador: PG/NodeTypes.java (instantiate no Event-Based Gateway da parte 7), PG/RunCompiler.java, PG/Interpreter.java, PG/StartPoint.java (Gateway); CF/ExclusiveGatewayCases.java, CF/EventCases.java.
  - Validação: PC/domain/model/NodeRules.java (sem entrada quando instantiate), EventRules.java (alvos).
  - Execução e quadro: RC/application/service/ActivateStartSubscriptions.java (uma inscrição por alvo), FireStartOccurrence.java (grupos da mesma Conversation); BC/domain/model/BindingActivation.java.
  - Painel: FE/properties (campo "Instancia o processo" no gateway), FE/model/block-notation.ts (marcador de Multiple Start).
  - E2E: E2E/process-service/start-event-gateway.spec.ts (novo).
  - Observabilidade: nenhuma linha nem medida nova: cada alvo do gateway é uma inscrição, e a ocorrência usa a linha e a medida da F2, com o gateway e o alvo no lugar do nó. O texto do ponto de início ganha o gateway.
- **Critério de aceite de observabilidade:**
  - A ocorrência diz o gateway e o alvo que disparou, na linha de log e na linha do tempo, provado por teste.
  - A segunda ocorrência da mesma Conversation cai em `delivered`, com o caso dos vários grupos coberto por teste.
  - Cada código novo de validação tem texto no painel, com teste.

### F9. Event-Based Gateway instanciador paralelo

- **Objetivo:** Event-Based Gateway paralelo instancia no primeiro evento de mensagem e a instância só conclui com todos.
- **Depende de:** F8.
- **Estimativa:** 8.
- **Requisitos (9: 9 ausentes):** 01:01-625, 12:12-127, 12:12-129, 12:12-130, 12:12-131, 12:12-134, 12:12-138, 12:12-139, 12:12-140.
- **Ordem dentro da fatia:** catálogo; interpretador; Conversation; painel; e2e.
- **Casos da suíte de conformidade (3):** 01:01-625, 12:12-130, 12:12-140.
- **Arquivos por camada:**
  - Catálogo e interpretador: PG/NodeTypes.java (eventGatewayType), PG/Interpreter.java (arma as demais capturas); CF/ParallelGatewayCases.java, CF/EventCases.java.
  - Validação: PC/domain/model/EventRules.java (Parallel exige instantiate, só mensagens, mesma CorrelationKey).
  - Execução: RC/application/service/FireStartOccurrence.java (Conversation).
  - Painel: FE/properties (tipo do gateway), FE/model/block-notation.ts (marcador de Parallel Multiple Start).
  - E2E: E2E/process-service/start-parallel-event-gateway.spec.ts (novo).
  - Observabilidade: nenhuma linha nem medida nova: os eventos que faltam ao gateway paralelo são esperas abertas da execução.
- **Critério de aceite de observabilidade:**
  - A execução iniciada pelo primeiro evento mostra na tela quais eventos ainda espera, provado no e2e.
  - As mensagens seguintes caem em `delivered`, com a linha e a medida da F4, provado por teste.
  - Cada código novo de validação tem texto no painel, com teste.

### F10. Início do Event Sub-Process

- **Objetivo:** o Start Event do Event Sub-Process dispara com o escopo pai ativo, interrompendo ou não o pai.
- **Depende de:** F2, F3, F4, F6, P1-F1 (#179), P1-F2 (#180), contêiner da parte 11 (e parte 13 para Compensation).
- **Estimativa:** 13.
- **Requisitos (7: 2 parciais, 5 ausentes):** 07:07-190, 07:07-191, 07:07-192, 07:07-193, 07:07-196, 10:10-068, 10:10-125.
- **Ordem dentro da fatia:** interpretador e casos; validação; inscrições por escopo no worker; painel; e2e.
- **Casos da suíte de conformidade (2):** 07:07-190, 07:07-196.
- **Arquivos por camada:**
  - Catálogo e interpretador: PG/RunCompiler.java, PG/RunSettle.java, PG/Interpreter.java (armar ao abrir o escopo, interromper e correr em paralelo), PG/NodeTypes.java (interrupting no Início); CF/SubprocessCases.java, CF/EventCases.java.
  - Validação: PC/domain/model/EventRules.java (um único Start Event com gatilho), NodeRules.java.
  - Execução: RC/application/service/ActivateStartSubscriptions.java (inscrição por ativação do escopo); RW/adapters/in/engine/InterpreterWorkflow.java (marcador próprio e história de replay).
  - Painel: FE/properties (campo "Interrompe o processo pai"), FE/model/block-notation.ts (contorno tracejado no não interruptivo).
  - E2E: E2E/process-service/event-subprocess-start.spec.ts (novo).
  - Observabilidade: `TimerFireDelay` com `event-subprocess`; texto dos fatos do escopo iniciado e do pai interrompido em `shared/process/timeline-text.ts`; a história do marcador próprio nas duas listas de replay. As recusas e os descartes são as linhas das partes 1 e 2.
- **Critério de aceite de observabilidade:**
  - O disparo dentro de uma execução mostra na linha do tempo o gatilho, o subprocesso e se o pai foi interrompido, com texto.
  - O timer do escopo conta em `TimerFireDelay` com `timerKind` igual a `event-subprocess`, contado da ativação do escopo.
  - O gatilho que chega com o escopo já encerrado escreve a linha `INFO` da parte 1 ou da parte 2, provado por teste.
  - A história do caminho novo está nas duas listas de replay.

## 6. Riscos

1. Se D03 for respondida com "sem cartão", a F1 e a F2 crescem em `run`, `task`, contratos e painel; a estimativa precisa ser refeita.
2. A F1 da parte 1 (#179) está em implementação e toca `NodeTypes`, o compilador e os validadores: a F1 desta parte começa depois do merge dela.
3. O desenho da parte 2 define `TimerDefinition` (B2) e `ConditionalDefinition` (B6) e responde o E10, o E11, o E14 e o E20, que esta parte segue: se o mantenedor responder diferente lá, D07, D09, D11 e D15 mudam junto.
4. Rajada depois de uma parada com ciclo curto (D09, opção A).
5. Determinismo: ponto de início novo no workflow sem `getVersion` e história de replay quebra execuções abertas.
6. Corrida entre a mensagem e a criação da execução: depende do `runId` derivado da ocorrência e da reentrega da fila.
7. A migração de execuções com Conversation reservada ou Início de Event Sub-Process armado não foi analisada; precisa entrar na F4 e na F10.
8. Sinal com muitos processos inscritos concentra escrita numa partição de inscrições.
9. A parte 3 só fecha depois das partes 7, 11 e 13 (D20 e D21), e o plano hoje diz que ela depende só da 1: o "Depende de" precisa mudar, sem criar ciclo com a parte 11, que depende da 3.

## 7. O que não foi conferido

- A base é a especificação 2.0 (formal/2011-01-03); a 2.0.2 não foi obtida (P13-06).
- Nenhum teste, build, Gradle, Nx ou `tsc` foi rodado: os estados foram conferidos por leitura e pela comparação das citações.
- As figuras da especificação (inclusive a 10.99): o material tem só o texto.
- Do desenho da parte 2, terminado ao mesmo tempo que este, foram lidas as decisões E09 a E14, E20, E25 e E26, as seções 4.1, 4.3 a 4.5 e as fatias B1 a B6; o restante não foi lido.
- ADRs 0019 e 0041 não foram relidos; 0029 e 0043 só nas passagens citadas.
- A documentação do Camunda 8 foi usada só como referência externa (assinaturas de início por versão e uma instância por chave de correlação).
- Se o `continueAsNew` do workflow de timer e o limite de histórico bastam para ciclos curtos: medir na F2.
- Os papéis padrão do `access` não foram conferidos para a tela de variáveis de ambiente.
- A prova por caso puro de cada um dos 30 requisitos do índice foi julgada por leitura, não por execução.

## Anexo: os 105 requisitos, com estado, citação e fatia

| Requisito | Estado   | Elemento                                                                                             | Citação                                                                                                                                                                                                     | O que falta                                                                                                                                                                                                              | Fatia |
| --------- | -------- | ---------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ | ----- |
| 01:01-108 | atendido | startEvent (None) [sub-classe Descriptive]                                                           | PG/NodeKind.java:10 `START("start", "Início"),`; PG/NodeTypes.java:124 `private static NodeType start() {`                                                                                                  | Nada: manter e cobrir com teste na fatia.                                                                                                                                                                                | F1    |
| 01:01-109 | atendido | startEvent (None) [sub-classe Descriptive]                                                           | PG/NodeKind.java:10 `START("start", "Início"),`; PG/NodeTypes.java:124 `private static NodeType start() {`                                                                                                  | Nada: manter e cobrir com teste na fatia.                                                                                                                                                                                | F1    |
| 01:01-110 | atendido | startEvent (None) [sub-classe Descriptive]                                                           | PG/NodeKind.java:10 `START("start", "Início"),`; PG/NodeTypes.java:124 `private static NodeType start() {`                                                                                                  | Nada: manter e cobrir com teste na fatia.                                                                                                                                                                                | F1    |
| 01:01-114 | parcial  | messageStartEvent [sub-classe Descriptive]                                                           | PG/NodeField.java:23 `TRIGGER_MESSAGE("triggerMessage", FieldType.TEXT, "Mensag...`; RC/domain/model/StartRequest.java:15 `public record StartRequest(WorkspaceId workspace, RunId r...`                    | A tela oferece o gatilho "Por mensagem" e guarda o texto, mas nenhum serviço inicia a execução por mensagem: toda instância nasce de um cartão.                                                                          | F4    |
| 01:01-115 | atendido | messageStartEvent [sub-classe Descriptive]                                                           | PG/NodeField.java:23 `TRIGGER_MESSAGE("triggerMessage", FieldType.TEXT, "Mensag...`; RC/domain/model/StartRequest.java:15 `public record StartRequest(WorkspaceId workspace, RunId r...`                    | Nada: manter e cobrir com teste na fatia.                                                                                                                                                                                | F4    |
| 01:01-116 | atendido | messageStartEvent [sub-classe Descriptive]                                                           | PG/NodeField.java:23 `TRIGGER_MESSAGE("triggerMessage", FieldType.TEXT, "Mensag...`; RC/domain/model/StartRequest.java:15 `public record StartRequest(WorkspaceId workspace, RunId r...`                    | Nada: manter e cobrir com teste na fatia.                                                                                                                                                                                | F4    |
| 01:01-117 | parcial  | messageStartEvent [sub-classe Descriptive]                                                           | PG/NodeField.java:23 `TRIGGER_MESSAGE("triggerMessage", FieldType.TEXT, "Mensag...`; RC/domain/model/StartRequest.java:15 `public record StartRequest(WorkspaceId workspace, RunId r...`                    | Só um texto livre; não há Message, referência, operação nem correlação.                                                                                                                                                  | F4    |
| 01:01-122 | parcial  | timerStartEvent [sub-classe Descriptive]                                                             | PG/NodeTypes.java:127 `fields(TRIGGER, OPTIONAL, SCHEDULE, CONDITIONAL, TRIGGER_...`; RC/domain/model/StartRequest.java:15 `public record StartRequest(WorkspaceId workspace, RunId r...`                   | A tela oferece o gatilho "Por agendamento" e guarda o texto, mas não há agendador que inicie a execução: toda instância nasce de um cartão.                                                                              | F2    |
| 01:01-123 | atendido | timerStartEvent [sub-classe Descriptive]                                                             | PG/NodeTypes.java:127 `fields(TRIGGER, OPTIONAL, SCHEDULE, CONDITIONAL, TRIGGER_...`; RC/domain/model/StartRequest.java:15 `public record StartRequest(WorkspaceId workspace, RunId r...`                   | Nada: manter e cobrir com teste na fatia.                                                                                                                                                                                | F2    |
| 01:01-124 | atendido | timerStartEvent [sub-classe Descriptive]                                                             | PG/NodeTypes.java:127 `fields(TRIGGER, OPTIONAL, SCHEDULE, CONDITIONAL, TRIGGER_...`; RC/domain/model/StartRequest.java:15 `public record StartRequest(WorkspaceId workspace, RunId r...`                   | Nada: manter e cobrir com teste na fatia.                                                                                                                                                                                | F2    |
| 01:01-125 | parcial  | timerStartEvent [sub-classe Descriptive]                                                             | PG/NodeTypes.java:127 `fields(TRIGGER, OPTIONAL, SCHEDULE, CONDITIONAL, TRIGGER_...`; RC/domain/model/StartRequest.java:15 `public record StartRequest(WorkspaceId workspace, RunId r...`                   | O agendamento é texto livre; não há timeDate, timeCycle nem timeDuration.                                                                                                                                                | F2    |
| 01:01-177 | ausente  | signalStartEvent [sub-classe Analytic]                                                               | PG/NodeTypes.java:127 `fields(TRIGGER, OPTIONAL, SCHEDULE, CONDITIONAL, TRIGGER_...`; PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome qu...`                                     | Não há início por sinal: faltam o sinal, o gatilho e a instanciação.                                                                                                                                                     | F3    |
| 01:01-178 | ausente  | signalStartEvent [sub-classe Analytic]                                                               | PG/NodeTypes.java:127 `fields(TRIGGER, OPTIONAL, SCHEDULE, CONDITIONAL, TRIGGER_...`; PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome qu...`                                     | Não há início por sinal: faltam o sinal, o gatilho e a instanciação.                                                                                                                                                     | F3    |
| 01:01-179 | ausente  | signalStartEvent [sub-classe Analytic]                                                               | PG/NodeTypes.java:127 `fields(TRIGGER, OPTIONAL, SCHEDULE, CONDITIONAL, TRIGGER_...`; PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome qu...`                                     | Não há início por sinal: faltam o sinal, o gatilho e a instanciação.                                                                                                                                                     | F3    |
| 01:01-180 | ausente  | signalStartEvent [sub-classe Analytic]                                                               | PG/NodeTypes.java:127 `fields(TRIGGER, OPTIONAL, SCHEDULE, CONDITIONAL, TRIGGER_...`; PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome qu...`                                     | Não há início por sinal: faltam o sinal, o gatilho e a instanciação.                                                                                                                                                     | F3    |
| 01:01-261 | ausente  | conditionalStartEvent [sub-classe Analytic]                                                          | PG/NodeTypes.java:127 `fields(TRIGGER, OPTIONAL, SCHEDULE, CONDITIONAL, TRIGGER_...`; PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome qu...`                                     | Não há início condicional.                                                                                                                                                                                               | F6    |
| 01:01-262 | ausente  | conditionalStartEvent [sub-classe Analytic]                                                          | PG/NodeTypes.java:127 `fields(TRIGGER, OPTIONAL, SCHEDULE, CONDITIONAL, TRIGGER_...`; PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome qu...`                                     | Não há início condicional.                                                                                                                                                                                               | F6    |
| 01:01-263 | ausente  | conditionalStartEvent [sub-classe Analytic]                                                          | PG/NodeTypes.java:127 `fields(TRIGGER, OPTIONAL, SCHEDULE, CONDITIONAL, TRIGGER_...`; PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome qu...`                                     | Não há início condicional.                                                                                                                                                                                               | F6    |
| 01:01-264 | ausente  | conditionalStartEvent [sub-classe Analytic]                                                          | PG/NodeTypes.java:127 `fields(TRIGGER, OPTIONAL, SCHEDULE, CONDITIONAL, TRIGGER_...`; PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome qu...`                                     | Não há início condicional.                                                                                                                                                                                               | F6    |
| 01:01-321 | atendido | startEvent (None) [sub-classe Common Executable]                                                     | PG/NodeKind.java:10 `START("start", "Início"),`; PG/NodeTypes.java:124 `private static NodeType start() {`                                                                                                  | Nada: manter e cobrir com teste na fatia.                                                                                                                                                                                | F1    |
| 01:01-322 | atendido | startEvent (None) [sub-classe Common Executable]                                                     | PG/NodeKind.java:10 `START("start", "Início"),`; PG/NodeTypes.java:124 `private static NodeType start() {`                                                                                                  | Nada: manter e cobrir com teste na fatia.                                                                                                                                                                                | F1    |
| 01:01-323 | atendido | startEvent (None) [sub-classe Common Executable]                                                     | PG/NodeKind.java:10 `START("start", "Início"),`; PG/NodeTypes.java:124 `private static NodeType start() {`                                                                                                  | Nada: manter e cobrir com teste na fatia.                                                                                                                                                                                | F1    |
| 01:01-376 | parcial  | messageStartEvent [sub-classe Common Executable]                                                     | PG/NodeField.java:23 `TRIGGER_MESSAGE("triggerMessage", FieldType.TEXT, "Mensag...`; RC/domain/model/StartRequest.java:15 `public record StartRequest(WorkspaceId workspace, RunId r...`                    | A tela oferece o gatilho "Por mensagem" e guarda o texto, mas nenhum serviço inicia a execução por mensagem: toda instância nasce de um cartão.                                                                          | F4    |
| 01:01-377 | parcial  | messageStartEvent [sub-classe Common Executable]                                                     | PG/NodeField.java:23 `TRIGGER_MESSAGE("triggerMessage", FieldType.TEXT, "Mensag...`; RC/domain/model/StartRequest.java:15 `public record StartRequest(WorkspaceId workspace, RunId r...`                    | O nó tem id, mas o evento de início por mensagem não executa.                                                                                                                                                            | F4    |
| 01:01-378 | parcial  | messageStartEvent [sub-classe Common Executable]                                                     | PG/NodeField.java:23 `TRIGGER_MESSAGE("triggerMessage", FieldType.TEXT, "Mensag...`; RC/domain/model/StartRequest.java:15 `public record StartRequest(WorkspaceId workspace, RunId r...`                    | O nó tem nome, mas o evento de início por mensagem não executa.                                                                                                                                                          | F4    |
| 01:01-379 | parcial  | messageStartEvent [sub-classe Common Executable]                                                     | PG/NodeField.java:23 `TRIGGER_MESSAGE("triggerMessage", FieldType.TEXT, "Mensag...`; RC/domain/model/StartRequest.java:15 `public record StartRequest(WorkspaceId workspace, RunId r...`                    | Só um texto livre; não há Message, referência, operação nem correlação.                                                                                                                                                  | F4    |
| 01:01-380 | ausente  | messageStartEvent [sub-classe Common Executable]                                                     | PG/NodeField.java:23 `TRIGGER_MESSAGE("triggerMessage", FieldType.TEXT, "Mensag...`; RC/domain/model/StartRequest.java:15 `public record StartRequest(WorkspaceId workspace, RunId r...`                    | O início não recebe dado nenhum da mensagem.                                                                                                                                                                             | F4    |
| 01:01-381 | ausente  | messageStartEvent [sub-classe Common Executable]                                                     | PG/NodeField.java:23 `TRIGGER_MESSAGE("triggerMessage", FieldType.TEXT, "Mensag...`; RC/domain/model/StartRequest.java:15 `public record StartRequest(WorkspaceId workspace, RunId r...`                    | Não há associação de saída no início.                                                                                                                                                                                    | F4    |
| 01:01-578 | parcial  | Start Event                                                                                          | PG/NodeKind.java:10 `START("start", "Início"),`; PG/RunCompiler.java:56 `Node start = firstStart(level.graph());`                                                                                           | Indica o começo do processo; há um só início e não há coreografia.                                                                                                                                                       | F1    |
| 01:01-597 | parcial  | Triggers de Start e Intermediate Events                                                              | PG/NodeTypes.java:127 `fields(TRIGGER, OPTIONAL, SCHEDULE, CONDITIONAL, TRIGGER_...`; PG/NodeField.java:50 `EVENT_NAME("eventName", FieldType.TEXT, "Evento aguardado",`                                    | Os gatilhos de início são só texto e não disparam; nos intermediários há mensagem e tempo.                                                                                                                               | F7    |
| 01:01-599 | atendido | Start Event só captura                                                                               | PG/NodeTypes.java:127 `fields(TRIGGER, OPTIONAL, SCHEDULE, CONDITIONAL, TRIGGER_...`; FE/model/conversion.ts:19 `start: ['trigger', 'schedule', 'triggerMessage'],`                                         | Nada: manter e cobrir com teste na fatia.                                                                                                                                                                                | F1    |
| 01:01-625 | ausente  | Event-Based e Parallel Event-Based: instanciação                                                     | PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome qu...`; RC/domain/model/StartRequest.java:15 `public record StartRequest(WorkspaceId workspace, RunId r...`                      | Não há gateway de evento que instancie o processo.                                                                                                                                                                       | F9    |
| 07:07-107 | ausente  | ReceiveTask, instantiate=true                                                                        | PG/NodeField.java:21 `"manual", "message", "schedule"),`; PC/domain/model/GraphValidator.java:136 `issues.add(ValidationIssue.ofNode("multiple-starts", star...`                                            | Não há Receive Task com instantiate; o Início "Por mensagem" é oferecido na tela e não inicia instâncias.                                                                                                                | F5    |
| 07:07-108 | ausente  | ReceiveTask, instantiate=true                                                                        | PG/NodeField.java:21 `"manual", "message", "schedule"),`; PC/domain/model/NodeRules.java:74 `issues.add(ValidationIssue.ofNode("no-input", node.id(),`                                                      | Sem instantiate, não há a regra de exigir true e ausência de Sequence Flow de entrada.                                                                                                                                   | F5    |
| 07:07-110 | ausente  | ReceiveTask, instantiate=true                                                                        | FE/model/block-notation.ts:191 `bpmnName: 'Evento de início por mensagem',`; FE/model/block-notation.ts:18 `export type NotationMarker =`                                                                   | Não há Receive Task instanciadora nem o marcador com aparência de Message Start Event.                                                                                                                                   | F5    |
| 07:07-119 | ausente  | ReceiveTask.instantiate                                                                              | PG/NodeField.java:15 `public enum NodeField {`; PG/NodeTypes.java:187 `return new NodeType(NodeKind.WAIT_EVENT, NodeCategory.EVE...`                                                                        | Não há o atributo instantiate.                                                                                                                                                                                           | F5    |
| 07:07-120 | ausente  | ReceiveTask.instantiate (várias)                                                                     | PC/domain/model/GraphValidator.java:136 `issues.add(ValidationIssue.ofNode("multiple-starts", star...`; PG/NodeField.java:15 `public enum NodeField {`                                                      | Não há instantiate, e o processo aceita um só Início.                                                                                                                                                                    | F5    |
| 07:07-190 | ausente  | Event Sub-Process (ocorrências)                                                                      | PG/NodeTypes.java:272 `return activity(NodeKind.SUBPROCESS, OutputMode.SINGLE,`; PG/NodeTypes.java:276 `CANCEL_PROPAGATION, OPTIONAL, MILESTONE, OPTIONAL),`                                                | Nenhum subprocesso é disparado por evento enquanto o pai está ativo.                                                                                                                                                     | F10   |
| 07:07-191 | ausente  | Event Sub-Process StartEvent (trigger)                                                               | PG/NodeField.java:21 `"manual", "message", "schedule"),`; PG/NodeTypes.java:272 `return activity(NodeKind.SUBPROCESS, OutputMode.SINGLE,`                                                                   | Sem Event Sub-Process, não há a exigência de trigger.                                                                                                                                                                    | F10   |
| 07:07-192 | ausente  | Event Sub-Process StartEvent (tipos de EventDefinition)                                              | PG/NodeField.java:21 `"manual", "message", "schedule"),`                                                                                                                                                    | Nenhum dos tipos de trigger de Event Sub-Process existe.                                                                                                                                                                 | F10   |
| 07:07-193 | ausente  | Event Sub-Process (um único StartEvent)                                                              | PC/domain/model/GraphValidator.java:136 `issues.add(ValidationIssue.ofNode("multiple-starts", star...`; PG/NodeTypes.java:272 `return activity(NodeKind.SUBPROCESS, OutputMode.SINGLE,`                     | Sem Event Sub-Process, não há a regra de um Start Event.                                                                                                                                                                 | F10   |
| 07:07-196 | ausente  | Event Sub-Process (efeito no pai)                                                                    | PG/NodeTypes.java:272 `return activity(NodeKind.SUBPROCESS, OutputMode.SINGLE,`; PG/NodeTypes.java:276 `CANCEL_PROPAGATION, OPTIONAL, MILESTONE, OPTIONAL),`                                                | Não há Start Event interruptivo ou não interruptivo de subprocesso.                                                                                                                                                      | F10   |
| 07:07-238 | ausente  | ReceiveTask, instantiate=true (instanciação)                                                         | PG/NodeField.java:21 `"manual", "message", "schedule"),`; PG/RunSignals.java:55 `if (target.step().kind() != NodeKind.WAIT_EVENT) {`                                                                        | A chegada de mensagem não inicia instância.                                                                                                                                                                              | F5    |
| 08:08-198 | ausente  | ReceiveTask, instantiate=true                                                                        | PG/NodeTypes.java:187 `return new NodeType(NodeKind.WAIT_EVENT, NodeCategory.EVE...`; PG/NodeTypes.java:189 `fields(DESCRIPTION, OPTIONAL, KEY, OPTIONAL, EVENT_NAME, ...`                                  | Falta Receive Task com instantiate true criando nova instância.                                                                                                                                                          | F5    |
| 10:10-033 | atendido | CatchEvent sem EventDefinition (catch None)                                                          | PG/NodeTypes.java:127 `fields(TRIGGER, OPTIONAL, SCHEDULE, CONDITIONAL, TRIGGER_...`; FE/model/block-notation.ts:61 `bpmnName: 'Evento de início',`                                                         | Nada: manter e cobrir com teste na fatia.                                                                                                                                                                                | F1    |
| 10:10-038 | ausente  | CatchEvent.parallelMultiple                                                                          | PG/NodeTypes.java:127 `fields(TRIGGER, OPTIONAL, SCHEDULE, CONDITIONAL, TRIGGER_...`                                                                                                                        | Permitir várias EventDefinitions no evento, com a semântica Multiple/Parallel Multiple, o marcador e a tela.                                                                                                             | F7    |
| 10:10-039 | ausente  | CatchEvent.parallelMultiple=true                                                                     | PG/NodeTypes.java:127 `fields(TRIGGER, OPTIONAL, SCHEDULE, CONDITIONAL, TRIGGER_...`                                                                                                                        | Instanciar o processo só depois de todos os gatilhos do evento Parallel Multiple, com correlação.                                                                                                                        | F7    |
| 10:10-055 | ausente  | StartEvent: opcionalidade por nível                                                                  | PC/domain/model/GraphValidator.java:128 `return List.of(ValidationIssue.ofProcess("missing-start",`                                                                                                         | Hoje o Início é obrigatório em todo processo; permitir nível sem Start Event, instanciando os elementos sem entrada.                                                                                                     | F1    |
| 10:10-057 | atendido | StartEvent: recomendação de uso                                                                      | PC/domain/model/GraphValidator.java:128 `return List.of(ValidationIssue.ofProcess("missing-start",`                                                                                                         | Nada: manter e cobrir com teste na fatia.                                                                                                                                                                                | F1    |
| 10:10-058 | ausente  | StartEvent implícito                                                                                 | PC/domain/model/GraphValidator.java:128 `return List.of(ValidationIssue.ofProcess("missing-start",`                                                                                                         | Não há Start Event implícito; implementar a instanciação sem Início, sem gatilho.                                                                                                                                        | F1    |
| 10:10-059 | atendido | StartEvent exigido quando há EndEvent                                                                | PC/domain/model/GraphValidator.java:128 `return List.of(ValidationIssue.ofProcess("missing-start",`                                                                                                         | Nada: manter e cobrir com teste na fatia.                                                                                                                                                                                | F1    |
| 10:10-060 | ausente  | Flow Objects sem Sequence Flow de entrada                                                            | PC/domain/model/NodeRules.java:73 `if (node.type().input() != InputLimit.NONE && incoming.is...`                                                                                                            | Instanciar, no início do processo, todos os Flow Objects sem Sequence Flow de entrada.                                                                                                                                   | F1    |
| 10:10-064 | ausente  | Vários StartEvent no mesmo nível                                                                     | PC/domain/model/GraphValidator.java:136 `issues.add(ValidationIssue.ofNode("multiple-starts", star...`; PG/RunCompiler.java:73 `if (node.kind() == NodeKind.START) {`                                       | Permitir vários Start Events no mesmo nível, cada um gerando uma instância no seu disparo.                                                                                                                               | F1    |
| 10:10-066 | ausente  | Vários StartEvent: recomendação                                                                      | PC/domain/model/GraphValidator.java:136 `issues.add(ValidationIssue.ofNode("multiple-starts", star...`                                                                                                      | O recurso de vários Start Events não existe; a recomendação de uso parcimonioso vale quando ele existir.                                                                                                                 | F1    |
| 10:10-067 | parcial  | StartEvent: efeito do disparo                                                                        | PG/Interpreter.java:27 `RunPlace start = RunPlace.in(plan, null, plan.startId());`; PG/Interpreter.java:32 `flow.addEffect(new RunEffect.ProcessStarted());`                                                | O disparo manual cria a execução e um token; só há uma saída por Início e gatilhos de mensagem, timer etc. não disparam.                                                                                                 | F1    |
| 10:10-068 | parcial  | StartEvent: contextos de uso                                                                         | PG/RunCompiler.java:56 `Node start = firstStart(level.graph());`; PG/RunSettle.java:74 `RunPlace entry = place.innerStart();`                                                                               | Início vale em processo de topo, subprocesso embutido e processo chamado; não há Event Sub-Process.                                                                                                                      | F10   |
| 10:10-069 | parcial  | StartEvent de Process top-level: tipos admitidos                                                     | PG/NodeField.java:21 `"manual", "message", "schedule"),`; PG/NodeTypes.java:127 `fields(TRIGGER, OPTIONAL, SCHEDULE, CONDITIONAL, TRIGGER_...`                                                              | Só None, Message e Timer são oferecidos e apenas None executa; faltam Conditional, Signal, Multiple, Parallel Multiple e a execução de Message e Timer.                                                                  | F7    |
| 10:10-071 | atendido | StartEvent sem EventDefinition (None), Process top-level                                             | PG/NodeField.java:21 `"manual", "message", "schedule"),`; PG/Interpreter.java:27 `RunPlace start = RunPlace.in(plan, null, plan.startId());`                                                                | Nada: manter e cobrir com teste na fatia.                                                                                                                                                                                | F1    |
| 10:10-073 | parcial  | StartEvent + MessageEventDefinition, Process top-level                                               | PG/NodeField.java:21 `"manual", "message", "schedule"),`; PG/NodeField.java:23 `TRIGGER_MESSAGE("triggerMessage", FieldType.TEXT, "Mensag...`                                                               | O campo "Por mensagem" é oferecido e validado, mas nenhuma mensagem inicia a execução; faltam a Message, a entrada por integração e a instanciação.                                                                      | F4    |
| 10:10-076 | parcial  | StartEvent + TimerEventDefinition, Process top-level                                                 | FE/properties/event-fields.tsx:44 `{ value: 'schedule', label: 'Por agendamento' },`; PG/Schedule.java:25 `return switch (recurrence) {`                                                                    | O agendamento é modelado e validado, mas nada registra o timer: o processo não inicia sozinho.                                                                                                                           | F2    |
| 10:10-078 | ausente  | StartEvent + ConditionalEventDefinition, Process top-level                                           | PG/NodeField.java:21 `"manual", "message", "schedule"),`                                                                                                                                                    | Criar ConditionalEventDefinition com Expression, avaliação contínua no motor, rearme (falso para verdadeiro) e tela.                                                                                                     | F6    |
| 10:10-079 | ausente  | StartEvent + ConditionalEventDefinition: rearme                                                      | PG/NodeField.java:21 `"manual", "message", "schedule"),`                                                                                                                                                    | Criar ConditionalEventDefinition com Expression, avaliação contínua no motor, rearme (falso para verdadeiro) e tela.                                                                                                     | F6    |
| 10:10-080 | ausente  | StartEvent + ConditionalEventDefinition: contexto da condição                                        | PG/NodeField.java:21 `"manual", "message", "schedule"),`                                                                                                                                                    | Criar ConditionalEventDefinition com Expression, avaliação contínua no motor, rearme (falso para verdadeiro) e tela. Validar que a expressão não refere dados nem atributos da instância.                                | F6    |
| 10:10-082 | ausente  | StartEvent + SignalEventDefinition, Process top-level                                                | PG/NodeField.java:21 `"manual", "message", "schedule"),`                                                                                                                                                    | Criar a definição de Signal (broadcast por nome), com lançamento, assinatura, entrega a todos os interessados e tela.                                                                                                    | F3    |
| 10:10-083 | ausente  | StartEvent + SignalEventDefinition: vários Processes                                                 | PG/NodeField.java:21 `"manual", "message", "schedule"),`                                                                                                                                                    | Criar a definição de Signal (broadcast por nome), com lançamento, assinatura, entrega a todos os interessados e tela. Vários processos devem iniciar com o mesmo Signal.                                                 | F3    |
| 10:10-085 | ausente  | StartEvent com várias EventDefinitions (Multiple), parallelMultiple=false, Process top-level         | PG/NodeField.java:21 `"manual", "message", "schedule"),`                                                                                                                                                    | Permitir várias EventDefinitions no evento, com a semântica Multiple/Parallel Multiple, o marcador e a tela.                                                                                                             | F7    |
| 10:10-087 | ausente  | StartEvent com várias EventDefinitions, parallelMultiple=true (Parallel Multiple), Process top-level | PG/NodeField.java:21 `"manual", "message", "schedule"),`                                                                                                                                                    | Permitir várias EventDefinitions no evento, com a semântica Multiple/Parallel Multiple, o marcador e a tela. Todos os gatilhos antes de instanciar.                                                                      | F7    |
| 10:10-125 | parcial  | StartEvent: herança de CatchEvent                                                                    | PG/NodeTypes.java:125 `return new NodeType(NodeKind.START, NodeCategory.EVENTS, ...`; PG/NodeTypes.java:127 `fields(TRIGGER, OPTIONAL, SCHEDULE, CONDITIONAL, TRIGGER_...`                                  | O Início não tem os atributos de CatchEvent (definições, saídas de dados, parallelMultiple) nem isInterrupting.                                                                                                          | F10   |
| 10:10-134 | ausente  | Process sem StartEvent: caminhos paralelos                                                           | PC/domain/model/GraphValidator.java:128 `return List.of(ValidationIssue.ofProcess("missing-start",`; PC/domain/model/NodeRules.java:73 `if (node.type().input() != InputLimit.NONE && incoming.is...`       | Sem Início, abrir um caminho paralelo com token próprio para cada elemento sem entrada.                                                                                                                                  | F1    |
| 10:10-303 | parcial  | Process: instanciação por StartEvent                                                                 | PG/Interpreter.java:27 `RunPlace start = RunPlace.in(plan, null, plan.startId());`; PG/Interpreter.java:32 `flow.addEffect(new RunEffect.ProcessStarted());`                                                | Cada início por coluna, manual ou automação cria uma execução; não há instanciação por evento nem Conversation com correlação.                                                                                           | F4    |
| 10:10-304 | ausente  | Process: StartEvents seguintes com a mesma correlação                                                | RC/domain/model/Trigger.java:8 `COLUMN("column"),`; RC/domain/model/Trigger.java:10 `AUTOMATION("automation");`                                                                                             | Criar CorrelationKey/CorrelationProperty e o roteamento de mensagens por correlação para instâncias.                                                                                                                     | F4    |
| 10:10-306 | ausente  | Instanciação por Event-Based Gateway ou Receive Task                                                 | PC/domain/model/GraphValidator.java:128 `return List.of(ValidationIssue.ofProcess("missing-start",`; PC/domain/model/NodeRules.java:73 `if (node.type().input() != InputLimit.NONE && incoming.is...`       | Permitir instanciar por Event-Based Gateway ou Receive Task sem entrada com instantiate=true.                                                                                                                            | F8    |
| 10:10-309 | ausente  | StartEvent Parallel Multiple para esperar vários eventos                                             | PG/NodeField.java:21 `"manual", "message", "schedule"),`                                                                                                                                                    | Permitir várias EventDefinitions no evento, com a semântica Multiple/Parallel Multiple, o marcador e a tela. Parallel Multiple Start para esperar vários eventos.                                                        | F7    |
| 10:10-310 | ausente  | StartEvents alternativos                                                                             | PC/domain/model/GraphValidator.java:136 `issues.add(ValidationIssue.ofNode("multiple-starts", star...`                                                                                                      | Permitir Start Events alternativos, cada um criando a instância sem esperar o outro.                                                                                                                                     | F1    |
| 10:10-312 | parcial  | StartEvent: token na saída                                                                           | PG/Interpreter.java:27 `RunPlace start = RunPlace.in(plan, null, plan.startId());`; PC/domain/model/ConnectionProblem.java:97 `return Optional.of(OUTPUT_TAKEN);`                                           | O Início cria a ficha e a leva pela única saída; faltam várias saídas e os Start por evento.                                                                                                                             | F1    |
| 10:10-316 | parcial  | StartEvent único: tratamento                                                                         | PG/Interpreter.java:27 `RunPlace start = RunPlace.in(plan, null, plan.startId());`; PG/Interpreter.java:32 `flow.addEffect(new RunEffect.ProcessStarted());`                                                | O início manual cria uma nova instância a cada comando; eventos de mensagem e timer do Início não geram instâncias.                                                                                                      | F2    |
| 11:11-054 | ausente  | StartEvent + várias EventDefinitions (Multiple)                                                      | PG/NodeField.java:21 `"manual", "message", "schedule"),`; PC/domain/model/GraphValidator.java:137 `start.name() + ": o processo deve ter um só Início."));`                                                 | Início com várias definições, disparado por qualquer uma delas.                                                                                                                                                          | F7    |
| 11:11-065 | ausente  | StartEvent + Parallel Multiple                                                                       | PG/NodeField.java:21 `"manual", "message", "schedule"),`; PG/NodeTypes.java:127 `fields(TRIGGER, OPTIONAL, SCHEDULE, CONDITIONAL, TRIGGER_...`                                                              | Início Parallel Multiple: a instância nasce só quando todos os gatilhos ocorrerem, com correlação.                                                                                                                       | F7    |
| 11:11-066 | ausente  | StartEvent.parallelMultiple                                                                          | PG/NodeField.java:21 `"manual", "message", "schedule"),`; PG/NodeTypes.java:127 `fields(TRIGGER, OPTIONAL, SCHEDULE, CONDITIONAL, TRIGGER_...`                                                              | Atributo parallelMultiple (padrão false) no Início, na tela e no motor.                                                                                                                                                  | F7    |
| 11:11-078 | parcial  | TimerEventDefinition.timeCycle (Expression [0..1])                                                   | PG/NodeField.java:22 `SCHEDULE("schedule", FieldType.SCHEDULE, "Agendamento", "...`; PG/NodeField.java:21 `"manual", "message", "schedule"),`                                                               | A única recorrência é a do agendamento do Início (diária, semanal ou mensal), que não é Expression e não é executada; o intermediário e a borda não repetem.                                                             | F2    |
| 11:11-086 | parcial  | StartEvent único                                                                                     | RC/domain/model/Trigger.java:10 `AUTOMATION("automation");`; RC/domain/model/Trigger.java:8 `COLUMN("column"),`                                                                                             | A instância nasce por início manual, coluna do quadro ou automação e segue os fluxos do Início; os gatilhos de evento (mensagem e agendamento) são oferecidos na tela, mas nunca criam instância quando o evento ocorre. | F2    |
| 11:11-087 | ausente  | Process com vários StartEvent                                                                        | PC/domain/model/GraphValidator.java:137 `start.name() + ": o processo deve ter um só Início."));`; PG/RunCompiler.java:56 `Node start = firstStart(level.graph());`                                         | O processo aceita um só Início (a validação recusa o segundo). Permitir vários Início, com as regras de instanciação de cada cenário.                                                                                    | F1    |
| 11:11-088 | ausente  | Exclusive start (vários StartEvent alternativos)                                                     | PC/domain/model/GraphValidator.java:137 `start.name() + ": o processo deve ter um só Início."));`; PG/RunCompiler.java:56 `Node start = firstStart(level.graph());`                                         | O processo aceita um só Início (a validação recusa o segundo). Permitir inícios alternativos, cada ocorrência criando uma instância.                                                                                     | F1    |
| 11:11-089 | ausente  | Exclusive start: dois StartEvent ligados a uma Activity                                              | PC/domain/model/GraphValidator.java:137 `start.name() + ": o processo deve ter um só Início."));`; PG/RunCompiler.java:56 `Node start = firstStart(level.graph());`                                         | O processo aceita um só Início (a validação recusa o segundo). Permitir dois Início ligados à mesma atividade, com uma instância por ocorrência.                                                                         | F1    |
| 11:11-090 | ausente  | Multiple Start Event com várias MessageEventDefinition                                               | PG/NodeField.java:21 `"manual", "message", "schedule"),`; PG/NodeTypes.java:127 `fields(TRIGGER, OPTIONAL, SCHEDULE, CONDITIONAL, TRIGGER_...`                                                              | Início Multiple com várias definições de mensagem, cada ocorrência criando uma instância.                                                                                                                                | F7    |
| 11:11-091 | ausente  | Process iniciado por Event-Based Gateway                                                             | PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome qu...`; PC/domain/model/GraphValidator.java:137 `start.name() + ": o processo deve ter um só Início."));`                        | Gateway baseado em eventos como início do processo (instantiate).                                                                                                                                                        | F8    |
| 11:11-092 | ausente  | Event-Based Gateway como início                                                                      | PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome qu...`; PC/domain/model/GraphValidator.java:137 `start.name() + ": o processo deve ter um só Início."));`                        | O primeiro evento que casar cria a instância e cancela a espera pelos demais.                                                                                                                                            | F8    |
| 11:11-093 | ausente  | Event-Based Gateway sem Sequence Flow de entrada                                                     | PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome qu...`; PC/domain/model/GraphValidator.java:137 `start.name() + ": o processo deve ter um só Início."));`                        | Validação que aceita gateway sem entrada só no início por eventos.                                                                                                                                                       | F8    |
| 11:11-094 | ausente  | Vários grupos de Event-Based Gateway iniciando um Process                                            | PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome qu...`; IC/domain/model/InboundKind.java:4 `* O que uma mensagem de entrada faz no domínio: cria um c...`                        | Vários grupos de gateways de eventos iniciando o processo, com a mesma correlação (Conversation e CorrelationKey).                                                                                                       | F8    |
| 11:11-095 | ausente  | Vários grupos de Event-Based Gateway: instância e roteamento                                         | PG/NodeKind.java:6 `* Os 20 tipos de nó do editor de processos, com o nome qu...`; IC/domain/model/InboundKind.java:4 `* O que uma mensagem de entrada faz no domínio: cria um c...`                        | O primeiro evento cria a instância e os seguintes são roteados a ela pela correlação.                                                                                                                                    | F8    |
| 11:11-096 | ausente  | Event synchronization no início do Process                                                           | PC/domain/model/GraphValidator.java:137 `start.name() + ": o processo deve ter um só Início."));`; PG/NodeTypes.java:127 `fields(TRIGGER, OPTIONAL, SCHEDULE, CONDITIONAL, TRIGGER_...`                     | Sincronização de vários Início disjuntos numa só instância, com a notação da Figura 10.99.                                                                                                                               | F7    |
| 11:11-098 | ausente  | Parallel Start Event                                                                                 | PG/NodeField.java:21 `"manual", "message", "schedule"),`; PG/NodeTypes.java:127 `fields(TRIGGER, OPTIONAL, SCHEDULE, CONDITIONAL, TRIGGER_...`                                                              | Parallel Start Event que agrupa Inícios disjuntos; a instância só nasce quando todos ocorrerem, com correlação.                                                                                                          | F7    |
| 12:12-123 | ausente  | EventBasedGateway no início do Process (variações)                                                   | PC/domain/model/GraphValidator.java:136 `issues.add(ValidationIssue.ofNode("multiple-starts", star...`; PG/Interpreter.java:27 `RunPlace start = RunPlace.in(plan, null, plan.startId());`                  | Criar as variações do Event Gateway para iniciar o processo.                                                                                                                                                             | F8    |
| 12:12-124 | ausente  | EventBasedGateway, instantiate=true                                                                  | PC/domain/model/GraphValidator.java:128 `return List.of(ValidationIssue.ofProcess("missing-start",`; PG/Interpreter.java:27 `RunPlace start = RunPlace.in(plan, null, plan.startId());`                     | Criar o atributo instantiate e instanciar o processo no primeiro evento.                                                                                                                                                 | F8    |
| 12:12-126 | ausente  | EventBasedGateway, instantiate=true: sem entradas                                                    | PC/domain/model/NodeRules.java:73 `if (node.type().input() != InputLimit.NONE && incoming.is...`; PC/domain/model/GraphValidator.java:128 `return List.of(ValidationIssue.ofProcess("missing-start",`       | Permitir Event Gateway instanciador sem entrada e recusar entrada nele.                                                                                                                                                  | F8    |
| 12:12-127 | ausente  | EventBasedGateway, eventGatewayType=Parallel (Parallel Event Gateway)                                | PC/domain/model/GraphValidator.java:136 `issues.add(ValidationIssue.ofNode("multiple-starts", star...`; PG/Interpreter.java:27 `RunPlace start = RunPlace.in(plan, null, plan.startId());`                  | Criar o Parallel Event Gateway: a primeira Message instancia e as demais completam a mesma instância.                                                                                                                    | F9    |
| 12:12-129 | ausente  | EventBasedGateway, eventGatewayType=Parallel exige instantiate=true                                  | PG/NodeKind.java:18 `DECISION("decision", "Decisão exclusiva"),`; PG/NodeKind.java:22 `PARALLEL_SPLIT("parallel-split", "Abertura paralela"),`                                                              | Validar que eventGatewayType=Parallel exige instantiate=true.                                                                                                                                                            | F9    |
| 12:12-130 | ausente  | EventBasedGateway Parallel: demais Events continuam ativos                                           | PG/RunActions.java:255 `flow.removeTokens(item -> item.id().equals(token.id())`; PG/Interpreter.java:27 `RunPlace start = RunPlace.in(plan, null, plan.startId());`                                         | Manter as demais esperas ativas depois da instanciação e só terminar depois de todas dispararem.                                                                                                                         | F9    |
| 12:12-131 | ausente  | EventBasedGateway Parallel: correlação das Messages                                                  | PG/NodeKind.java:18 `DECISION("decision", "Decisão exclusiva"),`; PG/NodeKind.java:22 `PARALLEL_SPLIT("parallel-split", "Abertura paralela"),`                                                              | Declarar e exigir correlação comum às Messages do Parallel Event Gateway.                                                                                                                                                | F9    |
| 12:12-133 | ausente  | EventBasedGateway.instantiate                                                                        | PG/NodeKind.java:61 `return fromValue(value).orElse(TASK);`; PD/DocumentReader.java:96 `if (known && !DocumentPath.isAbsent(entry.getValue())) {`                                                           | Criar o atributo instantiate (padrão false).                                                                                                                                                                             | F8    |
| 12:12-134 | ausente  | EventBasedGateway.eventGatewayType                                                                   | PG/NodeKind.java:61 `return fromValue(value).orElse(TASK);`; PD/DocumentReader.java:96 `if (known && !DocumentPath.isAbsent(entry.getValue())) {`                                                           | Criar o atributo eventGatewayType (Exclusive ou Parallel).                                                                                                                                                               | F9    |
| 12:12-135 | ausente  | EventBasedGateway no início, sem ser destino de SequenceFlow                                         | PC/domain/model/GraphValidator.java:136 `issues.add(ValidationIssue.ofNode("multiple-starts", star...`; PC/domain/model/GraphValidator.java:128 `return List.of(ValidationIssue.ofProcess("missing-start",` | Permitir vários Event Gateways de início sem entrada, junto com Start Events comuns; hoje há um só Início.                                                                                                               | F8    |
| 12:12-138 | ausente  | EventBasedGateway Parallel no início: só gatilhos de Message                                         | PG/NodeKind.java:18 `DECISION("decision", "Decisão exclusiva"),`; PG/NodeKind.java:22 `PARALLEL_SPLIT("parallel-split", "Abertura paralela"),`                                                              | Restringir o Parallel Event Gateway de início a gatilhos de Message.                                                                                                                                                     | F9    |
| 12:12-139 | ausente  | EventBasedGateway Parallel no início: mesma Conversation e correlação                                | PG/NodeKind.java:18 `DECISION("decision", "Decisão exclusiva"),`; PG/NodeKind.java:22 `PARALLEL_SPLIT("parallel-split", "Abertura paralela"),`                                                              | Exigir a mesma Conversation e correlação nos gatilhos do Parallel Event Gateway.                                                                                                                                         | F9    |
| 12:12-140 | ausente  | EventBasedGateway Parallel: Messages seguintes na instância existente                                | PG/RunSignals.java:58 `return RunActions.choose(target, List.of(Ports.RECEIVED),...`; PG/Interpreter.java:27 `RunPlace start = RunPlace.in(plan, null, plan.startId());`                                    | Rotear as Messages seguintes para a instância já ativa em vez de criar outra.                                                                                                                                            | F9    |
