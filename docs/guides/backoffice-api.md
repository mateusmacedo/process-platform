# Guia: API do backoffice e o mock

O painel [`apps/frontend/backoffice`](../../apps/frontend/backoffice/README.md) fala com a API dele pelo `backoffice-bff`, e não direto ([ADR 0023](../adr/0023-api-do-painel-pelo-bff-e-barreira-de-login-no-servidor.md)), ligada por `NEXT_PUBLIC_PANEL_API=on`. O quadro vive no serviço `board` e só existe com a API ([ADR 0028](../adr/0028-retirada-do-motor-e-do-localstorage-do-painel-por-etapas.md)), e o contrato dele é o OpenAPI do serviço. As definições de processo ficam no navegador ou, com a API, num servidor de mock em container, enquanto o backend delas não existe; o contrato OpenAPI do mock é a referência dos dois lados ([ADR 0018](../adr/0018-contrato-openapi-e-mock-da-api-do-backoffice.md)).

| O quê                                | Onde                                                                                                                                                |
| ------------------------------------ | --------------------------------------------------------------------------------------------------------------------------------------------------- |
| Contrato das definições de processo  | [`apps/frontend/backoffice-mock/openapi.yaml`](../../apps/frontend/backoffice-mock/openapi.yaml)                                                    |
| Contrato do quadro                   | [`apps/backend/board/openapi/openapi.yaml`](../../apps/backend/board/openapi/openapi.yaml), gerado do serviço `board`                               |
| Mock (Mockoon CLI em container)      | [`apps/frontend/backoffice-mock`](../../apps/frontend/backoffice-mock/README.md): targets, variáveis, dados iniciais, operações só do mock, limites |
| Cliente HTTP do painel               | `apps/frontend/backoffice/src/shared/api`                                                                                                           |
| Repasse `/panel-api/*` ao mock       | [`apps/backend/backoffice-bff`](../../apps/backend/backoffice-bff/README.md#tradução-para-a-api-do-painel), com o `Bearer` de quem está logado      |
| Repasse `/panel-api/v1/*` ao `board` | [`apps/backend/backoffice-bff`](../../apps/backend/backoffice-bff/README.md#tradução-para-o-board), com o `Bearer` de quem está logado              |
| Apoio dos testes de ponta a ponta    | `apps/frontend/backoffice-e2e/src/support`                                                                                                          |

O mock é só HTTP: não emula serviço da AWS e fica fora do `infra/local`, onde o Floci segue como o único ambiente AWS virtualizado.

## Subir o mock

Precisa de Docker com Compose v2.

```bash
pnpm nx run backoffice-mock:up       # sobe o container e espera ficar saudável
pnpm nx run backoffice-mock:status   # situação do container
pnpm nx run backoffice-mock:reset    # volta os dados ao estado inicial
pnpm nx run backoffice-mock:down     # para e remove o container
```

Ele responde em `http://127.0.0.1:4010`, só em loopback, com os exemplos de demonstração: cinco processos publicados, descritos nos [dados iniciais do mock](../../apps/frontend/backoffice-mock/README.md#dados-iniciais). O mock não tem quadros: eles são do serviço `board`. O estado fica em memória e volta ao inicial quando o container reinicia. Use sempre a forma `nx run backoffice-mock:<target>`: `nx reset` é um comando do próprio Nx.

O painel não chama esse endereço: ele chama `/panel-api/*` na própria origem, e o BFF leva a chamada ao mock (seção abaixo).

## Ligar o painel à API

O painel não chama a API direto: o cliente usa a própria origem, em `/panel-api/*`, e o `backoffice-bff` leva a chamada à API com o token de quem está logado, como a rule `login-required` exige. A flag `NEXT_PUBLIC_PANEL_API` liga isso no painel. Em `apps/frontend/backoffice/.env.local`:

```bash
NEXT_PUBLIC_PANEL_API=on
BFF_URL=http://127.0.0.1:4020
```

- O valor é `on`. Vazio, as definições de processo ficam no navegador e o quadro não abre: `/quadro`, a lista de execuções, as tarefas e a leitura de quadros do editor dizem "Os quadros precisam da API do painel, que está desligada neste ambiente.". Outro valor falha o build, como acontece com um `NEXT_PUBLIC_STAGE` inválido. A flag não leva endereço.
- A flag entra no bundle no build: depois de mudar, reinicie o `pnpm nx dev backoffice` ou refaça o build. O cache do Nx separa o build com a flag do build sem ela.
- Ela é pública, como toda `NEXT_PUBLIC_*`: nunca leva segredo.
- `BFF_URL` é variável do servidor. No ambiente local, o rewrite `/panel-api/:path*` do `next.config.js` leva a chamada ao BFF.
- O BFF só registra as rotas das definições de processo (`/panel-api/process-definitions*`) com `PANEL_API_BASE_URL` definida. No modo HTTP local (`pnpm nx serve backoffice-bff`), o `scripts/local-env.sh` a aponta para o mock, em `http://127.0.0.1:4010` (`BACKOFFICE_MOCK_PORT` muda a porta; `PANEL_API_BASE_URL=` vazia desliga as rotas). O passo a passo de subir o BFF e o painel está na seção [Sessão](../../apps/frontend/backoffice/README.md#sessão) do README do painel.
- Passam só as rotas do contrato, com `If-Match` e `If-None-Match` na ida e `ETag` e `Location` na volta, e o corpo do pedido e a resposta vão até 5 MiB. A tabela de rotas e os códigos de erro (`502` com `panel_api_unavailable`) estão no [README do BFF](../../apps/backend/backoffice-bff/README.md#tradução-para-a-api-do-painel).
- O quadro não passa mais pelo mock: o BFF leva `/panel-api/v1/workspaces/{workspaceId}/...` ao serviço `board` (endereço `BOARD_BASE_URL`, lido do SSM `board/api/base-url`), só com as operações do contrato do `board` ([`openapi.yaml`](../../apps/backend/board/openapi/openapi.yaml)), `Idempotency-Key`, `If-Match`, `Content-Type` e `Accept` na ida e `ETag` e os cabeçalhos do download do anexo na volta, pedido até 1 MiB e resposta até 5 MiB. Os detalhes estão no [README do BFF](../../apps/backend/backoffice-bff/README.md#tradução-para-o-board).

### Limites conhecidos

- O `serverless.yml` do BFF declara no API Gateway só `/auth/*` e as rotas do `board` (`/panel-api/v1/workspaces/{proxy+}`): `/access/*` e as definições de processo só funcionam no modo HTTP local, pelo rewrite do Next, e nada roteia o API Gateway do BFF para a origem do painel.
- O BFF não repassa `/panel-api/boards` (`404`): o painel usa as rotas do `board`, e o mock não tem mais `/boards`.
- No stage `local` do Floci, `panelApiBaseUrl` fica vazio, porque a Lambda não alcança o mock, que escuta em `127.0.0.1:4010` do host.
- O mock ignora o `Bearer`: validar o token fica para a API real.

## Com e sem a API

|                              | Sem `NEXT_PUBLIC_PANEL_API`                                                                           | Com `NEXT_PUBLIC_PANEL_API=on`                                                                                                        |
| ---------------------------- | ----------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------- |
| Quadros                      | Não abrem: a tela diz que precisa da API                                                              | Serviço `board`, no workspace ativo, por comandos                                                                                     |
| Definições de processo       | `localStorage` do navegador                                                                           | API, um documento inteiro por processo                                                                                                |
| Gravação do quadro           | Não há                                                                                                | Cada ação vira um comando, enviado na ordem em que foi feita; o efeito previsto vale na tela na hora                                  |
| Gravação do processo         | Em "Salvar rascunho", em "Publicar versão" e a cada ação do catálogo, como criar, renomear e arquivar | Nos mesmos momentos                                                                                                                   |
| Mudança feita em outro lugar | No editor, só alcança as abas do mesmo navegador                                                      | A tela relê ao voltar para a aba; no quadro, o comando sobre revisão antiga recebe 412 e a tela relê o card; no editor, vira conflito |
| Falha ao ler ou gravar       | Armazenamento bloqueado ou cheio                                                                      | Sem rede, tempo esgotado, recusa ou erro do servidor                                                                                  |

Ficam só no navegador: qual processo está aberto, o tema e as preferências de tela. O quadro e o card abertos ficam no endereço.

O painel não chama `fetch` espalhado pelo código. As telas pedem a API por `usePanelApi()` (`src/shared/api/panel-api-context.tsx`), que devolve `null` com a flag desligada, e todo erro volta como valor, com o tipo da falha e a mensagem pronta para a tela. O 401 do BFF (sessão vencida) sai com a mensagem "Sua sessão expirou. Entre de novo para continuar.".

A concorrência é otimista. No editor, o painel guarda a revisão do documento que leu e a manda no `If-Match` ao gravar; se alguém gravou antes, a API responde 412 e a tela entra em conflito, em vez de sobrescrever em silêncio. No quadro, as edições levam a revisão do card ou da coluna, e o 412 faz a tela reler o card e pedir para refazer a mudança.

A relação entre cards de quadros diferentes é um comando só: o serviço `board` grava as duas pontas numa transação, e a tela não grava o outro quadro ([ADR 0038](../adr/0038-relacao-entre-cartoes-nas-duas-pontas-numa-transacao.md)).

O que cada tela mostra com a API (carregando, erro de leitura com nova tentativa, falha de gravação e, no editor, conflito, com os botões de cada aviso) e o aviso de saída do quadro estão no [`README.md` do painel](../../apps/frontend/backoffice/README.md#estados-de-tela-com-a-api).

### Releitura ao voltar para a aba

A API não avisa o que foi gravado em outro lugar. Com a API ligada, a tela relê do servidor quando a pessoa volta para a aba, depois de ter saído dela:

| Tela                                      | O que é relido                       | Quando não relê                                                                        |
| ----------------------------------------- | ------------------------------------ | -------------------------------------------------------------------------------------- |
| Quadro                                    | A lista de quadros e o quadro aberto | Enquanto há mudança por gravar; a lista, também enquanto um quadro está sendo excluído |
| Editor                                    | O catálogo de processos              | Enquanto o desenho tem alteração não salva                                             |
| Lista de execuções e diagrama da execução | Os quadros, e o processo no diagrama | Enquanto uma leitura ainda está em andamento                                           |

O que mudou em outro lugar e não foi relido aparece na gravação seguinte: no quadro, como o card relido depois do 412; no editor, como conflito. Sem a API, o editor não relê: a mudança de outra aba chega pelo próprio navegador.

### "Ver diagrama" com a API

O link "Ver diagrama" de um card abre uma página que lê o quadro do servidor. Por isso ele envia a mudança pendente e espera a resposta ("Gravando o quadro antes de abrir…") antes de seguir. Se a gravação falha ou entra em conflito, o diagrama não abre, e o aviso acima do quadro diz o motivo. O clique que abre o link em outra aba não espera a gravação, e a outra aba pode abrir com a situação anterior.

## Simular lentidão e falha

O cabeçalho `X-Mock-Scenario` existe só no mock e no e2e e fica fora dos contratos. O painel nunca o envia, e o BFF não o repassa (só passam os cabeçalhos da lista do BFF, como `If-Match`, `If-None-Match` e `Idempotency-Key`): ele vale em chamada direta ao mock, como no `curl` abaixo, e no e2e, que o põe na chamada a `/panel-api/*` antes de levá-la ao mock ou ao `board` simulado. No `board` simulado, `error` responde 500 e `unavailable` responde 502 `board_unavailable`, como o BFF quando o serviço não responde, no corpo de erro do `board`.

| Valor         | Efeito                                     |
| ------------- | ------------------------------------------ |
| `slow`        | A resposta de sucesso demora 1,5 s         |
| `error`       | 500 em Problem Details, sem ler nem gravar |
| `unavailable` | 503 em Problem Details, sem ler nem gravar |

```bash
curl -i -H 'X-Mock-Scenario: unavailable' http://127.0.0.1:4010/process-definitions
```

## Testes de ponta a ponta

O e2e sobe o painel com `NEXT_PUBLIC_PANEL_API=on` e não sobe o BFF, o `board` nem o Floci. Duas fixtures automáticas de `src/support/session-test.ts` fazem o papel do BFF no navegador, com `page.route`:

- `board`: o serviço `board` simulado em memória, um por teste, que responde a `/panel-api/v1/workspaces/{workspaceId}/...` como o BFF repassa: só as operações do contrato do `board` (fora dele, `404 not_found`), `If-Match` (revisão velha recebe `412 precondition_failed`), `ETag`, `Idempotency-Key` (a repetição devolve a primeira resposta), os `409` de coluna travada, limite rígido cheio e barreira da coluna de conclusão, e o status e o corpo do serviço sem mudança. Cada pedido e cada resposta são conferidos contra o [`openapi.yaml`](../../apps/backend/board/openapi/openapi.yaml) do `board` (Ajv, com o recorte de JSON Schema 2020-12 do OpenAPI 3.1), e o teste falha se sobrar algum desvio. Ela responde também `GET /access/workspaces/{id}`, com as pessoas do workspace ativo.
- `panelApiRelay` (`src/support/panel-api-relay.ts`): leva `/panel-api/process-definitions*` ao mock, com `If-Match` na ida e `ETag` e `Location` na volta. Por isso o e2e exige o mock no ar: sem ele, a execução para antes do primeiro teste e diz como subir.

```bash
pnpm nx run backoffice-mock:up
pnpm nx e2e backoffice-e2e
```

- O estado do mock é um só, então os testes rodam **um por vez**.
- Um servidor do painel já aberto na porta 3000 é reaproveitado. Ele precisa ter sido iniciado com `NEXT_PUBLIC_PANEL_API=on`; se não foi, pare-o antes de rodar o e2e.
- Quem muda `BACKOFFICE_MOCK_PORT` ou `BACKOFFICE_MOCK_ADMIN_TOKEN` no `.env` do mock exporta os mesmos valores para o e2e.

Todo teste começa com o quadro `board-1`, "Quadro principal", no workspace ativo `ws-e2e` (`src/support/board-service/baseline.ts`). O spec semeia e lê o quadro pelo `board`, no lugar do mock. Os registros dele não mudam no lugar: o card gravado direto (`board.saveCard`) com a tela aberta é a mudança de outra pessoa, e a próxima edição do painel sobre aquele card recebe o `412`. O spec que depende das definições de processo importa o `test` de `src/support/mock-test.ts`, que, antes de cada teste, devolve o mock à **base do e2e** (`src/support/baseline`: o processo `process-1`, "Processo de exemplo"), e não aos dados iniciais do mock, que são um conjunto de demonstração e podem mudar.

| Apoio          | O que faz                                                                                                                                                                                       |
| -------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `board`        | `seedBoard` cria ou troca um quadro com colunas e cards; `cardTitles`, `cardByTitle` e os registros (`boards`, `cards`) leem o que o serviço guardou; `saveCard` grava a versão nova de um card |
| `mock`         | `seedDefinition` grava uma definição pelos endpoints do contrato; `readDefinition` e `listDefinitions` leem o que está gravado                                                                  |
| `mockScenario` | `start('slow' \| 'error' \| 'unavailable')` liga o cenário só nas chamadas da página a `/panel-api/*` (mock e `board` simulado); `stop()` desliga                                               |

```ts
import { expect } from '@playwright/test';

import { boardOf } from './support/board-service/baseline';
import { test } from './support/session-test';

test('mostra o quadro semeado', async ({ page, board }) => {
  board.seedBoard(
    boardOf({
      lanes: [{ id: 'todo', name: 'A fazer', cards: ['Card semeado'] }],
    }),
  );

  await page.goto('/quadro');

  await expect(
    page.getByRole('heading', { name: 'Card semeado' }),
  ).toBeVisible();
});
```

O `localStorage` continua sendo o lugar de semear o que é só do navegador, como o tema.

## No CI

Os jobs de e2e do `ci.yml` e do `release.yml` sobem o mock antes dos testes, mostram o log dele quando o e2e falha e o derrubam no fim. O `test` e o `validate` do projeto `backoffice-mock` não precisam do container e rodam com os outros projetos.

## Mudar a API

O contrato manda: operação, campo ou erro novo entra primeiro no `openapi.yaml`, e só depois no mock e no painel. O passo a passo e as regras do contrato estão no [`README.md`](../../apps/frontend/backoffice-mock/README.md) e no [`AGENTS.md`](../../apps/frontend/backoffice-mock/AGENTS.md) do projeto do mock.
