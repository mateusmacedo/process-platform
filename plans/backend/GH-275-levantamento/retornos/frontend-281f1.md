# Retorno frontend #281 F1 e F3: "Explicar caminho" no cartão e o pedido de ajuste

Worktree GH-279. Sem commit. Nenhum teste de caso alterado; os arquivos em validação não foram editados.

## Situação

- **F1 e F3 implementadas.** Os 3 specs de tela rodaram na configuração do painel, um por vez: `path-explanation` 18/18,
  `path-explanation-section` 1/1, `path-adjustment` 4/4.

## Defeito de teste (qa, corrigido por quem orquestra)

Os 3 specs de tela usavam comandos do jest-dom, que o painel não tem; agora usam `textContent`.

## Arquivos (`apps/frontend/backoffice/src/`)

Novos: `shared/api/explanation-{contract,readers,api}.ts`, `shared/hooks/use-assistance-enabled.ts` (movido de
`processos/description`, o antigo foi para a lixeira), `app/(painel)/quadro/details/path-explanation.tsx`,
`path-explanation-result.tsx`, `path-explanation-statement.tsx`, `app/(painel)/processos/adjustment-notice.tsx`.

Alterados: `shared/api/panel-api.ts`, `shared/api/client-event-routes.ts`, `quadro/details/process-section.tsx`,
`processos/ready-editor.tsx`, `processos/process-address.ts`, `processos/process-workspace.tsx` e
`processos/assisted-rule/assisted-rule-scope.tsx` (só o import do hook). O Biome reformatou o que precisava.

Kits (chave `explanations`): os 10 do retorno da qa. Em `quadro/service-screen-test-kit.tsx`,
`quadro/board-workspace-api-test-kit.tsx` e `quadro/details/process-section-test-kit.tsx` também troquei
`assistance: {}` por `createFakeAssistanceApi()`, porque o cartão agora lê a chave.

## F3: seleção na abertura (liberada por quem orquestra)

`ready-editor.tsx` passa `focusStepId` a `processos/process-editor.tsx`, onde `OpeningSelection` seleciona o bloco uma
vez, depois de desenhado, por `useReactFlow().updateNode`. A mudança passa por `onNodesChange` sem histórico, e
`savedNode` (`model/draft.ts`) não grava `selected` (documento, rascunho e desfazer: conferidos por leitura).

A primeira tentativa, marcar `selected` em `editor-opening.ts`, não funciona: `toProcessGraph` descarta a seleção. O
arquivo voltou ao HEAD por `git checkout --` (ele só tinha a minha edição, conferido pela leitura anterior a ela).

**Limite: bloco dentro de subprocesso (`sub/etapa`).** O aviso mostra o nome, mas o editor não abre o nível nem
seleciona: o `openPath` começa vazio em `use-document-history.ts` e abri-lo pede mudança nele, em
`use-process-editor.ts` e em `editor-layout.tsx` (vetado).

## Decisões (opções, escolhida, porquê)

1. **Editar os 2 arquivos fora da lista ou parar.** **Escolhida: parar** (silêncio não é autorização); depois quem
   orquestra liberou.
2. **Componente em um ou três arquivos.** Três (`path-explanation`, `-result`, `-statement`), pelo limite de ~300 linhas;
   o aviso do editor também em arquivo próprio.
3. **`explanation-api-fake.ts` (tabela do desenho).** Não criado: nada o usa, os specs simulam a porta com `vi.fn`.
4. **`runId` no cartão.** Não enviado: o serviço escolhe a execução atual; `card.run` pode ser só uma reserva.
5. **503.** Qualquer 503 vira "indisponível agora" com "Tentar de novo"; `access_unavailable` mostra a mensagem dele,
   também com o botão.
6. **Sem `executions:read`.** "Este cartão ainda não tem execução." só aparece se a execução não estiver em
   `unreadable`, para não afirmar o que não foi lido.
7. **Um `listitem` por afirmação.** Valores, regra e referências usam blocos, sem listas internas.
8. **Aviso do editor.** Só etapa e versão (decisão 2 da qa, já aceita).

## Validação

Biome nos arquivos editados: sem erro. Vitest na configuração do painel, um arquivo por vez, verdes: `explanation-api` 6,
`explanation-routes` 1, `client-event-routes` 8, `panel-api` 9, `assisted-rule` 15, `process-bindings-field` 10, os 11
specs `process-section*`, `delegated-step-section` 4, `kanban-card-details-api` 9, `kanban-card-details` 9,
`kanban-card-address` 5, `kanban-card-children` 5, `process-address` 4, `editor-opening` 3, `process-editor` 13,
`process-workspace` 19.

- Specs de tela, depois do F3: `path-explanation` 18, `path-explanation-section` 1, `path-adjustment` 4, verdes.
- `assisted-rule-access`: 1 falha, "does not even read the switch without processes:update". Meu diff em
  `process-workspace` e `assisted-rule-scope` é só o import. **Não reproduzi no HEAD.**

Não rodado: `tsc`, `typecheck`, lint do Nx, build, e2e e os demais specs do painel.

## Ajustes depois da revisão

- 503 e demais falhas com botão mostram também `error.message` (o 401 mantém "Sua sessão expirou");
  `access_unavailable` ganhou "Tentar de novo" (corrige a decisão 5).
- O cartão mostra o título da coluna quando o quadro a tem; o tipo do cartão segue pelo id.
- `writeProcessAddress` apaga `etapa`, `ajuste` e `versao` ao trocar de processo.
- Os 10 specs `process-section-*` restantes e o `process-address` rodaram verdes depois das mudanças nos kits.
  Os specs de nível do quadro foram só amostrados: rodar a suíte.

## Sem teste (para a qa, por causa da meta de 90%)

`Waiting` (pode responder, candidatos, assumida, nomes pelo diretório), regra manual, observação, causa do
encerramento, `valueText` fora de número, título da coluna, recusas do leitor (ações, execuções ligadas, candidatos),
caminho `sub/etapa` do aviso, 401, 404, `access_unavailable` e a limpeza do endereço.

## Observabilidade

`explanations` entrou em `API_WORDS` (medida da rota sem cartão, execução nem espaço, com teste). O painel não registra
conteúdo da explicação.

## Depende de outro papel

- quem orquestra: `typecheck` do painel; conferir o `assisted-rule-access`.
