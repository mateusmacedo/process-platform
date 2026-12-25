# Retorno: fatia 16.2, parte de painel e de e2e (issue #242)

Situação: FINAL

**Nada foi compilado, formatado nem testado.** O código e os testes foram escritos pela leitura, como o pedido manda. Conferi por script só três coisas: todo import aponta para um arquivo que existe e exporta o nome, não há import sem uso, e as linhas acima de 80 colunas que sobraram são texto. O `openapi.yaml` regerado apareceu durante o trabalho, e o que escrevi foi conferido contra ele (`messageFlowSide`, `usedBy`, `UsingProcess`, o `409` do `DELETE` e `ComparisonResponse.declarations`).

Os quatro arquivos fora da lista foram alterados com o aval de 25/12 (`process-editor.tsx`, `editor-dialogs.tsx`, `process-workspace.tsx` e `model/declaration-edits.ts`). O que mudou neles está na seção 3.

## 1. O que foi feito

- **Modelo**: os tipos da colaboração iguais aos do contrato; criar, alterar e remover participante e fluxo; a conta de vazio; a regra de que lado do fluxo cada tipo fica, lida do `messageFlowSide` que o serviço serve; os elementos do desenho com o endereço em `/`.
- **Rascunho**: `declarations.collaboration` lida e gravada, sempre na mesma ordem de membros. Sem conteúdo, o membro não é gravado. Membro desconhecido sai e conta como ajuste, e a tela avisa.
- **Aba "Colaboração"**, a última das Definições: participantes (nome, processo, contorno do Pool, empresas e papéis ao mesmo tempo, documentação) e fluxos (nome, origem, destino, inverter, documentação), mais o nome e a documentação da colaboração.
- **Outro processo**: o participante pode usar a versão publicada de outro processo, e a ponta do fluxo oferece os elementos dela.
- **Problemas**: cada código aparece junto do que ele cita, com o texto do serviço. Clicar num problema de definição na lista "Propriedades" abre as Definições na aba dele, para a colaboração e para as abas que já existiam; antes, o clique não fazia nada.
- **Comparação**: participante e fluxo que entraram, saíram ou mudaram; o fluxo diz quem ele liga ("Pedido, de Loja para Fornecedor").
- **Tela do parceiro**: o botão "Onde é usado" em cada linha, com os processos, as versões e o caminho para o editor, e a mesma lista na recusa da remoção (`partner_in_use`).
- **E2E**: spec novo com 13 testes, 3 testes novos em `partners.spec.ts` e o serviço simulado com a colaboração.

## 2. Arquivos

**`backoffice`, `processos/definitions/`**

- alterados: `definitions-dialog.tsx`, `definitions-dialog.spec.tsx`
- novos: `collaboration-tab.tsx`, `collaboration-details.tsx`, `participants-section.tsx`, `participant-row.tsx`, `participant-process-field.tsx`, `partner-checklist.tsx`, `partners-notice.tsx`, `message-flows-section.tsx`, `message-flow-row.tsx`, `message-flow-end-fields.tsx`, `flow-element-select.tsx`, `optional-name-field.tsx`, `add-button.tsx`, `collaboration-change.ts`, `definitions-opening.ts`, `use-collaboration-choices.ts`, `use-flow-elements.ts`, `collaboration-tab-test-kit.tsx`, `collaboration-tab.spec.tsx`, `message-flow-row.spec.tsx`, `definitions-opening.spec.ts`

**`backoffice`, `processos/model/`**

- alterados: `declarations.ts`, `declarations.spec.ts`, `draft-declarations.ts`, `draft.ts`, `declaration-edits.ts`, `declaration-edits.spec.ts`
- novos: `collaboration.ts`, `collaboration-edits.ts`, `collaboration-reading.ts`, `collaboration-issues.ts`, `collaboration-description.ts`, `message-flow-edits.ts`, `message-flow-rules.ts` (cada um com o spec), `collaboration-test-kit.ts`, `message-flow-table.json`

**`backoffice`, `processos/`**: alterados `process-editor.tsx`, `editor-dialogs.tsx`, `process-workspace.tsx`, `comparison-view.ts`, `comparison-view.spec.ts`, `validation-issues.spec.ts` e `editor-dialogs.spec.tsx`; novo `process-editor-definitions.spec.tsx`. O `validation-issues.ts` **não mudou** (decisão 1).

**`backoffice`, `administracao/parceiros/`**

- alterados: `partners-screen.tsx`, `partner-table.tsx`, `partner-remove-dialog.tsx`, `partners-test-kit.tsx`
- novos: `partner-usage.tsx`, `partner-usage-dialog.tsx`, `partner-usage.spec.tsx`
- movido (pela lixeira): `partner-api-default.ts`, para `src/shared/api/`

**`backoffice`, `src/shared/api/`**

- alterados: `partner-api.ts`, `partner-contract.ts`, `partner-contract-readers.ts`, `partner-errors.ts`, `partner-api-fake.ts` e os três specs; `process-contract.ts`, `process-contract-readers.ts` e `process-api.spec.ts` (o cliente do catálogo de nós)
- novo: `partner-api-default.ts`

**`backoffice-e2e/src/`**

- alterados: `partners.spec.ts`, `support/process-service/node-types.json`, `partner-handlers.ts`, `revision-diff.ts`, `validation-answers.ts`. O `support/process-service/partners.ts` não precisou mudar.
- novos: `process-collaboration.spec.ts` e, em `support/`, `process-collaboration-screen.ts`, `process-collaboration-sample.ts`, `process-collaboration-reading.ts`, `process-collaboration-diff.ts`, `process-collaboration-partners.ts`

Acima da referência de 300 linhas, só specs: `process-collaboration.spec.ts` (cerca de 550), `collaboration-tab.spec.tsx` (444) e `message-flow-row.spec.tsx` (cerca de 350).

## 3. Linhas nos arquivos da base, para quem refizer a base

- **`model/declarations.ts`**: o import de `./collaboration` no topo; `collaboration?: Collaboration` como último membro de `Declarations`; a última condição de `isEmptyDeclarations`.
- **`model/draft-declarations.ts`**: só `export` em quatro funções que já existiam (`optional`, `isText`, `isFlag`, `readBase`). A assinatura de `readBase` quebrou em linhas, porque passou de 80 colunas.
- **`model/draft.ts`**: o import de `./collaboration-reading` no lugar do de `./draft-declarations`; `...savedCollaboration(declarations.collaboration)` depois de `eventDefinitions`; e a chamada `readDeclarationsAndCollaboration` no lugar de `readDeclarations`, que continua igual e é chamada por ela.
- **`definitions/definitions-dialog.tsx`**: três imports; a constante `ITEMS_TAB` passou para `definitions-opening.ts`; dois membros opcionais em `DefinitionsDialogProps` (`issue` e `processName`); `useState(() => openingTab(props))`; o `CTab` e o `CTabPanel` da colaboração, por último.

Os quatro do aval. Nada foi reordenado nem renomeado; o bloco é único onde o TypeScript deixa (import, tipo e uso ficam em lugares diferentes):

**`process-workspace.tsx`**, em `ReadyEditor`, depois de `catalog={blocks}`:

```tsx
processName={active.name}
```

**`model/declaration-edits.ts`**, o import `import { collaborationIds } from './collaboration';` e, no fim de `declarationIds`, antes do `return ids`:

```ts
for (const id of collaborationIds(declarations.collaboration)) {
  ids.add(id);
}
```

No `declaration-edits.spec.ts`: o import de `SHOP_COLLABORATION` e o caso "junta os ids da colaboração, dos participantes e dos fluxos de mensagem", depois do primeiro de "usos das definições".

**`editor-dialogs.tsx`**:

```diff
+import type { ProcessIssue } from './model/issues';
+  const [definitionsIssue, setDefinitionsIssue] = useState<ProcessIssue>();
-    openDefinitions: () => setDefinitionsOpen(true),
+    openDefinitions: (issue?: ProcessIssue) => {
+      setDefinitionsIssue(issue);
+      setDefinitionsOpen(true);
+    },
     closeDefinitions: () => setDefinitionsOpen(false),
+    definitionsIssue,
   readonly canSave: boolean;
+  /** O nome do processo aberto, para o participante que é ele mesmo. */
+  readonly processName?: string;
   canSave,
+  processName,
           onClose={dialogs.closeDefinitions}
+          issue={dialogs.definitionsIssue}
+          processName={processName}
```

**`process-editor.tsx`**:

```diff
+import { isDeclarationIssue, type ProcessIssue } from './model/issues';
   readonly canSave?: boolean;
+  /** O nome do processo aberto, que o participante dele recebe na colaboração. */
+  readonly processName?: string;
   readonly store: DraftStore;
+  readonly processName?: string;
   canSave = true,
+  processName,
-    focusIssue: focus.focusIssue,
+    focusIssue: (issue: ProcessIssue) =>
+      isDeclarationIssue(issue)
+        ? dialogs.openDefinitions(issue)
+        : focus.focusIssue(issue),
-            onOpenDefinitions={dialogs.openDefinitions}
+            onOpenDefinitions={() => dialogs.openDefinitions()}
-      <EditorDialogs editor={editor} dialogs={dialogs} canSave={canSave} />
+      <EditorDialogs
+        editor={editor}
+        dialogs={dialogs}
+        canSave={canSave}
+        processName={processName}
+      />
   canSave,
+  processName,
             canSave={canSave}
+            processName={processName}
```

No `editor-dialogs.spec.tsx`: o import de `SHOP_COLLABORATION` e o caso "abre as definições na aba do problema escolhido", depois de "abre e fecha as definições".

A troca em `onOpenDefinitions` é necessária: o `DefinitionsButton` liga `onOpen` direto no `onClick`, e o evento do clique chegaria como se fosse o problema.

**Para a aba "Mensagens" da outra frente**: `definitions-opening.ts` diz em que aba cada problema abre. Um tipo novo de definição precisa entrar lá, em `tabOfItem`; sem isso, o problema dele abre em "Itens de dados".

## 4. Decisões

1. **De onde vem o texto de cada problema.** Opções: (A) o texto que o serviço manda, como hoje; (B) uma tabela por código em `validation-issues.ts`, como o pedido sugere. A mantém uma fonte só e já traz o nome do participante ou do fluxo; B repetiria os textos e perderia a parte variável (nome, versão, bloco). Escolhida: A. O texto de cada código está fixado em teste. Fonte: `validation-issues.ts:9` a `18` e `apps/frontend/backoffice/AGENTS.md` ("o editor mostra os problemas que a validação do `process` aponta").
2. **Como saber de qual ponta é o problema.** Opções: (A) o membro que a chave traz; (B) levar `field` ao `ProcessIssue`, que está em `model/issues.ts`, fora da lista. Escolhida: A. Fonte: retorno do serviço, seção 5, decisão 5 ("a chave é o contrato com a tela").
3. **Lugar de `version-uses-limit`.** Ele não tem dono, então sai na lista de problemas do processo; repeti-o no alto da aba Colaboração, porque é nos parceiros que a pessoa resolve parte dele. As conexões ficam nos blocos.
4. **Remover participante com fluxos.** Opções: (A) recusar, como as outras definições em uso; (B) tirar junto e dizer quantos. Escolhida: B, o comportamento que o desenho dá ao canvas (seção 4.10, "Remover"), para os dois lugares fazerem o mesmo. Desfazer traz tudo de volta.
5. **Trocar o processo do participante.** Outra versão do mesmo processo mantém as pontas; outro processo, ou nenhum, leva as pontas para a borda, com aviso. Sem isso, o fluxo ficaria apontando um elemento que não existe.
6. **O próprio processo nasce com o primeiro participante** (desenho, seção 4.1), com o nome do processo. "Este processo" fica só como reserva, para o editor montado sem o nome.
7. **Segundo Pool sem contorno e segundo "Este processo".** A aba não deixa criar nenhum dos dois e diz de quem é o primeiro. Documento gravado fora da tela continua mostrado, com o problema do serviço.
8. **Inverter origem e destino.** Com dois participantes, o da outra ponta não é oferecido, e não haveria como trocar o sentido do fluxo. Opções: (A) um botão de inverter; (B) remover e criar de novo. Escolhida: A, com recusa explicada quando o elemento só vale de um lado.
9. **Parceiros no editor.** A 16.1 previu a chave `partners` no `PanelApi`, que muda `panel-api.ts` e os apoios de teste que listam todas as chaves, fora da lista. Opções: essa chave, ou o mesmo parâmetro com padrão da página de Parceiros. Escolhida: o parâmetro; o padrão foi para `src/shared/api`, porque agora duas pastas o usam (rule `file-organization`). **Precisa do mantenedor** só se ele quiser a chave.
10. **Catálogo de nós lido pela aba.** O `BlockSpec`, que o editor já tem, não traz o lado, e mudá-lo pede `model/blocks.ts`, da lista proibida. A aba lê o `GET /node-types` ao abrir: um pedido a mais.
11. **`messageFlowSide` opcional no tipo do painel.** O contrato sempre o traz; opcional, ele não quebra os três arquivos de teste fora da lista que montam `NodeType`. A falta conta como "não se liga".
12. **`usedBy` obrigatório na leitura de um parceiro.** Se o membro faltar, a leitura vira falha com "Tentar de novo", e a tela nunca diz "ninguém usa" por engano.
13. **Onde mostrar o uso.** A lista não traz `usedBy`, então uma coluna pediria uma leitura por linha. Escolhida: um botão por linha, que lê ao abrir.
14. **Leitor em arquivo próprio, chamado por `draft.ts`.** Chamado por `draft-declarations.ts`, faria um ciclo de imports, que o Biome recusa.

## 5. Requisitos, na parte do painel

Specs: `rules` = `message-flow-rules.spec.ts`, `reading` = `collaboration-reading.spec.ts`, `tab` = `collaboration-tab.spec.tsx`, `row` = `message-flow-row.spec.tsx`, `e2e` = `process-collaboration.spec.ts`.

| Requisito                                                        | Prova no painel                                                                                                                                                                                                                                       | Situação                                                                               |
| ---------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------- |
| 01:01-047, 01:01-061                                             | `reading`: "lê tudo o que o contrato aceita, sem ajuste", "grava, relê e acha tudo igual", "não perde o membro do processo que só declara participantes"; `e2e`: "declara os participantes e o fluxo de mensagem, salva, recarrega e acha tudo igual" | atendido                                                                               |
| 04:04-056, 04:04-098                                             | `reading`: os dois primeiros da linha acima (documentação e extensões); `tab`: "muda o nome e a documentação..."; `row`: "cria o fluxo, muda o nome e a documentação..."                                                                              | atendido; as extensões são preservadas, sem edição na tela, como nas outras definições |
| 04:04-035, 04:04-059, 04:04-060                                  | `tab`: "marca e desmarca a empresa e o papel do participante"; `e2e`: o primeiro teste                                                                                                                                                                | atendido                                                                               |
| 04:04-064, 04:04-068                                             | `partner-usage.spec.tsx` (7 testes); `partners.spec.ts`: "diz em que processos o parceiro é usado...", "recusa remover o parceiro em uso..."                                                                                                          | atendido                                                                               |
| 01:01-723, 04:04-104, 07:07-037                                  | `rules`, "Tabela 7.4 do BPMN": as 36 células, os 21 tipos e a raia                                                                                                                                                                                    | atendido                                                                               |
| 01:01-724                                                        | `message-flow-edits.spec.ts`: "não limita quantos fluxos chegam ao mesmo elemento"                                                                                                                                                                    | atendido                                                                               |
| 01:01-725, 04:04-092, 07:07-038, 10:10-135, 10:10-179, 10:10-298 | `rules`: "não oferece o participante da outra ponta"; `row`: o mesmo, com a explicação; `e2e`: "só oferece o que as regras aceitam..." e o texto de `message-flow-same-pool` em "mostra o texto de cada problema..."                                  | atendido                                                                               |
| 01:01-726                                                        | `rules`: `lane` na tabela e em "recusa %s nas duas pontas"                                                                                                                                                                                            | atendido; a raia não aparece entre os elementos                                        |
| 01:01-727                                                        | `rules`: os gateways na tabela; `row` e `e2e`: a Decisão entre os blocos que não podem ser origem                                                                                                                                                     | atendido                                                                               |
| 01:01-730, 02:02-011, 02:02-012                                  | `rules`: `annotation` nas duas pontas; `e2e`: a Anotação entre os recusados                                                                                                                                                                           | atendido                                                                               |
| 01:01-731                                                        | `rules`: `pool` como origem e destino; `row`: "troca a origem pelo destino quando os dois lados aceitam"                                                                                                                                              | atendido                                                                               |
| 04:04-105                                                        | é do modelo do serviço; no painel, a ponta só tem `participantRef` e `elementRef`                                                                                                                                                                     | provado no serviço                                                                     |
| 10:10-136                                                        | o mesmo teste de 01:01-724, com três fluxos no mesmo Início                                                                                                                                                                                           | atendido                                                                               |
| 10:10-138, 10:10-180                                             | `rules`: "diz por que o Início não é origem e o Fim não é destino"; `e2e`: "só oferece o que as regras aceitam..."                                                                                                                                    | atendido                                                                               |

"Atendido" vale pelo teste escrito; nenhum rodou ainda. O desenho no canvas é da 16.3, e a aba diz que ele vem depois.

## 6. A lista da Tabela 7.4 e as cópias

- `model/message-flow-table.json` é cópia byte a byte de `apps/backend/process/src/test/resources/message-flow-table.json`, e o `node-types.json` do e2e, do golden do serviço (conferidas com `cmp`).
- O último teste de `process-collaboration.spec.ts` lê as cópias e os originais e falha quando diferem. Ele fica no e2e porque só esse projeto do Nx depende do `process` e do `backoffice`: mudar um lado o faz rodar.
- O teste do painel usa um catálogo de teste (`collaboration-test-kit.ts`), com o lado de cada tipo escrito à mão e conferido contra a tabela. O código de produção não tem tabela: lê o serviço.

## 7. Observabilidade

Nenhum sinal novo. O que a pessoa vê:

- o texto de cada código: lista "Propriedades" do editor e, na aba, junto do participante, do parceiro ou da ponta;
- `version-uses-limit`: lista "Propriedades" e alto da aba;
- participante e fluxo na comparação: Versões, "Comparar revisões", seção "Definições";
- `partner_in_use` e os processos: janela de remover, em Parceiros;
- membro desconhecido no rascunho: o aviso de valores ajustados, que o editor já tem.

## 8. Testes que já existiam e mudaram

Nenhuma expectativa foi trocada. O exemplo do catálogo em `process-api.spec.ts` ganhou `messageFlowSide: 'both'`; `renderPartners` aceita `permissions`; os demais só ganharam casos.

## 9. Mudanças fora da minha lista

### Código: aplicado, nada pendente

| Arquivo, em `processos/`     | O que mudou                                                                                 | Prova                                                                                                             |
| ---------------------------- | ------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------- |
| `editor-dialogs.tsx`         | `openDefinitions(issue?)`, e `issue` e `processName` passados ao diálogo                    | `editor-dialogs.spec.tsx`: "abre as definições na aba do problema escolhido"                                      |
| `process-editor.tsx`         | o clique num problema de definição abre as Definições; `processName` levado até os diálogos | `process-editor-definitions.spec.tsx`: o clique nas cinco abas, a reabertura pelo botão e o nome do processo      |
| `process-workspace.tsx`      | `processName={active.name}`                                                                 | e2e: `renameOwnParticipant` procura o participante pelo nome do processo, em todo teste que declara participantes |
| `model/declaration-edits.ts` | os ids da colaboração em `declarationIds`                                                   | `declaration-edits.spec.ts`: "junta os ids da colaboração, dos participantes e dos fluxos de mensagem"            |

**As outras abas abrem pelo mesmo caminho**, sem desvio só para a colaboração. O teste de unidade clica num problema de cada uma: Colaboração, Erros, Escalações, Sinais e Itens de dados. No e2e, "mostra o texto de cada problema..." abre a Colaboração pelo clique, e "com problemas em mais de uma aba, o escolhido na lista abre a dele" prova Erros e Colaboração. Dentro de um subprocesso a lista só traz os problemas daquele nível, e nenhum é de definição.

### Documentação, para a sessão aplicar

- **`apps/frontend/backoffice/README.md`, linha 147** (Definições), depois de "com as definições de evento reutilizáveis.": "A última aba, "Colaboração", declara com quem o processo conversa: os participantes (o próprio processo, uma versão publicada de outro ou só a borda, com as empresas e os papéis de Parceiros) e os fluxos de mensagem entre eles. Cada ponta só oferece o que a Table 7.4 do BPMN aceita, pelo `messageFlowSide` do catálogo de nós, e diz por que o resto não entra. Clicar num problema de definição na lista "Propriedades" abre a janela na aba dele. O desenho dos participantes no canvas ainda não existe ([ADR 0059](../../../docs/adr/0059-colaboracao-participantes-fluxos-de-mensagem-e-parceiros.md))."
- **Mesmo arquivo, linha 20** (Parceiros): trocar "edita nome e descrição e remove" por "edita nome e descrição, mostra em quais versões publicadas cada um é usado e remove; o que está em uso não sai, e a janela lista os processos".
- **Mesmo arquivo, linha 275**: "janela "Definições" do processo: itens de dados, erros, escalações, sinais e colaboração".
- **`apps/frontend/backoffice/AGENTS.md`**: nada muda.
- **`apps/frontend/backoffice-e2e/AGENTS.md`, item "Parceiros"**, antes de "Não confere permissão": "A leitura de um parceiro traz `usedBy`, tirado das versões publicadas dos processos semeados que o citam, e a remoção do que está em uso recebe `409 partner_in_use`; o rascunho não conta."
- **Mesmo arquivo, item novo depois de "Parceiros"**: "- Colaboração (`src/support/process-collaboration-*.ts`): `processWithCollaboration({ collaboration, published })` semeia o processo da base com participantes e fluxos; `collaborationProblems(problemas)` (`process-service/validation-answers.ts`) devolve cada problema enquanto o participante ou o fluxo dele está no documento, sem repetir a regra do serviço; a comparação lista o que mudou na colaboração; e `tabTo` anda pela janela só com o Tab. Exemplo: `src/process-collaboration.spec.ts`."
- **Mesmo arquivo, item `processes`**: trocar "a comparação lista os blocos e as ligações que mudaram" por "a comparação lista os blocos, as ligações, os participantes e os fluxos de mensagem que mudaram".
- **`docs/guides/backoffice-api.md`, linha 41** (Parceiros): trocar `administracao/parceiros/partner-api-default.ts` por `src/shared/api/partner-api-default.ts`, "a página o recebe" por "a página e a aba Colaboração do editor o recebem", e acrescentar no fim: "a leitura por id traz `usedBy`, os processos com versão publicada que cita o parceiro (a lista não traz o membro), e a remoção do que está em uso volta `409 partner_in_use`".

## 10. O que não foi testado nem conferido

- Compilação, tipos, formatação, lint, testes de unidade e e2e: nada rodou.
- A cobertura do código novo, que estimei pela leitura dos ramos.
- O teste só com teclado usa a seta para baixo num `<select>` fechado, que no Chromium do Linux troca o valor. No macOS ela abre a lista, e o teste falharia lá.
- A aparência da aba nos dois temas: só usei classes do CoreUI e do Bootstrap que o painel já usa, sem estilo novo.
- Remover um bloco que é ponta de um fluxo não muda o fluxo: ele fica com "Elemento que não existe" e o problema do serviço. O desenho põe esse acerto na 16.3.

## 11. Validação, um comando por vez

Pela trava, quando for pesado. O filtro do Vitest é por trecho do caminho. Os comandos de tipos (`tsc` e `typecheck`) não foram conferidos; no painel, o `tsconfig.json` deixa os specs de fora, e por isso há um segundo para eles.

```bash
pnpm format
pnpm format:check
~/.claude/bin/heavy-run 'pnpm nx lint backoffice'
~/.claude/bin/heavy-run 'pnpm nx lint backoffice-e2e'
~/.claude/bin/heavy-run 'pnpm exec tsc -p apps/frontend/backoffice/tsconfig.json --noEmit'
~/.claude/bin/heavy-run 'pnpm exec tsc -p apps/frontend/backoffice/tsconfig.spec.json --noEmit'
~/.claude/bin/heavy-run 'pnpm nx typecheck backoffice-e2e'
~/.claude/bin/heavy-run 'pnpm nx test backoffice -- processos/model/collaboration processos/model/message-flow processos/model/declaration processos/model/draft'
~/.claude/bin/heavy-run 'pnpm nx test backoffice -- processos/definitions comparison-view validation-issues'
~/.claude/bin/heavy-run 'pnpm nx test backoffice -- processos/process-editor processos/editor-dialogs processos/process-workspace'
~/.claude/bin/heavy-run 'pnpm nx test backoffice -- administracao/parceiros shared/api/partner shared/api/process-api'
node tools/ai/check-legacy-name.mjs
```

O `pnpm format` pode juntar ou quebrar algumas linhas minhas. No e2e, que roda só na esteira: `process-collaboration.spec.ts`, `partners.spec.ts` e, pela mudança no serviço simulado, `process-publication.spec.ts`, `process-definitions.spec.ts` e `process-node-catalog.spec.ts`.

Na implantação, `process`, `run`, `run-worker` e `task` vêm antes do painel: a leitura antiga recusa um documento com a colaboração.
