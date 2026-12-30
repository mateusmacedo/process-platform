# GH-365, revisão independente do espaço de trabalho ativo

Alvo: `origin/main` (`422b77dbe`) contra a worktree `GH-365` em `4932e987f`, árvore limpa (`git status` vazio no fim). Dois commits entraram às 03:38, durante a leitura. Depois das 03:30, só `layout/nav.spec.ts` e `core/session/history-position.spec.ts` tinham data nova; o código de produção lido é o do commit.

Só leitura. Nenhum teste, build, lint ou navegador foi rodado. Caminhos a partir de `apps/frontend/backoffice/src`, salvo indicação.

## Veredito

O que está no diff (troca no menu, rodapé, espaço no endereço, recusa, pergunta antes de descartar) está bem montado. A issue **não está pronta**: não há conta, API, BFF nem observabilidade.

## Achados

### Altos

**A1. Quatro partes da issue não existem.**
`git diff origin/main --name-only` só traz arquivos de `apps/frontend`.

- `shared/hooks/use-bff-session.ts`, `stateOf`: não preenche `recentWorkspaceIds`. `selectWorkspace` não chama rota.
- Cenário: a pessoa usa "Vendas" e entra em outro navegador; abre no primeiro da lista, sem "últimos usados" e sem aviso de perda.
- Não há tipo novo em `shared/api/client-events.ts`: troca, recusa e falha ao guardar não deixam sinal.
- `apps/frontend/backoffice/AGENTS.md`, item das `permissions`, já diz que o espaço vem "dos últimos usados guardados na conta". Hoje é falso.
- Correção: entregar `access`, BFF, contrato e sinais antes de fechar a #365; até lá, tirar a afirmação do `AGENTS.md`.

### Médios

**M1. O espaço da aba sobrevive à saída e passa para a pessoa seguinte.**
`shared/hooks/use-bff-session.ts:183-185` (`signOut`) não limpa `backoffice-workspace`; nenhum outro código limpa (busca por `remove`/`clear` da chave).

- Cenário 1: A sai na aba com "Jurídico". B entra, sem "Jurídico": vê "O espaço de trabalho que você usava não está mais disponível", que é falso para B.
- Cenário 2: B também tem "Jurídico": abre nele, e não no dele.
- Cenário 3: a sessão de A expira em `?espaco=w-a`; B entra pelo `returnTo`. Como `addressId === tabId`, `resolveActiveWorkspace` (`core/session/active-workspace.ts:43`) trata como perda, e B não vê a recusa.
- Correção: guardar na aba o id da pessoa junto do espaço, ou limpar a chave na saída e quando a pessoa lida for outra.

**M2. "Sair" com rascunho encerra a sessão antes do aviso.**
`use-bff-session.ts:183-185` chama `api.end()` e só depois `navigate`; o aviso é o `beforeunload` de `core/session/switch-guards.tsx:65-76`.

- Cenário: editor com rascunho, "Sair", o navegador pergunta, a pessoa cancela. Ela fica na tela, com os dados à vista, já sem sessão: não consegue salvar.
- Correção: perguntar pelas guardas (o mesmo diálogo) antes de `api.end()`.

**M3. No quadro, "Trocar sem salvar" não descarta.**
`app/(painel)/quadro/use-board.ts:94`; `quadro/store/intent-runner.ts:117-137`: o `drain` segue `while (entry !== undefined)`, sem cancelamento na desmontagem (`command-board-store.ts` não tem `dispose`).

- Cenário: três movimentos na fila em rede lenta, "Trocar sem salvar". Os comandos continuam saindo para o espaço anterior, apesar do texto "elas são descartadas". Só se perdem se um falhar e a fila parar.
- Nada vai para o espaço errado (o caminho leva o id antigo), mas o critério 3 diz "nem grava dado do espaço anterior".
- Correção: cancelar a fila no descarte, ou trocar o texto e a ação para o quadro (esperar a gravação).

**M4. Só o editor e o quadro avisam.**
`useSwitchGuard` só é chamado em `processos/process-editor.tsx:163` e `quadro/use-board.ts:94`.

- Cenário: formulário preenchido fora deles (conexões, parceiros, integrações, decisão de tarefa, detalhes do cartão) e voltar do navegador para um endereço de outro espaço: a `key` do portão (`layout/workspace-gate.tsx:158`) remonta e o texto some sem aviso. Não conferi tela a tela quais têm rascunho alcançável.
- A perda de acesso (403) também descarta o rascunho sem falar dele (ali não há o que salvar; falta dizer).
- Correção: inscrever os formulários, ou o mantenedor aceitar o limite por escrito.

**M5. Documentação velha.**

- `apps/frontend/backoffice/README.md:370`: "O cabeçalho mostra o espaço [...] A escolha fica no navegador, e [...] vale o primeiro."
- `apps/frontend/backoffice/README.md:5`: "cabeçalho com o espaço de trabalho em uso".
- `docs/guides/backoffice-nova-pagina.md:139`: "workspace escolhido no cabeçalho". O guia também não manda usar `PanelLink`.

**M6. Acessibilidade.**

- Botões de fechar do diálogo e do aviso de perda se chamam "Close" (`CCloseButton.js`, padrão `'Close'`; o próprio `workspace-gate.spec.tsx` clica em `name: 'Close'`). Correção: passar `aria-label="Fechar"` ou botão próprio.
- `layout/workspace-dialog.tsx:66-81`: `CListGroup` é `ul` (padrão do CoreUI) com `button` como filho direto: HTML inválido e sem `listitem`, então o leitor de tela não conta os itens. Correção: `li` envolvendo o botão.
- `workspace-dialog.tsx:62`: `aria-live` em volta da lista inteira relê os nomes a cada tecla. Correção: anunciar só a contagem.
- `workspace-gate.tsx:21-35`: a recusa entra sem recarga e sem levar o foco nem anunciar; o foco de quem escolhe por ela não tem para onde voltar. Não conferido no navegador.

### Baixos

- **B1.** `shared/hooks/session-reread.ts:9,13` usa `sessionStorage` sem `try` dentro de `reported()` (`shared/api/forbidden-responses.ts`). Com armazenamento bloqueado, o 403 vira promessa rejeitada em vez de `ApiResult`. Correção: `try` e devolver `true`.
- **B2.** Depois de perder o acesso, um voltar ou link para o espaço perdido vai calado à raiz da seção (`workspace-gate.tsx:126-156`, `leavingLost`), e não à recusa; com o aviso já dispensado, nada explica.
- **B3.** `switch-guards.tsx` (`clear`) apaga as inscrições, e o efeito de inserção não reinscreve em tela que não remonta. Se a navegação depois do `clear()` não acontecer (`workspace-dialog.tsx:180-182`), o rascunho fica sem proteção.
- **B4.** `shared/api/client-events.ts:120` lê o espaço no envio: erro ocorrido em A e enviado depois da troca sai como B.

## Critérios de aceite

| #   | Critério                                                                            | Situação        | Código                                                 | Teste                                                                                   | Falta                                             |
| --- | ----------------------------------------------------------------------------------- | --------------- | ------------------------------------------------------ | --------------------------------------------------------------------------------------- | ------------------------------------------------- |
| 1   | Ver e trocar pelo menu; teclado e temas; sem seletor no cabeçalho                   | Feito no código | `layout/workspace-{menu,dialog}.tsx`, `app-header.tsx` | `workspace-menu.spec`, `workspace-dialog.spec`, e2e "só com o teclado" e bloco de temas | rodar; M6                                         |
| 2   | Nome no rodapé em todas as telas                                                    | Feito           | `layout/app-footer.tsx`                                | `app-footer.spec`, `workspace-gate.spec`                                                | nada visto                                        |
| 3   | Depois da troca, nada do anterior (ver, tempo real, gravar), com teste em cada tela | Parcial         | `key` no portão; `closed` em `use-realtime.ts`         | `workspace-switch.spec.tsx` (10 telas: pedidos e canais), `use-realtime.spec`           | gravação não é provada por tela; M3               |
| 4   | Link copiado abre no espaço dele; recusa sem o nome                                 | Parcial         | `AddressWriter`, `PanelLink`, `resolveActiveWorkspace` | gate spec, e2e                                                                          | o "Copiar link" sem asserção de `espaco`; M1 e B2 |
| 5   | Duas abas, depois de recarregar                                                     | Feito           | endereço e `sessionStorage`                            | e2e "duas abas"                                                                         | rodar                                             |
| 6   | Busca e últimos usados no topo                                                      | Parcial         | `workspace-choices.ts`                                 | `workspace-choices.spec`, dialog spec, e2e de 37+                                       | últimos usados nunca chegam (A1)                  |
| 7   | Outro navegador abre no último usado; aviso                                         | **Não feito**   | nenhum                                                 | nenhum                                                                                  | A1                                                |
| 8   | Tela, API e BFF juntos                                                              | **Não feito**   | só a tela                                              | nenhum                                                                                  | A1                                                |
| 9   | Log, medida ou trace, com teste                                                     | **Não feito**   | nenhum                                                 | nenhum                                                                                  | A1                                                |
| 10  | Documentação e contrato                                                             | Parcial         | dois `AGENTS.md`                                       | n/a                                                                                     | contrato do BFF; M5; frase falsa do `AGENTS.md`   |

## Pergunta 2: caminhos de dado do espaço errado

Por leitura, sem achar vazamento: troca rápida e resposta atrasada (telas desmontadas, caminho com o id, `closed` no tempo real), duas abas, aba duplicada, recarga e link colado (o endereço vence a aba), voltar e avançar (o portão não monta tela enquanto endereço e sessão diferem). Os furos são de identidade na aba (M1) e de escrita pendente no anterior (M3). A chave `backoffice:processos:ativo` não é por espaço; o id antigo entra como candidato (`use-process-workspace.ts:164`), e não conferi o filtro pela lista. `/administracao/espacos/espaco?id=` mostra o espaço do `id`, e não o ativo, de propósito (`switch-target.ts:6`).

## Pergunta 3: rascunho e armadilha

Perdas sem aviso: M4 e B3. Aviso que prejudica: M2. Não achei pergunta sem saída: "Cancelar" sempre existe. Se `guard.save` rejeitasse, o diálogo ficaria preso em "salvando" (`workspace-dialog.tsx:207-219`, sem `try`), mas o único `save` de hoje (`use-draft.ts`) captura o erro. Com qualquer diálogo de troca aberto, voltar e avançar são desfeitos (documentado em `history-switch-guard.tsx:16`); no celular, o "voltar" não fecha o diálogo.

## Pergunta 4: histórico contra o Next 16.4.6 instalado

`next/dist/client/components/`:

- `app-router.js`, `handlePopState`: estado `null` é ignorado; sem `__NA`, recarrega. O `stamped` preserva o `null` por isso.
- `app-router.js:274-315`: o Next remenda `pushState`/`replaceState` e registra o `popstate` num `useEffect`. O `instrumentation-client.ts` instala antes, então o Next encadeia sobre o invólucro e o nosso ouvinte (captura, registrado antes) corre primeiro. O `replaceState(null)` do `writeWorkspaceAddress` ganha o estado do Next e depois a posição.
- `app-router.js`, `pageshow` persistido: restaura por `restore`, sem `popstate`; a pergunta não participa, e a posição do módulo sobrevive (raciocínio, não visto).
- `layout-router.js:519-521`: telas em `<Activity>` oculta; `bfcache-state-manager.js:13`: no máximo 3. Um rascunho em rota despejada some sem aviso (comportamento anterior à #365).
- `app-router-instance.js`, ramo `ACTION_NAVIGATE || ACTION_RESTORE`: descarta a ação pendente, o que justifica o `AddressWriter` antes das telas.
- Âncora (`adoptAnchorEntry`): trata todo `popstate` sem estado como entrada nova. Um voltar para entrada antiga sem estado receberia número errado; não sei produzir o caso no painel.
- Navegação para fora: só o `beforeunload`. Efeito do ouvinte permanente sobre o `bfcache`: não conferido.

Não achei defeito de ordem. Nada disso foi visto em navegador por mim.

## Pergunta 6: asserções frouxas

- `workspace-switch.spec.tsx`: o filtro `w-1|-old` roda depois de `settle()`; não vê pedido do espaço anterior ainda em fila, nem gravação (nenhuma é provocada, salvo Migrações). `openChannels` sem `/w-1` passa trivialmente em tela sem canal. O `next/navigation` é simulado: não há `<Activity>` nem roteador real.
- `quadro/kanban-card-address.spec.tsx`: `stringContaining('card=QD-1')` passa sem `espaco`.
- `e2e`, "a recusa não chama a API": bom. Falta o caso de recusa em aba que já tinha outro espaço gravado.
- `e2e`, voltar e avançar: não recarrega antes de voltar, que é a razão do `instrumentation-client.ts`.
- `workspace-dialog.spec`, "últimos usados no topo": usa sessão montada à mão; passa com o recurso inexistente na aplicação.
- `use-realtime.spec`, "descarta o que o canal entrega depois de fechado": asserções firmes.
- Specs não lidos por inteiro: li os corpos citados e, dos demais, só os títulos.

### Sabotagens a rodar (quem orquestra)

| Sabotagem                                                                                              | Previsão (por leitura)                                                                                  |
| ------------------------------------------------------------------------------------------------------ | ------------------------------------------------------------------------------------------------------- |
| Em `card-link.ts`, apagar `espaco` da URL antes de copiar                                              | nenhum teste falha                                                                                      |
| Apagar `src/instrumentation-client.ts`                                                                 | os unitários passam (instalam sozinhos) e os e2e de voltar também (`guardTraversals` instala no efeito) |
| Em `intent-runner.ts`/`use-board.ts`, nada a apagar: acrescentar ao e2e uma troca com comando pendente | vê o pedido ao espaço anterior depois da troca (M3)                                                     |
| Tirar o `useSwitchGuard` de `use-board.ts`                                                             | deve falhar `use-board.spec`; conferir                                                                  |
| `useInsertionEffect` por `useEffect` na inscrição de `switch-guards.tsx`                               | deve falhar `switch-guards.spec` (usa `<Activity>`)                                                     |
| Tirar `key={active.id}` do portão                                                                      | deve falhar `workspace-switch.spec.tsx`; conferir em quantas das 10 telas                               |
| Tirar o `withForbiddenReport` de `partner-api-default.ts`                                              | não conferi se há teste                                                                                 |
| Mover `AddressWriter` para depois de `{children}`                                                      | não conferi se há teste                                                                                 |

## Pergunta 7: observabilidade e documentação

Observabilidade: não feita. Documentação: parcial (M5 e a frase falsa do A1).

## Não conferido

Testes, `tsc`, build, e2e, Sonar e cobertura; navegador (ordem dos ouvintes, `history.go`, `beforeunload`, foco, leitor de tela, contraste, temas); filtro do processo ativo por lista; formulários tela a tela; `active-workspace.spec`, `use-bff-session.spec` e outros specs só pelos títulos; os retornos `qa-365-*` como prova.
