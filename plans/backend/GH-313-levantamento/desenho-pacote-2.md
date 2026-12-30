# GH-313, pacote 2: simulação, criação de processo e medida (#353, #325, #355)

Desenho do arquiteto, 30/12/2026, sobre a worktree `GH-322` no commit `dd7a8f83c`, com outros agentes editando: confira as linhas antes de editar. Nada foi implementado nem executado. O que não tem prova está marcado **não conferido**.

Caminhos curtos: `PRC` = `apps/backend/process/src/main/java/dev/processplatform/process`, `PRC-core` = `apps/backend/process/core/src/main/java/dev/processplatform/process/core`, `UI` = `apps/frontend/backoffice/src`, `PROC` = `UI/app/(painel)/processos`, `BFF` = `apps/backend/backoffice-bff/cmd/backoffice-bff`.

**Ordem com o pacote 4**: o acesso passou a ser o segundo pacote (relatório, entrada 13). Este pacote vem depois dele e parte da `main` com a lib `packages/idempotency`, o `tools/ai/check-idempotency.mjs` e o hook de chave de intenção do painel (`desenho-acesso.md`, seções 1.3, 2.2 e 5). Na data deste desenho a lib ainda não existe: o backend confere no começo. O passo 2.3 do plano vira "o `process` passa a usar a lib".

## 1. Estado atual

| Item                       | Hoje                                                                                                                                                                                                                                                                             | Fonte                                                                                                    |
| -------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------- |
| Dado de exemplo            | A simulação manda `input` vazio (`NO_EXAMPLE_DATA`). O Início escolhido já tem formulário do evento (`simulation-start-form.tsx`), e cada etapa parada tem o seu (`simulation-person-answers.tsx`, `simulation-event-answers.tsx`). Nada é guardado: fechar a janela perde tudo. | `PROC/simulation-dialog.tsx:31`, `PROC/use-simulation.ts`                                                |
| Repetir respostas          | O servidor aplica `answers` em ordem e devolve `applied` e o problema da primeira recusada; o painel já mostra a recusa e mantém o que valeu.                                                                                                                                    | `PRC-core/application/service/SimulateProcess.java`; `use-simulation.ts` (`settle`)                      |
| Revisões                   | `GET .../draft/revisions` devolve id, número, autor, data e hash, sem paginação (lê todas). Nenhuma tela chama. Não há leitura do documento de uma revisão antiga, nem volta.                                                                                                    | `PRC/adapters/in/rest/DraftResource.java:117`; `PRC/adapters/out/persistence/DynamoDefinitions.java:109` |
| Comparação                 | Só aceita `draft` ou número de versão publicada.                                                                                                                                                                                                                                 | `PRC-core/application/service/CompareRevisions.java:25`                                                  |
| Chave de repetição         | Das 14 rotas de gravação do contrato, só `duplicates` e `versions` aceitam `Idempotency-Key`. O hash é de método e caminho, sem o corpo.                                                                                                                                         | `PRC/adapters/in/rest/RequestHash.java:18`                                                               |
| Recibo                     | 24 h; o tipo do resultado é inferido do `sk` e só conhece definição e versão.                                                                                                                                                                                                    | `PRC/adapters/out/persistence/ReceiptItems.java:22` e `:57`                                              |
| Efeitos antes da transação | `CreateProcess` grava o documento no S3; `CreateConnection` grava o segredo antes do Dynamo, ambos com id novo a cada tentativa. O segredo é removido se o `add` falha (`SecretRollback`); o objeto do S3 fica órfão.                                                            | `CreateProcess.java:72`; `CreateConnection.java:75`                                                      |
| Medida no navegador        | `client-events` aceita `screen_error`, `script_error` e `request_failed`; não há tempo de tela nem desistência.                                                                                                                                                                  | `BFF/client_event_report.go:13`; guia `observabilidade-de-recurso-novo.md:584`                           |
| Exclusão do espaço         | O `process` não tem consumidor: rascunhos e definições ficam.                                                                                                                                                                                                                    | `desenho-pacote-1.md:131`                                                                                |

O que falta por critério: a #353 não tem dado de exemplo, lista, comparação nem volta de revisão; a #325 (parte `process`) não tem a chave em 12 rotas nem a checagem; a #355 (só a medida) não registra lentidão nem ação abandonada. O restante da #355 (contraste, janela, consultas do cartão, mensagem de reatribuição, colar lista) **não é deste pacote** (relatório, entrada 8) e a #355 continua aberta depois do PR.

## 2. Contrato

### 2.1 Conjuntos de exemplo

Um conjunto é o caminho que a pessoa percorreu: `{name, start?, input, answers}`, no formato que `POST .../simulations` já recebe (`SimulationBody`, `UI/shared/api/process-simulation-contract.ts:123`). Os valores do formulário do Início vão em `start.values` e os das etapas em `answers`. **A simulação não muda**: o painel carrega o conjunto e o envia.

| Rota (sob `/v1/workspaces/{workspaceId}/processes/{processId}`) | Permissão          | Cabeçalhos                    | Resposta                                                                               |
| --------------------------------------------------------------- | ------------------ | ----------------------------- | -------------------------------------------------------------------------------------- |
| `GET /sample-sets`                                              | `processes:update` |                               | `200 {items:[{sampleSetId,name,author,updatedAt,expiresAt,revision}]}`, sem os valores |
| `GET /sample-sets/{sampleSetId}`                                | `processes:update` |                               | `200` com `start`, `input`, `answers`; `ETag`                                          |
| `POST /sample-sets`                                             | `processes:update` | `Idempotency-Key`             | `201`                                                                                  |
| `PUT /sample-sets/{sampleSetId}`                                | `processes:update` | `Idempotency-Key`, `If-Match` | `200`                                                                                  |
| `DELETE /sample-sets/{sampleSetId}`                             | `processes:update` | `Idempotency-Key`, `If-Match` | `204`                                                                                  |

Limites: 20 conjuntos por processo, 64 KiB por conjunto (serializado), 200 respostas, nome de 1 a 80 caracteres, único no processo. Erros: `400 invalid_input`, `404 not_found`, `409 sample_set_name_taken`, `409 sample_set_limit_reached`, `412`, `413 sample_set_too_large`, `428`. O BFF repassa pelo mesmo relayer (**não conferido** se o roteamento do `process` no BFF é por prefixo; se for por rota, o backend acrescenta) e a função do `process` ganha os caminhos no `serverless.yml`.

### 2.2 Revisões

- `GET .../draft/revisions?limit=50&cursor=`: resposta ganha `nextCursor` (ausente na última página) e, em cada item, `restoredFrom` (opcional). Sem `limit`, página de 50. Nenhum cliente chama hoje, então a paginação não quebra ninguém.
- `GET .../draft/revisions/{number}`: `200` com a revisão e o `document`. `processes:read`. `404` se o número não existe.
- `POST .../draft/revisions/{number}/restore`: `processes:update`, `If-Match` (revisão corrente), `Idempotency-Key`. Lê o documento antigo e grava **uma revisão nova** com ele, pela mesma regra do `SaveDraft` (`ProcessDefinition.saveDraft`), com `restoredFrom=number`. `200` com o rascunho e o `ETag` novo. Nenhuma revisão é apagada.
- Comparação: os lados `from` e `to` passam a aceitar também `r<número>` (revisão do rascunho), além de `draft` e do número de versão. Compatível.

**Outra pessoa editando ao mesmo tempo**: o `If-Match` e a condição do `saveDraft` (`DynamoDefinitions.java:157`) decidem. Quem chega depois recebe `412` com o `ETag` corrente; a tela recarrega a lista e pede nova confirmação. O editor aberto da outra pessoa recebe `412` na próxima gravação, como hoje.

**Revisão que cita o que não existe mais** (conexão, processo filho, papel, parceiro): a volta é aceita, porque o rascunho pode estar inválido e o `SaveDraft` não confere referências; a validação (`POST .../validations`, que o editor já chama) mostra o problema, e publicar continua barrado. Recusar a volta impediria justamente a correção. Revisão antiga com documento ilegível sai como `500` pelo `IllegalStateException` de `S3DraftDocuments`; o bucket não expira objetos correntes (só versões não correntes, `modules/s3-bucket/main.tf:92-101`).

### 2.3 e 2.4 Chave nas rotas do `process`

**Com chave obrigatória** (todas as que gravam, como o `board`, decisão D6 do acesso): as 14 atuais (`POST` de `connections`, `partners`, `processes`, `archive`, `restore`, `duplicates`, `versions`, `versions/{n}/deactivation`; `PATCH` de conexão, parceiro e processo; `PUT draft`; `DELETE` de conexão e parceiro) e as 4 novas (restaurar revisão, `POST`, `PUT` e `DELETE` de conjunto).

**Dispensadas**, com `x-idempotency-exempt` no contrato: `contract-readings`, `simulations`, `validations` e `schema-conversions` (os casos de uso não escrevem).

- **Ordem dentro do caso de uso**: permissão, depois **recibo**, depois busca do alvo e precondição. Sem isso, repetir um pedido que deu certo recebe `412` (`PATCH`, `PUT draft`, `archive`) ou `404` (`DELETE`).
- **Primeiro resultado**: imagem guardada, com discriminador `kind` no recibo (`definition`, `version`, `connection`, `partner`, `sample-set`, `empty`). Ausente, vale a inferência pelo `sk` (recibos antigos). O `empty` é o `204`. A imagem da conexão é a do item, que não tem o segredo.
- **Corpo diferente**: `409 idempotency_key_reused`. **Sem a chave**: o mesmo status das duas rotas atuais (`400`).
- **Primeiro pedido em andamento**: ver a questão Q2. Recomendado: sem reserva; as duas execuções correm, a transação do recibo deixa uma ganhar, e a perdedora relê o recibo e devolve o mesmo resultado; se a transação caiu por `TransactionConflict` sem recibo ainda, `409 conflict` para tentar de novo. A recusa do recibo é conferida **antes** da recusa de nome duplicado, senão a repetição de uma criação sai como "nome em uso".
- **Sobras da perdedora**: o segredo da conexão é removido pelo `SecretRollback`, que já roda em qualquer falha do `add`. O documento do S3 de `CreateProcess`, `DuplicateProcess`, `SaveDraft` e da volta fica órfão: a porta `DraftDocuments` ganha `remove`, chamada quando a transação é recusada (**não** quando o desfecho é desconhecido, como prazo estourado). Queda do processo entre o efeito e a transação continua deixando órfão, como hoje.

## 3. Dado

| Item             | `pk`                                | `sk`                         | Observação                                                                    |
| ---------------- | ----------------------------------- | ---------------------------- | ----------------------------------------------------------------------------- |
| Conjunto         | `WS#<w>#PROCESS#<p>`                | `SAMPLE#<id>`                | `name`, `author`, `updatedAt`, `revision`, corpo como texto JSON, `expiresAt` |
| Nome do conjunto | idem                                | `SAMPLENAME#<chave do nome>` | unicidade, mesma transação e mesmo `expiresAt`                                |
| Revisão          | idem                                | `REVISION#<n>` (já existe)   | atributo novo opcional `restoredFrom`                                         |
| Recibo           | como hoje (`ProcessTable.java:155`) | `RECEIPT`                    | atributos novos `kind` e `bodyHash`                                           |

- **Validade do conjunto**: 90 dias a partir da última gravação (TTL `expiresAt`, já ligado na tabela, `envs/local/data/main.tf:142`); a leitura pula o vencido. Ver Q1.
- **Limite de 20**: `Query` por prefixo antes de criar. Duas criações ao mesmo tempo podem passar para 21; para fechar, um contador no item de cabeçalho dos conjuntos, na mesma transação, com condição `< 20` (é o que o desenho pede).
- **Volume**: 20 × 64 KiB por processo, dentro do limite de 400 KB por item.
- **Exclusão do espaço**: ninguém lê, porque o `access` não concede permissão em espaço excluído; o TTL remove o conjunto. O `process` não ganha consumidor (ver Q1).
- **Transição do hash** (expandir e contrair): o recibo grava `requestHash` = método e caminho (o formato antigo, que o código anterior lê) **e** `bodyHash` = método, caminho e corpo. O código novo compara `bodyHash` quando existe e `requestHash` quando não existe. Repetição que atravessa a implantação ou a volta não vira `409`. Depois de estável, um passo futuro deixa só o hash completo. O adaptador do `process` monta os dois; a lib só vê o que ele devolve como `requestHash`.
- **Migração**: nenhuma.

## 4. Tela

Rota: `/processos`, sem página nova.

**Janela da simulação**

- Acima do formulário do Início: seletor "Conjunto de exemplo" (nenhum, ou um dos guardados) e botão "Carregar". Carregar preenche o Início e envia as respostas; a simulação para onde o desenho não aceitar e diz qual resposta foi recusada e o campo.
- Depois de simular: "Guardar como exemplo" (pede o nome), "Atualizar exemplo" e "Excluir" (confirmação).
- Aviso fixo junto do guardar: "Use dados fictícios. Quem edita o processo vê estes valores, e o conjunto some em 90 dias sem alteração."
- **Formulário mudou**: resposta de campo que não existe mais, tipo diferente, obrigatório novo ou opção removida aparece como recusa na etapa; a pessoa responde à mão e atualiza o conjunto. Nada é apagado sozinho. **Não conferido** o que a simulação faz com chave de campo que não existe (ignorar ou recusar): o qa cobre; se ignorar, a tela lista as respostas sem campo correspondente.
- Estados: carregando (`output`), vazio ("Nenhum conjunto guardado"), erro com "Tentar de novo"; sem `processes:update`, o bloco não aparece.

**Histórico do rascunho**

- Item "Histórico do rascunho" no menu do editor (`editor-toolbar.tsx`), abrindo uma janela com tabela: número, data, autor (nome resolvido por `UI/shared/process/workspace-directory.tsx`; desconhecido mostra o id), "voltada da revisão N" e a marca "atual".
- Ações por linha: "Comparar com a atual" (reusa `comparison-view.ts` e `use-revision-comparison.ts`) e "Voltar a esta revisão" (só com `processes:update`, com confirmação; desabilitada na atual).
- Com alteração local ainda não gravada, a volta avisa que ela será perdida e exige confirmação. Depois da volta, o editor recarrega o rascunho e zera o desfazer e refazer.
- Estados: carregando, vazio (só a revisão 1), erro com nova tentativa, "Carregar mais".
- Teclado e leitor de tela: tabela com cabeçalhos; cada botão com rótulo que inclui o número da revisão; foco no título ao abrir e de volta ao botão de origem ao fechar (conferir o `CModal`, que monta duas vezes, problema conhecido da #355); resultado da volta anunciado por `role="status"`.

**Chave no painel**: o hook do pacote 4 (chave nasce na confirmação, muda com o conteúdo ou depois do sucesso). Na gravação automática do rascunho, a intenção é (revisão esperada, documento). Arquivos: `UI/shared/api/{process-api,connection-api,partner-api}.ts` e os chamadores; `publication.ts` e `catalog-actions.ts` já mandam chave.

## 5. Segurança

- Conjunto de exemplo pode ter dado pessoal: ler e gravar pede `processes:update`; a lista não traz valores; nome e valores **nunca** vão para log, medida ou trace; sem cópia em `localStorage`; o e2e usa dados fictícios.
- `processId`, `sampleSetId` e número de revisão sempre lidos dentro da partição do espaço autorizado.
- Abuso: tetos de tamanho e quantidade; o corpo do conjunto é JSON validado com as mesmas leituras da simulação (`SimulationReader`), e não gravado cru.
- Documento de revisão antiga tem o mesmo acesso do rascunho (`processes:read`).
- Recibo guarda imagem de conexão e parceiro por 24 h: conferir que a imagem não leva segredo, com teste.
- Medida: lista fechada de rotas e ações; sem texto digitado, sem endereço completo, sem id de pessoa. O `workspaceId` segue no log, como hoje, e **não** vira dimensão de medida.

## 6. Observabilidade

| Camada       | Automático                                        | A escrever, com teste                                                                                                                                                                                                                      |
| ------------ | ------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| Painel e BFF | `request_completed`, traces HTTP                  | medidas abaixo                                                                                                                                                                                                                             |
| `process`    | logs de pedido, `RequestRefusals` (`409`), traces | `Request replayed operation=…` INFO e medida `ReplayedRequests` (mesmos nomes do acesso); `Draft restored workspaceId= processId= from= to=` INFO; `Sample set saved/removed` INFO com ids e tamanho; WARN quando a limpeza de órfão falha |
| Grafana      |                                                   | painel "Navegador": p75 de LCP e INP por rota; abandono por ação                                                                                                                                                                           |

**Medida de tempo de tela e ação abandonada (2.5)**

- **Lentidão**: `useReportWebVitals` do Next (`node_modules/next/dist/docs/01-app/03-api-reference/04-functions/use-report-web-vitals.md`), num componente cliente próprio, sem dependência nova. Envia `LCP`, `INP` e `CLS` por rota modelo. Como o LCP só mede a carga completa, a navegação interna também é medida: `screen_ready`, do clique até os dados da tela chegarem, registrado por um hook usado nos estados de carregamento. **Não conferido** qual ponto único cobre todas as telas; o frontend levanta antes e lista as cobertas.
- **Abandono**: ação é uma intenção com formulário (`create_process`, `publish_version`, `create_connection`, `create_partner`, `start_run`, `decide_task`, `resolve_incident`, `invite_person`, `create_workspace`, `create_role`, `create_card`; lista fechada no painel e no BFF, completada no levantamento). Abandonada = a pessoa mexeu no formulário e ele fechou sem sucesso (`reason`: `closed`, `navigated`, `unloaded`, `failed`), com `durationMs`.
- **Contrato do relato**: kinds novos `web_vital {route, name, value}`, `screen_ready {route, durationMs}`, `action_abandoned {route, action, reason, durationMs}`, com os mesmos limites de formato. Viram medidas `ClientWebVital` (dimensões `Route`, `Name`), `ClientScreenReady` (`Route`) e `ClientActionAbandoned` (`Action`, `Reason`).
- **Cotas separadas**: hoje o teto é de 40 linhas por pessoa a cada 10 min (`client_event_ceiling.go`) e há um limite por aba no painel. Os kinds novos **não** geram linha de log (só medida) e têm cota própria (120 por pessoa a cada 10 min; 60 por aba), para não calar os erros. Vão em relatório próprio.

## 7. Desempenho

- Janela da simulação: +1 chamada (lista) na abertura e +1 ao carregar um conjunto. Cada carga é um pedido de simulação.
- Histórico: 1 `Query` paginada (50) por página e 1 leitura do S3 por documento aberto; comparação, 2 leituras.
- Gravação com chave: +1 `GetItem` consistente do recibo antes; a transação ganha 1 item.
- Medidas: no máximo 1 relato por navegação, agrupando os eventos (`SEND_DELAY_MS`).

## 8. Passos por papel

Ordem: **A** (backend e qa em paralelo) → **B** (backend) → **C** (frontend) em paralelo com **D** (devops) → **E** (arquiteto). Dentro de A, a chave (2.4) e os conjuntos e revisões (2.1, 2.2) tocam os mesmos `Resource` e casos de uso: são feitos pelo mesmo agente, a chave primeiro.

| Passo | Papel     | Arquivos (exclusivos)                                                                                                                                                                                                                               | Pronto quando                                                                                                                                                                  |
| ----- | --------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| A1    | qa        | `apps/backend/process{,/core}/src/test`                                                                                                                                                                                                             | testes falham: criação repetida cria dois; `PUT` repetido dá `412`; corpo diferente; recibo antigo; corrida de duas tentativas; volta cria revisão; `412` na volta concorrente |
| A2    | backend   | `PRC-core/**`, `PRC/**`, `apps/backend/process/openapi`, `process/src/main/resources`, `packages/outbox/…/MetricLines.java`, `process/build.gradle` é do devops                                                                                     | chave em 14 rotas; recibo com `kind` e `bodyHash`; rotas de revisão                                                                                                            |
| B1    | backend   | os mesmos                                                                                                                                                                                                                                           | conjuntos de exemplo                                                                                                                                                           |
| B2    | backend   | `BFF/client_event_*.go`, `BFF` rotas do `process`, `apps/backend/backoffice-bff/openapi`                                                                                                                                                            | kinds novos, cotas e medidas                                                                                                                                                   |
| B3    | qa        | `BFF/*_test.go`, testes do `process`                                                                                                                                                                                                                |                                                                                                                                                                                |
| C1    | frontend  | `UI/shared/api/{process-api,process-contract,process-contract-readers,process-api-fake,connection-api,partner-api,client-events}.ts`, `PROC/**` (menos testes)                                                                                      | exemplos, histórico, chaves                                                                                                                                                    |
| C2    | frontend  | `UI/app/client-events-listener.tsx`, componente de web vitals, hook de tela pronta e de abandono, os formulários da lista de ações                                                                                                                  | medidas enviadas                                                                                                                                                               |
| C3    | qa        | `*.spec.*` afetados, `apps/frontend/backoffice-e2e` (serviço `process` simulado exige a chave; percurso por exemplo; volta de revisão)                                                                                                              |                                                                                                                                                                                |
| D1    | devops    | `apps/backend/process/{serverless.yml,build.gradle,project.json,scripts}`, demais `scripts/*.sh` que gravam no `process`, `tools/ai/check-idempotency.*` (tirar `process` da lista `PENDING`), `infra/terraform/modules/observability-stack/config` | smokes com chave; painel do Grafana                                                                                                                                            |
| E1    | arquiteto | ADR 0032 (recibo do `process`), ADR do rascunho (**não conferido** qual: provável 0030 ou o da entrega 02), guia da API, guia de observabilidade (tira a lacuna da linha 584)                                                                       | `check-instructions`                                                                                                                                                           |

`C1` e `C2` dividem `client-events.ts`: ficam com um agente só.

Validação do orquestrador: `:process-core:testClasses`, `:process:testClasses`, `go test` do BFF, um arquivo do Vitest por tela, `typecheck`, `check-idempotency`.

## 9. Volta atrás e implantação

1. **BFF e painel primeiro**, mandando a chave (mesma decisão da entrada 35 para o `access`): o `process` atual ignora o cabeçalho. Exceção: o BFF novo vem antes do painel, porque o BFF antigo recusa com `400` o relato inteiro com kind desconhecido.
2. Depois o `process`, que passa a exigir a chave. Aba antiga recebe `400`; a mensagem pede para recarregar.
3. **Volta**: primeiro o `process`, depois painel e BFF. Os recibos seguem legíveis pelo código antigo (`requestHash` no formato antigo); exceção: recibos das rotas novas (`connection`, `partner`) não são lidos por ele, o que só importa se a mesma chave for reusada em `duplicates` ou `versions`. Conjuntos e `restoredFrom` ficam na tabela e são ignorados; `Query` de revisões não os alcança (prefixos diferentes). Nada sem volta.

## O que a Operação assistida (milestone 35) pode usar

- Chamar: `validations`, `simulations` (contrato inalterado), rascunho com `If-Match` **e `Idempotency-Key`** (o passo 3.7 dela cria o rascunho inicial e precisa mandar a chave), revisões (leitura e volta) e conjuntos (leitura).
- Não reescrever: `simulation-dialog.tsx`, `use-simulation.ts`, a janela de histórico e o hook de chave. A volta muda a revisão, então o descarte de resposta obsoleta do 3.5 já a cobre.

## Decisões

| Id  | Questão e opções                                                                                          | Escolhida | Por quê                                                                         | Fonte                             |
| --- | --------------------------------------------------------------------------------------------------------- | --------- | ------------------------------------------------------------------------------- | --------------------------------- |
| P1  | formato do conjunto: (a) início e respostas, como a simulação recebe; (b) mapa de valores por etapa, novo | a         | determina o caminho sem mudar o motor nem criar segundo formato                 | `SimulationBody`; #353            |
| P2  | guardar o conjunto: (a) no `process`; (b) no navegador                                                    | a         | "opção de guardar", e o painel não guarda dado de domínio no `localStorage`     | `AGENTS.md` do backoffice         |
| P3  | permissão: (a) `processes:read`; (b) `processes:update`                                                   | b         | menor exposição de dado pessoal                                                 | critério de escolha do mantenedor |
| P4  | volta: (a) rota que copia a revisão; (b) o painel lê e faz `PUT draft`                                    | a         | atômica, registra a origem                                                      | #353                              |
| P5  | referência inexistente na volta: (a) aceitar e validar; (b) recusar                                       | a         | rascunho admite inválido; publicar segue barrado                                | `SaveDraft.java`                  |
| P6  | hash antigo: (a) dois atributos; (b) trocar e aceitar `409` por 24 h                                      | a         | compatível nos dois sentidos                                                    | `senior-engineering`              |
| P7  | chave: (a) todas as gravações; (b) só criações                                                            | a         | igual ao D6 do acesso e ao `board`; `If-Match` não devolve o primeiro resultado | `desenho-acesso.md`, seção 2      |
| P8  | lentidão: (a) web vitals do Next mais tela pronta; (b) só duração dos pedidos                             | a         | o BFF já mede pedidos; falta o que o navegador vê                               | guia, linha 584                   |

## 10. Questões

**Q1. Quanto tempo o conjunto de exemplo fica?** 1) 90 dias desde a última gravação, por TTL, mais exclusão manual **(recomendada)**: limita o dado pessoal, inclusive de espaço excluído, ao custo de a pessoa perder um exemplo parado; 2) sem validade, só exclusão manual: nada some, mas o dado de um espaço excluído fica para sempre, porque o `process` não consome a exclusão; 3) sem validade e com consumidor de exclusão no `process`: limpa na hora, ao custo de fila, função e Terraform novos, fora do pacote.

**Q2. Pedido repetido com o primeiro ainda em andamento.** 1) sem reserva; uma transação ganha, a outra devolve o mesmo resultado ou `409 conflict` **(recomendada)**: registro e recibo nunca se separam e não há chave presa depois de queda; perde: os efeitos externos (segredo, S3) rodam duas vezes e são desfeitos, e uma queda na perdedora deixa órfão; 2) reserva "em andamento" com prazo e `409 request_in_progress`: efeitos externos rodam uma vez; perde: estado a mais fora da transação, chave bloqueada até o prazo depois de queda, e desvio do ADR 0032 (recibo na mesma transação), que também valeria rever no pacote 4. O desenho do acesso recusou a 2 antes do critério das 02:11; a recomendação aqui se mantém por robustez, e não por simplicidade.

**Q3. Restante da #355.** Fica fora deste pacote, como confirmado (entrada 8). 1) continuar na issue #355, aberta, para um pacote posterior **(recomendada)**; 2) trazer agora: passa do recorte confirmado.
