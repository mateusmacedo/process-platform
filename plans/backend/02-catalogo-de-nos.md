# Catálogo dos 18 tipos de nó (base dos passos 02.5, 02.10 e 02.11)

Levantado em 08/12/2026, só leitura. Citações no formato `arquivo:linha`, relativas a `apps/frontend/backoffice/src/`, com `processos/` no lugar de `app/(painel)/processos/` e `shared/process/` como está. "Regras" remete à numeração de `02-regras-de-validacao.md` (no mesmo diretório deste arquivo).

## 1. Onde o tipo é definido hoje

| Lugar                                                                          | O que define                                                                                                                            | Citação                                                                |
| ------------------------------------------------------------------------------ | --------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------- |
| `BlockKind` (18 valores)                                                       | união de tipos do desenho                                                                                                               | `processos/model/blocks.ts:3-21`                                       |
| `SPEC_BY_KIND`                                                                 | rótulo, dica, categoria, limite de entrada (`none`, `one`, `many`) e modo de saída (`none`, `single`, `branches`, `events`, `verdicts`) | `processos/model/blocks.ts:210-355`                                    |
| `BLOCK_SPECS`                                                                  | ordem da biblioteca e `BLOCK_CATEGORIES` (eventos, atividades, desvios, notas)                                                          | `processos/model/blocks.ts:363-390`                                    |
| `PAIRED_SPLIT`, `acceptsExceptions`, `hasStepFields`, `hasRole`, `hasBranches` | pares abertura e junção; quem aceita exceção, campos e papel                                                                            | `processos/model/blocks.ts:411-441`                                    |
| `FIELDS_BY_KIND`                                                               | campos de dados de cada tipo, na ordem do painel                                                                                        | `processos/model/conversion.ts:18-90`                                  |
| `BlockData`                                                                    | o tipo de todos os campos (planos e opcionais)                                                                                          | `processos/model/blocks.ts:93-144`                                     |
| portas                                                                         | ids `in`, `out`, `received`, `expired`, `approved`, `rejected` e o id do ramo; `outputPorts`                                            | `processos/model/ports.ts:10-17`, `89-104`                             |
| dados padrão ao criar o bloco                                                  | ramos "Sim" e "Não", subprocesso Início-Fim, temporizador de 1 hora etc.                                                                | `processos/model/block-factory.ts:77-104`                              |
| `StepKind` (16 valores, sem `exception` e `annotation`)                        | tipo da etapa do roteiro que o motor executa                                                                                            | `shared/process/plan.ts:4-20`                                          |
| lista de tipos aceitos na leitura do roteiro                                   | `STEP_KINDS`                                                                                                                            | `shared/process/plan-parse.ts:32-49`                                   |
| `KIND_DATA`                                                                    | o que cada tipo acrescenta à etapa na compilação                                                                                        | `processos/model/plan-compile.ts:259-278`                              |
| `COMPLETE_KINDS` e `CHOOSE_KINDS`                                              | quem se conclui e quem escolhe saída                                                                                                    | `shared/process/engine-kinds.ts:15-28`                                 |
| `RULE_KINDS`                                                                   | quem decide sozinho pelas condições                                                                                                     | `shared/process/engine-rules.ts:19-22`                                 |
| `CHOICE_KINDS`                                                                 | quem oferece o dado `saida`                                                                                                             | `processos/model/data-catalog.ts:44-49`                                |
| componente do canvas por tipo                                                  | mapa tipo para nó do React Flow                                                                                                         | `processos/nodes/node-types.ts`, `processos/nodes/gateway-node.tsx:14` |
| texto do tipo no quadro                                                        | rótulo de `StepKind`                                                                                                                    | `app/(painel)/quadro/model/step-kind-text.ts:13`                       |
| cor por tipo                                                                   | SCSS                                                                                                                                    | `scss/_custom.scss:378`                                                |
| contrato do mock                                                               | `StepKind` do `ProcessPlan`                                                                                                             | `apps/frontend/backoffice-mock/openapi.yaml:428-448`                   |

Os 18 tipos do plano batem com o `BlockKind`: `start`, `task`, `human-task`, `approval`, `automated-task`, `send-message`, `wait-event`, `timer`, `decision`, `merge`, `inclusive-split`, `inclusive-join`, `parallel-split`, `parallel-join`, `exception`, `subprocess`, `end`, `annotation`.

## 2. Convenções que valem para todos os tipos

- **Campos comuns** (fora de `FIELDS_BY_KIND`, `conversion.ts:14-15`): `label` (título; vazio, vale o rótulo do tipo, `blocks.ts:405-408`) e `laneId` (raia). `description` está em quase todos. `milestone` (marco do quadro: nome que o quadro liga a uma coluna) está em `task`, `human-task`, `approval`, `automated-task`, `send-message`, `wait-event`, `timer`, `subprocess` e `end`.
- **Posição e apresentação**: `position` e `parentId` (só da exceção) ficam no nó; `selected` e medidas nunca são gravados (`draft.ts:11-48`). A proposta (seção 4) separa os metadados de apresentação do grafo.
- **Portas de entrada**: sempre o id `in` (`blocks.ts:206`); o limite é `none` (não aceita), `one` (uma ligação) ou `many` (várias, `input-taken` só para `one`).
- **Portas de saída**: `out` na saída única; o id do ramo em decisões e aberturas; `received` e `expired` na espera por evento; `approved` e `rejected` na aprovação. A ordem das portas é a da tela e é a ordem em que o motor escolhe "a primeira saída" (`ports.ts:89-104`).
- **Chave de dado (`key`)**: nos tipos que produzem dado para os seguintes; sem ela vale a sugerida pelo título (`suggestDataKey`) com sufixo numérico se repetir (`data-catalog.ts:60-74`). Nomes de dado nas expressões: `etapas.<chave>.<dado>` e `entrada.<dado>` (`expression.ts:11-14`).
- **Dados que o motor preenche**: `saida` (nome da saída escolhida) nos tipos de escolha (`decision`, `inclusive-split`, `wait-event`, `approval`) e `parecer` (observação de quem agiu; o editor só o oferece na `approval`, `data-catalog.ts:132-148`); `engine-steps.ts:203` e `269` guardam `note` em qualquer etapa concluída, e `expression.ts:70-79` o expõe como `parecer`.
- **Papel**: o bloco com `role` usa o papel dele; sem papel, o nome da raia (`plan-compile.ts:369`).
- **Marco do quadro**: ao chegar numa etapa com `milestone`, o motor registra no log e grava o último marco da execução (`engine-flow.ts:102-120`).
- **Tempo**: o motor do navegador nunca dispara prazo sozinho. `dueIn`, `deadline`, `duration`, `until` e `timeout` só calculam o prazo (`engine-due.ts:57-82`) para marcar "antes do previsto" e atraso; quem conclui é a pessoa. O interpretador do Temporal vai tratar o prazo vencido como acontecimento (ADR 0039).

## 3. Resumo dos 18 tipos

|   # | Tipo              | Rótulo                       | Categoria  | Entrada | Saídas (ids)                         | Como o motor do navegador o trata                                     |
| --: | ----------------- | ---------------------------- | ---------- | ------- | ------------------------------------ | --------------------------------------------------------------------- |
|   1 | `start`           | Início                       | eventos    | nenhuma | `out`                                | atravessa sozinho pela primeira saída                                 |
|   2 | `task`            | Etapa                        | atividades | uma     | `out`                                | para; a pessoa conclui (`complete`)                                   |
|   3 | `human-task`      | Tarefa humana                | atividades | uma     | `out`                                | para; a pessoa conclui (`complete`)                                   |
|   4 | `approval`        | Aprovação                    | atividades | uma     | `approved`, `rejected`               | para; a pessoa escolhe (`choose`); rejeitar exige parecer             |
|   5 | `automated-task`  | Tarefa automatizada          | atividades | uma     | `out`                                | para; a pessoa conclui, nada executa                                  |
|   6 | `send-message`    | Enviar mensagem              | atividades | uma     | `out`                                | para; a pessoa conclui, nada é enviado                                |
|   7 | `wait-event`      | Aguardar evento              | eventos    | uma     | `received`, `expired` (só com prazo) | para; a pessoa escolhe a saída (`choose`)                             |
|   8 | `timer`           | Temporizador                 | eventos    | uma     | `out`                                | para; a pessoa conclui, antes do prazo vale "antes do previsto"       |
|   9 | `decision`        | Decisão exclusiva            | desvios    | uma     | um por ramo                          | uma saída; sozinho pelas condições se `automatic`                     |
|  10 | `merge`           | Convergência de alternativas | desvios    | várias  | `out`                                | cada chegada atravessa sozinha, sem esperar                           |
|  11 | `inclusive-split` | Decisão inclusiva            | desvios    | uma     | um por ramo                          | uma ou mais saídas; sozinho pelas condições se `automatic`            |
|  12 | `inclusive-join`  | Junção inclusiva             | desvios    | várias  | `out`                                | a ficha espera; dispara quando nenhuma outra ficha do nível a alcança |
|  13 | `parallel-split`  | Abertura paralela            | desvios    | uma     | um por ramo                          | atravessa sozinho por todas as saídas                                 |
|  14 | `parallel-join`   | Sincronização paralela       | desvios    | várias  | `out`                                | igual à junção inclusiva                                              |
|  15 | `exception`       | Evento de exceção            | eventos    | nenhuma | `out` (meaning `exception`)          | não é etapa; vira evento da tarefa a que está presa                   |
|  16 | `subprocess`      | Subprocesso                  | atividades | uma     | `out`                                | entra no canvas interno; sem Início interno vale como tarefa          |
|  17 | `end`             | Fim                          | eventos    | várias  | nenhuma                              | encerra o caminho com um desfecho                                     |
|  18 | `annotation`      | Anotação                     | notas      | nenhuma | nenhuma                              | fora do roteiro (não compila)                                         |

## 4. Detalhe por tipo

Legenda da coluna "Obrigatório": **sim** (a falta é erro e bloqueia a publicação), **aviso** (a falta é aviso, não bloqueia), **cond.** (obrigatório quando a condição vale), **não** (opcional). Tipos de dado: `texto`, `texto longo`, `Duração` (`amount` inteiro de 1 a 999, `unit` em `minutes`, `hours`, `days`, `weeks`), `Agendamento`, `booleano`, `lista de Ramo`, `lista de Campo`, `lista de Mapeamento`. As regras de forma de cada tipo estão na seção 5 de `02-regras-de-validacao.md`.

### 4.1 `start` (Início)

Fontes: `blocks.ts:211`, `conversion.ts:21`, `plan-compile.ts:130-145`, `engine-settle.ts:51-63`, `engine.ts:99`.

- **Portas**: entrada nenhuma; saída `out` (uma). Um por nível (regras 1 e 2).
- **Dados padrão ao criar**: `trigger = manual` (`block-factory.ts:92-93`).

| Campo            | Tipo                                                                                                                                  | Obrigatório                                  | Observação |
| ---------------- | ------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------- | ---------- |
| `trigger`        | `manual`, `message` ou `schedule`                                                                                                     | não (vale `manual`)                          |            |
| `schedule`       | Agendamento (`recurrence` `once`, `daily`, `weekly`, `monthly`; `time` `HH:MM`; `date`, `weekday`, `monthDay` conforme a recorrência) | cond.: `trigger = schedule` (erro, regra 16) |            |
| `triggerMessage` | texto                                                                                                                                 | cond.: `trigger = message` (erro, regra 17)  |            |

- **Semântica**: `startRun` põe uma ficha no Início e atravessa os passos automáticos até uma etapa que espere ação. A etapa leva só `details` de leitura (gatilho, agendamento, mensagem); o motor do navegador só inicia manualmente, e agendamento e mensagem não disparam nada. O interpretador do Temporal precisa decidir quem inicia por agendamento e por mensagem (fora da 02).
- **Regras**: 1, 2, 11, 16, 17.

### 4.2 `task` (Etapa)

Fontes: `blocks.ts:219`, `conversion.ts:22`, `plan-compile.ts:147-149`, `engine-kinds.ts:15-21`, `engine-steps.ts:177-205`.

- **Portas**: entrada uma; saída `out`.

| Campo         | Tipo                     | Obrigatório           | Observação                                                  |
| ------------- | ------------------------ | --------------------- | ----------------------------------------------------------- |
| `description` | texto                    | não                   |                                                             |
| `key`         | texto (formato de chave) | não (vale a sugerida) | regras 34 e 35                                              |
| `milestone`   | texto                    | não                   |                                                             |
| `fields`      | lista de Campo           | não                   | nome obrigatório e único, lista com opções (regras 25 a 27) |

Campo (`StepField`, `shared/process/fields.ts:30-41`): `id`, `label` (texto), `type` (`text`, `long-text`, `number`, `date`, `choice`, `checkbox`), `required` (booleano), `options` (só `choice`), `key` (chave), `initial` (expressão do valor inicial, regra 39).

- **Semântica**: a ficha para. `completeStep` confere os campos (`validateValues`: obrigatórios e formato), registra o histórico com a observação, guarda os valores e a observação (`values`, `note`) e segue pela primeira saída. Sem saída ligada, o caminho termina como um Fim de desfecho "outro" ("Caminho sem continuação", `engine-flow.ts:15-18`).
- **Regras**: 7, 11, 25 a 27, 34 a 39.

### 4.3 `human-task` (Tarefa humana)

Fontes: `blocks.ts:227`, `conversion.ts:23-32`, `plan-compile.ts:151-159`.

- **Portas**: entrada uma; saída `out`. Aceita exceções presas.

| Campo            | Tipo           | Obrigatório                     | Observação                      |
| ---------------- | -------------- | ------------------------------- | ------------------------------- |
| `description`    | texto          | não                             |                                 |
| `key`            | texto          | não                             |                                 |
| `role`           | texto          | aviso (regra 14)                | sem papel, vale a raia do bloco |
| `instructions`   | texto longo    | não                             |                                 |
| `expectedResult` | texto          | não                             |                                 |
| `dueIn`          | Duração        | não (inválida é erro, regra 15) | prazo de atendimento            |
| `milestone`      | texto          | não                             |                                 |
| `fields`         | lista de Campo | não                             |                                 |

- **Semântica**: igual à `task` (`complete`), com `dueIn` somado à chegada para marcar atraso (`engine-due.ts:57-67`). Exceções presas podem interromper a tarefa (4.15).
- **Regras**: 7, 11, 14, 15, 25 a 27, 34 a 39.

### 4.4 `approval` (Aprovação)

Fontes: `blocks.ts:235`, `conversion.ts:33-41`, `ports.ts:71-74`, `plan-compile.ts:161-168`, `engine-steps.ts:232-271`.

- **Portas**: entrada uma; saídas `approved` ("Aprovado") e `rejected` ("Rejeitado"), nessa ordem; a favorável vem primeiro. Aceita exceções presas.

| Campo          | Tipo           | Obrigatório                         | Observação |
| -------------- | -------------- | ----------------------------------- | ---------- |
| `description`  | texto          | não                                 |            |
| `key`          | texto          | não                                 |            |
| `role`         | texto          | aviso (regra 14: "papel aprovador") |            |
| `instructions` | texto longo    | não                                 |            |
| `dueIn`        | Duração        | não                                 |            |
| `milestone`    | texto          | não                                 |            |
| `fields`       | lista de Campo | não                                 |            |

- **Semântica**: `choose` com exatamente uma saída. Rejeitar sem observação é recusado (`NOTE_REQUIRED`, `engine-steps.ts:245-248`). Guarda `saida` (nome da saída), `parecer` (observação) e os campos; o histórico usa o tipo de evento `approval`.
- **Regras**: 7, 10, 14, 15, 25 a 27, 34 a 39.

### 4.5 `automated-task` (Tarefa automatizada)

Fontes: `blocks.ts:243`, `conversion.ts:42-51`, `plan-compile.ts:170-181`.

- **Portas**: entrada uma; saída `out`. Aceita exceções presas.

| Campo         | Tipo           | Obrigatório      | Observação           |
| ------------- | -------------- | ---------------- | -------------------- |
| `description` | texto          | não              |                      |
| `key`         | texto          | não              |                      |
| `system`      | texto          | aviso (regra 14) | sistema que executa  |
| `operation`   | texto          | não              |                      |
| `inputs`      | texto          | não              | descritivo, sem tipo |
| `outputs`     | texto          | não              | descritivo, sem tipo |
| `milestone`   | texto          | não              |                      |
| `fields`      | lista de Campo | não              |                      |

- **Semântica**: `complete` manual. `system`, `operation`, `inputs` e `outputs` viram só `details` de leitura; o navegador não executa nada (o texto do diálogo de simulação diz isso, `simulation-dialog.tsx:113-116`). No servidor, a simulação troca a atividade por resultado controlado (02.11) e a execução real é conector, na 07.
- **Regras**: 7, 11, 14, 25 a 27, 34 a 39.

### 4.6 `send-message` (Enviar mensagem)

Fontes: `blocks.ts:251`, `conversion.ts:52-60`, `plan-compile.ts:183-194`.

- **Portas**: entrada uma; saída `out`.

| Campo         | Tipo                                      | Obrigatório      | Observação         |
| ------------- | ----------------------------------------- | ---------------- | ------------------ |
| `description` | texto                                     | não              |                    |
| `key`         | texto                                     | não              |                    |
| `recipient`   | texto                                     | aviso (regra 14) |                    |
| `channel`     | `email`, `sms`, `messaging-app`, `in-app` | aviso (regra 14) |                    |
| `content`     | texto                                     | não              | conteúdo ou modelo |
| `milestone`   | texto                                     | não              |                    |
| `fields`      | lista de Campo                            | não              |                    |

- **Semântica**: `complete` manual; nada é enviado. `recipient`, `channel` e `content` viram `details`.
- **Regras**: 7, 11, 14, 25 a 27, 34 a 39.

### 4.7 `wait-event` (Aguardar evento)

Fontes: `blocks.ts:259`, `conversion.ts:61`, `ports.ts:56-68`, `plan-compile.ts:196-202`, `engine-kinds.ts:62-74`.

- **Portas**: entrada uma; saída `received` ("Evento recebido") sempre e `expired` ("Prazo expirado") só quando há `deadline`.

| Campo         | Tipo    | Obrigatório      | Observação                     |
| ------------- | ------- | ---------------- | ------------------------------ |
| `description` | texto   | não              |                                |
| `key`         | texto   | não              |                                |
| `eventName`   | texto   | aviso (regra 14) | evento aguardado               |
| `deadline`    | Duração | não              | existir cria a porta `expired` |
| `milestone`   | texto   | não              |                                |

- **Semântica**: `choose` com uma saída. Sem prazo, `expired` não é oferecida (`choicesOf`). O motor não recebe evento nem vence o prazo: a pessoa escolhe `received` ou `expired`, e escolher `expired` antes do prazo registra "antes do previsto" (`engine-steps.ts:253-255`). Guarda `saida`.
- **Regras**: 7, 10, 14, 15, 34, 35.

### 4.8 `timer` (Temporizador)

Fontes: `blocks.ts:267`, `conversion.ts:62`, `plan-compile.ts:204-211`, `engine-due.ts:40-51`.

- **Portas**: entrada uma; saída `out`.
- **Dados padrão ao criar**: `timerMode = duration`, `duration = 1 hour` (`block-factory.ts:96-97`).

| Campo         | Tipo                                            | Obrigatório                             | Observação                                                                                    |
| ------------- | ----------------------------------------------- | --------------------------------------- | --------------------------------------------------------------------------------------------- |
| `description` | texto                                           | não                                     |                                                                                               |
| `timerMode`   | `duration` ou `until`                           | não                                     | o compilador trata tudo que não é `until` como `duration`                                     |
| `duration`    | Duração                                         | cond.: modo `duration` (erro, regra 19) |                                                                                               |
| `until`       | data e hora locais `AAAA-MM-DDTHH:MM`, sem fuso | cond.: modo `until` (erro, regra 18)    | o `Date` lê no fuso de quem executa (`engine-due.ts:48-50`); o backend precisa decidir o fuso |
| `milestone`   | texto                                           | não                                     |                                                                                               |

- **Semântica**: `complete` manual. O prazo é `chegada + duração` ou `until`; concluir antes registra "antes do previsto". Não há `key` nem `fields`.
- **Regras**: 7, 11, 15, 18, 19.

### 4.9 `decision` (Decisão exclusiva)

Fontes: `blocks.ts:275`, `conversion.ts:63`, `block-factory.ts:81-88`, `plan-compile.ts:213-221`, `engine-rules.ts:106-150`.

- **Portas**: entrada uma; uma saída por ramo (id = id do ramo, `meaning` `condition`). Mínimo de dois ramos (regra 12).
- **Dados padrão ao criar**: ramos "Sim" e "Não".

| Campo             | Tipo                                                      | Obrigatório                                                           | Observação                                     |
| ----------------- | --------------------------------------------------------- | --------------------------------------------------------------------- | ---------------------------------------------- |
| `description`     | texto                                                     | não                                                                   |                                                |
| `key`             | texto                                                     | não                                                                   |                                                |
| `automatic`       | booleano                                                  | não                                                                   | decide sozinha pelas condições                 |
| `branches`        | lista de Ramo (`id`, `label`, `condition`, `description`) | sim, ao menos 2 (regra 12); nome obrigatório e único (regras 22 e 23) | `condition` é expressão CEL                    |
| `defaultBranchId` | id de ramo                                                | não (aviso se `automatic` sem padrão, regra 42)                       | o ramo padrão não pode ter condição (regra 24) |

- **Semântica**: `choose` com exatamente uma saída. Com `automatic = true` e o motor de expressão disponível, `decideByRule` avalia as condições dos ramos não padrão na ordem do desenho e segue pela primeira atendida; sem nenhuma, pelo ramo padrão; sem padrão (ou com condição que não calcula), a ficha para e a escolha fica com uma pessoa, com o motivo no histórico ("Nenhuma condição foi atendida. A escolha ficou com uma pessoa."). Guarda `saida`. É o caso "regra que não decide" do 02.11 (ADR 0019).
- **Regras**: 7, 9, 12, 22 a 24, 34, 35, 40 a 42.

### 4.10 `merge` (Convergência de alternativas)

Fontes: `blocks.ts:283`, `conversion.ts:64`, `plan-compile.ts:271`.

- **Portas**: entrada várias; saída `out`.

| Campo         | Tipo  | Obrigatório | Observação |
| ------------- | ----- | ----------- | ---------- |
| `description` | texto | não         |            |

- **Semântica**: não é junção (`isJoin` só vale para as duas junções): cada ficha que chega atravessa sozinha pela primeira saída, sem esperar as outras (`engine-settle.ts:51-63`). Exige pelo menos duas entradas (regra 8).
- **Regras**: 7, 8, 11.

### 4.11 `inclusive-split` (Decisão inclusiva)

Fontes: `blocks.ts:291`, `conversion.ts:65-71`, `plan-compile.ts:272`, `engine-kinds.ts:76-79`.

- **Portas**: entrada uma; uma saída por ramo.
- **Dados padrão ao criar**: ramos "Caminho 1" e "Caminho 2" (`block-factory.ts:89-91`).
- **Campos**: os mesmos da `decision` (`description`, `key`, `automatic`, `branches`, `defaultBranchId`).
- **Semântica**: `choose` com uma ou mais saídas (`allowsManyChoices`); sem nenhuma, recusa (`SOME_EXIT_NEEDED`). Automática: segue por **todas** as condições atendidas; sem nenhuma, pelo padrão; senão, a pessoa. Cada saída escolhida vira uma ficha.
- **Par**: a `inclusive-join` aponta esta abertura por `pairId` (4.12).
- **Regras**: 7, 9, 12, 22 a 24, 34, 35, 40 a 42; ramos: 31 a 33 (quando há junção).

### 4.12 `inclusive-join` (Junção inclusiva)

Fontes: `blocks.ts:299`, `conversion.ts:72`, `engine-joins.ts:47-68`, `engine-settle.ts:80-82` e `149-156`.

- **Portas**: entrada várias; saída `out`.

| Campo         | Tipo                    | Obrigatório                | Observação                        |
| ------------- | ----------------------- | -------------------------- | --------------------------------- |
| `description` | texto                   | não                        |                                   |
| `pairId`      | id da `inclusive-split` | sim (erro, regras 28 a 30) | só a validação lê; o motor ignora |

- **Semântica**: a ficha que chega fica em espera (`waiting`). A junção dispara quando **nenhuma outra ficha do mesmo nível consegue alcançá-la** (`blockersOf`, `canReach`); as fichas em espera viram uma e seguem pela primeira saída. Se as únicas "bloqueadoras" são fichas esperando em outras junções, dispara a de espera mais antiga para desfazer o impasse. O motor não usa `pairId`: ele usa alcance no grafo, então um laço de volta ou um caminho que nunca chega mudam o comportamento. O interpretador Java precisa repetir essa regra (ADR 0039) ou trocá-la por uma que use o par.
- **Regras**: 7, 8, 11, 28 a 30.

### 4.13 `parallel-split` (Abertura paralela)

Fontes: `blocks.ts:307`, `conversion.ts:73`, `plan-compile.ts:274`, `engine-settle.ts:51-63`.

- **Portas**: entrada uma; uma saída por ramo (`meaning` `parallel`).
- **Dados padrão ao criar**: "Caminho 1" e "Caminho 2".

| Campo         | Tipo                                         | Obrigatório                               | Observação                                                    |
| ------------- | -------------------------------------------- | ----------------------------------------- | ------------------------------------------------------------- |
| `description` | texto                                        | não                                       |                                                               |
| `branches`    | lista de Ramo (`id`, `label`, `description`) | sim, ao menos 2; nome obrigatório e único | não tem `condition`, `automatic`, `defaultBranchId` nem `key` |

- **Semântica**: atravessa sozinha, saindo por **todas** as saídas ao mesmo tempo (uma ficha por ramo).
- **Regras**: 7, 9, 12, 22, 23; ramos 31 a 33 (quando há sincronização). Regra nova do Java: salto entre ramos (regras, seção 1, nota após a tabela).

### 4.14 `parallel-join` (Sincronização paralela)

Fontes: `blocks.ts:315`, `conversion.ts:74`.

- **Portas**: entrada várias; saída `out`.
- **Campos**: `description` (não) e `pairId` (sim, id da `parallel-split`).
- **Semântica**: idêntica à `inclusive-join` (4.12); o motor trata as duas junções com a mesma regra (`isJoin`, `engine-kinds.ts:58-60`).
- **Regras**: 7, 8, 11, 28 a 30.

### 4.15 `exception` (Evento de exceção)

Fontes: `blocks.ts:323`, `conversion.ts:75`, `ports.ts:41-44` e `76-86`, `plan-compile.ts:329-352`, `engine-steps.ts:278-304`.

- **Portas**: entrada nenhuma; saída `out` com `meaning = exception` e rótulo "Erro técnico" ou "Tempo esgotado" conforme o gatilho. O nó é preso (`parentId`) a uma `human-task`, `approval`, `automated-task` ou `subprocess` (regra 13).
- **Dados padrão ao criar**: `exceptionTrigger = error`, `interrupting = true`.

| Campo              | Tipo                 | Obrigatório                               | Observação                                              |
| ------------------ | -------------------- | ----------------------------------------- | ------------------------------------------------------- |
| `exceptionTrigger` | `error` ou `timeout` | não (vale `error`)                        |                                                         |
| `timeout`          | Duração              | cond.: gatilho `timeout` (erro, regra 20) |                                                         |
| `interrupting`     | booleano             | não (vale `true`)                         | `false` abre um caminho a mais sem encerrar a atividade |

- **Semântica**: não vira etapa; vira `PlanEvent` (`id`, `label`, `trigger`, `interrupting`, `timeout`, `to`) na etapa a que está presa. `raiseEvent` aciona a exceção enquanto a etapa está ativa (ou, no subprocesso, pela ficha de escopo): se interrompe, consome a ficha (e as de dentro do subprocesso) e segue pelo destino; se não, deixa a ficha onde está e abre um caminho a mais. O gatilho `timeout` só calcula o prazo (`engine-due.ts:76-82`); quem aciona é a pessoa. Ficha em espera numa junção não recebe exceção.
- **Regras**: 11, 13, 15 (`timeout`), 20.

### 4.16 `subprocess` (Subprocesso)

Fontes: `blocks.ts:331`, `conversion.ts:76-87`, `plan-compile.ts:223-238`, `engine-kinds.ts:30-55`, `engine-rules.ts:205-256`, `engine-settle.ts:66-141`, `processos/model/subprocess-call.ts`.

- **Portas**: entrada uma; saída `out`. Aceita exceções presas.
- **Dados padrão ao criar**: canvas interno com Início ligado a Fim (`block-factory.ts:42-71`).

| Campo         | Tipo                                            | Obrigatório                                                           | Observação                                                                                                                      |
| ------------- | ----------------------------------------------- | --------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------- |
| `description` | texto                                           | não                                                                   |                                                                                                                                 |
| `key`         | texto                                           | não                                                                   |                                                                                                                                 |
| `goal`        | texto                                           | não                                                                   | só leitura (`details`)                                                                                                          |
| `inputs`      | texto                                           | não                                                                   | descritivo; só leitura                                                                                                          |
| `outputs`     | texto                                           | não                                                                   | descritivo; só leitura                                                                                                          |
| `dataInputs`  | lista de Mapeamento (`id`, `key`, `expression`) | não (cada item: chave válida e única, expressão preenchida, regra 43) | lidas com os dados do nível de fora ao começar                                                                                  |
| `dataOutputs` | lista de Mapeamento                             | não (regra 44)                                                        | calculadas com os dados de dentro ao terminar                                                                                   |
| `process`     | grafo interno (`nodes`, `edges`)                | não, mas o canvas interno é validado como um nível (regra 6)          |                                                                                                                                 |
| `called`      | referência `definitionId`, `name`, `version`    | não                                                                   | chama versão publicada; o desenho dela é copiado em `process` (`subprocess-call.ts:48-84`, no máximo 5 níveis); não é compilado |
| `milestone`   | texto                                           | não                                                                   |                                                                                                                                 |

- **Semântica**: com canvas interno que tenha Início, a chegada calcula `dataInputs`, limpa o que uma passagem anterior deixou dentro, põe uma ficha de escopo (`scope`) e abre o Início interno. Enquanto houver ficha dentro, o subprocesso está em andamento. Sem ficha interna, `leaveScope` calcula `dataOutputs` com os dados de dentro e segue pela primeira saída. Sem Início interno, vale como tarefa simples (`complete`). Em expressões, dentro do subprocesso `entrada.<dado>` lê as entradas declaradas, e `etapas.<chave>` lê só os blocos do mesmo nível (`engine-rules.ts:54-61`). Um `end` dentro do canvas interno encerra o caminho, não a execução.
- **Regras**: 6, 7, 11, 34, 35, 43, 44; recusas do `callPatch` na seção 4 de `02-regras-de-validacao.md`.

### 4.17 `end` (Fim)

Fontes: `blocks.ts:339`, `conversion.ts:88`, `plan-compile.ts:240-249`, `engine-settle.ts:36-40` e `70-73`, `engine-flow.ts:167-180`.

- **Portas**: entrada várias; saída nenhuma.
- **Dados padrão ao criar**: `outcome = completed`.

| Campo          | Tipo                                                     | Obrigatório                               | Observação                      |
| -------------- | -------------------------------------------------------- | ----------------------------------------- | ------------------------------- |
| `outcome`      | `completed`, `rejected`, `cancelled`, `expired`, `other` | aviso (regra 14)                          | sem ele o motor usa "Concluído" |
| `outcomeLabel` | texto                                                    | cond.: `outcome = other` (erro, regra 21) | nome do desfecho                |
| `milestone`    | texto                                                    | não                                       |                                 |

- **Semântica**: a chegada encerra o caminho e registra o desfecho; na raiz, o desfecho vira o da execução. A execução termina quando não sobra ficha. Saída sem destino (ou com destino que não é etapa) também termina o caminho, com desfecho "Caminho sem continuação" (`other`).
- **Regras**: 7, 14, 21.

### 4.18 `annotation` (Anotação)

Fontes: `blocks.ts:347`, `conversion.ts:89`, `validation.ts:133`.

- **Portas**: nenhuma de entrada nem de saída.
- **Campos**: nenhum além de `label` e a posição.
- **Semântica**: nota livre; o compilador a deixa fora do roteiro (`plan-compile.ts:39-44`) e a validação a ignora. Não entra no interpretador.
- **Regras**: nenhuma.

## 5. O que o interpretador e o catálogo (02.10) precisam decidir a partir daqui

1. **Campo `milestone`** existe em 9 tipos e liga o grafo ao quadro; o catálogo de nós precisa dizer em quais tipos ele vale (ADR 0030 trata do quadro).
2. **Quem inicia** (`schedule` e `message`) e **quem vence o prazo** (`wait-event`, `timer`, `exception` por tempo, `dueIn`): hoje é a pessoa; no Temporal é acontecimento do interpretador (ADR 0039). A simulação do 02.11 precisa dizer como trata o tempo (o pedido traz o resultado).
3. **Junções** hoje usam alcance no grafo, não o `pairId`; escolher uma das duas regras e usar a mesma no interpretador e na validação (`validation-pairs.ts` confere só o caminho de cada ramo até a junção).
4. **Fuso** de `until` e de `schedule.time` (hoje, o do navegador).
5. **Atividades** (`automated-task`, `send-message`): na simulação viram "resultado controlado"; os campos `inputs`, `outputs`, `system`, `operation`, `recipient`, `channel` e `content` são texto livre hoje, sem esquema.
6. **`exception`** não é nó do roteiro: o grafo da API pode manter o nó (como o editor desenha) ou guardar a exceção na tarefa; o contrato do grafo (02.5) escolhe.
7. **`subprocess` por cópia**: `process` carrega o desenho congelado e `called` só a referência; o interpretador lê o canvas interno do próprio grafo.
8. **`annotation`** e `position` são apresentação: ficam fora do hash da versão se a decisão for separar os metadados (proposta, seção 4).
