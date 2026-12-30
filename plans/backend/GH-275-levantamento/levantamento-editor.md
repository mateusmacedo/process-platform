# GH-278, passo 3.1: levantamento do editor de processos

Só leitura de código, na worktree `GH-276`. Caminhos curtos: `proc/` = `apps/frontend/backoffice/src/app/(painel)/processos/`; `graph/` = `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/`; `asst/` = `apps/backend/assistance/`.

## 1. Formato do documento

- `ProcessDocument { version: 2, lanes, graph, declarations? }` (`proc/model/document.ts:14-23`).
- Leitura: `parseDocument` aceita as versões 1 e 2 e devolve `{ document, adjusted }`; JSON ruim ou versão desconhecida vira `null` (`proc/model/draft.ts:280-311`).
- Gravação: `serializeDocument` (`proc/model/draft.ts:130`).
- Bloco: `{ id, type, position, data, parentId? }` (`draft.ts:176-204`). Subprocesso guarda o grafo interno em `data.process`.
- Ligação: `{ id, source, target, sourceHandle, targetHandle, data? { label, anchors } }` (`draft.ts:222-239`).

## 2. Identificadores

- O editor recebe um `createId` injetável; o padrão é `defaultCreateId` (`proc/use-process-editor.ts:28,47`).
- `createBlock({ kind, position, createId })` gera o identificador do bloco e os das partes internas (`proc/model/block-factory.ts:80-140`). A decisão criada pelo editor nasce com os ramos "Sim" e "Não" (`block-factory.ts:84-91`): a materialização da proposta **não** pode usar esse padrão, senão sobram dois ramos.
- A proposta usa identificadores temporários (ADR 0065; `asst/core/.../ProposedOperation.java:11-14`). `proc/model/proposal-ids.ts` é da importação de contratos e não serve de alocador.
- A chave de dado do bloco (`etapas.<chave>`) é derivada do nome quando `data.key` falta, com unicidade (`proc/model/data-catalog.ts:112-127`). A condição só pode ser escrita depois de todos os blocos materializados.
- Campo: sem `key`, vale o `id` nas expressões (`apps/frontend/backoffice/src/shared/process/fields.ts:114`).

## 3. Portas e ligações

- O Início **não tem campos** (`graph/model/NodeTypes.java:156-163`; `hasStepFields`, `NodeType.java:82-84`): o formulário do pedido vai numa tarefa humana.
- Painel: entrada e saídas em `proc/model/ports.ts` (`outputPorts`, `:170`; `inputLimit`, `:194`); aprovação `approved` e `rejected` (`:20-22`, `:101-102`); decisão usa o id do ramo (`:59`). Regras de ligação em `proc/model/connections.ts:30-115`.
- Núcleo: `graph/model/Ports.java` (`in`, `out`, `approved`, `rejected`, id do ramo).
- Convergência (`merge`): entradas `MANY`, uma saída (`graph/model/NodeTypes.java:293-295`; `NodeKind.java:23`). Tarefa, aprovação e decisão aceitam uma entrada; a proposta recusa a segunda (`asst/core/.../ProposedDesign.java:170-201`).

## 4. Propriedade desconhecida

- `sanitizeBlockData` monta `data` com **chaves fixas** (`proc/model/draft-fields.ts:48` em diante): chave que o leitor não conhece é descartada na leitura **sem contar** em `adjusted`.
- O mesmo vale para o que está fora de `data`: o bloco só leva `id`, `type`, `position`, `data` e `parentId` (`draft.ts:197-204`), a ligação só os campos da seção 1, e o documento só `version`, `lanes`, `graph` e `declarations`.
- Logo, o editor de hoje já perde a propriedade desconhecida ao gravar. Detectar: comparar o documento recebido do servidor com `serializeDocument(parseDocument(texto))`; caminho presente no primeiro e ausente no segundo é perda.
- Não conferido: se o `process` também descarta propriedade desconhecida ao gravar o rascunho.

## 5. Histórico

- `History { past, present, future, lastKey }`, limite de 100 (`proc/model/history.ts:2-18`).
- `commit` não cria passo se o documento é o mesmo objeto e funde passos seguidos com a mesma `key` (`history.ts:30-44`). `undo` e `redo` em `:75-95`.
- `useDocumentHistory` expõe `changeDocument({ update, key })`, `undo` e `redo` (`proc/use-document-history.ts:125-131,216-234`). Uma chamada sem `key` é um passo. `changeDocument` age no documento inteiro, inclusive em nível de subprocesso.
- Arrasto e mudanças silenciosas usam outros caminhos (`changeQuietly`, `onDragStop`, `use-document-history.ts:139` em diante).

## 6. Revisão e contador local

- Revisão do servidor: `RevisionRef { id, number }` (`apps/frontend/backoffice/src/shared/api/process-contract.ts:10-13`). O armazenamento guarda só o `id` (`proc/api-draft-store.ts:65,108`); o pedido de sugestão pede o **número** (`asst/core/.../SuggestionBase.java`, `draftRevision`): o armazenamento precisa expor o número.
- Gravação só por comando: `save()` em `proc/use-draft.ts` (botão em `editor-draft-bar.tsx:28,69`); não há gravação automática. Gravação sobre revisão velha abre o conflito "ficar com o meu" ou "descartar" (`api-draft-store.ts:96-135`).
- **Não existe contador de edição local.** `editorChange` só aparece no tipo do pedido (`shared/api/assistance-contract.ts:102`); tem de ser criado.

## 7. Processo novo

- "Novo processo" abre `ProcessNameDialog` e chama `actions.create(name)` (`proc/catalog-dialogs.tsx:171-181`; botão em `process-switcher.tsx:180`).
- O processo nasce com o **desenho de exemplo**, e não vazio (`proc/process-workspace.tsx:144`; `proc/document-payload.ts:34-41`; `proc/catalog-actions.ts:90-99`).

## 8. O que o serviço e o painel já têm da sugestão

- Operações: `addStep`, `insertStep`, `addBranch`, `addField`, `connect`, `setBranchComparison`, `setFieldRule`, `setAssignee` (`asst/core/.../OperationType.java:15-23`).
- Cinco blocos, sem a Convergência (`StepBlocks.java:13-15`); tipos de campo `text`, `long-text`, `number`, `date`, `choice`, `checkbox` (`:25-26`).
- Sem operação para ramo padrão nem para decisão automática. O bloco novo tem só id, tipo e nome (`ProposedDesign.java:101-107`).
- O corpo do pedido não tem o documento em edição (`asst/src/.../SuggestionBody.java:14-24`), e o recurso passa `null` (`SuggestionsResource.java:124`), embora o núcleo já o aceite (`RequestSuggestion.java:176-187`).
- Trecho de origem: `sourceExcerpt` da parte é conferido no texto e nas respostas, e vazio é aceito (`SuggestedParts.java:95-100`); o `source` da operação não é conferido.
- Painel: cliente, contrato e `useSuggestion` prontos (`shared/api/assistance-*.ts`, `shared/hooks/use-suggestion.ts`); nada do editor os usa ainda.

## 9. Lista fechada de operações de criação (fecha o passo 3.1)

`addStep` (início, tarefa humana, decisão, aprovação, fim e **convergência**), `insertStep`, `addBranch`, `addField`, `connect`, `setBranchComparison`, `setFieldRule`, `setAssignee` e a nova **`setDefaultBranch`**. Sem remover e sem religar. O porquê de cada uma está no [desenho](./desenho-descrever-processo.md).
