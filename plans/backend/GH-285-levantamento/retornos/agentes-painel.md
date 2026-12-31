# Retorno: agentes-painel (BFF e painel do cadastro de agentes operadores, #286)

## Pendência que bloqueia a validação

O `apps/backend/access/openapi/openapi.yaml` ainda não tem nenhuma rota de agente (`grep -c agent` dá 0). Enquanto
o agente do `access` não as acrescentar, falham, por esperado:

- `access-idempotency.spec.ts`, caso "há uma chamada para cada rota do contrato que pede a chave" (1 falha, 21
  passam), porque as três gravações novas estão no `WRITES` e não estão no contrato;
- `TestAccessRoutesSeguemOContratoDoAccess` no BFF (compara a lista e o contrato nos dois sentidos);
- o e2e: o simulado recusa rota "fora do contrato". Isso atinge `access-agents.spec.ts` e também os testes que já
  abrem a aba Diretório ou Agentes, porque o Diretório agora lê `GET .../agents`.

O yaml é gerado pelo build (`quarkus.smallrye-openapi.store-schema-directory=openapi`): as três falhas só podem sair
depois que quem roda o Gradle o gerar.

Os caminhos esperados no contrato, com os nomes de parâmetro que usei, são `/agent-profiles`,
`/workspaces/{id}/agents`, `/workspaces/{id}/agents/{agentId}` e `/workspaces/{id}/agent-operators`, com
`Idempotency-Key` no `POST` e nos dois `PUT`. Conferir quando o arquivo aparecer.

## Arquivos

### `apps/backend/backoffice-bff`

- `cmd/backoffice-bff/access_routes.go`: 7 rotas novas na lista explícita.
- `cmd/backoffice-bff/access_agents_test.go` (novo).
- `README.md`: 4 linhas na tabela de rotas e a menção aos agentes.

### `apps/frontend/backoffice/src`

- `shared/api`: `agent-contract.ts`, `access-agents-api.ts` e `access-agents-api.spec.ts` (novos);
  `access-api.ts` (inclui o cliente dos agentes e completa a recusa `supervisor_in_use`);
  `client-event-routes.ts` e `.spec.ts`; `access-idempotency.spec.ts` (3 gravações novas).
- `app/(painel)/administracao/espacos/espaco` (novos): `agents-panel.tsx`, `agents-view.ts`, `agent-list.tsx`,
  `agent-operators-card.tsx`, `agent-dialog.tsx`, `agent-form-fields.tsx`, `agent-scope-fields.tsx`,
  `agent-select-field.tsx`, `agent-draft.ts`, `agent-texts.ts`, `directory-agents.tsx`, `use-kept-load.ts`,
  `agents-test-kit.tsx`, `agents-panel.spec.tsx`, `agent-form.spec.tsx`, `agents-directory.spec.tsx`.
- No mesmo diretório: `workspace-screen.tsx` (aba "Agentes") e `directory-panel.tsx` (lista de agentes).
- `app/(painel)/administracao/access-test-kit.tsx`: o `fakeAccessApi` ganhou os métodos novos, porque a interface
  `AccessApi` cresceu. Nenhuma asserção existente mudou.

### `apps/frontend/backoffice-e2e/src`

- `access-agents.spec.ts` (novo, 4 casos).
- `support/access-service/agent-registry.ts` e `agent-handlers.ts` (novos).
- `support/access-service/access-handlers.ts` (inclui os handlers) e `access-world.ts` (registro dos agentes e
  recusa `supervisor_in_use` na remoção de membro).

### `docs`

- `guides/backoffice-api.md`: 24 para 31 rotas, as rotas dos agentes e a revisão deles.

## Critérios e provas

| Pedido                                     | Prova                                                                                                                                                                                                                                    |
| ------------------------------------------ | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 1. Rotas no BFF, conferidas com o contrato | `access_agents_test.go` (3 testes) e `access_directory_test.go` (comparação com o OpenAPI). `access_agents_test.go` **não compilado**; nenhum dos dois rodado                                                                            |
| 2. Chave                                   | `agents-panel.spec`: "liga a chave com a revisão lida e anuncia o resultado"; "no conflito, mostra o valor atual e mantém a escolha"; "a recusa que não é de revisão não relê a chave"                                                   |
| 2. Lista, cadastro e edição                | `agent-form.spec`: "grava o recorte escolhido e anuncia"; "abre com o cadastro atual e grava com a revisão lida"; "cancelar fecha sem gravar"                                                                                            |
| 2. Perfil diz o que faz e limita o recorte | `agent-form.spec`: "mostra o que o perfil faz e só os dados e as ações dele"; "desmarcar a fonte desmarca a citação e explica"                                                                                                           |
| 3. Diretório com "IA" em texto             | `agents-directory.spec`: "aparecem em lista própria, com IA em texto"; "sem agentes…"; "na falha…"                                                                                                                                       |
| 4. Carregando, vazio, erro                 | `agents-panel.spec`: "mostra o carregando e, sem agentes, oferece cadastrar"; "na falha, diz o motivo e tenta de novo"; "a falha do catálogo…"; "a chave que não pôde ser lida…"; "o cadastro que não pôde ser lido não derruba a lista" |
| 4. Somente leitura                         | `agents-panel.spec`: "sem workspace:manage, é só leitura e não pede o cadastro completo"; e2e "quem não tem workspace:manage só vê…" (não rodado)                                                                                        |
| 4. Conflito mantém o digitado              | `agent-form.spec`: "no conflito, mostra o valor atual e mantém o digitado"                                                                                                                                                               |
| 4. Chave desligada com agentes             | `agents-panel.spec`: "desligada com agentes, diz o que acontece com eles" e o caso do plural                                                                                                                                             |
| 4. Supervisora fora do espaço ou pendente  | `agents-panel.spec`: "avisa da supervisora fora do espaço e da que não aceitou o convite"; `agent-form.spec`: "a supervisora que saiu aparece como tal…". **Conta desativada: ver a lacuna abaixo**                                      |
| 5. `supervisor_in_use`                     | `agents-directory.spec`: "diz quais agentes são e onde trocar a supervisora"; `access-agents-api.spec`: "a recusa da supervisora mantém os agentes citados…"                                                                             |
| 6. Rótulos, foco, anúncio                  | `agent-form.spec`: "cobra cada campo e leva o foco ao primeiro" (campos buscados pelo rótulo). Teclado no formulário inteiro: e2e "cadastra pelo teclado…" (não rodado)                                                                  |
| 7. Unidade e e2e                           | Specs acima e `access-agents.spec.ts`                                                                                                                                                                                                    |

## O que rodou

- Vitest, um arquivo por vez: `agents-panel` 13, `agent-form` 11, `agents-directory` 4, `access-agents-api` 21,
  `directory-panel` 15, `workspace-screen` 22, `stale-revision` 4, `client-event-routes` 11, `member-attributes` 11,
  todos passando. `access-idempotency`: 21 passam e 1 falha (ver a pendência).
- Cobertura somada dos quatro specs novos sobre os arquivos `*agent*` e `use-kept-load.ts`: 98% das instruções
  (410/418) e 94% dos ramos (296/314). Não é a medição de linhas do Sonar.
- O Biome rodou com `--write` em `apps/frontend/backoffice/src` (2 arquivos corrigidos) e em
  `apps/frontend/backoffice-e2e/src` (4 corrigidos) inteiros, e não só nos meus caminhos: pode ter formatado arquivo
  que outro agente alterou.
- Biome, `gofmt -l` no BFF, `check-instructions`, `check-floci-only`, `check-legacy-name` e `check-if-match`: ok.

## O que não rodou

- `go test ./cmd/...` do BFF: falta o arquivo gerado `packages/go-tracing/span-attributes.json`.
- O e2e inteiro, inclusive o novo, e o `tsc`/`lint` do Nx, por restrição do pedido. Os tipos do e2e e do painel não
  foram conferidos por compilador.
- Nada conferido no navegador nem no Floci.

## Lacuna do contrato (precisa de decisão)

Nada do que o painel lê diz se a **conta** da supervisora está desativada (o membro só tem `active` ou `pending`), e o
pedido manda avisar da supervisora inativa. Sugestão enviada ao `team-lead`: `supervisorActive` no `AgentSummary`.
O `AgentSummaryResponse` do `access` hoje não traz o campo. A tela avisa só de "fora do espaço" e "convite pendente".

## Observabilidade

As rotas novas entram pelo mesmo repasse, que já registra `request_completed` e `access_relay_failed` (`README.md`
do BFF); o BFF não ganhou log próprio. No painel, `client-event-routes.ts` ganhou `agent-operators`,
`agent-profiles` e `agents`, para o evento de erro do navegador manter a rota legível. Os logs do cadastro são do
`access` e não foram conferidos aqui.

## Conferência com o código do `access` (o OpenAPI ainda não traz as rotas)

- `AgentResponse`, `AgentSummaryResponse`, `AgentProfilesResponse`, `AgentOperatorsResponse` e `AgentRequest`
  batem com o cliente. Os `@Path` das três classes e os nomes `{id}` e `{agentId}` batem com os que usei. A remoção
  de membro já declara `409` com `ErrorResponse`.
- O `access` também recusa por campo `provider`, `reads`, `writes` e `actions`; a tela marca o campo recusado.

## Decisões

| Questão                                                          | Opções                                                       | Escolhida e porquê                                                                                                | Fonte                        |
| ---------------------------------------------------------------- | ------------------------------------------------------------ | ----------------------------------------------------------------------------------------------------------------- | ---------------------------- |
| Onde fica a seção                                                | cartão no topo da página ou aba                              | Aba "Agentes": não faz pedidos a cada abertura da página e segue o padrão dela                                    | `workspace-screen.tsx`       |
| Cliente da API                                                   | à parte ou dentro do `AccessApi`                             | Dentro, como os outros `access-*-api.ts`                                                                          | `shared/api`                 |
| Aviso de supervisora na lista (o resumo não traz `supervisorId`) | ler o detalhe de cada agente ou avisar só na edição          | Quem administra lê o detalhe em paralelo: o aviso precisa aparecer sem abrir a edição. Custa um pedido por agente | `contrato-agentes.md`        |
| Formulário                                                       | janela ou página                                             | Janela, como papéis e agrupamentos                                                                                | `group-form-dialog.tsx`      |
| Versão do perfil na edição                                       | trocar pela mais nova ou manter a gravada                    | Manter; todas as versões aparecem, e trocar de perfil zera o recorte                                              | #286                         |
| Digitado x revisão                                               | formulário com `key` na revisão ou estado separado           | Estado separado, e recarga que falha mantém o último valor (`use-kept-load.ts`): nada digitado se perde           | pedido, item 2               |
| Nome repetido (`group_name_taken`)                               | texto do catálogo geral ou erro no campo                     | Erro no campo, com texto de agente: o geral fala de agrupamento                                                   | `AccessError.java`           |
| Texto do `supervisor_in_use`                                     | texto próprio ou o do serviço                                | O do serviço, que cita os agentes, mais "Isso se faz na aba Agentes."                                             | `RemoveMember.java`          |
| Simulado do e2e                                                  | dentro do `access-world.ts` ou módulos próprios              | `agent-registry.ts` e `agent-handlers.ts`: o `access-world.ts` já passa de 400 linhas                             | rule de tamanho              |
| Permissão no simulado                                            | não conferir, como os demais, ou conferir `workspace:manage` | Conferir: o e2e de somente leitura passa a falhar se a tela pedir o cadastro completo                             | `contrato-agentes.md`        |
| Catálogo de perfis do simulado                                   | escrito à mão ou lido do JSON publicado                      | Lido de `packages/contracts/agent-profiles`, sem `instructions` nem `returnReasons`: não diverge do catálogo real | `AgentProfilesResponse.java` |

## Fora

- Suspender e reativar agente (não há rota no contrato).
