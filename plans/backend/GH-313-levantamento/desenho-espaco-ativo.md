# GH-365: desenho do espaço de trabalho ativo

Escopo confirmado pelo mantenedor, na #365. Base: worktree `GH-322`. Levantamento só por leitura: nada foi executado, e o que não foi conferido está marcado. Caminhos sem prefixo partem de `apps/frontend/backoffice/src`; `(painel)` é `app/(painel)`.

## 1. Como o espaço ativo funciona hoje

- A preferência é lida do `localStorage` uma vez, na montagem, e gravada na troca (`shared/hooks/use-bff-session.ts:48-64`, `:111-112`, `:160-164`). Não há ouvinte de `storage` para ela (o único é o `subscribeStorage` do quadro, `(painel)/quadro/browser-storage.ts:50-57`).
- Sem preferência válida, vale o primeiro (`core/session/active-workspace.ts:16-24`).
- Duas abas mantêm cada uma a sua escolha **até recarregar**; depois, as duas abrem no último gravado.
- O seletor está em `layout/app-header.tsx:109` (`layout/workspace-switcher.tsx`), e o menu do usuário só tem Perfil e Sair (`app-header.tsx:119-163`). O rodapé não mostra o espaço (`layout/app-footer.tsx`).

## 2. Levantamento

### 2.1 Telas

| Tela (rota)                              | Usa o ativo?     | Onde                                                                                                 | O que acontece na troca                                                                                                                                                                                                                                                                         |
| ---------------------------------------- | ---------------- | ---------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Quadro (`/quadro`)                       | Sim              | `quadro/service-board-workspace.tsx:36`, `key` na `:50`                                              | Remonta. `?board` e `?card` do outro espaço são reescritos (`use-board-address.ts:53-86`)                                                                                                                                                                                                       |
| Automações (`/quadro/automacoes`)        | Sim              | `automations-screen.tsx:92`, `key` na `:111`                                                         | Remonta, mas o `?board` fica (`:91`): **pede o quadro do espaço anterior no novo** (lido, não reproduzido)                                                                                                                                                                                      |
| Processos (`/processos`)                 | Sim              | `process-workspace.tsx:268`, `key` `:284-286`                                                        | Remonta. `?processo` e o último aberto são validados na lista (`use-process-workspace.ts:160-164`); o armazenado é um por aba, e não por espaço (`active-process-store.ts:8`). **Rascunho não salvo se perde sem pergunta** (o salvar é só manual, `use-draft.ts:45-60`; lido, não reproduzido) |
| Execuções (`/processos/execucao`)        | Sim              | `run-list.tsx:128-134`, `run-diagram.tsx:172-184`                                                    | Remonta. **`?run` fica** (`runs-view.tsx:66`): pede a execução do espaço anterior no novo (lido, não reproduzido)                                                                                                                                                                               |
| Tarefas (`/processos/tarefas`)           | Sim              | `task-inbox.tsx:141-153`                                                                             | Remonta                                                                                                                                                                                                                                                                                         |
| Intervenções (`/processos/intervencoes`) | Sim              | `incident-list.tsx:154-166`                                                                          | Remonta                                                                                                                                                                                                                                                                                         |
| Migrações (`/processos/migracoes`)       | Indireto         | `migration-wizard.tsx:31-42`, pelo `useProcessCatalog` (`shared/process/use-process-catalog.ts:103`) | **Não remonta**: não há `key`, e `processId`, `step`, `selection` e `plan` sobrevivem. O `workspaceId` novo vai com a seleção e o plano do anterior (`:34-42`, `:84-86`)                                                                                                                        |
| Conexões                                 | Sim              | `connections-screen.tsx:173-179`                                                                     | Remonta                                                                                                                                                                                                                                                                                         |
| Integrações (webhooks e entrada)         | Sim              | `webhooks-tab.tsx:236-242`, `inbound-tab.tsx:209-215`                                                | Remonta                                                                                                                                                                                                                                                                                         |
| Parceiros                                | Sim              | `partners-screen.tsx:216-223`                                                                        | Remonta                                                                                                                                                                                                                                                                                         |
| Sem acesso                               | Sim (nome)       | `sem-acesso/no-access-message.tsx:20`                                                                | Acompanha                                                                                                                                                                                                                                                                                       |
| Menu lateral e guarda de rota            | Sim (permissões) | `layout/app-sidebar.tsx:108`, `layout/default-layout.tsx:56`                                         | Acompanha                                                                                                                                                                                                                                                                                       |
| Espaços (`/administracao/espacos`)       | Não              | `workspaces-screen.tsx:29`                                                                           | Lista todos, de propósito. Fora do escopo                                                                                                                                                                                                                                                       |
| Espaço (`…/espaco?id=`)                  | Não              | `workspace-screen.tsx:39`                                                                            | **Mostra o espaço do `?id`, e não o ativo.** Fora do escopo (administração)                                                                                                                                                                                                                     |
| Pessoas                                  | Não              | `people-screen.tsx`                                                                                  | Da plataforma                                                                                                                                                                                                                                                                                   |
| Perfil                                   | Não              | `profile-screen.tsx:56`                                                                              | Lista os espaços da pessoa                                                                                                                                                                                                                                                                      |
| Início (`/`)                             | Não              | `(painel)/page.tsx` (sem sessão no arquivo)                                                          |                                                                                                                                                                                                                                                                                                 |

### 2.2 Chamadas

Todas as telas do escopo mandam o `workspaceId` no caminho; o ativo vem de `useSession().activeWorkspace`. Dentro do quadro e do processo, os consumidores são filhos das telas acima e remontam com elas (`card-process-scope.tsx:50`, `pending-steps-view.tsx:217`, `process-bindings-field.tsx:115`, `use-schema-conversion.ts:121`, `use-collaboration-choices.ts:44`, `task-history.tsx:117`). Que nenhuma delas guarda resposta em cache fora do componente **não foi conferido** arquivo a arquivo; os testes da seção 5 cobrem.

### 2.3 Tempo real

`useRealtime` fecha a assinatura e abre outra quando muda o `workspaceId` (`shared/hooks/use-realtime.ts`, efeito com essa dependência). Assinantes: `quadro/use-board-realtime.ts:44` (`board:`), `quadro/details/process-section.tsx:185` (`card:`), `processos/execucao/use-run-view.ts:178` (`run:`) e `processos/tarefas/task-inbox.tsx:36` (`tasks:mine`). Que um aviso já em trânsito não chega ao ouvinte depois do fechamento (`shared/api/realtime-event-source.ts:197-240`) **não foi conferido**: precisa de teste.

### 2.4 Outros pontos

- **Links.** Alteram o endereço atual, e manteriam um parâmetro novo: `quadro/use-board-address.ts:53`, `use-card-url.ts:81`, `card-link.ts:20` (copiar), `processos/process-address.ts:19`. **Montam do zero e o perderiam:** `automations-screen.tsx:56`, `migracoes/report-table.tsx:42`, `batch-progress.tsx:101` e `:111`, `parceiros/partner-usage.tsx:19`, `quadro/details/relations-section.tsx:23-27`, `shared/process/card-link.ts:7-19`, `run-links.ts:9` e os itens de `layout/nav.ts`.
- **Login.** O `proxy.ts:39-41` leva caminho e query no `returnTo`: o espaço sobreviveria à entrada.
- **Trabalho pendente.** O editor de processos não salva sozinho nem ao desmontar, e não achei `beforeunload` nele. O `useSerialWriter` grava ao desmontar, mas não tem chamador em produção.
- **Fora da árvore das telas:** o relato de eventos do cliente leva o ativo (`app/providers.tsx:23-33`); os avisos (`ToastProvider`) sobrevivem à troca.
- **Sem acesso ao espaço hoje:** cada serviço responde `403` pela falta de permissão, e a lista só é relida nos casos da seção 1.7 do desenho do pacote 1.

## 3. Proposta

### D1. Espaço no endereço

| Opção                                   | Ganha                                                          | Perde                                            |
| --------------------------------------- | -------------------------------------------------------------- | ------------------------------------------------ |
| A. Parâmetro de query `?espaco=<id>`    | Rotas, `proxy.ts` e menu seguem iguais; `returnTo` já preserva | Todo montador de link tem de levar o parâmetro   |
| B. Segmento de caminho `/e/<id>/quadro` | Impossível esquecer o espaço                                   | Move todas as rotas, o menu, o proxy e o e2e     |
| C. Só `sessionStorage`                  | Pouco código                                                   | O link copiado não leva o espaço (contra a #365) |

**Escolhida: A.** Um único módulo monta os endereços do painel, e os montadores de 2.4 passam por ele; um teste por montador. Nome do parâmetro: dúvida Q1.

### D2. Precedência

`endereço` → `aba (sessionStorage)` → `conta (recentWorkspaceIds[0])` → `primeiro da lista`. A aba grava o que resolveu; o painel põe o parâmetro no endereço com `replaceState` em cada rota. A chave `backoffice-workspace` do `localStorage` deixa de ser lida. Por quê: é a ordem que atende juntas "duas abas depois de recarregar" e "abre no último em outro navegador". A função pura fica em `core/session/active-workspace.ts`.

- **Endereço com espaço que a pessoa não alcança:** tela de recusa, sem o nome, com a opção de escolher outro. Não cai no primeiro.
- **Aba ou conta com espaço perdido ou excluído:** abre o próximo da ordem, com aviso.
- **`403` com o espaço ativo:** o painel relê a sessão (`recheck`), e a regra acima decide. Assim a exclusão noutra sessão aparece.

### D3. Zerar as telas na troca

Opções: manter uma `key` por tela; uma `key={activeWorkspace.id}` no conteúdo do painel (`layout/default-layout.tsx`). **Escolhida:** a do layout: um ponto, cobre Migrações e toda tela futura. As `key` atuais podem ficar.

E a troca **navega para a raiz da seção atual** com o espaço novo (`/quadro`, `/quadro/automacoes`, `/processos`, `/processos/execucao`), sem `board`, `card`, `run`, `processo`. `/administracao/espacos/espaco?id=` não muda.

### D4. Trabalho não salvo

Opções: trocar e descartar (hoje); perguntar antes. **Escolhida:** perguntar. A troca passa por um registro de guardas na sessão: cada tela com alteração pendente se inscreve. O editor de processos já tem `guardRef` com `hasChanges` e `save` (`use-process-workspace.ts:105-141`, `process-editor.tsx:164`) e o diálogo `switch-confirm-dialog.tsx`.

### D5. Guardar na conta

Opções: (a) um `lastWorkspaceId` no agregado da pessoa; (b) uma lista `recentWorkspaceIds` (até 5) num item próprio da pessoa; (c) último na conta e recentes no navegador. **Escolhida: (b):** o primeiro é o último usado, serve às duas exigências em qualquer navegador e não disputa a versão do agregado. Ver Q2.

Contrato do `access`:

```text
GET  /me                                   -> + "recentWorkspaceIds": ["ws-2","ws-1"]
PUT  /me/recent-workspaces/{workspaceId}   -> 204; 404 not_found se a pessoa não alcança o espaço
```

- Entre abas, a última gravação vence. O vizinho (`board`) exige `Idempotency-Key` também no `PUT` (ex.: `CardDueResource.java:76-83`), e a #325 pede a chave em toda rota que grava; a lista de dispensa dela é só para rota que calcula ou confere. Ver Q4. O `GET /me` devolve só os ids que ainda estão na lista.
- Falha ao gravar não impede a troca: aviso na tela.
- BFF: a rota entra em `cmd/backoffice-bff/access_routes.go`; `recentWorkspaceIds` desce em `GET /auth/session` (`internal/access/client.go:41-67`, `internal/core/session.go:70`, `cmd/backoffice-bff/auth.go:48-95`), para o painel resolver sem segundo pedido.
- O `/auth/session` está fora do OpenAPI do BFF (`apps/backend/backoffice-bff/openapi/openapi.yaml:6-14`): só o do `access` muda, e o campo da sessão é coberto pelos testes do BFF e do painel.
- Terraform: a entrada do `access` gera as rotas do `openapi.yaml` (`envs/local/access/entry.tf:5-13`): não há lista a editar.

### D6. Menu, busca e rodapé

Vizinhos: `process-switcher.tsx` troca de processo num menu suspenso sem busca, e `process-search.tsx` é o padrão de busca do painel (`role` de busca, `aria-controls`, resultados em `aria-live`); o diálogo reaproveita o segundo. Opções: lista dentro do próprio menu suspenso; item "Trocar de espaço" no menu que abre um diálogo com busca e lista. **Escolhida:** o diálogo: campo de texto dentro de um menu disputa as setas e o foco, e o critério pede uso só pelo teclado (o comportamento do CoreUI com campo dentro do menu **não foi conferido**). O menu mostra o nome do ativo acima do item. A lista traz primeiro os recentes, depois o resto em ordem alfabética; busca local sobre a lista da sessão, sem acento nem caixa. Rodapé: "Espaço: <nome>" em `app-footer.tsx`. O `WorkspaceSwitcher` sai do cabeçalho.

### D7. Observabilidade

| Sinal                                                                    | Onde                                                                                                                                                                                                                                   |
| ------------------------------------------------------------------------ | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| INFO `Recent workspace saved workspaceId=…` e medida `WorkspaceSwitches` | `access`, na rota `PUT`                                                                                                                                                                                                                |
| Recusa da gravação (404)                                                 | `RequestRefusals`, que o `access` já conta (`config/UseCases.java:64`)                                                                                                                                                                 |
| Falha ao guardar (5xx)                                                   | log de falha do `access` e do repasse no BFF; aviso no painel                                                                                                                                                                          |
| Recusa por endereço sem acesso (só no painel, sem pedido)                | tipo novo no relato de eventos do cliente, que hoje só aceita `screen_error`, `script_error` e `request_failed` (`shared/api/client-events.ts:25-30`); muda junto o `client_event_report.go` e o `/v1/client-events` do OpenAPI do BFF |

## 4. Cruzamento com a #326 e a #325 (pacote 4)

| Arquivo                                                                               | #365                  | #325 (chave nas rotas `POST`) | #326 (erros 401/403/503)              | Mesmas linhas?                                                   |
| ------------------------------------------------------------------------------------- | --------------------- | ----------------------------- | ------------------------------------- | ---------------------------------------------------------------- |
| `access/…/adapters/in/rest/MeResource.java`, `MeResponse.java`                        | rota e campo          | não (sem `POST`)              | não                                   | não                                                              |
| `access/…/adapters/in/rest/*Resource.java` (demais)                                   | não                   | sim                           | não                                   | não                                                              |
| `access` `core/`, `config/UseCases.java`, `adapters/out/persistence/AccessTable.java` | preferência           | recibos                       | não                                   | provável em `UseCases` e `AccessTable`                           |
| `access/openapi/openapi.yaml`                                                         | caminho e campo novos | cabeçalho em cada `POST`      | não                                   | blocos diferentes, mas é gerado: **regenerar depois do segundo** |
| `backoffice-bff/…/access_routes.go`                                                   | uma linha na lista    | possivelmente                 | não                                   | não conferido                                                    |
| `backoffice-bff` sessão (`internal/access/client.go`, `core/session.go`, `auth.go`)   | campo novo            | não                           | possível ("quem saiu volta ao login") | provável em `client.go`                                          |
| `shared/api/access-api.ts`, `access-routes.ts`                                        | rota nova             | envio da chave                | textos de erro                        | provável                                                         |
| `shared/hooks/use-bff-session.ts`                                                     | reescrito em parte    | não                           | possível                              | provável                                                         |
| `AccessGrants` dos 5 serviços                                                         | não                   | não                           | sim                                   | não                                                              |

Além dos arquivos: a #325 pede uma checagem que reprova rota de gravação sem chave. Com a chave no `PUT` novo (Q4, recomendada), ele precisa da lib de chave e recibo que a #325 cria para o `access`: o backend da #365 vem depois do 4.2.

O OpenAPI do BFF (`/v1/client-events`) também muda na #365.

**Ordem recomendada:** o backend do pacote 4 (`access` e BFF) primeiro, e o backend da #365 sobre ele; o frontend da #365 pode andar em paralelo no que não toca `access-api.ts` e `use-bff-session.ts`.

## 5. Divisão do trabalho

| Passo | Papel                                       | Arquivos (exclusivos)                                                                                                                                                                               | Depende de |
| ----- | ------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ---------- |
| 1     | frontend                                    | assinaturas: `core/session/{active-workspace,session}.ts`, módulo de endereços novo em `core/session/`                                                                                              |            |
| 2     | qa (o e2e, depois dos contratos do passo 3) | specs de `core/session`, `shared/hooks`, `layout`, um por tela do escopo; `backoffice-e2e/src` (segundo espaço na fixture, rota nova no `access` simulado, fixture `grants` para a perda de acesso) | 1          |
| 3     | backend                                     | `apps/backend/access/**` (menos testes), com o `openapi.yaml` primeiro                                                                                                                              | pacote 4   |
| 4     | backend                                     | `apps/backend/backoffice-bff/**` (menos testes)                                                                                                                                                     | 3          |
| 5     | frontend                                    | resolução e troca: `core/session`, `shared/hooks/use-bff-session.ts`, `use-realtime.ts`, `layout/**`                                                                                                | 1          |
| 6     | frontend                                    | montadores de link (2.4), guardas de trabalho não salvo, recusa, `shared/api/access-api.ts`                                                                                                         | 4, 5       |
| 7     | devops                                      | medida no dashboard; nada no Terraform de rotas                                                                                                                                                     | 3          |
| 8     | arquiteto                                   | ADR novo (espaço no endereço e precedência), `backoffice/AGENTS.md:53`, guia de página nova (link leva o espaço)                                                                                    | 5          |

qa: nos specs, o e2e com duas abas, o link aberto com outro ativo, a troca em cada tela sem pedido ao espaço anterior (conferido pelo registro de pedidos do simulado), o aviso de tempo real do espaço anterior descartado, o teclado, os dois temas e a lista com muitos espaços (quem administra a plataforma). O e2e confere cada resposta contra o OpenAPI do dono, então depende do contrato novo do `access`.

## 6. Dúvidas para o mantenedor

**Q1. Nome do parâmetro do endereço** (hoje há `board`, `card`, `run`, `processo` e `id`): 1) `espaco` (recomendado: o que a pessoa vê é em português, como `processo`); 2) `workspace`.

**Q2. Onde ficam os "últimos usados":** 1) na conta, até 5, junto do último (recomendado: vale em qualquer navegador); 2) só o último na conta e os demais no navegador.

**Q3. Ordem com o pacote 4:** 1) backend do pacote 4 antes (recomendado, ver seção 4); 2) a #365 antes, e a #325 inclui a rota nova.

**Q4. Chave no `PUT` novo:** 1) com `Idempotency-Key`, como o vizinho e a #325 (recomendado; prende a ordem ao pacote 4); 2) sem chave, como exceção escrita no contrato, por ser uma preferência em que a última gravação vence.
