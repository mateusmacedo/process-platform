# Guia: API do backoffice

O painel [`apps/frontend/backoffice`](../../apps/frontend/backoffice/README.md) fala com os serviços pelo `backoffice-bff`, e não direto ([ADR 0023](../adr/0023-api-do-painel-pelo-bff-e-barreira-de-login-no-servidor.md)). O quadro vive no serviço `board`, as definições de processo, o catálogo das atividades automáticas e as conexões no `process`, as execuções no `run` e as tarefas humanas no `task`; o contrato de cada um é o OpenAPI do próprio serviço. O painel não executa processo nem avalia expressão. O painel não guarda quadro nem processo no navegador ([ADR 0028](../adr/0028-retirada-do-motor-e-do-localstorage-do-painel-por-etapas.md)).

| O quê                                                             | Onde                                                                                                                                               |
| ----------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------- |
| Contrato das definições, do catálogo de atividades e das conexões | [`apps/backend/process/openapi/openapi.yaml`](../../apps/backend/process/openapi/openapi.yaml), do serviço `process`                               |
| Contrato do quadro                                                | [`apps/backend/board/openapi/openapi.yaml`](../../apps/backend/board/openapi/openapi.yaml), gerado do serviço `board`                              |
| Contrato das execuções                                            | [`apps/backend/run/openapi/openapi.yaml`](../../apps/backend/run/openapi/openapi.yaml), gerado do serviço `run`                                    |
| Contrato das tarefas                                              | [`apps/backend/task/openapi/openapi.yaml`](../../apps/backend/task/openapi/openapi.yaml), gerado do serviço `task`                                 |
| Cliente HTTP do painel                                            | `apps/frontend/backoffice/src/shared/api`                                                                                                          |
| Repasse `/panel-api/v1/*` ao `board`                              | [`apps/backend/backoffice-bff`](../../apps/backend/backoffice-bff/README.md#tradução-para-o-board), com o `Bearer` de quem está logado             |
| Repasse `/panel-api/v1/*` ao `process`                            | [`apps/backend/backoffice-bff`](../../apps/backend/backoffice-bff/README.md#tradução-para-o-process), com o `Bearer` de quem está logado           |
| Repasse `/panel-api/v1/*` ao `run` e ao `task`                    | [`apps/backend/backoffice-bff`](../../apps/backend/backoffice-bff/README.md#tradução-para-o-run-e-para-o-task), com o `Bearer` de quem está logado |
| Contrato do canal de tempo real                                   | [`apps/backend/backoffice-bff/openapi/openapi.yaml`](../../apps/backend/backoffice-bff/openapi/openapi.yaml), do próprio BFF                       |
| Apoio dos testes de ponta a ponta                                 | `apps/frontend/backoffice-e2e/src/support`                                                                                                         |

## Ligar o painel à API

O painel não chama a API direto: o cliente usa a própria origem, em `/panel-api/*`, e o `backoffice-bff` leva a chamada ao serviço com o token de quem está logado, como a rule `login-required` exige. A API está sempre ligada: não há variável que a desligue. Em `apps/frontend/backoffice/.env.local`:

```bash
BFF_URL=http://127.0.0.1:4020
```

- `BFF_URL` é variável do servidor. No ambiente local, o rewrite `/panel-api/:path*` do `next.config.js` leva a chamada ao BFF.
- O BFF leva `/panel-api/v1/workspaces/{workspaceId}/...` ao serviço `board` (`BOARD_BASE_URL`, lido do SSM `board/api/base-url`), ao serviço `process` (`PROCESS_BASE_URL`, lido do SSM `process/api/base-url`), ao serviço `run` (`RUN_BASE_URL`, lido do SSM `run/api/base-url`) e ao serviço `task` (`TASK_BASE_URL`, lido do SSM `task/api/base-url`), só com as operações da lista explícita de cada contrato, `Idempotency-Key`, `If-Match`, `Content-Type` e `Accept` na ida e `ETag` e os cabeçalhos do download do anexo na volta, pedido até 1 MiB e resposta até 5 MiB. Os detalhes estão no README do BFF, nas seções [Tradução para o board](../../apps/backend/backoffice-bff/README.md#tradução-para-o-board), [Tradução para o process](../../apps/backend/backoffice-bff/README.md#tradução-para-o-process) e [Tradução para o run e para o task](../../apps/backend/backoffice-bff/README.md#tradução-para-o-run-e-para-o-task). O passo a passo de subir o BFF e o painel está na seção [Sessão](../../apps/frontend/backoffice/README.md#sessão) do README do painel.

### Limites conhecidos

- O `serverless.yml` do BFF declara no API Gateway só `/auth/*` e as rotas de `/panel-api/v1/workspaces/{proxy+}` (`board`, `process`, `run` e `task`, que o BFF separa pela lista de cada um): `/access/*` só funciona no modo HTTP local, pelo rewrite do Next, e nada roteia o API Gateway do BFF para a origem do painel.
- O BFF não repassa `/panel-api/boards` nem `/panel-api/process-definitions` (`404`): o painel usa só as rotas do `board`, do `process`, do `run` e do `task`.

## O que a API faz

| O quê                        | Como                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                   |
| ---------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Quadros                      | Serviço `board`, no workspace ativo, por comandos                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                      |
| Definições de processo       | Serviço `process`, no workspace ativo: lista, rascunho com revisão, validação, simulação, comparação e versões publicadas                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                              |
| Catálogo de atividades       | Serviço `process`: `GET .../activity-types` devolve as versões do catálogo das atividades automáticas (nome, versão, categoria, tipo de conexão, entrada e saída), só de leitura, que o editor oferece em "Atividade". O cliente é o `listActivityTypes` do `ProcessApi` (chave `processes`), ao lado do catálogo de nós                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                               |
| Conexões                     | Serviço `process`, chave `connections` do `PanelApi`: lista, cria, altera e remove as conexões do workspace ativo; a escrita pede só `workspace:manage`, e a lista e a leitura por id aceitam também `processes:read`, que o editor usa para escolher a conexão do bloco. O `PATCH` e o `DELETE` levam a `revision` da conexão no `If-Match` (`412` com revisão velha, `428` sem o cabeçalho). O segredo só vai na gravação, e a resposta diz apenas se ele está configurado; o `400 invalid_input` do segredo (vazio, com caractere de controle, ou ausente ao trocar o servidor do destino) traz `fields` com `secret`, e o painel o mostra junto do campo. A conexão traz `ratePerMinute` (1 a 600) e, no e-mail, `allowedRecipientDomains` (até 20 domínios), e o destino do e-mail é o endereço de respostas. Os `409` são `connection_name_taken` e `connection_in_use` (conexão usada por uma versão publicada) |
| Execuções                    | Serviço `run`: a execução, a linha do tempo, os pedidos de cancelar, pausar e retomar (a pausa fica "solicitada" até o ponto seguro), o sinal de uma etapa que espera evento, as intervenções (os incidentes abertos do workspace e a resolução de cada um), as execuções filhas de um subprocesso (a lista de uma execução, `.../children`; a filha tem o link da mãe e não pausa nem retoma) e o cancelamento com compensação (as etapas concluídas que têm o que desfazer viram tarefas "Desfazer", uma de cada vez, e a execução fica "Desfazendo etapas" até a última); o início à mão e a delegação são do `board`                                                                                                                                                                                                                                                                                               |
| Tarefas                      | Serviço `task`: a caixa da pessoa (`me/tasks`, as tarefas de que ela responde, por pessoa ou papel do workspace), as tarefas que ela vê, a tarefa, assumir, devolver, reatribuir (`tasks:assign`) e a decisão (concluir, escolher o caminho ou acionar uma exceção; a tarefa de compensação só conclui)                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                |
| Gravação do quadro           | Cada ação vira um comando, enviado na ordem em que foi feita; o efeito previsto vale na tela na hora                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                   |
| Gravação do processo         | Em "Salvar rascunho", em "Publicar versão" e a cada ação do catálogo, como criar, renomear e arquivar                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                  |
| Mudança feita em outro lugar | O canal de tempo real avisa, e a tela relê o que mudou; a releitura ao voltar para a aba fica como reserva; no quadro, o comando sobre revisão antiga recebe 412 e a tela relê o card; no editor, vira conflito                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                        |
| Falha ao ler ou gravar       | Sem rede, tempo esgotado, recusa ou erro do servidor                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                   |

Ficam só no navegador: qual processo está aberto, o tema e as preferências de tela. O quadro e o card abertos ficam no endereço.

O painel não chama `fetch` espalhado pelo código. As telas pedem a API por `usePanelApi()` (`src/shared/api/panel-api-context.tsx`), e todo erro volta como valor, com o tipo da falha e a mensagem pronta para a tela. O 401 do BFF (sessão vencida) sai com a mensagem "Sua sessão expirou. Entre de novo para continuar.".

A concorrência é otimista. No editor, o painel guarda a revisão do documento que leu e a manda no `If-Match` ao gravar; se alguém gravou antes, a API responde 412 e a tela entra em conflito, em vez de sobrescrever em silêncio. No quadro, as edições levam a revisão do card ou da coluna, e o 412 faz a tela reler o card e pedir para refazer a mudança. Nas conexões, o painel manda a `revision` lida da lista no `If-Match` de toda alteração e remoção; a recusa (`412`, `409 conflict` e os demais códigos) aparece como aviso na janela, com o texto do `code` em `connection-errors.ts`, e a pessoa abre a janela de novo.

A relação entre cards de quadros diferentes é um comando só: o serviço `board` grava as duas pontas numa transação, e a tela não grava o outro quadro ([ADR 0038](../adr/0038-relacao-entre-cartoes-nas-duas-pontas-numa-transacao.md)).

O que cada tela mostra com a API (carregando, erro de leitura com nova tentativa, falha de gravação e, no editor, conflito, com os botões de cada aviso) e o aviso de saída do quadro estão no [`README.md` do painel](../../apps/frontend/backoffice/README.md#estados-de-tela-com-a-api).

### Tempo real

O canal de tempo real avisa o que foi gravado em outro lugar ([ADR 0045](../adr/0045-tempo-real-do-painel-por-sse-no-bff.md)). A tela abre uma conexão `EventSource` na própria origem, `GET /panel-api/v1/realtime/stream?workspaceId=<ws>&resource=<tipo>:<id>`, com os recursos que mostra: `board:<id>` no quadro, `run:<id>` na execução, `card:<id>` no processo do card e `tasks:mine` em "Minhas tarefas". O BFF lê, com o token de quem está logado, o registro de mudanças de cada serviço dono (`GET /v1/workspaces/{workspaceId}/changes` do `board`, do `run` e do `task`, que entregam só o que a pessoa pode ler) e manda três eventos:

| Evento   | O que diz                                                                     | O que a tela faz                                                          |
| -------- | ----------------------------------------------------------------------------- | ------------------------------------------------------------------------- |
| `ready`  | A conexão abriu ou reabriu                                                    | Depois de uma queda, relê tudo, porque algo pode ter mudado no caminho    |
| `change` | O recurso (`board`, `column`, `card`, `run` ou `task`) mudou para a revisão N | Relê a visão afetada se a revisão for maior que a lida; ignora a repetida |
| `reset`  | A continuidade se perdeu (cursor mais velho que os 7 dias do registro)        | Relê tudo                                                                 |

O canal só avisa: os comandos continuam por HTTP. O `id:` de cada evento é o cursor, que o navegador devolve no `Last-Event-ID` ao reconectar, e a retomada não perde mudança. Enquanto reconecta, a tela mostra "Reconectando…"; se a conexão fecha de vez (sessão vencida), a tela relê a sessão. No ambiente local, o canal passa pelo rewrite `/panel-api/:path*` do Next com `Cache-Control: no-transform` e um comentário de manutenção a cada 15 s, porque o Next comprime a resposta sem o primeiro e corta a conexão parada aos 30 s. O contrato está no [OpenAPI do BFF](../../apps/backend/backoffice-bff/openapi/openapi.yaml), e o funcionamento no [README do BFF](../../apps/backend/backoffice-bff/README.md).

### Releitura ao voltar para a aba

A releitura ao voltar para a aba fica como reserva do canal, e é a única forma de atualização das telas que não assinam o canal (editor, intervenções e conexões). A tela relê do servidor quando a pessoa volta para a aba, depois de ter saído dela:

| Tela                                      | O que é relido                                           | Quando não relê                                                                            |
| ----------------------------------------- | -------------------------------------------------------- | ------------------------------------------------------------------------------------------ |
| Quadro                                    | A lista de quadros e o quadro aberto                     | Enquanto há mudança por gravar; a lista, também enquanto um quadro está sendo excluído     |
| Editor                                    | O catálogo de processos                                  | Enquanto o desenho tem alteração não salva                                                 |
| Lista de execuções e diagrama da execução | As execuções do `run`, e o desenho da versão no diagrama | Enquanto uma leitura ainda está em andamento                                               |
| Processo do card e tarefas                | A execução, a linha do tempo e as tarefas abertas        | Enquanto uma leitura ainda está em andamento; também depois de cada pedido                 |
| Intervenções                              | Os incidentes abertos do `run`, da primeira página       | Enquanto a lista não está pronta (carregando ou com erro); também depois de cada resolução |
| Conexões                                  | A lista de conexões do workspace                         | Enquanto uma leitura ainda está em andamento; também depois de cada gravação ou remoção    |

O que mudou em outro lugar e não foi relido aparece na gravação seguinte: no quadro, como o card relido depois do 412; no editor, como conflito.

### "Ver diagrama"

O link "Ver diagrama" de um card abre uma página que lê o quadro do servidor. Por isso ele envia a mudança pendente e espera a resposta ("Gravando o quadro antes de abrir…") antes de seguir. Se a gravação falha ou entra em conflito, o diagrama não abre, e o aviso acima do quadro diz o motivo. O clique que abre o link em outra aba não espera a gravação, e a outra aba pode abrir com a situação anterior.

## Simular lentidão e falha

O cabeçalho `X-Mock-Scenario` existe só no e2e e fica fora dos contratos. O painel nunca o envia, e o BFF não o repassa (só passam os cabeçalhos da lista do BFF, como `If-Match`, `If-None-Match` e `Idempotency-Key`): o e2e o põe na chamada a `/panel-api/*` antes de levá-la ao `board` ou ao `process` simulado, que o leem. `error` responde 500, e `unavailable` responde 502, com o `code` que o BFF devolve quando o serviço não responde (`board_unavailable` no `board`, `process_unavailable` no `process`), no corpo de erro do serviço.

| Valor         | Efeito                                                               |
| ------------- | -------------------------------------------------------------------- |
| `slow`        | A resposta de sucesso demora 1,5 s                                   |
| `error`       | 500 `internal_error`, sem ler nem gravar                             |
| `unavailable` | 502 `board_unavailable` ou `process_unavailable`, sem ler nem gravar |

## Testes de ponta a ponta

O e2e sobe o painel e não sobe o BFF, o `board`, o `process` nem o Floci. Fixtures automáticas de `src/support/session-test.ts` fazem o papel do BFF e dos serviços no navegador, com `page.route`:

- `board`: o serviço `board` simulado em memória, um por teste, que responde a `/panel-api/v1/workspaces/{workspaceId}/...` como o BFF repassa: só as operações do contrato do `board` (fora dele, `404 not_found`), `If-Match` (revisão velha recebe `412 precondition_failed`), `ETag`, `Idempotency-Key` (a repetição devolve a primeira resposta), os `409` de coluna travada, limite rígido cheio e barreira da coluna de conclusão, e o status e o corpo do serviço sem mudança. Cada pedido e cada resposta são conferidos contra o [`openapi.yaml`](../../apps/backend/board/openapi/openapi.yaml) do `board` (Ajv, com o recorte de JSON Schema 2020-12 do OpenAPI 3.1), e o teste falha se sobrar algum desvio. Ela responde também `GET /access/workspaces/{id}`, com as pessoas do workspace ativo.
- `processes`: o serviço `process` simulado em memória, um por teste, que responde às rotas de processo (`/processes...`, `/node-types`, `/activity-types` e `/connections...`) do mesmo prefixo, pelo mesmo motor do `board` (`src/support/openapi-service.ts`): só as operações do contrato do `process`, `If-Match` (a revisão do processo é um número e a do rascunho é um id, as duas com `412` e `428`), `ETag`, `Idempotency-Key`, o `409 name_taken` e o `422 invalid_graph` da publicação, o catálogo de nós, o catálogo de atividades, lido dos mesmos arquivos de `packages/contracts/activities` que o serviço embute, e as conexões, em memória (`processes.connections`), com a revisão no `If-Match`, o nome único e o `409 connection_in_use`. Cada pedido e cada resposta são conferidos contra o [`openapi.yaml`](../../apps/backend/process/openapi/openapi.yaml) do `process`, com a mesma conferência estrita do `board`. A validação, a simulação e a comparação não repetem a regra do serviço, que tem teste no backend: a validação e a simulação respondem o que o teste manda (`answerValidation` e `answerSimulation`; por padrão, nenhum problema e um desenho que não começa), e a comparação lista os blocos que mudaram entre os dois lados.
- `mockScenario`: liga `slow`, `error` ou `unavailable` nas chamadas da página a `/panel-api/*`, que o `board` e o `process` simulados leem.

```bash
pnpm nx e2e backoffice-e2e
```

- Os testes rodam **um por vez** (`workers: 1`), e cada teste começa com o estado novo dos dois serviços simulados.
- Um servidor do painel já aberto na porta 3000 é reaproveitado.

Todo teste começa com o quadro `board-1`, "Quadro principal", no workspace ativo `ws-e2e` (`src/support/board-service/baseline.ts`) e com o processo `process-1`, "Processo de exemplo", publicado na versão 1 e sem alteração por publicar (`src/support/process-service/samples`). As execuções e as tarefas vêm dos falsos do `run` e do `task` (`src/support/run-service` e `src/support/task-service`), conferidos contra o OpenAPI de cada um; o `run` simulado segue um roteiro que o teste define, e o `board` simulado reage a ele (marco, fim da execução e etapa delegada). A sessão padrão tem as permissões do quadro, de processo, de execução e de tarefa. O spec semeia e lê pelas fixtures. Os registros não mudam no lugar: o card gravado direto (`board.saveCard`) ou o rascunho gravado por `processes.writeElsewhere` com a tela aberta é a mudança de outra pessoa, e a próxima edição do painel sobre ele recebe o `412`. A sessão padrão tem as permissões do quadro e as de processo (`processes:read`, `processes:create`, `processes:update` e `processes:publish`) no workspace ativo.

| Apoio          | O que faz                                                                                                                                                                                                                                                                         |
| -------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `board`        | `seedBoard` cria ou troca um quadro com colunas e cards; `cardTitles`, `cardByTitle` e os registros (`boards`, `cards`) leem o que o serviço guardou; `saveCard` grava a versão nova de um card                                                                                   |
| `processes`    | `seed` cria ou troca um processo (rascunho e versões); `find`, `draftText` e `versionNumbers` leem o que o serviço guardou; `writeElsewhere` grava o rascunho como outra pessoa; `answerValidation`, `answerSimulation` e `rejectNextPublication` dão o que o serviço responderia |
| `mockScenario` | `start('slow' \| 'error' \| 'unavailable')` liga o cenário só nas chamadas da página a `/panel-api/*` (`board` e `process` simulados); `stop()` desliga                                                                                                                           |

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

Os jobs de e2e do `ci.yml` e do `release.yml` só instalam o navegador e rodam o Playwright: os serviços são simulados no navegador, e o CI não precisa de container nem de Floci. No PR o e2e roda quando algum projeto afetado o alcança (o painel, o `board`, o `process` ou o próprio e2e).

## Mudar a API

O contrato manda: operação, campo ou erro novo entra primeiro no `openapi.yaml` do serviço (`board` ou `process`), e só depois no BFF e no painel. O BFF só repassa as operações da lista explícita dele, e um teste lê o contrato do serviço e falha se uma operação não estiver nela (README do BFF, seções de tradução). O cliente do painel fica em `apps/frontend/backoffice/src/shared/api`, com um leitor tolerante por resposta.
