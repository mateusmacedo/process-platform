# GH-365, frontend, primeira rodada

Worktree `GH-365`, sem commit. Caminhos a partir de `apps/frontend/backoffice/src`.

## Arquivos

Novos:

- `core/session/panel-address.ts`: `WORKSPACE_PARAM` (`espaco`), `withWorkspace`, `requestedWorkspaceOf`, `writeWorkspaceAddress`.
- `core/session/use-panel-href.ts`: `usePanelHref()`.
- `core/session/switch-guards.tsx`: `SwitchGuardProvider`, `useSwitchGuard`, `useSwitchGuards`.
- `shared/ui/panel-link.tsx`: `PanelLink`.
- `layout/{workspace-gate,workspace-dialog,workspace-menu}.tsx`, `layout/{workspace-choices,switch-target}.ts`.

Alterados:

- Sessão: `core/session/active-workspace.ts` (`resolveActiveWorkspace` e `TAB_WORKSPACE_STORAGE_KEY` no lugar de `activeWorkspaceOf` e `ACTIVE_WORKSPACE_STORAGE_KEY`), `core/session/session.ts` (`lostWorkspaceId?`, `recentWorkspaceIds?`), `shared/hooks/use-bff-session.ts`, `shared/hooks/use-realtime.ts`.
- Layout: `default-layout`, `app-header`, `app-footer`, `app-sidebar`, `app-sidebar-nav`, `app-breadcrumb`.
- Guardas: `app/(painel)/processos/process-editor.tsx`, `app/(painel)/quadro/use-board.ts`.
- Links (`Link` para `PanelLink`): telas de execuções, intervenções, tarefas, migrações, parceiros, editor (avisos e campos), vínculos do quadro, detalhes do cartão e `shared/process/{task-process-data,incident-wait,child-wait}.tsx`. `relations-section.tsx` (`<a>`) e `automations-screen.tsx` (`router.replace`) usam o mesmo módulo.
- Texto: `app/(painel)/sem-acesso/no-access-message.tsx` ("no cabeçalho" para "no menu do usuário").

Removido, com `trash`: `layout/workspace-switcher.tsx`.

## Como funciona

1. A sessão resolve o espaço: endereço, aba (`sessionStorage`, mesma chave `backoffice-workspace`), conta (argumento vazio) e primeiro. O `localStorage` deixa de ser lido.
2. `WorkspaceGate` (acima do `SessionGate`) lê o `?espaco=`: outro espaço alcançável troca a sessão sem montar tela; espaço alheio mostra a recusa; sem parâmetro, escreve o do ativo. O conteúdo tem `key={active.id}`.
3. A troca pelo menu só navega (`router.push` para a raiz da seção com o espaço novo); o portão faz o resto.

## Decisões

| Questão                                                                         | Opções                                                                                  | Escolhida e porquê                                                                                                                                                                                                                                                                                       |
| ------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Quem dispara a troca                                                            | (a) `selectWorkspace` e depois navegar; (b) navegar, e o endereço trocar a sessão       | (b): em (a) a rota antiga remonta no espaço novo e pede o quadro anterior                                                                                                                                                                                                                                |
| Como os links levam o espaço                                                    | (a) `workspaceId` em cada montador puro; (b) `PanelLink`/`usePanelHref` na renderização | (b): assinaturas dos montadores e `nav.ts` ficam iguais (`activeHref` e `allowsRoute` comparam caminho)                                                                                                                                                                                                  |
| Recusa e aba com espaço perdido (o painel escreve o parâmetro em todo endereço) | (a) todo id inalcançável é recusa; (b) id igual ao da aba é perda                       | (b): sem isso, recarregar depois de perder o acesso daria recusa, e não o próximo com aviso                                                                                                                                                                                                              |
| Onde a recusa aparece                                                           | (a) status novo na sessão; (b) no portão                                                | (b): a sessão fica num espaço alcançável; o rodapé mostra esse, nunca o nome recusado                                                                                                                                                                                                                    |
| Escrita do parâmetro                                                            | efeito no próprio portão; componente irmão antes das telas                              | irmão: um `replaceState` depois do `router.replace('/sem-acesso')` descartaria a navegação (`next/dist/client/components/app-router-instance.js:151-154` descarta a ação pendente; `app-router.js:302-313` mostra que o `replaceState` com `null` dispara um `restore`; lido, **não visto em execução**) |
| Guardas de alteração não salva                                                  | `useEffect`; `useInsertionEffect`                                                       | inserção: esconder desfaz os efeitos de layout e passivos (`react-dom-client.development.js`, `disappearLayoutEffects`, linha 16485), e o rascunho continua vivo; a exclusão desfaz o de inserção mesmo escondido (linha 15563). Lido no react-dom instalado, **não testado**                            |
| Quem inscreve guarda                                                            | só o editor; editor e quadro                                                            | os dois; o quadro (gravação pendente ou com falha) não tem "Salvar e trocar"                                                                                                                                                                                                                             |
| Tempo real (2.3)                                                                | confiar no `close()`; marcar o efeito como fechado                                      | marca: os tratadores são `useEffectEvent` e leriam a tela nova                                                                                                                                                                                                                                           |
| Raiz da seção                                                                   |                                                                                         | item de menu mais específico; `/administracao/espacos/espaco?id=` mantém o `id`; `/sem-acesso` vai para `/`                                                                                                                                                                                              |

## Onde o desenho diverge do código

- **Decisão pendente (D2, "Não cai no primeiro")**: na recusa, nenhuma tela mostra dado, mas a sessão, o menu lateral, o rodapé e o `sessionStorage` de uma aba nova assumem o espaço da aba, da conta ou o primeiro. Opções: (a) manter (menu e saída continuam utilizáveis; recomendada); (b) sessão sem espaço ativo na recusa, com o menu vazio e o rodapé sem nome, o que pede um campo a mais na sessão para o `SessionGate` não mandar para `/sem-acesso`.
- A `key` do portão descarta as telas escondidas porque o conteúdo do layout é o roteador de rotas, que guarda as escondidas em estado próprio (`next/dist/client/components/bfcache-state-manager.js:14-24`, `layout-router.js:392,519`). Lido, **não visto em execução**.

- O parâmetro do quadro é `quadro`, e não `board` (`quadro/use-board-address.ts`).
- A lista 2.4 estava incompleta: há links em tabelas, avisos, breadcrumb, menu do usuário e `shared/process`.
- `workspaceHref` e a volta para `/administracao/espacos` ficaram com `Link` comum (administração não usa o ativo); o portão põe o parâmetro depois de abrir.

## Limitação

Voltar ou avançar do navegador para um endereço de outro espaço troca **sem perguntar**, e o rascunho não salvo se perde. A pergunta só existe na troca pelo diálogo.

## Conferência

Biome nos 47 arquivos alterados: sem erro. Vitest, um arquivo por vez, nos specs relacionados (não a suíte). `tsc` e navegador: **não rodados**.

**O `typecheck` de quem orquestra só passa depois do qa**: o alvo confere também os specs, e três deixam de compilar: `core/session/active-workspace.spec.ts` (importa `activeWorkspaceOf`), `shared/hooks/use-bff-session.spec.tsx:4` (importa `ACTIVE_WORKSPACE_STORAGE_KEY`; o Vitest o roda, e falham só os 2 testes abaixo) e `layout/workspace-switcher.spec.tsx` (importa o módulo removido).

Tamanho: `WorkspaceDialog` segue acima de ~80 linhas, mesmo com a lista e o rodapé em componentes próprios. Proposta: levar a troca (escolher, salvar, navegar) a um hook `useWorkspaceSwitch`.

### Specs que quebram (para o qa)

Só por causa do `espaco` no `href`: rodei os 14 arquivos com o `withWorkspace` desligado, todos passaram, e restaurei. A asserção esperada passa a levar `&espaco=<id>` (ou `?espaco=<id>`).

| Arquivo (`.spec.tsx`)                                              | Testes |
| ------------------------------------------------------------------ | ------ |
| `administracao/parceiros/partner-usage`                            | 1      |
| `processos/execucao/run-child`                                     | 3      |
| `processos/execucao/run-incident`                                  | 2      |
| `processos/execucao/run-list`                                      | 3      |
| `processos/execucao/runs-view`                                     | 2      |
| `processos/intervencoes/incident-list`                             | 2      |
| `processos/tarefas/task-inbox`                                     | 1      |
| `quadro/details/process-section`                                   | 1      |
| `quadro/details/process-section-child`                             | 3      |
| `quadro/details/process-section-incident`                          | 2      |
| `quadro/kanban-card-details-api`                                   | 1      |
| `quadro/kanban-relations`                                          | 1      |
| `quadro/automacoes/automations-screen` ("abre o primeiro quadro…") | 1      |
| `shared/process/task-process-data`                                 | 1      |

Por mudança pedida:

- `shared/hooks/use-bff-session.spec.tsx`: "usa o workspace guardado no navegador" e "escolher um workspace troca as permissões e guarda a escolha" leem e gravam o `localStorage`; agora é `sessionStorage` com `TAB_WORKSPACE_STORAGE_KEY`.
- `app/(painel)/sem-acesso/page.spec.tsx`: o texto diz "no menu do usuário".
- `core/session/active-workspace.spec.ts`: importa `activeWorkspaceOf`, que saiu (não rodado).
- `layout/workspace-switcher.spec.tsx`: o componente saiu; o spec deve sair (não rodado).
- `backoffice-e2e/src/workspace-access.spec.ts`: semeia o `localStorage` e usa o seletor do cabeçalho (lido, não rodado).

## Para o qa testar

- A guarda da tela escondida dá para testar no Vitest com `<Activity mode="hidden">`.
- Spec que abrir o diálogo ou montar o portão com espaço ativo precisa de `useRouter`, `usePathname` e `useSearchParams` no mock de `next/navigation`. O de `app-header.spec` só tem `usePathname`; o `layout.spec` passa porque a sessão dele tem `workspaces: []`.
- `app-header.spec.tsx:215-224` passa porque o nome está no menu do usuário, fechado mas no DOM; `:226` passa porque a sessão padrão não tem espaços. Vale reescrever os dois para abrir o menu.

Controles e nomes acessíveis:

- Botão "Abrir o menu do usuário" (`layout/app-header.tsx`), com o texto "Espaço de trabalho" e o nome (`layout/workspace-menu.tsx`) e o item "Trocar de espaço" (só com dois ou mais).
- Diálogo "Trocar de espaço" (`layout/workspace-dialog.tsx`): campo "Buscar espaço de trabalho", lista "Espaços de trabalho", um botão por espaço, o ativo com `aria-current="true"` e o selo "Em uso", "Nada encontrado.".
- Mesmo diálogo, "Alterações não salvas": "Cancelar", "Trocar sem salvar", "Salvar e trocar"; falha: "Não foi possível salvar. Tente de novo ou troque sem salvar.".
- Recusa (`layout/workspace-gate.tsx`): título "Você não tem acesso a este espaço de trabalho", botão "Escolher outro espaço".
- Aviso de perda: "O espaço de trabalho que você usava não está mais disponível. Você está em <nome>.".
- Rodapé (`layout/app-footer.tsx`): "Espaço: <nome>".

Comportamentos: as quatro origens da resolução e a perda (`resolveActiveWorkspace`); endereço alheio em aba nova; `espaco` escrito em cada rota; troca em cada seção sem pedido com o espaço anterior (inclusive Migrações e Automações com `?quadro`); tela escondida descartada; editor com rascunho não salvo, visível e depois de ir a outra página; aviso de tempo real entregue depois do `close`; busca sem acento e ordem; foco no campo ao abrir e de volta ao botão do menu ao fechar; Escape; dois temas; `/sem-acesso` aberto sem parâmetro numa rota sem permissão.

O foco (entrada no campo e retorno) saiu da leitura do `CFocusTrap` do CoreUI e **não foi visto no navegador**. O portão, o diálogo e as guardas não têm teste ainda.

## Ponto de encaixe da segunda rodada

- **Conta**: preencher `recentWorkspaceIds` em `SessionState`, em `stateOf` (`use-bff-session.ts`), a partir de `check.access`. A resolução (`accountIds`) e a ordem da lista (`Session.recentWorkspaceIds`, hoje ausente da saída enquanto o estado não a tiver) já o usam.
- **Aviso em outro navegador (depende do backend)**: o aviso de perda só nasce do que a aba guardava. Pelo D5, o `GET /me` devolve só os ids ainda válidos, e o painel não tem como saber que o último usado se perdeu. O critério "quem entra em outro navegador [...] abre em outro disponível, com aviso" fica **sem cobertura** até o contrato informar a perda.
- **Guardar a escolha**: chamar a rota em `selectWorkspace`, que cobre menu e link aberto; a falha vira aviso na tela e não impede a troca.
- **Relato da recusa**: efeito em `WorkspaceRefusal` (`workspace-gate.tsx`), com o tipo novo de `client-events.ts`. Até lá, a troca e a recusa não têm sinal (rule `observability-delivery`).
- **Documentos** (arquiteto): `apps/frontend/backoffice/AGENTS.md`, o item das `permissions` ainda cita o seletor do cabeçalho, o `localStorage` e `workspace-switcher.tsx`; guia de página nova (link do painel usa `PanelLink`).

## Releitura no 403

D2, terceiro ponto. Caminhos a partir de `apps/frontend/backoffice/src`.

- `shared/api/forbidden-responses.ts` (novo): `withForbiddenReport(client)` avisa o `403` de caminhos `/v1/workspaces/{id}/...`; `onWorkspaceForbidden` é quem ouve. O resultado não muda.
- Aplicado nos dois clientes de `/panel-api`: `createPanelApi` (`shared/api/panel-api.ts`) e `shared/api/partner-api-default.ts`.
- `shared/hooks/use-forbidden-recheck.ts` (novo), chamado por `use-bff-session.ts`: só o espaço ativo dispara o `recheck`.
- `shared/hooks/session-reread.ts` (novo): o `shouldRereadSession` saiu do `use-realtime.ts`, agora com a chave por parâmetro. Uma releitura por minuto; no 403, uma chave por espaço (`bo_forbidden_session_reread:<id>`).

### Decisões

| Questão                 | Opções                                                                                  | Escolhida e porquê                                                                                                             |
| ----------------------- | --------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------ |
| Onde observar o 403     | (a) em cada tela; (b) no `createHttpClient`; (c) invólucro nos clientes de `/panel-api` | (c): o `createHttpClient` também serve sessão, entrada e `access`, que ficam fora do pedido                                    |
| Chave do limite no 403  | uma para tudo; uma por espaço                                                           | por espaço: perder um segundo espaço dentro de um minuto também é percebido                                                    |
| Caminho sem o invólucro |                                                                                         | `/access/*` (diretório e membros do espaço, inclusive do ativo) e o relato ao BFF não disparam: o pedido limita a `/panel-api` |

Sinal: a releitura não tem log nem relato; entra com os de `client-events.ts` na segunda rodada.

### Para o qa

1. 403 num caminho do espaço ativo relê `GET /auth/session` uma vez; o espaço fora da lista abre o próximo, com o aviso de perda.
2. Espaço ainda na lista: a tela mostra o erro de hoje, sem segunda leitura (várias respostas 403 juntas ou repetidas em menos de um minuto).
3. 403 de outro espaço, de `/access/*` ou outro status não relê.
4. `download` recusado com 403 também relê.
5. Um 403 pelo cadastro de parceiros (`defaultPartnerApi`) também relê.

Conferência: Biome sem erro nos 7 arquivos; `use-realtime` (13), `panel-api` (9) e `partner-api` (26) passam; em `use-bff-session` falham só os 2 testes de `localStorage` já listados. O código novo não tem teste próprio e não foi visto no navegador.

### Endereço depois da perda

Antes, o `quadro`, o `card` e o `run` do espaço perdido ficavam no endereço, e a tela remontava pedindo o recurso antigo. Agora o portão (`layout/workspace-gate.tsx`, `LostWorkspaceExit`) não monta tela enquanto o endereço pede o espaço perdido e faz `router.replace(switchTarget(...))`, a mesma raiz de seção da troca. **Não visto no navegador.**

### Caminhos conferidos

Todos os clientes de `/panel-api`, parceiros inclusive, montam o caminho por `workspacePath` (`shared/api/board-routes.ts:72-74`); a comparação usa o mesmo `segment`.

### Para o qa, também

- Teste da perda: com `?quadro=` e `card=` no endereço, o 403 leva à raiz da seção no espaço novo, sem pedido ao recurso antigo. O mock de `next/navigation` precisa de `useRouter`.
- Os falsos em memória (`PanelApiProvider`) não passam pelo invólucro: use `createPanelApi({ fetch })` ou `withForbiddenReport` sobre um cliente simulado.
- O limite fica no `sessionStorage`: limpe `bo_forbidden_session_reread:<id>` entre os casos.
- Com o espaço ainda na lista, confira que a mensagem de erro continua depois da releitura. Se alguma tela recarrega porque o objeto da sessão mudou: **não conferido**.
