# GH-313, pacote 3: formulários (#352)

Desenho do arquiteto, 30/12/2026, sobre a worktree `GH-322` no commit `dd7a8f83c`, com outros agentes editando: confira as linhas antes de editar. Nada foi implementado nem executado. O que não tem prova está marcado **não conferido**.

Caminhos curtos: `PG` = `packages/process-graph/src/main/java/dev/processplatform/process/graph`, `PRC-core` = `apps/backend/process/core/src/main/java/dev/processplatform/process/core`, `TSK-core` e `RUN-core` = o mesmo em `task` e `run`, `UI` = `apps/frontend/backoffice/src`.

## 1. Estado atual

| Item                | Hoje                                                                                                                                                                                                                         | Fonte                                                                                                                                                         |
| ------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Opção renomeada     | A regra de exibição confere a chave do campo citado, e não o valor. O motor devolve só os caminhos lidos (`Checked.references`), sem os literais comparados.                                                                 | `PRC-core/domain/model/FieldVisibilityRules.java:40`; `PG/domain/port/out/ExpressionEngine.java:249`; `packages/process-cel/…/DataReferences.java`            |
| Subcampos           | Só texto, número, data, escolha e caixa. Sem texto longo, lista e arquivo.                                                                                                                                                   | `PG/domain/model/StepField.java:42`                                                                                                                           |
| Condição no grupo   | `FieldVisibilityRules` percorre só os campos do topo; `GroupRows.read` não aplica visibilidade.                                                                                                                              | `FieldVisibilityRules.java:40`; `PG/domain/model/GroupRows.java`                                                                                              |
| Conferência por API | Só em campo de texto do topo; chave do veredito é o `fieldId`.                                                                                                                                                               | `RUN-core/domain/model/TaskForm.java:216`; `TSK-core/application/service/FieldChecks.java`                                                                    |
| Incidente           | `confirm` recebe valores sem conferência, por decisão do ADR 0054.                                                                                                                                                           | `docs/adr/0054-conferencia-de-campo-por-api-externa.md:42`; `RUN-core/domain/model/ProcessRun.java:1349` (`requireFits`)                                      |
| Limites             | 50 linhas, 10 subcampos, 100 itens por lista, 200 caracteres por texto de linha, arquivo até 512.000 bytes, 20 conferências por minuto por pessoa, 60 por minuto e 5 simultâneas por conexão (padrões), 8 s por conferência. | `StepField.java:51`; `PG/domain/model/FileRules.java:18`; `activity-worker/internal/core/check.go:53`; `ConnectionSettings.java:32-33`; `FieldChecks.java:21` |

Por critério: não há grupo com todos os tipos; valor recusado conclui pelo incidente; processo com opção inexistente publica.

**Caminhos que concluem etapa** (para o "nenhum caminho"):

| Caminho                                                                               | Valores de pessoa?                             | Conferência                                                                                                 |
| ------------------------------------------------------------------------------------- | ---------------------------------------------- | ----------------------------------------------------------------------------------------------------------- |
| Decisão da tarefa (`TSK-core/application/service/DecideTask.java:103`)                | sim                                            | já tem, só no topo                                                                                          |
| Conclusão delegada a card filho (`CompleteDelegatedTask.java:60`, `completeForChild`) | não envia valores                              | nada a fazer; teste prova                                                                                   |
| `confirm` de incidente (`RequestResolution`)                                          | sim                                            | **falta**                                                                                                   |
| `skip`, `fail`, `retry`, `reassign`                                                   | `requireFits` recusa valores fora do `confirm` | nada                                                                                                        |
| Migração, mensagem, sinal, tempo, atividade automática                                | não são campo de pessoa conferido              | nada (**não conferido** se a saída de subprocesso repassa campo conferido; ela vem de decisão já conferida) |

## 2. Contrato

### 3.1 Regra de opção

- A porta `ExpressionEngine.Checked` ganha `comparisons`: `(caminho, literais, operação)`. O `process-cel` extrai, na mesma caminhada da árvore do `DataReferences`: `==` e `!=` com constante dos dois lados possíveis, `in` com lista constante, `startsWith`, `endsWith`, `contains` e `matches` (nestas quatro, ao menos uma opção precisa satisfazer), e o uso dentro de `all`, `exists`, `filter` e `map` sobre um grupo (a variável local vira o caminho do grupo).
- O `process` confere, na validação e na publicação: se o caminho é um campo de escolha, cada literal tem de ser uma opção, com comparação exata. Código `choice-option`, no nó e no item (`ValidationIssue.ofNodeItem`), com o rótulo do campo e o valor citado: `a condição cita a opção "X", que o campo "Y" não tem`.
- **Onde vale**: condição de ramo, valor inicial, entradas e saídas de subprocesso, entradas de atividade, correlação e assinatura (sobre os dados do processo), candidatos, textos com interpolação, tempo de borda, repetição, script e regra de exibição (topo e subcampo). Um ponto comum (`ExpressionFinding`) atende o que já passa por ele; `FieldVisibilityRules` e `CorrelationRules` têm chamada própria.
- Automação do quadro não lê campo de etapa (`board/core/domain/model/AutomationEntry.java:58` monta o escopo sem etapas), então fica fora. Atividade automática é a entrada de atividade acima.
- Comparação entre dois campos, ou com valor calculado, não é conferida (sem literal).
- **Processo já publicado continua valendo**: a regra só roda em validar e publicar; o `run` não revalida. Voltar a uma revisão ou duplicar mostra o problema no rascunho.

### 3.2 Grupo com todos os tipos, condição e conferência

- `SUBFIELD_TYPES` passa a ter `long-text`, `list` e `file`. Grupo dentro de grupo continua proibido (profundidade aprovada).
- Subcampo aceita `itemType` (lista), `file` (arquivo), `visibleWhen` e `check` (texto), com as mesmas validações do topo.
- **Condição do subcampo**: lê campo anterior do topo por `formulario.<campo>` e campo anterior da mesma linha por `linha.<campo>` (ver Q2). Subcampo oculto não é exigido nem gravado. A mesma regra em `GroupRows`, no `HiddenFields` do `task`, na simulação e no avaliador do painel.
- **Endereço de célula**: `<campoDoGrupo>/<linha>/<subcampo>`, linha a partir de 1. Vale para erros, veredito, "não conferido" e a tela. Campo do topo continua sendo o `fieldId`, então o que está gravado e o evento `task.decided.v1` seguem compatíveis (**não conferido** o esquema do evento em `packages/contracts`: se `notChecked` tiver padrão de id, o backend ajusta de forma aditiva).
- `field-checks` do `task`: ganha `groupId` opcional. `files`: o `fieldId` pode ser o de um subcampo, com `groupId`; o arquivo vai na célula como `FileReference`.
- Erros: `400 invalid_input` com os endereços; `field_check_refused` (`TSK-core/TaskError.java:39`, com o status de hoje, e a lista de campos pelo endereço) e `429`.

### 3.3 Incidente

- `POST .../incidents/{incidentId}/resolutions` com `kind=confirm`: o `run` confere todo campo preenchido que tem `check`, inclusive as células, **antes** de registrar o fato. Recusado, ou indisponível em campo `block`: `422 field_check_refused` com `fields:[{address,message}]`, e nada é gravado. Indisponível em `allow`: segue e grava "não conferido", como na tarefa. Limite estourado: `429`.
- **Exceção**: corpo com `override: {justification}` (10 a 500 caracteres), aceito só com a permissão nova **`executions:override-check`**, além de `executions:manage`. Sem a permissão: `403`. `override` sem campo barrado: `400`. A exceção passa o recusado e o indisponível `block`; nunca passa obrigatório ausente, tipo inválido ou o `429`.
- O agregado recusa o `confirm` sem veredito para cada campo com conferência (`ProcessRun.requestResolution`), como a tarefa faz. A guarda fica no pedido, e não no interpretador, para o histórico antigo do Temporal repetir sem mudança.
- Idempotência: o `run` já exige a chave; a repetição devolve o recibo sem conferir de novo.
- A tarefa **não** ganha exceção (ver Q4).

## 3. Dado

- Definição e versão: os subcampos já são parte do documento; os atributos novos são opcionais. Sem migração.
- **Semântica**: não precisa de número novo (`Semantics.CURRENT` segue 6): versão publicada antes não tem subcampo novo, porque a publicação recusava.
- Fato `IncidentResolutionRequested`: campos opcionais `notChecked` (endereços) e `override {justification, fields}`; o ator já está na autoria. `IncidentResolution` e `packages/run-persistence` (`EventBodies`, `RunParts`) idem; ausentes, lê-se vazio.
- **Volume**: 50 linhas × 100 itens de lista × até 200 caracteres passa de 1 MB, acima dos 400 KB de um item do DynamoDB. O desenho limita o **grupo serializado a 100 KiB** (`400 invalid_input`, "o grupo tem dados demais"), na decisão, no `confirm` e na simulação. **Não conferido** o teto atual de `FormEntries` e `TaskParts` para os valores somados: o backend confere e o qa testa o maior formulário válido. Ver Q3.
- Arquivos em grupo: até 50 por subcampo; vão para o mesmo armazenamento dos atuais, e só os citados na decisão são mantidos (`keepingUsed`, `DecideTask`).

## 4. Tela

| Onde                                                                                    | O que muda                                                                                                                                                                 |
| --------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Editor, `processos/form-builder/{group-settings,group-subfield,preview-fields}.tsx/.ts` | tipos novos, tipo do item, regras de arquivo, condição e conferência por subcampo                                                                                          |
| Editor, condições                                                                       | o construtor oferece as opções do campo em seletor; o problema `choice-option` aparece no nó e leva ao item. Renomear opção **não** reescreve expressão: a validação acusa |
| Tarefa, `shared/process/group-field-input.tsx`                                          | renderiza todos os tipos pelos mesmos componentes do topo (`list-field-input`, `file-field-input`, `checked-field-input`), com condição por linha                          |
| Simulação, `simulation-field-input.tsx`                                                 | o mesmo, sem chamar a API                                                                                                                                                  |
| Execução e cartão                                                                       | valores do grupo e "Não conferido na API" por célula                                                                                                                       |
| Intervenções, `intervencoes/incident-resolution-dialog.tsx`                             | erro por campo depois do envio; com a permissão, bloco "Concluir mesmo assim", justificativa obrigatória e confirmação                                                     |

Estados: carregando ("Conferindo…" com o botão desabilitado), erro por célula com texto ligado por `aria-describedby`, indisponível com aviso. Teclado: adicionar e remover linha por botão, foco vai para o primeiro campo da linha nova e, ao remover, para o botão da linha anterior; cada campo rotulado com "Grupo, linha N, campo"; a lista de recusados tem `role="alert"` e leva o foco ao primeiro. Campo que aparece ou some por condição não rouba o foco.

A permissão nova entra no menu de papéis (`shared/api/permission-labels.ts`): "Concluir sem a conferência por API".

## 5. Segurança

- `executions:override-check` é separada de `executions:manage`. Quem a tem por padrão é a Q5. Catálogo em `access/core/domain/model/Permission.java` (precedente: `executions:migrate`).
- O `activity-worker` passa a aceitar dois clientes de máquina: `task` e `run`, cada um com o escopo `connections.check`. O `run` tem cliente, segredo e permissão de leitura próprios; o destino continua sem ir no pedido; o veredito nunca vem do navegador.
- O valor conferido, a justificativa e o nome de arquivo não vão para log, medida nem trace. A justificativa fica no histórico da execução, visível a quem tem `executions:read`; a tela avisa para não pôr dado pessoal.
- Abuso: o lote não pode virar varredura: conta 1 no limite da pessoa e debita cada valor distinto do limite da conexão; teto de valores por pedido (Q1).
- Arquivo em célula: mesma checagem de tipo, tamanho e dono; o `FileReference` de outra tarefa é recusado, com teste.

## 6. Observabilidade

| Camada            | Automático                       | A escrever, com teste                                                                                             |
| ----------------- | -------------------------------- | ----------------------------------------------------------------------------------------------------------------- |
| `process`         | `RequestRefusals`                | `Publication refused code=choice-option count=` INFO e medida por código de problema (**não conferido** se já há) |
| `task` e `run`    | traces HTTP, `request_completed` | `field_check_batch workspaceId= taskId                                                                            | runId= cells= distinct= result= durationMs=`INFO;`field_check_failed`WARN como hoje;`run`WARN`Field check overridden workspaceId= runId= incidentId= fields=`e medida`FieldCheckOverrides` |
| `activity-worker` | log por conferência              | o mesmo registro por valor do lote, com o chamador (`task` ou `run`)                                              |
| Grafana           |                                  | séries de recusa e de exceção; alerta não é pedido                                                                |

## 7. Desempenho

- Extração das comparações: na mesma caminhada da árvore; sem consulta.
- Decisão sem grupo conferido: igual a hoje. Com grupo: 50 linhas × 10 subcampos = **500 células**. Uma chamada por célula estoura 20 por minuto por pessoa e 8 s. Desenho: rota de lote no worker (`POST /v1/workspaces/{workspaceId}/field-check-batches`), valores repetidos conferidos uma vez, paralelismo limitado à capacidade da conexão (5), 1 unidade do limite da pessoa por lote, e teto de **50 valores distintos por decisão** (cabe no limite de 60 por minuto da conexão). Acima disso: `400 too_many_checked_values`, dizendo quantos. 50 linhas com um subcampo conferido cabem. Ver Q1.
- Prazo: o lote inteiro dentro dos 8 s; o que não voltou é "indisponível", e segue a política do campo. API de 1 s com capacidade 5 confere 40 valores em 8 s (conta, não medida).

## 8. Passos por papel

Ordem: **A** (contrato interno) → **B** (3.1) e **C** (3.2) → **D** (3.3, usa o lote de C) → **E** telas → **F** documentos. Backend: B e C não podem ser dois agentes ao mesmo tempo, porque dividem `PG` e `PRC-core`.

| Passo | Papel               | Arquivos (exclusivos)                                                                                                                                                                                                   | Pronto quando                                                          |
| ----- | ------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------- |
| A     | qa                  | `packages/{process-cel,process-graph}/src/test`, `apps/backend/process{,/core}/src/test`                                                                                                                                | falham: opção renomeada publica; cada tipo no grupo recusado           |
| B     | backend             | `packages/process-cel/src/main`, `PG/**`, `PRC-core/**`, `process/src/main`, `process/openapi`                                                                                                                          | `choice-option` em cada linha da lista "onde vale"                     |
| C1    | backend             | `PG/**`, `PRC-core/**`, `packages/process-document/src/main`, `packages/{task,run}-persistence/src/main`, `apps/backend/{task,run}` (main e openapi), `packages/contracts` (**não conferido** se é código ou só schema) | preenchimento e leitura por tipo                                       |
| C2    | backend             | `apps/backend/activity-worker/{cmd,internal}` (menos `_test.go`), `task` (cliente do lote)                                                                                                                              | rota de lote                                                           |
| C3    | qa                  | testes de `task`, `run`, `activity-worker`                                                                                                                                                                              | preenchimento, conferência e leitura por tipo; 500 células; 100 KiB    |
| D1    | devops              | `infra/terraform/envs/local/platform/{identity,main}.tf`, `apps/backend/{run,activity-worker,task}/serverless.yml`, `scripts/`, `observability-stack/config`                                                            | cliente `run`, SSM, rotas, segredo                                     |
| D2    | backend             | `apps/backend/{run,activity-worker,access}` (main e openapi), `apps/backend/backoffice-bff` se a rota não repassar o corpo                                                                                              | 3.3 e a permissão                                                      |
| D3    | qa                  | testes de `run`, `access`, worker                                                                                                                                                                                       | recusado não conclui; exceção exige permissão; histórico antigo repete |
| E     | frontend, depois qa | `UI/shared/process/**`, `UI/shared/api/{task,run,process}-*`, `UI/app/(painel)/processos/{form-builder,intervencoes,properties}`, `simulation-field-input.tsx`, `permission-labels.ts`; e2e                             | telas da seção 4                                                       |
| F     | arquiteto           | ADR 0019 (opções), ADR 0054 (grupo, lote, incidente), ADR 0033 (segundo cliente), ADR 0053 (arquivo em grupo), ADR 0061 só se a matriz de papéis mudar (**não conferido**), guias                                       | `check-instructions`                                                   |

Validação do orquestrador: `testClasses` de `process-cel`, `process-graph`, `process`, `task`, `run`, `access`; `go vet` do worker; `terraform validate`; `typecheck`; um arquivo do Vitest por tela. Conferência por API: um teste por linha de tipo, como pede o pedido.

**Reversão de decisão registrada**: o passo 3.3 troca o trecho "A resolução de um incidente não confere" (ADR 0054, linha 42), e o lote cumpre o gatilho de revisão do próprio ADR ("a conferência dentro de um grupo de linhas", linha 77). O #352 aprovado sustenta a troca; o ADR muda na mesma entrega.

## 9. Volta atrás e implantação

1. `access` (permissão) → `activity-worker` (lote e segundo cliente) e Terraform → `process`, `task`, `run` → BFF → painel. Tudo aditivo até alguém publicar um formulário com o que é novo, então o painel por último impede publicar antes de o resto estar pronto.
2. Volta na ordem inversa. **Sem volta limpa** depois que uma versão com subcampo novo, condição ou conferência no grupo for publicada: o código anterior mostraria o subcampo sem a condição, exigiria campo oculto e não conferiria a célula. Para voltar, antes se desativa essa versão. `choice-option` e a conferência do incidente voltam sem efeito no dado.

## Operação assistida (milestone 35)

Chama `validations` e recebe `choice-option`; a parte 4 (#279) confere a regra pelo mesmo `process-cel` e não reimplementa a checagem de opção nem o editor de condição de subcampo.

## Decisões

| Id  | Questão e opções                                                                     | Escolhida | Por quê                                                                                                                                        | Fonte                           |
| --- | ------------------------------------------------------------------------------------ | --------- | ---------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------- |
| F1  | comparações: (a) o motor devolve os literais da árvore; (b) ler o texto da expressão | a         | (b) erra com aspas, listas e comprehensions                                                                                                    | `DataReferences.java`           |
| F2  | renomear opção: (a) só validar; (b) reescrever expressões                            | a         | o critério pede impedir a publicação e apontar o campo                                                                                         | #352                            |
| F3  | quem confere o incidente: (a) `run` chama o worker; (b) `run` pede ao `task`         | a         | a tarefa vencida não aceita conferência (`requireAnswerableBy`); o `run` é o dono da resolução; consulta sem efeito é permitida entre serviços | `CheckTaskField.java`; ADR 0024 |
| F4  | quando: (a) no pedido, síncrono; (b) na entrega assíncrona, com `RejectResolution`   | a         | a pessoa vê a recusa na hora e nada é gravado                                                                                                  | `DeliverResolution.java`        |
| F5  | conferência no grupo: (a) uma chamada por célula; (b) lote                           | b         | (a) não cabe nos limites                                                                                                                       | seção 7                         |

## 10. Questões

**Q1. Teto da conferência no grupo (500 células possíveis).** 1) lote, 50 valores distintos por decisão, erro claro acima disso **(recomendada)**: cabe nos limites de hoje; perde: 50 linhas com 2 subcampos conferidos e valores todos diferentes não passam. 2) lote aceitando o veredito guardado há até 5 minutos na própria decisão, e teto de 500: a pessoa confere ao digitar e a decisão reaproveita; perde: muda o ADR 0054 (o guardado só vale quando a API falha), e a digitação também esbarra em 20 por minuto. 3) conferência assíncrona da decisão: sem teto; perde: a decisão deixa de responder na hora, mudança grande em `task` e tela. 4) subir os limites por pessoa e conexão: perde a proteção do sistema externo.

**Q2. Como o subcampo lê outro da mesma linha.** 1) raiz nova `linha.<campo>`, só em subcampo **(recomendada)**: sem ambiguidade; é convenção nova no ADR 0019. 2) `formulario.<campo>` procura na linha e depois no topo: sem raiz nova; perde: ambíguo quando as chaves repetem.

**Q3. Tamanho do grupo.** 1) 100 KiB serializado por grupo **(recomendada)**: protege o item de 400 KB; perde: 50 linhas × 100 itens não cabem. 2) reduzir itens por lista e linhas dentro de grupo: previsível no editor; perde: encolhe limites já publicados. 3) guardar o grupo no S3: sem teto prático; perde: persistência, leitura e expressões mudam.

**Q4. A tarefa também tem exceção?** 1) não; só o incidente, como no plano (3.3) **(recomendada)**: menor superfície; 2) sim, com a mesma permissão: a #352 diz "a mesma conferência ao concluir a tarefa e ao resolver o incidente, com exceção só por permissão própria", que admite essa leitura; custa rota, tela e auditoria no `task`. O mantenedor confirma a leitura.

**Q5. Quem recebe `executions:override-check`.** 1) só o papel de administrador do espaço; os demais por papel próprio **(recomendada)**; 2) todo papel que já tem `executions:manage`: nada muda para quem opera hoje, e a permissão deixa de separar. **Não conferido** como os papéis padrão são montados no `access` e nos modelos do ADR 0061.
