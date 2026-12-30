# Retorno do frontend: achados do Sonar no painel, PR #368

## Resultado

| Regra       | Arquivo                                                        | Situação                                        |
| ----------- | -------------------------------------------------------------- | ----------------------------------------------- |
| `S5332`     | `core/session/panel-address.ts`                                | corrigido                                       |
| `S4123`     | `layout/unsaved-changes.tsx`                                   | corrigido                                       |
| `S6754`     | `shared/hooks/use-bff-session.ts`                              | corrigido                                       |
| `S2871` (2) | `app/(painel)/administracao/espacos/espaco/member-dialogs.tsx` | corrigido                                       |
| `S1874`     | `core/session/switch-guards.tsx`                               | **não corrigido: depende de decisão**           |
| `S7503`     | `app/(painel)/administracao/wire-access-test-kit.ts`           | **não corrigido: o arquivo ficou com o qa-368** |

## Arquivos alterados

Todos em `apps/frontend/backoffice/src`: os cinco das quatro primeiras linhas da tabela e o `core/session/switch-guards.tsx`, que ganhou só uma linha de `WHY:`.

## Pendências para quem orquestra

### 1. `S1874`: `returnValue` no `beforeunload`

- O painel não declara `browserslist` (busca nos `package.json`, em `docs/`, no README e no `src`), então vale o padrão do Next 16.4.6: Chrome, Edge e Firefox 111+ e Safari 16.4+ (`node_modules/next/dist/docs/03-architecture/supported-browsers.md:8-19`).
- `preventDefault()` só abre o aviso a partir do Chrome e do Edge 119. Fontes: `mdn/browser-compat-data`, `api/Window.json`, `beforeunload_event.preventdefault_activation`; MDN, evento `beforeunload` ("legacy support, e.g. Chrome/Edge < 119").
- Portanto, **Chrome e Edge 111 a 118 ainda precisam do `returnValue`**. Apagar a linha tiraria o aviso de alteração não salva nesses navegadores, e os testes em `jsdom` não mostrariam.
- Opções:
  - (a) declarar no painel o piso `chrome 119` e `edge 119` (`browserslist` no `package.json`) e apagar a linha: resolve na causa, mas deixa de atender 111 a 118;
  - (b) manter como está, com o achado aberto: o gate exige nenhum achado aberto, então o PR não passa assim;
  - (c) trocar por outra forma de gravar o `returnValue` ou por `onbeforeunload` devolvendo texto: descartada, só cala a ferramenta ou troca um legado por outro.
- Recomendação: (a). É decisão do mantenedor, porque muda os navegadores atendidos. Também mexe no `package.json`.
- A mesma linha existe em `app/(painel)/quadro/use-unsaved-warning.ts:6`, fora da lista do Sonar e do pedido. Com (a), ela sai junto.
- Nada foi marcado nem suprimido.

### 2. `S7503`: `wire-access-test-kit.ts`

O qa-368 já tinha mudado o arquivo (`expectSameKeyOnRetry` virou `keysSentByRetry`, e entrou o `SOME_KEY`), então não editei, como o pedido manda. Na minha leitura, a linha 30 ainda era `vi.fn<typeof fetch>(async () => unavailable())`. A troca que falta: `vi.fn<typeof fetch>(() => Promise.resolve(unavailable()))`. O retorno do qa-368 não cita o `S7503`.

## Decisões

| Questão                    | Opções                                                                | Escolhida e porquê                                                                                                                                |
| -------------------------- | --------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------- |
| Base do `URL` (`S5332`)    | `https://painel.invalid`; esquema próprio; separar o endereço à mão   | `https`: o `URL` analisa igual ao `http` e só o caminho é devolvido. Esquema não especial muda a análise, e separar à mão refaz o que o `URL` faz |
| Telas sem `save` (`S4123`) | `?? Promise.resolve(false)`; filtrar com `flatMap`, como no `discard` | `Promise.resolve(false)`: mantém "sem `save` conta como falha". Filtrar faria a tela sem `save` passar por salva e ser descartada                 |
| Nome do setter (`S6754`)   | `setStoredChoice`; renomear o valor para `choice`                     | `setStoredChoice`: `choice` já existe no mesmo hook                                                                                               |
| Ordenação (`S2871`)        | função `sortedByName` no arquivo; comparador repetido nas duas linhas | função: os dois lados precisam da mesma ordem (padrão `localeCompare` de `processos/model/contract-compare.ts:68`)                                |
| `S1874`                    | ver acima                                                             | código mantido, com `WHY:` acima de `useLeavingWarning`                                                                                           |

## Validação

Vitest, um arquivo por vez, pelo `heavy-run`; os 11 passaram, 149 testes:

`panel-address` (12), `switch-guards` (13), `workspace-dialog` (19), `workspace-dialog-recent` (4), `history-switch-guard` (9), `app-header-sign-out` (5), `use-bff-session` (39), `use-bff-session-access` (3), `workspace-switch` (12), `workspace-screen` (20) e `espacos/intent-keys` (13).

## O que não foi testado

- `format:check`, `lint`, `typecheck`, `build`, e2e e a análise do Sonar.
- Os demais specs do painel, inclusive os que o qa-368 está editando e não estão na lista acima.
- Nenhuma conferência no navegador.

## Observações

- O pedido `regras-comuns.md` aponta a worktree `GH-322`; segui o líder e trabalhei na `GH-326`.
- `apps/frontend/backoffice-e2e/src/support/workspaces.ts:12` usa a mesma base `http://painel.invalid`; fora do meu escopo e da lista.
- O `git status` mostra `quadro/use-board-address.ts` modificado, e não fui eu.
- Sem log nem medida nova: nenhuma mudança altera comportamento.
