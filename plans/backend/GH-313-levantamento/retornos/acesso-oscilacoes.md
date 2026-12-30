# Retorno do frontend: duas oscilações do E2E do PR #368

## Resumo

- Item 5 (quadro no endereço): causa achada, reproduzida no Vitest e corrigida no painel.
- Item 6 (voltar sem perguntar): **causa não provada**. Nada foi alterado.

## Item 5: `?quadro=board-second` com o `board-1` na tela

**Causa.** `apps/frontend/backoffice/src/app/(painel)/quadro/use-board-address.ts:77` gravava o quadro com `replaceState(window.history.state, ...)`. Esse estado leva `__NA`, e o `replaceState` do Next, com `__NA`, só repassa a escrita ao navegador, sem avisar o roteador (`next@16.4.6`, `dist/client/components/app-router.js`, `window.history.replaceState`, linhas 302 a 312). Sequência:

1. o `WorkspaceGate` grava `espaco=ws-e2e` com estado `null` (`core/session/panel-address.ts:33`), e o roteador passa a conhecer `?quadro=board-second&espaco=ws-e2e`;
2. o quadro grava `quadro=board-1` por fora do roteador;
3. o roteador confirma o passo 1, e o `HistoryUpdater` regrava o endereço que conhece, com `board-second`.

A hipótese do pedido (duas gravações a partir do mesmo endereço lido) não é a causa: a segunda lê o endereço já com o espaço. Quem apaga é o roteador.

**Correção.** Estado `null`, como nas outras gravações do painel, e o `WHY:` do hook ajustado.

**Teste.** `use-board-address.spec.tsx`, "o quadro gravado no endereço sobrevive ao roteador confirmar a escrita anterior": ordem forçada (espaço, quadro, confirmação), sem relógio.

**Sabotagem.** Com `window.history.state` na linha do `replaceState` (o código de antes), o teste falha com `'/quadro?quadro=sumiu&espaco=w-1'`, a mesma forma do CI. Com `null`, passa.

**Outras telas.** Não há a mesma corrida: `processos/process-address.ts:24`, `quadro/use-card-url.ts:118` e `core/session/panel-address.ts:33` já passam `null`, e `automacoes/automations-screen.tsx:56` usa `router.replace`. A busca foi por `pushState`, `replaceState`, `router.push` e `router.replace` em `src`.

## Item 6: o voltar navegou sem perguntar

**O que o log prova.** A linha `waiting for "…?espaco=ws-e2e-2&processo=process-1" navigation to finish...` só sai quando há um documento pendente, e o endereço vem do pedido de rede dele (`playwright-core@1.65.0`, `lib/coreBundle.js`, `_performWaitForNavigationCheck`, perto da linha 24155). Ou seja, o navegador carregou um **documento** para o destino; não foi só troca de endereço dentro da página.

**Hipóteses do pedido, pela leitura do código (sem teste novo para a primeira):**

- Guarda armada só num efeito depois da alteração: não. A guarda é instalada na montagem e lê `pending()` na hora do `popstate` (`layout/history-switch-guard.tsx`), e o rascunho se atualiza em `useInsertionEffect` (`core/session/switch-guards.tsx`), no mesmo commit do texto "Alterações não salvas" que o teste espera.
- Posição perdida no `reload`: não para a entrada atual. A posição vem do `history.state` (`core/session/history-position.ts:49`), e `history-position.spec.ts` já cobre "depois de recarregar, conta a partir da posição que a entrada já tinha".

**Leituras que continuam abertas (não separadas):**

1. Travessia entre documentos: não há `popstate`, e nenhum código da página consegue segurar o voltar.
2. O `popstate` chegou, a guarda não segurou (entrada sem posição ou nada pendente) e o Next carregou o documento (entrada sem `__NA`, ou falha ao buscar a rota).

**Perda de trabalho.** Com algo pendente, uma carga de documento dispara o `beforeunload` de `switch-guards.tsx`, e o Playwright **aceita** esse diálogo sozinho quando ninguém o escuta (`coreBundle.js`, `Dialog._close`, perto da linha 14278). Por isso, no navegador de uma pessoa é esperado o aviso nativo antes de sair. **Não conferido num navegador.** Perda silenciosa só caberia se `pending()` estivesse vazio.

**Evidência que falta:** o `error-context.md` e o trace da primeira tentativa (o trace do reenvio é o da que passou), se houve diálogo `beforeunload` e quantos blocos havia na tela. Sugestão para quem orquestra: guardar o trace da primeira falha, ou registrar no spec os diálogos vistos (aceitando-os), como diagnóstico. Não fiz nenhuma das duas. Não removi o `reload` do teste, porque seria contornar.

## Arquivos alterados

`apps/frontend/backoffice`:

- `src/app/(painel)/quadro/use-board-address.ts`
- `src/app/(painel)/quadro/use-board-address.spec.tsx`

## Decisões

| Questão                  | Opções                                                                                              | Escolhida         | Porquê                                                                                |
| ------------------------ | --------------------------------------------------------------------------------------------------- | ----------------- | ------------------------------------------------------------------------------------- |
| Como corrigir o item 5   | estado `null`; repetir a gravação depois da confirmação do roteador                                 | `null`            | é o padrão dos vizinhos (`panel-address.ts:28`) e avisa o roteador na própria escrita |
| Como testar o item 5     | substituto mínimo do `replaceState` do Next; só conferir o argumento passado; subir o roteador real | substituto        | prova o endereço final que a pessoa vê; o roteador real não cabe num teste de unidade |
| Item 6 sem causa provada | mexer em `history-position` por hipótese; alterar o spec; só relatar                                | só relatar        | sem reprodução, qualquer mudança seria palpite                                        |
| Recusa do gancho do zsh  | reenviar a busca com aspas; abandonar a busca                                                       | abandonar a busca | o pedido manda parar de tentar o que o gancho recusar                                 |

**Gancho.** O `zsh-guard` recusou um comando meu por `--include=*.spec.tsx` sem aspas, numa busca acessória pelos specs que usam o hook. A busca não foi repetida. A correção e as validações, que estavam no mesmo comando, foram feitas depois, em chamadas separadas. Os três specs rodados abaixo foram escolhidos pelo nome, e não por busca: pode haver outro que use o hook.

## Validação

Vitest, um arquivo por vez, pelo `heavy-run`: `use-board-address.spec.tsx` (5), `board-workspace-api-boards.spec.tsx` (5), `kanban-card-address.spec.tsx` (5) e `board-workspace-switch.spec.tsx` (4), todos verdes. `biome check` nos dois arquivos alterados: sem apontamento.

## Não testado

- E2E, `typecheck` e a suíte inteira (são de quem orquestra).
- O item 5 no navegador real: o roteador do teste é um substituto.

Observabilidade: é correção de endereço no navegador, sem rota, evento ou recurso novo; nada a registrar.
