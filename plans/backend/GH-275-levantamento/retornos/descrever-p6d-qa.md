# P6d (qa): retorno

## Situação

- 10 specs novos em `processos/description/`, com 73 testes, todos verdes. Nenhum código de produção e nenhum spec existente foi alterado por mim.
- Os 28 specs de `description/`, um por chamada: 208 testes, 0 falhas, com `--testTimeout=20000` e cobertura.
- Sabotagem: 70 aplicadas, uma por vez, restauradas por cópia e conferidas com `cmp`. Os 73 testes caem com ao menos uma.
- Cobertura de `description/` (só os specs de `description/`): antes 94,10% de linhas e 87,77% de ramos; depois **98,38% e 94,04%**.
- Nenhum teste vermelho por defeito de produção.

## Atenção de quem orquestra

1. **Produção mudou durante o meu trabalho** (22:05:35): `use-resumable-description.ts`, `use-preview-canvas.ts`, `proposal-changes.tsx` e `use-guarded-request.ts`. Não fui eu; a trava de `cmp` parou o roteiro antes de qualquer sobrescrita. Ajustei o meu spec ao código novo (`assignee` é objeto, e não texto) e refiz a medida.
2. **`description-screen.spec.tsx` estourou o tempo** na linha de base, com os 5 s padrão e cobertura ligada: 3 testes de "montagem" (revela uma parte; parar; cancelar), com carga entre 5,1 e 5,7. Sozinho, com `--testTimeout=20000`, passou 24/24. Sem cobertura e com o tempo padrão não foi repetido.
3. **Permissão negada**: `heavy-run "pnpm exec biome check --write ..."` com a lista montada por expansão do zsh ("Permissão negada sem perguntar"). Rodei a forma simples, só de leitura, com caminhos literais (permitida) e apliquei à mão os 4 ajustes de formato apontados.

## Falta rodar (não é meu)

- `pnpm nx typecheck backoffice`: **não conferi os tipos** dos specs novos.
- Lint pelo Nx, build, e2e e Sonar.

## Arquivos (`apps/frontend/backoffice/src/app/(painel)/processos/description/`)

| Tema              | Arquivo                                                                                  |
| ----------------- | ---------------------------------------------------------------------------------------- |
| 1                 | `model/proposal-changes.spec.ts`, `proposal-changes.spec.tsx`                            |
| 2                 | `request-guard.spec.ts`                                                                  |
| 3                 | `use-resumable-description.spec.tsx`                                                     |
| 3 e 4 (tela)      | `description-resume-unsaved.spec.tsx`                                                    |
| 5                 | `use-proposal-selection.spec.ts`, `use-apply-proposal.spec.tsx`                          |
| meta de cobertura | `proposal-fields.spec.tsx`, `use-elapsed-seconds.spec.ts`, `description-session.spec.ts` |

## Abaixo da meta (acima de 90% em linhas e ramos)

| Arquivo                                     | Linhas | Ramos |
| ------------------------------------------- | ------ | ----- |
| `use-preview-materialization.ts`            | 75,0   | 50,0  |
| `model/inherit-identities.ts`               | 94,7   | 62,5  |
| `proposal-list.tsx`                         | 92,3   | 80,0  |
| `description-session.ts`                    | 93,8   | 83,3  |
| `question-card.tsx`                         | 100    | 83,3  |
| `use-preview-canvas.ts`                     | 95,1   | 85,7  |
| `use-preview-announcement.ts`               | 100    | 87,5  |
| `proposal-panel.tsx`                        | 93,8   | 88,9  |
| `model/materialize-conditions.ts`           | 98,1   | 89,3  |
| `block-phrases.ts` (exatamente 90)          | 100    | 90,0  |
| `use-assistance-enabled.ts` (exatamente 90) | 100    | 90,0  |

Os demais estão acima. O total do projeto não foi medido.

## Decisões

| Questão                                       | Opções                                                | Escolhida e porquê                                                                                                                   |
| --------------------------------------------- | ----------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------ |
| Nível dos testes do tema 5 e 3                | tela inteira; `renderHook` com dublês                 | `renderHook`: os testes de tela levam 2 a 5 s e já estouram sob carga; a tela ficou só no tema 4 e no aviso de rede                  |
| Tema 1, "candidato por expressão"             | só o modelo; modelo e componente                      | os dois: o texto do candidato mora em `proposal-changes.tsx`                                                                         |
| Arquivos fora dos 5 temas abaixo da meta      | só relatar; specs extras                              | 3 specs pequenos para os baratos (campos da proposta, contador, sessão), porque a meta vale por arquivo; o resto está relatado acima |
| Medida com o limite de 5 s estourando         | mexer no spec; `--testTimeout` só na linha de comando | a linha de comando: nenhum limite foi mudado em arquivo                                                                              |
| Teste "não desenha a lista quando nada mudou" | `textContent` vazio; sem elemento                     | sem elemento: uma lista vazia também não tem texto, e o teste não cairia                                                             |

## Nota sobre a S30

Tirar só a condição `workspaceId === undefined || processId === undefined` não derruba nada: sem um deles, a chave da guarda não coincide e nada é lido. O teste cai pela S69, que simula um valor padrão no lugar do ausente.

## Sabotagens

| Id  | Arquivo                        | De                                                                                                                            | Para                                                                                               | Falhas | `cmp` |
| --- | ------------------------------ | ----------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------- | ------ | ----- |
| S0  | `model/proposal-changes.ts`    | `[...names, target?.data.label ?? edge.target]`                                                                               | `[target?.data.label ?? edge.target]`                                                              | 1/12   | igual |
| S1  | `model/proposal-changes.ts`    | `target?.data.label ?? edge.target`                                                                                           | `edge.target`                                                                                      | 3/12   | igual |
| S2  | `model/proposal-changes.ts`    | `after: later.get(port)?.join(', ') ?? NONE,`                                                                                 | `after: later.get(port)?.join(', ') ?? '',`                                                        | 1/12   | igual |
| S3  | `model/proposal-changes.ts`    | `subject: branch ? 'Ligação do ramo ${branch.label}' : 'Ligação',`                                                            | `subject: 'Ligação',`                                                                              | 1/12   | igual |
| S4  | `model/proposal-changes.ts`    | `after: branch.condition \|\| 'Sem condição',`                                                                                | `after: branch.condition \|\| '',`                                                                 | 1/12   | igual |
| S5  | `model/proposal-changes.ts`    | `const old = earlier.find((item) => item.id === branch.id);`                                                                  | `const old = earlier.find((item) => item.id === branch.id) ?? { condition: 'zz' };`                | 1/12   | igual |
| S6  | `model/proposal-changes.ts`    | `before: old.visibleWhen \|\| 'Sempre visível',`                                                                              | `before: old.visibleWhen \|\| '',`                                                                 | 1/12   | igual |
| S7  | `model/proposal-changes.ts`    | `graphAt({ root: document.graph, path: levelPath })`                                                                          | `graphAt({ root: document.graph, path: [] })`                                                      | 1/12   | igual |
| S8  | `model/proposal-changes.ts`    | `earlier === undefined \|\| later === undefined`                                                                              | `earlier === undefined && later === undefined`                                                     | 1/12   | igual |
| S9  | `model/proposal-changes.ts`    | `if (after === undefined) {`                                                                                                  | `if (after === null) {`                                                                            | 1/12   | igual |
| S10 | `model/proposal-changes.ts`    | `if (document === proposed) {`                                                                                                | `if (document === null) {`                                                                         | 1/12   | igual |
| S11 | `model/proposal-changes.ts`    | `if (difference.before !== difference.after) {`                                                                               | `if (difference) {`                                                                                | 9/12   | igual |
| S12 | `proposal-changes.tsx`         | `return candidate.expression;`                                                                                                | `return 'expr';`                                                                                   | 1/4    | igual |
| S13 | `proposal-changes.tsx`         | `: candidateName(data.assignee);`                                                                                             | `: 'x';`                                                                                           | 1/4    | igual |
| S14 | `proposal-changes.tsx`         | `return 'O responsável do cartão';`                                                                                           | `return 'Cartão';`                                                                                 | 1/4    | igual |
| S15 | `proposal-changes.tsx`         | `\|\| 'Ninguém';`                                                                                                             | `\|\| '';`                                                                                         | 1/4    | igual |
| S16 | `proposal-changes.tsx`         | `if (changes.length === 0) {`                                                                                                 | `if (changes.length < 0) {`                                                                        | 1/4    | igual |
| S17 | `request-guard.ts`             | `return stored === null ? null : (JSON.parse(stored) as GuardedRequest);`                                                     | `return null;`                                                                                     | 4/7    | igual |
| S18 | `request-guard.ts`             | `window.sessionStorage.setItem(key, JSON.stringify(request)); } catch {`                                                      | `window.sessionStorage.setItem(key, JSON.stringify(request)); } finally {`                         | 1/7    | igual |
| S19 | `request-guard.ts`             | `// WHY: armazenamento bloqueado ou conteúdo estragado só tira a retomada; o pedido segue no serviço. return null;`           | `throw new Error('sabotagem');`                                                                    | 2/7    | igual |
| S20 | `request-guard.ts`             | `if (personId === undefined) {`                                                                                               | `if (personId === null) {`                                                                         | 1/7    | igual |
| S21 | `request-guard.ts`             | `JSON.stringify([workspaceId, processId, personId])`                                                                          | `JSON.stringify([processId, personId])`                                                            | 1/7    | igual |
| S22 | `request-guard.ts`             | `JSON.stringify([workspaceId, processId, personId])`                                                                          | `JSON.stringify([workspaceId, personId])`                                                          | 1/7    | igual |
| S23 | `request-guard.ts`             | `JSON.stringify([workspaceId, processId, personId])`                                                                          | `JSON.stringify([workspaceId, processId])`                                                         | 1/7    | igual |
| S24 | `use-resumable-description.ts` | `status === 'pending' \|\| status === 'ready'`                                                                                | `status === 'ready'`                                                                               | 1/12   | igual |
| S25 | `use-resumable-description.ts` | `status === 'pending' \|\| status === 'ready'`                                                                                | `status === 'pending'`                                                                             | 1/12   | igual |
| S26 | `use-resumable-description.ts` | `? !isResumable(result.value)`                                                                                                | `? false`                                                                                          | 3/12   | igual |
| S27 | `use-resumable-description.ts` | `: result.error.kind === 'not-found';`                                                                                        | `: false;`                                                                                         | 1/12   | igual |
| S28 | `use-resumable-description.ts` | `: result.error.kind === 'not-found';`                                                                                        | `: true;`                                                                                          | 2/12   | igual |
| S29 | `use-resumable-description.ts` | `removeRequestGuard(owner); return; } let abandoned`                                                                          | `return; } let abandoned`                                                                          | 1/12   | igual |
| S30 | `use-resumable-description.ts` | `if (workspaceId === undefined \|\| processId === undefined) {`                                                               | `if (workspaceId === null) {`                                                                      | 0/12   | igual |
| S31 | `use-resumable-description.ts` | `if (abandoned) {`                                                                                                            | `if (abandoned === null) {`                                                                        | 1/12   | igual |
| S32 | `use-description-flow.ts`      | `resumed.unsaved ? -1 : editor.editorChange`                                                                                  | `editor.editorChange`                                                                              | 1/2    | igual |
| S33 | `use-resumable-description.ts` | `: result.error.kind === 'not-found';`                                                                                        | `: true;`                                                                                          | 1/2    | igual |
| S34 | `use-proposal-selection.ts`    | `selectSteps({ steps, excluded }).dropped`                                                                                    | `selectSteps({ steps, excluded }).dropped.slice(0, 1)`                                             | 1/4    | igual |
| S35 | `use-proposal-selection.ts`    | `const others = before.filter((item) => itemKey(item) !== key);`                                                              | `const others = before;`                                                                           | 1/4    | igual |
| S36 | `use-proposal-selection.ts`    | `next.delete(key);`                                                                                                           | `next.has(key);`                                                                                   | 1/4    | igual |
| S37 | `use-proposal-selection.ts`    | `setExcluded([]); `                                                                                                           | (apagar)                                                                                           | 1/4    | igual |
| S38 | `use-apply-proposal.ts`        | `setCheck({ suggestionId: id, lost });`                                                                                       | `setCheck(null);`                                                                                  | 1/13   | igual |
| S39 | `use-apply-proposal.ts`        | `if (phase === 'ready' && suggestionId !== null) {`                                                                           | `if (suggestionId !== null) {`                                                                     | 1/13   | igual |
| S40 | `use-apply-proposal.ts`        | `if (server === null) { setProblem(UNCHECKED_DRAFT);`                                                                         | `if (server === null) {`                                                                           | 1/13   | igual |
| S41 | `use-apply-proposal.ts`        | `onObsolete(); return; } const lost`                                                                                          | `return; } const lost`                                                                             | 1/13   | igual |
| S42 | `use-apply-proposal.ts`        | `const reset = () => { setCheck(null);`                                                                                       | `const reset = () => {`                                                                            | 1/13   | igual |
| S43 | `use-apply-proposal.ts`        | `partial ? 'partial' : 'applied'`                                                                                             | `'partial'`                                                                                        | 1/13   | igual |
| S44 | `use-apply-proposal.ts`        | `\|\| resolved.current.has(suggestionId)`                                                                                     | (apagar)                                                                                           | 1/13   | igual |
| S45 | `use-apply-proposal.ts`        | `suggestionId === null \|\| resolved`                                                                                         | `resolved`                                                                                         | 1/13   | igual |
| S46 | `use-apply-proposal.ts`        | `setProblem(UNCHECKED_DRAFT); setApplying(false);`                                                                            | `setProblem(UNCHECKED_DRAFT);`                                                                     | 2/13   | igual |
| S47 | `use-apply-proposal.ts`        | `onObsolete(); setApplying(false); return; } const tally`                                                                     | `setApplying(false); return; } const tally`                                                        | 1/13   | igual |
| S48 | `use-apply-proposal.ts`        | `setProblem(UNCHECKED_VALIDATION);`                                                                                           | `setProblem(NO_PROBLEM);`                                                                          | 1/13   | igual |
| S49 | `use-apply-proposal.ts`        | `isStaleProposal({ requested, current: latest.current })`                                                                     | `requested === null`                                                                               | 1/13   | igual |
| S50 | `description-session.ts`       | `if (!result.ok) { return null; } const { revision`                                                                           | `if (!result) { return null; } const { revision`                                                   | 1/3    | igual |
| S51 | `description-session.ts`       | `if (!result.ok) { return null; } const { issues`                                                                             | `if (!result) { return null; } const { issues`                                                     | 1/3    | igual |
| S52 | `description-session.ts`       | `issue.severity === 'error'`                                                                                                  | `issue.severity !== 'error'`                                                                       | 1/3    | igual |
| S53 | `use-elapsed-seconds.ts`       | `if (!running) {`                                                                                                             | `if (running === null) {`                                                                          | 1/2    | igual |
| S54 | `use-elapsed-seconds.ts`       | `setSeconds(0); `                                                                                                             | (apagar)                                                                                           | 1/2    | igual |
| S55 | `assignee-field.tsx`           | `wanted !== '' && normalizedText(option.name) === wanted`                                                                     | `false`                                                                                            | 1/14   | igual |
| S56 | `assignee-field.tsx`           | `wanted !== '' && normalizedText(option.name) === wanted`                                                                     | `normalizedText(option.name).includes(wanted)`                                                     | 1/14   | igual |
| S57 | `assignee-field.tsx`           | `suggested && choice === undefined`                                                                                           | `suggested`                                                                                        | 1/14   | igual |
| S58 | `assignee-field.tsx`           | `return ANY_MEMBER;`                                                                                                          | `return PENDING;`                                                                                  | 1/14   | igual |
| S59 | `assignee-field.tsx`           | `candidates: [option.candidate] });`                                                                                          | `candidates: [] });`                                                                               | 2/14   | igual |
| S60 | `assignee-field.tsx`           | `onChoose({ kind: 'anyMember' }); return;`                                                                                    | `return;`                                                                                          | 1/14   | igual |
| S61 | `assignee-field.tsx`           | `onChoose(option && {`                                                                                                        | `option && onChoose({`                                                                             | 1/14   | igual |
| S62 | `origin-confirmations.tsx`     | `onInclude(item.ref, included);`                                                                                              | `onInclude(item.ref, true);`                                                                       | 1/14   | igual |
| S63 | `origin-confirmations.tsx`     | `kept={!items.some((item) => gone.has(itemKey(item.ref)))}`                                                                   | `kept={true}`                                                                                      | 1/14   | igual |
| S64 | `origin-confirmations.tsx`     | `item.ref.branchId === undefined`                                                                                             | `item !== undefined`                                                                               | 1/14   | igual |
| S65 | `question-card.tsx`            | `onAnswer(free.trim());`                                                                                                      | `onAnswer(free);`                                                                                  | 1/14   | igual |
| S66 | `question-card.tsx`            | `if (free.trim() !== '') {`                                                                                                   | `if (free !== null) {`                                                                             | 1/14   | igual |
| S67 | `question-card.tsx`            | `document.getElementById(inputId)?.focus();`                                                                                  | `document.getElementById(inputId);`                                                                | 1/14   | igual |
| S68 | `question-card.tsx`            | `if (!TYPING_TAGS.has(document.activeElement?.tagName ?? '')) {`                                                              | `if (TYPING_TAGS) {`                                                                               | 1/14   | igual |
| S69 | `use-resumable-description.ts` | `if (workspaceId === undefined \|\| processId === undefined) { return; } const owner = { workspaceId, processId, personId };` | `const owner = { workspaceId: workspaceId ?? 'w-1', processId: processId ?? 'proc-1', personId };` | 2/12   | igual |

## Teste e sabotagem que o derruba

### `model/proposal-changes.spec.ts`

- proposalChanges: ligações mostra o destino de antes e o de depois do bloco que já existia: S1, S11
- proposalChanges: ligações diz "Nenhum" no lado em que a porta não tem ligação: S1, S2, S11
- proposalChanges: ligações junta os destinos da mesma porta e usa o id do destino que não existe: S0, S1, S11
- proposalChanges: ligações nomeia a ligação pelo ramo de onde ela sai: S3, S11
- proposalChanges: ramos e campos diz "Sem condição" no lado em que a condição está vazia: S4, S11
- proposalChanges: ramos e campos não compara a condição do ramo que é novo: S5, S11
- proposalChanges: ramos e campos mostra a regra de exibição do campo que já existia, e só a lista do novo: S6, S11
- proposalChanges: níveis e nada mudado compara os blocos do subprocesso aberto: S7, S11
- proposalChanges: níveis e nada mudado não mostra nada quando o nível aberto falta num dos lados: S8
- proposalChanges: níveis e nada mudado deixa de fora o bloco que é novo e o que saiu: S9
- proposalChanges: níveis e nada mudado não mostra nada quando a proposta é o próprio documento: S10
- proposalChanges: níveis e nada mudado não mostra nada quando a cópia do documento é igual: S11

### `proposal-changes.spec.tsx`

- ProposalChanges: responsável escreve o candidato por expressão com a própria expressão: S12
- ProposalChanges: responsável escreve o responsável do cartão, a própria pessoa e o que a lista não leu: S13, S14
- ProposalChanges: responsável diz "Ninguém" quando a lista de candidatos fica vazia: S15
- ProposalChanges: responsável não desenha a lista quando nada mudou: S16

### `request-guard.spec.ts`

- guarda do pedido de descrição devolve o que gravou: S17
- guarda do pedido de descrição não lança com o armazenamento bloqueado, e não devolve nada: S18, S19
- guarda do pedido de descrição não devolve nada de um conteúdo estragado: S19
- guarda do pedido de descrição não guarda, não lê e não apaga sem o id da pessoa: S20
- guarda do pedido de descrição tem uma guarda própria para outro espaço: S17, S21
- guarda do pedido de descrição tem uma guarda própria para outro processo: S17, S22
- guarda do pedido de descrição tem uma guarda própria para outra pessoa: S17, S23

### `use-resumable-description.spec.tsx`

- useResumableDescription volta o pedido que o serviço diz pending, e a pessoa o encerra: S24
- useResumableDescription volta o pedido que o serviço diz ready, e a pessoa o encerra: S25
- useResumableDescription não volta o pedido cancelled e apaga a guarda: S26
- useResumableDescription não volta o pedido failed e apaga a guarda: S26
- useResumableDescription não volta o pedido expired e apaga a guarda: S26
- useResumableDescription apaga a guarda do pedido que não existe mais: S27
- useResumableDescription volta o pedido quando a leitura falha por network e mantém a guarda: S28
- useResumableDescription volta o pedido quando a leitura falha por server e mantém a guarda: S28
- useResumableDescription não lê nem volta a guarda sem id, e a apaga: S29
- useResumableDescription não faz nada enquanto a tela não tem o espaço: S69
- useResumableDescription não faz nada enquanto a tela não tem o processo: S69
- useResumableDescription ignora a resposta que chega depois de a tela sair: S31

### `description-resume-unsaved.spec.tsx`

- Descrever processo: retomada descarta como obsoleta a proposta feita sobre desenho não salvo, e pede de novo pelo formulário: S32
- Descrever processo: retomada retoma quando a rede falha na leitura, avisa e oferece tentar de novo: S33

### `use-proposal-selection.spec.ts`

- useProposalSelection leva junto a ligação do bloco desmarcado: S34
- useProposalSelection não repete o item desmarcado duas vezes e o devolve ao marcar: S35
- useProposalSelection guarda o responsável escolhido e o esquece quando a escolha é desfeita: S36
- useProposalSelection volta ao começo com o que foi desmarcado e escolhido: S37

### `use-apply-proposal.spec.tsx`

- useApplyProposal: conferência ao ficar pronta libera o aplicar depois de ler o rascunho: S38
- useApplyProposal: conferência ao ficar pronta não confere antes de a proposta ficar pronta: S39
- useApplyProposal: conferência ao ficar pronta avisa quando o rascunho não responde: S40
- useApplyProposal: conferência ao ficar pronta descarta quando o rascunho mudou no servidor: S41
- useApplyProposal: conferência ao ficar pronta volta ao começo no reset: S42
- useApplyProposal: aplicar aplica e registra o desfecho com as contagens: S43
- useApplyProposal: aplicar registra como parcial quando algo foi desmarcado, e uma vez só: S44
- useApplyProposal: aplicar não registra desfecho sem pedido: S45
- useApplyProposal: aplicar não aplica quando o rascunho não responde: S46
- useApplyProposal: aplicar não aplica quando o pedido não tem base: S46
- useApplyProposal: aplicar descarta sem aplicar quando o rascunho mudou depois da conferência: S47
- useApplyProposal: aplicar não aplica quando a validação não responde: S48
- useApplyProposal: aplicar descarta sem aplicar quando o editor mudou durante a validação: S49

### `description-session.spec.ts`

- createDescriptionSession não devolve rascunho quando a leitura falha: S50
- createDescriptionSession não devolve contagens quando a validação falha: S51
- createDescriptionSession separa os erros dos avisos da validação: S52

### `use-elapsed-seconds.spec.ts`

- useElapsedSeconds não conta enquanto está desligado: S53
- useElapsedSeconds conta os segundos, para ao desligar e recomeça do zero: S54

### `proposal-fields.spec.tsx`

- AssigneeField sugere quem tem o nome escrito na descrição e confirma com um clique: S55, S59
- AssigneeField não sugere ninguém sem texto, mesmo com a lista lida: S56
- AssigneeField mostra a escolha feita e deixa de sugerir: S57
- AssigneeField mostra "Qualquer membro" quando foi a escolha: S58
- AssigneeField entrega a escolha do valor "person:p-1": S59
- AssigneeField entrega a escolha do valor "any": S60
- AssigneeField entrega a escolha do valor "": S61
- OriginConfirmations pergunta numa vez só pelos blocos que fecham o fluxo e tira todos juntos: S62
- OriginConfirmations marca "Tirar" no item que já saiu: S63
- OriginConfirmations não oferece manter ou tirar um ramo: S64
- QuestionCard envia a resposta livre sem os espaços das pontas: S65
- QuestionCard não envia resposta em branco: S66
- QuestionCard leva o foco para a resposta livre: S67
- QuestionCard não tira o foco de quem está digitando: S68
