# Parte 8 (#163): conferência das tarefas na main

Commit conferido: `8adf06af9`. Levantamento: `b1bde5205`. Data: 24/12/2026. Só leitura: nada foi executado, editado ou publicado.

Arquivo completo, por requisito: `(scratchpad da sessão)/conferencia-08/conferencia.json`.

## Contagem por estado

| Estado   | Levantamento | Conferido |
| -------- | ------------ | --------- |
| ausente  | 31           | 32        |
| parcial  | 46           | 45        |
| atendido | 26           | 26        |
| total    | 103          | 103       |

| Tipo      | ausente | parcial | atendido |
| --------- | ------- | ------- | -------- |
| elemento  | 3       | 9       | 9        |
| atributo  | 12      | 19      | 12       |
| regra     | 3       | 5       | 0        |
| semantica | 14      | 12      | 5        |

- O conjunto de ids do JSON é igual ao da lista: 103 e 103, sem falta, sobra ou repetição (`confere_ids.py`).
- Citações do JSON conferidas pelo `check_citations.py`: 360, 0 não batem.
- Citações do levantamento para estes 103 requisitos, refeitas na main de hoje: 318, 0 não batem.
- Entre `b1bde5205` e `8adf06af9`, nenhum arquivo Java ou Go de produção mudou. No painel mudaram só a disposição automática e a comparação de texto da busca, e entrou a suíte de conformidade.
- A suíte tem caso para 5 requisitos da parte (07:07-091, 231, 232, 234 e 08:08-199): `packages/process-graph/src/test/java/dev/processplatform/process/graph/conformance/TaskCases.java:36`, `packages/process-graph/src/test/java/dev/processplatform/process/graph/conformance/TaskCases.java:48`. Os testes não foram rodados.

## O que mudou desde o levantamento

Nenhuma mudança vem de código novo. Vêm da releitura.

| Requisito                                     | Antes   | Depois                      | Motivo                                                                                                                                                                                                                                                                                         | Citação                                                                                                                                                                                                                                                                                                     |
| --------------------------------------------- | ------- | --------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 08:08-203 (Abstract Task conclui na ativação) | parcial | ausente                     | É o mesmo requisito e a mesma falta de 07:07-243 (linha 20041), que está como ausente. A Etapa sempre espera uma pessoa.                                                                                                                                                                       | `process-graph:model/RunStep.java:50`, `process-graph:model/RunStep.java:131`                                                                                                                                                                                                                               |
| 01:01-352 (borda em Service Task)             | parcial | parcial, falta corrigida    | O levantamento diz que o erro é acionado à mão. Na semântica atual a tarefa automatizada não abre tarefa, então ninguém envia `raise`; o tempo limite não é armado e a resolução de incidente só repete, pula ou confirma. A borda não dispara na execução, embora dê para desenhar e simular. | `process-graph:model/Semantics.java:27`, `run-worker:InterpreterWorkflow.java:1486`, `run-worker:Decisions.java:39`, `run-worker:InterpreterWorkflow.java:734`, `run-worker:Incidents.java:215`, `apps/backend/process/src/main/java/dev/processplatform/process/adapters/in/rest/SimulationReader.java:73` |
| 08:08-193 (fault do serviço)                  | parcial | parcial, mesma consequência | A borda de erro da tarefa automatizada é desenhável e não dispara.                                                                                                                                                                                                                             | `run-worker:InterpreterWorkflow.java:1614`, `run-worker:InterpreterWorkflow.java:1644`                                                                                                                                                                                                                      |
| 01:01-153 (sendTask)                          | parcial | parcial, falta precisada    | Os canais sem atividade só aparecem quando o bloco está sem atividade escolhida. O envelope é o mesmo nos dois marcadores, e a especificação pede o preenchido no Send Task (linhas 7868 a 7870).                                                                                              | `painel:processos/properties/block-fields.tsx:74`, `painel:processos/block-symbol.tsx:14`, `painel:processos/block-symbol.tsx:15`                                                                                                                                                                           |
| 07:07-027 (atributos de instância)            | ausente | ausente, falta precisada    | A Table 10.4 só tem `state`; `actualOwner` e `taskPriority` são da User Task (Table 10.14). A etapa concluída já expõe `saida` e `parecer`, que não são atributos de instância.                                                                                                                | `packages/process-cel/src/main/java/dev/processplatform/process/cel/CelExpressionEngine.java:79`, `process-graph:model/DataKeys.java:20`                                                                                                                                                                    |

## Pontos que a lista marca como "pede decisão" (9)

- **07:07-088** `ServiceTask.implementation`: A tabela dá o padrão ##webService e a lista de valores válidos ##WebService (o XSD usa ##WebService); recomenda-se a grafia do XSD e aceitar as duas na importação.
- **07:07-103** `SendTask.implementation`: Padrão escrito ##webService contra o valor válido ##WebService; mesma decisão de 07-088.
- **07:07-122** `ReceiveTask.implementation`: Padrão escrito ##webService contra o valor válido ##WebService; mesma decisão de 07-088.
- **07:07-143** `ManualTask (não gerenciada)`: 07-143 diz que o motor não rastreia início nem conclusão; 07-240 diz que a tarefa é distribuída e concluída (modelo conceitual); a definição de 24/12 pede que tudo funcione: decidir se a Manual Task atravessa o fluxo sem acompanhar ou pede confirmação.
- **07:07-144** `ManualTask (texto sobre atributos, redação literal)`: Erro editorial: "The User Task" no texto da Manual Task; a Manual Task não ganha atributos além dos de Activity (conferir com 07-149).
- **07:07-240** `ManualTask (execução)`: A especificação chama o modelo de conceitual (nunca executado por TI), e a definição de 24/12 pede que tudo funcione; conflito também com 07-143 (motor não rastreia início nem fim).
- **07:07-243** `Task (Abstract Task, execução)`: A especificação chama a Abstract Task de conceitual (conclui na ativação, nunca executada por TI); mudar a Etapa atual contraria o uso de pessoas: decidir se a Etapa vira Abstract Task que atravessa ou permanece como atividade de pessoa.
- **08:08-200** `ManualTask`: O texto diz que a Manual Task é modelo conceitual, nunca executado por sistema de TI, e o mantenedor exige que nada seja conceitual; falta decidir como ela executa.
- **08:08-203** `Task abstrata (sem especialização)`: O texto chama a tarefa abstrata de modelo conceitual, nunca executado, e o mantenedor exige que nada seja conceitual; falta decidir se a Etapa passa a concluir sozinha ou continua esperando uma pessoa.

Conferido no texto: o XSD dentro da especificação usa `##WebService` como padrão de `receiveTask`, `sendTask` e `serviceTask` (linhas 9542 a 9620), e as tabelas escrevem `##webService` (linhas 7844, 7905 e 7967). Para a User Task e a Business Rule Task o padrão é `##unspecified` (linhas 8035 e 8136).

## Pontos novos que a conferência encontrou

1. **Borda em tarefa automatizada não dispara** (01:01-352 e 08:08-193). Depende da parte 2 (eventos de borda, #157).
2. **Par com estados diferentes**: 07:07-231 e 07:07-232 (atendidos) dizem o mesmo que 08:08-192 (parcial), nas linhas 20019 a 20022; 07:07-234 (atendido) diz o mesmo que 08:08-194 (parcial), nas linhas 20024 e 20025. A decidir: a atividade do catálogo vale como Operation e Message, ou os quatro ficam parciais. Mantive os estados do levantamento.
3. **Critério de "parcial" no Receive Task**: 01:01-156, 157, 158 e 07:07-104 estão como parciais porque o Aguardar evento espera a mensagem; 07:07-111 e 07:07-122 estão como ausentes. O painel declara o Aguardar evento como evento intermediário exato (`painel:processos/model/block-notation.ts:67`), e não há elemento `receiveTask`. Mantive os estados do levantamento.
4. **Dependências além da parte 1**: o plano diz que a parte 8 depende só da parte 1 (`plans/backend/13-catalogo-de-nos-bpmn.md:58`). Há requisitos da lista que também tocam as partes 2 (borda), 9 (recursos), 10 (laço e multi-instância), 14 (dados), 15 (instâncias) e 18 (coreografia). O campo `dependsOn` do JSON diz quais. As partes 1 e 2 são da trilha da sessão jarvis.

## Perguntas em aberto que tocam a parte

Texto de `perguntas-em-aberto.md`. "Parcial" é a marca do arquivo; a resposta parcial copiada no JSON é do levantamento e não foi reconferida.

### Da parte

- **tarefas-lacos-recursos#10** (sem resposta): A Message de uma SendTask precisa ser correlacionada com a de uma ReceiveTask ou evento de captura, e por qual chave? Requisitos: 07:07-090, 07:07-094, 07:07-104, 07:07-235, 08:08-194, 08:08-195.
- **tarefas-lacos-recursos#11** (sem resposta): O que a Operation de uma SendTask determina em relação à messageRef quando as duas estão presentes? Requisitos: 07:07-094, 07:07-234, 08:08-194, 09:09-095.
- **subprocessos-chamadas-transacoes#47** (sem resposta): Quais linguagens de script a especificação exige? Requisitos: 07:07-132, 07:07-136, 07:07-137, 07:07-242, 08:08-202.
- **10-419** (parcial): SendTask e IntermediateThrowEvent com MessageEventDefinition têm a mesma semântica de execução? Onde diferem? Requisitos: 01:01-153, 07:07-090, 07:07-234.
- **10-459** (parcial): O que acontece com o efeito externo já iniciado quando um evento interruptivo cancela uma ServiceTask? Requisitos: 08:08-193, 01:01-352.
- **10-460** (parcial): SendTask admite evento de borda de erro, tempo e mensagem? Requisitos: 01:01-153, 07:07-090.
- **10-465** (parcial): Que eventos de borda a especificação admite em ManualTask? Requisitos: 07:07-125, 07:07-141, 07:07-143, 07:07-240, 08:08-200.
- **10-466** (parcial): Que eventos de borda a especificação admite em ReceiveTask? Requisitos: 07:07-104, 07:07-235, 08:08-195.
- **10-467** (parcial): Que eventos de borda a especificação admite em ScriptTask? Requisitos: 07:07-132, 07:07-242, 08:08-202.
- **10-468** (parcial): Que eventos de borda a especificação admite em BusinessRuleTask? Requisitos: 07:07-127, 07:07-241, 08:08-201.
- **07-245** (parcial): Que ciclo de vida a especificação exige de uma UserTask além de criar, atribuir e concluir (assumir, delegar, suspender)? Requisitos: 08:08-199, 01:01-332, 07:07-028.
- **07-251** (parcial): Como a especificação liga os errorRef de uma Operation ao fluxo de erro da tarefa? Requisitos: 08:08-193, 01:01-347.
- **07-254** (parcial): O que distingue a ReceiveTask de um evento intermediário de captura de mensagem? Requisitos: 01:01-156, 07:07-104, 07:07-105, 07:07-235.
- **07-258** (parcial): Quais scriptFormat precisam ser suportados e o que o script pode ler e escrever? Requisitos: 07:07-136, 07:07-137, 09:09-103.
- **07-272** (parcial): ioSpecification é obrigatória para quais tarefas, e como associações com transformação e atribuição são avaliadas? Requisitos: 01:01-338, 01:01-348, 09:09-093, 09:09-094, 09:09-095, 09:09-098.

### Vizinhas (a parte dona é outra)

- **gateways-fluxos#21** (sem resposta) [parte 7 (gateways)]: A especificação trata o par gateway por eventos + captura de mensagem + captura de timer como equivalente a uma tarefa de recepção com evento de borda de timer? Requisitos: 07:07-104, 08:08-195.
- **subprocessos-chamadas-transacoes#45** (sem resposta) [parte 12 (chamada e globais)]: O que implementation e renderings determinam na execução de uma GlobalUserTask? Requisitos: 01:01-335, 01:01-336.
- **tarefas-lacos-recursos#42** (sem resposta) [partes 9 e 10]: Cada instância de uma UserTask multi-instância pode ter responsável e prazo próprios? Requisitos: 01:01-341, 01:01-337.
- **tarefas-lacos-recursos#43** (sem resposta) [parte 10 (multi-instância)]: Como erros de uma instância de ServiceTask multi-instância afetam as demais? Requisitos: 01:01-351.
- **tarefas-lacos-recursos#48** (sem resposta) [parte 9 (recursos)]: O name de um ResourceRole tem efeito de execução ou é só rótulo? Requisitos: 01:01-337.
- **tarefas-lacos-recursos#50** (sem resposta) [parte 9 (recursos)]: Um HumanPerformer precisa assumir a tarefa ou já é o dono dela? Requisitos: 01:01-337.
- **10-431** (parcial) [parte 2 (borda)]: A mensagem interrompe a atividade em qualquer estado dela (inclusive atividade automática em andamento)? Requisitos: 08:08-193, 01:01-352.
- **08-304** (parcial) [parte 12 (chamada e globais)]: O que uma GlobalBusinessRuleTask devolve à CallActivity? Requisitos: 07:07-127.
- **07-261** (parcial) [parte 6 (fluxos)]: O default de uma Activity só vale quando há fluxos condicionais saindo dela? O que ocorre sem nenhuma condição verdadeira? Requisitos: 07:07-077.
- **07-262** (parcial) [partes 6 e 10]: Como startQuantity>1 se combina com vários fluxos de entrada e com laço ou multi-instância? Requisitos: 07:07-209.
- **07-263** (parcial) [partes 6 e 10]: O que acontece a jusante com as várias fichas de completionQuantity>1? Requisitos: 07:07-003.
- **07-265** (parcial) [parte 9 (recursos)]: resourceRef pode apontar para algo além de papel ou pessoa (grupo, sistema, equipamento)? Requisitos: 01:01-337.
- **07-268** (parcial) [parte 9 (recursos)]: Que diferença de execução há entre Performer, HumanPerformer e PotentialOwner? Requisitos: 01:01-337.
- **07-270** (parcial) [parte 9 (recursos)]: Com vários ResourceRole, a candidatura é a união deles? Há precedência? Requisitos: 01:01-337.
- **07-271** (parcial) [parte 9 (recursos)]: Que papel um recurso tem em atividade automática? Requisitos: 07:07-083.
- **08-331** (parcial) [parte 9 (recursos)]: Recursos do nível do processo são herdados pelas atividades? Requisitos: 01:01-337.
- **07-273** (parcial) [parte 14 (dados)]: A saída precisa poder ser associada a um DataObject do processo? Requisitos: 01:01-340, 01:01-350.

## O que a plataforma tem hoje para a parte

### Catálogo

- 20 tipos de nó; os de atividade são Etapa, Tarefa humana, Aprovação, Tarefa automatizada, Enviar mensagem, Para cada e Subprocesso: `process-graph:model/NodeKind.java:9`, `process-graph:model/NodeKind.java:11`, `process-graph:model/NodeKind.java:12`, `process-graph:model/NodeKind.java:14`, `process-graph:model/NodeKind.java:15`, `process-graph:model/NodeKind.java:29`.
- Campos por tipo: `process-graph:model/NodeTypes.java:134`, `process-graph:model/NodeTypes.java:141`, `process-graph:model/NodeTypes.java:168`, `process-graph:model/NodeTypes.java:178`.
- Espera de mensagem como evento intermediário: `process-graph:model/NodeTypes.java:187`, `process-graph:model/NodeTypes.java:189`.
- Atividades do catálogo: só `http.request` (request) e `email.send` (message): `packages/contracts/activities/http.request.v1.json:6`, `packages/contracts/activities/email.send.v1.json:6`, `process-graph:model/ActivityCategory.java:11`, `process-graph:model/ActivityCategory.java:12`. O esquema não declara erros.
- Não há Manual, Script, Business Rule nem Receive Task, nem `implementation`, Operation, ioSpecification, rendering ou ResourceRole: busca em 2.835 arquivos de fonte, 0 ocorrências.

### Validação

- Bloco de atividade: atividade conhecida, categoria no envio, conexão e expressão nos campos obrigatórios: `process-graph:model/ActivityRules.java:148`, `process-graph:model/ActivityRules.java:104`.
- Borda só em tarefa humana, aprovação, automatizada e subprocesso: `process-core:NodeRules.java:150`. Etapa, Enviar mensagem e Para cada não aceitam.

### Interpretador

- Quem espera o quê: pessoa, atividade, mensagem, tempo ou execução filha: `process-graph:model/RunStep.java:42`, `process-graph:model/RunStep.java:50`, `process-graph:model/RunStep.java:131`.
- Prazo, compensação e responsável só em parte dos tipos: `process-graph:model/RunStep.java:57`, `process-graph:model/RunStep.java:59`.
- Estados da etapa: ACTIVE, WAITING e DONE: `process-graph:model/RunStepStates.java:18`.
- Mensagem recebida não leva dados: `process-graph:model/RunEvent.java:85`, `process-graph:model/RunSignals.java:58`.
- Entrada da atividade por expressão, só escalar: `process-graph:model/ActivityBlocks.java:81`, `process-graph:model/ActivityBlocks.java:85`, `process-graph:model/RunExpressions.java:75`.
- Expressões CEL leem `etapas` e `entrada` (e `formulario` na regra de exibição): `process-graph:port/out/ExpressionEngine.java:25`, `process-graph:port/out/ExpressionEngine.java:28`, `process-graph:port/out/ExpressionEngine.java:34`, `packages/process-cel/src/main/java/dev/processplatform/process/cel/CelExpressionEngine.java:79`.
- Semântica atual é a 3: `process-graph:model/Semantics.java:27`, `process-graph:model/Semantics.java:65`.

### Worker

- Despacho: filha, atividade, timer, sinal ou tarefa: `run-worker:InterpreterWorkflow.java:1482`, `run-worker:InterpreterWorkflow.java:1485`, `run-worker:InterpreterWorkflow.java:1494`, `run-worker:InterpreterWorkflow.java:1504`.
- Atividade executada no `activity-worker`, com conectores HTTP e e-mail: `run-worker:InterpreterWorkflow.java:1598`, `apps/backend/activity-worker/cmd/activity-worker/engine.go:44`, `apps/backend/activity-worker/internal/email/connector.go:67`, `apps/backend/activity-worker/internal/core/runner.go:128`.
- Falha da atividade abre incidente, e não evento de erro: `run-worker:InterpreterWorkflow.java:1614`, `run-worker:InterpreterWorkflow.java:1644`.

### Serviços

- `task`: um responsável (pessoa, papel ou qualquer um), com assumir, devolver, reatribuir e decidir: `task-core:TaskAssignee.java:17`, `task-core:TaskAssignee.java:86`, `task-core:TaskState.java:13`, `task-core:TaskState.java:16`.
- `run`: sinal da espera por evento, com ativação e nome: `apps/backend/run/openapi/openapi.yaml:684`.
- `process`: publica com a semântica atual e simula `raise` e `deadline`: `process-core:ProcessVersion.java:42`, `apps/backend/process/src/main/java/dev/processplatform/process/adapters/in/rest/SimulationReader.java:73`.

### Contratos

- Tarefa: `nodeKind`, `fields`, `initialValues` e a decisão `complete`, `choose` ou `raise`: `apps/backend/task/openapi/openapi.yaml:408`, `apps/backend/task/openapi/openapi.yaml:191`, `apps/backend/task/openapi/openapi.yaml:431`.
- Atividades: `packages/contracts/activities/email.send.v1.json:36`, `packages/contracts/activities/http.request.v1.json:43`.

### BFF e painel

- Rotas de tarefa no BFF: `apps/backend/backoffice-bff/cmd/backoffice-bff/task_routes.go:13`.
- Nomes BPMN no editor: Tarefa, Tarefa de usuário, Tarefa de serviço, Tarefa de envio e Evento intermediário de captura: `painel:processos/model/block-notation.ts:91`, `painel:processos/model/block-notation.ts:97`, `painel:processos/model/block-notation.ts:109`, `painel:processos/model/block-notation.ts:115`, `painel:processos/model/block-notation.ts:67`.
- Marcadores: pessoa, engrenagem, envelope (o mesmo para envio e captura): `painel:processos/block-symbol.tsx:14`, `painel:processos/block-symbol.tsx:15`.
- Responsável e canal no editor: `painel:processos/properties/assignee-field.tsx:22`, `painel:processos/model/fields.ts:70`, `painel:processos/properties/block-fields.tsx:74`.
- Caixa "Minhas tarefas" em `/processos/tarefas`; os dados do processo aparecem no detalhe do card e na execução, não na tarefa: `painel:quadro/details/process-data-section.tsx:33`.

### E2E

- Há cenários de tarefas, atividades no editor, atividade na execução e sinal: `e2e:process-tasks.spec.ts:66`, `e2e:process-activities.spec.ts:88`, `e2e:process-run-activity.spec.ts:45`, `e2e:process-run-signals.spec.ts:35`.

## O que não foi conferido

- Nada foi executado (testes, build, e2e, Floci ou navegador), pelos limites da tarefa. Todo estado vem de leitura de código. Em particular, o "não dispara" da borda em tarefa automatizada saiu dos caminhos de despacho, decisão e incidente, e não de uma execução.
- O texto dos 103 requisitos é o da lista. Reli na especificação só os trechos de `implementation`, marcadores de Send e Receive Task, atributos de instância, ciclo de vida e execução das tarefas. As tabelas 2.1, 2.2 e 2.3 das sub-classes (linhas 1271 a 1489) e os demais trechos não foram relidos.
- As respostas parciais das perguntas em aberto foram copiadas do levantamento.
- O desenho dos ícones não foi visto na tela: a conclusão sobre o envelope vem de `message` e `send` usarem o mesmo `cilEnvelopeClosed`.
- O "sem cenário" do e2e vem de busca por termos, e não da leitura de todos os specs.
- Os estados valem para a semântica atual (3). O comportamento das versões publicadas com as semânticas 1 e 2 não foi avaliado.
- Caso de borda não testado: numa tarefa retomada por migração, o `dueAt` antigo pode vencer numa versão nova sem `dueIn`, e o interpretador acionaria a borda por tempo (`run-worker:InterpreterWorkflow.java:1502` e `process-graph:model/RunSignals.java:47`).
- A divisão em fatias e as decisões não fazem parte desta conferência.
