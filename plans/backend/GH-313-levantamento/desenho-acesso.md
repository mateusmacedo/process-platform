# GH-313, pacote do acesso: chave de repetição (#325, parte do `access`) e erros do `access` (#326)

Desenho do arquiteto, 30/12/2026, sobre a worktree `GH-322`. Nada foi implementado nem executado; o que não tem prova está marcado **não conferido**.

Caminhos curtos: `ACC` = `apps/backend/access/src/main/java/dev/processplatform/access`, `ACC-core` = `apps/backend/access/core/src/main/java/dev/processplatform/access/core`, `UI` = `apps/frontend/backoffice/src`.

## Fontes que regem

- [ADR 0032](../../../docs/adr/0032-outbox-eventos-e-idempotencia.md), linha 23: implementação própria, num ponto só do adaptador de persistência; chave, **hash do corpo** e **recibo da resposta** na **mesma `TransactWriteItems`** da mudança, com TTL; corpo diferente é `409 idempotency_key_reused`. A linha 28 rejeita o Powertools.
- [ADR 0037](../../../docs/adr/0037-modelo-de-dominio-do-board.md), linha 24: todo pedido de escrita exige a chave.
- Rule `services-errors` de `apps/backend`: `400`, `401`, `403`; não usar `500` para erro do cliente. Ela **não** fala de `503` de dependência (lacuna; a decisão é da #326).

## 1. Lib da chave e do recibo

### 1.1 As cinco cópias

| Ponto                  | `board`, `run`, `task`                                                           | `integration`                                                                                                                                                                                                                                            | `process`                                                                                                                         |
| ---------------------- | -------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------- |
| Formato da chave       | 1 a 128 ASCII visíveis (laço)                                                    | idem (expressão regular)                                                                                                                                                                                                                                 | idem                                                                                                                              |
| Erro da chave inválida | `BoardError`, `RunError`, `TaskError.invalidInput`                               | `IntegrationError.invalidInput`                                                                                                                                                                                                                          | `ProcessError.invalidInput`                                                                                                       |
| Hash do pedido         | SHA-256 de método, caminho e **corpo** (`adapters/in/rest/IncomingRequest.hash`) | impressão do domínio (`definition.fingerprint`, `CreateWebhook`)                                                                                                                                                                                         | SHA-256 de método e caminho (`adapters/in/rest/RequestHash`; usado em `ProcessesResource.java:251` e `VersionsResource.java:106`) |
| Recibo                 | hash, desfecho, resultado                                                        | ator, chave, impressão, `resultId`, vencimento; relê o recurso                                                                                                                                                                                           | hash, resultado                                                                                                                   |
| Validade               | 30 dias (`CommandRecords`, `RECEIPT_LIFETIME`)                                   | 24 h (`IdempotencyReceipt`, `RETENTION`)                                                                                                                                                                                                                 | 24 h (`ReceiptItems.LIFETIME`)                                                                                                    |
| Condição da gravação   | ausente **ou vencido** (`ReceiptItem.absentOrExpired`)                           | as duas criações usam `attribute_not_exists(pk)` (`packages/integration-persistence/…/IntegrationWrites.java:26`; `DynamoWebhookSubscriptions.java:89`, `DynamoInboundIntegrations.java:132`); `IntegrationTable.java:129` tem a variante com vencimento | não conferida                                                                                                                     |
| Corpo diferente        | `409`                                                                            | `409`                                                                                                                                                                                                                                                    | `409` (`IdempotentReplay`)                                                                                                        |

- **Igual:** o formato da chave, o `409`, o recibo na tabela do serviço com TTL.
- **Difere:** a validade (nos ADRs, a busca por idempotência junto de prazo só achou o 0048, 7 dias, para a entrada externa; o 0032 pede TTL sem prazo); o erro (cada núcleo tem o seu); a condição nas criações do `integration`, em que um recibo vencido que o TTL ainda não removeu barraria a gravação (as demais escritas de recibo dele não foram conferidas).
- **Achado para o pacote 2:** o hash do `process` não inclui o corpo. Nas duas rotas que o usam hoje o efeito disso **não foi conferido**; nas rotas novas dele, a lib resolve.
- O `packages/outbox` já tem o formato do item (`IdempotencyRecord`, com imagem opcional do resultado) e a ação transacional `TransactionActions.putIfAbsentOrExpired`. A lib nova **usa** esses dois, e não os repete.

### 1.2 Onde mora (D1)

Opções: (a) tudo em `packages/outbox`; (b) lib nova pura `packages/idempotency`, com o Dynamo continuando no `outbox`; (c) lib nova com puro e Dynamo juntos. **Escolhida: (b).** Por quê: o `access-core` não depende de nenhum projeto (`access/core/build.gradle`), e (a) e (c) levariam o SDK da AWS para o núcleo; o ADR 0032 quer a gravação no adaptador.

**Como nasce:** o `AGENTS.md` pede gerador do Nx para lib nova; **não conferido** se há gerador para lib Java (o devops confere; sem gerador, o líder decide). Registro: `settings.gradle` e o `build.gradle` de quem usa; `sonar-project.properties` e o `labeler.yml` já cobrem `packages/**`.

### 1.3 API

```java
// packages/idempotency (Java puro, sem AWS e sem Jakarta)
public record IdempotencyKey(String value) {}      // 1..128 ASCII visíveis
public final class RequestHash { static String of(String method, String path, byte[] body); }
public record Receipt(String requestHash, Object result) {
  public <T> T result(Class<T> type);
}
public record ReceiptScope(String owner, IdempotencyKey key) {}  // owner é composto pelo serviço
public interface Receipts { Uni<Receipt> find(ReceiptScope scope); }   // vencido = null
public final class Replay {                        // acha e compara o hash
  public static Uni<Receipt> find(Receipts r, ReceiptScope s, String hash);
}
public final class IdempotencyRefusal extends RuntimeException {
  public enum Code { INVALID_KEY, KEY_REUSED }
}
public record NewReceipt(ReceiptScope scope, String requestHash, Object result) {}
```

- `Uni` é do Mutiny, que os núcleos já usam.
- **Tradução do erro (D2):** o `ErrorMapper` de cada serviço mapeia a `IdempotencyRefusal`: `INVALID_KEY` vira `400 invalid_input`, `KEY_REUSED` vira `409 idempotency_key_reused` (ver a tabela de decisões).
- **Hash:** método, caminho e corpo cru, como o `board`. O caminho carrega o espaço e o alvo.

### 1.4 Tabela, validade e resposta repetida

- **Item** (tabela do `access`): `pk = RECEIPT#<pessoa>`, `sk = KEY#<chave>`. A chave vai na `sk` porque ela aceita `#`; o publicador reconhece a outbox pela chave de ordenação fixa e pela marca na partição (`OutboxItem.java:141-147`), que o recibo não tem. Nenhum prefixo de `AccessTable.java:45-88` começa com `RECEIPT#`.
- **Exclusão do espaço (pacote 1):** o recibo guarda imagem de dado do espaço e não é varrido; some pelo TTL em até 24 h (mais o atraso do TTL). Se a regra de exclusão exigir apagar antes, o recibo entra na limpeza (**não conferido** se o pacote 1 pede limpeza no `access`).
- **Escopo (D3):** no `access`, o `owner` é a pessoa, e não o espaço, porque há rotas sem espaço (`/people`, `/workspaces`, `/platform-admins`, `/me/...`). O espaço entra no hash pelo caminho: a mesma chave em outro espaço é `409`. No pacote 2, o adaptador do `process` compõe o `owner` com espaço e pessoa, e o item dele não muda de forma.
- **TTL:** `expiresAt`, que a tabela já usa (`envs/local/data/main.tf:65`).
- **Validade (D4):** 24 h (como `process` e `integration`); 30 dias (como `board`, `run` e `task`, que também recebem reentrega de fila). **Recomendada: 24 h**, parâmetro da lib; o `access` não grava por fila. Dúvida Q1.
- **O que a repetição devolve (D5):** a imagem guardada do resultado; ou o `resultId` e a releitura. **Escolhida: a imagem**: o ADR 0032 diz "recibo da resposta" e o critério da #325 pede "o primeiro resultado". Custo: nome e e-mail ficam no recibo por 24 h nas rotas de pessoa e convite. Rota sem corpo de resposta guarda só o hash e responde o mesmo status.
- **Mesmo corpo:** resposta original, sem executar. **Corpo diferente:** `409`, sem executar.
- **Duas tentativas ao mesmo tempo:** as duas não acham recibo e executam; a transação com `putIfAbsentOrExpired` deixa uma ganhar. A que perde tem dois caminhos:
  1. a condição do recibo foi recusada (`TransactionActions.refusedAt` no índice dele): relê o recibo e repete a resposta;
  2. a transação foi cancelada por `TransactionConflict`, sem a condição conferida (`TransactionActions.disputed`): relê o recibo; se já existe, repete a resposta; se não, `409 conflict` para tentar de novo (molde: `CommandRecords.settle` e `disputedOr`, do `board`, que devolve pré-condição falhada).

  Sem reserva "em andamento" (opção recusada: estado a mais para limpar).

### 1.5 No adaptador do `access`

- **Transação em toda escrita.** Hoje são uma escrita só e viram transação com o recibo: `DynamoRoles.java:39` e `:52`, `DynamoMemberships.java:85`, `DynamoWorkspaces.java:91`, `DynamoGroups.java:107` e as três `updateItem`/`putItem` de `DynamoPeople.java:133-167` que uma rota use. As que já são transação ganham uma ação (`DynamoWorkspaces.java:73` e `:103`, `DynamoGroups.java:69-97`, `DynamoMemberships.java:98`, `DynamoPeople.java:108`).
- **Cuidado:** hoje todo cancelamento é lido como versão velha (`AccessTable.refusingStaleTransaction`, linhas 130-143) ou identidade já ligada (`DynamoPeople.alreadyLinked`). A recusa do recibo é conferida **antes**.
- O `access` usa o cliente Enhanced. O recibo entra como um bean `ReceiptItem` próprio com a condição do `IdempotencyRecord`, ou a transação passa ao cliente de baixo nível. **Não conferido** qual dá menos mudança: o backend decide no passo 1.
- As portas do núcleo (`Workspaces`, `Roles`, `Groups`, `Memberships`, `People`) recebem um `NewReceipt` na escrita, como o `add(subscription, receipt)` do `integration`.
- **A leitura do recibo vem antes da busca do alvo, mas a resposta guardada só sai depois da permissão atual** (entradas 53 e 56 do relatório de decisões). As exclusões não guardam resposta: a repetição delas responde `204` direto, porque depois de um `DELETE /workspaces/{id}` o `resolveGrants` já não acharia o espaço. Repetição que refaz efeito no provedor exige a permissão atual; sem ela, `204` sem efeito.

### 1.5.1 Rotas com efeito no Cognito

| Rota                               | Ordem hoje                                                                                 | Onde o recibo entra                                                                                                                   |
| ---------------------------------- | ------------------------------------------------------------------------------------------ | ------------------------------------------------------------------------------------------------------------------------------------- |
| desativar (`DeactivatePerson`)     | grava `active=false` → desativa no Cognito → **encerra as sessões** → recusa se nada mudou | na transação da gravação; a **repetição com recibo refaz os dois passos do Cognito** antes de responder, se a pessoa continua inativa |
| reativar (`ReactivatePerson`)      | reativa no Cognito → grava `active=true`                                                   | na transação da gravação, que é o último passo                                                                                        |
| excluir espaço (`DeleteWorkspace`) | uma transação (espaço e evento na outbox)                                                  | nela                                                                                                                                  |

Na desativação, pôr o recibo sem refazer os efeitos **pioraria** o que há hoje: hoje a repetição sem chave roda de novo o Cognito e o encerramento (e só então responde `409`); com o recibo devolvido direto, uma queda depois da gravação deixaria as sessões abertas para sempre. Gravação que não muda nada não grava recibo.

### 1.6 Os outros serviços (fora do pacote)

`process` (pacote 2) passa a usar a lib e inclui o corpo no hash. `board`, `run`, `task` e `integration` trocariam a `IdempotencyKey` própria pela da lib e, o `integration`, a condição do recibo; nenhuma issue cobre isso (dúvida Q3).

## 2. Rotas do `access`

19 rotas de gravação no `openapi.yaml`. **18 levam a chave; 1 é dispensada.**

| Rota                                                                            | Chave                            | Repetição sem a chave (conferido só nas criações de pessoa, convite e espaço; o resto é o esperado, **não conferido**) |
| ------------------------------------------------------------------------------- | -------------------------------- | ---------------------------------------------------------------------------------------------------------------------- |
| `POST /people`                                                                  | sim                              | `409 identity_exists`                                                                                                  |
| `POST /people/{personId}/deactivation`, `.../reactivation`                      | sim                              | mesmo efeito                                                                                                           |
| `PUT` e `DELETE /platform-admins/{personId}`                                    | sim                              | mesmo efeito ou `404`                                                                                                  |
| `POST /workspaces`                                                              | sim                              | **segundo espaço**                                                                                                     |
| `PATCH` e `DELETE /workspaces/{id}`                                             | sim                              | mesmo efeito ou `404`                                                                                                  |
| `POST /workspaces/{id}/roles`                                                   | sim                              | **segundo papel** (ou conflito de nome, não conferido)                                                                 |
| `PUT` e `DELETE .../roles/{roleId}`                                             | sim                              | mesmo efeito ou `404`                                                                                                  |
| `POST .../groups`                                                               | sim                              | `409` de nome                                                                                                          |
| `PUT` e `DELETE .../groups/{groupId}`                                           | sim                              | mesmo efeito ou `404`                                                                                                  |
| `POST .../invitations`                                                          | sim                              | `409 already_member`                                                                                                   |
| `PUT .../members/{personId}`, `.../attributes`, `DELETE .../members/{personId}` | sim                              | mesmo efeito, conflito ou `404`                                                                                        |
| `POST .../directory-resolutions`                                                | **dispensada**: só resolve nomes |                                                                                                                        |

- **Lista de dispensa (D6):** a #325 dispensa o que "calcula ou confere". Opções: leitura literal (18 com chave); dispensar também `PUT` e `DELETE` por serem repetíveis. **Escolhida: literal**, como o `board`, que exige a chave nas 65 rotas de gravação.
- **No contrato:** `Idempotency-Key` como parâmetro de cabeçalho obrigatório nas 18; na dispensada, a extensão `x-idempotency-exempt: "<motivo>"`. A rota `GET /workspaces/{id}/status` do pacote 1 é leitura e não entra.
- Cabeçalho ausente: o mesmo status que o `board` devolve (**não conferido**; o backend copia).

### 2.1 Convite e criação de pessoa: queda no meio

`InvitePerson` faz três coisas: cria a conta no Cognito (`PersonProvisioning.provision`), registra a pessoa (`People.register`) e grava o vínculo (`Memberships.save`). O recibo é atômico só com a última.

| Queda                                  | Repetição hoje                                                                                                                                                                                                             | Correção                                                                                                                                                                                                                                                                       |
| -------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| depois do Cognito, antes do `register` | `findByEmail` não acha; `adminCreateUser` dá `UsernameExists` → `409` **até a pessoa fazer o primeiro login**, quando `IdentifyPerson.register` a registra pelo perfil do provedor e o convite passa a cair no `include()` | ao receber `IDENTITY_EXISTS`, ler a identidade pelo e-mail (porta nova em `IdentityAdministration`, sobre `AdminGetUser`), aceitar só com `email_verified` e registrar; a corrida com o primeiro login é resolvida pelo `register` condicional, que devolve a pessoa já ligada |
| depois do `register`, antes do vínculo | `InvitePerson.include` grava `newMember` em vez de `invitedMember`: o vínculo nasce sem a marca de convite pendente                                                                                                        | no `include()`, pessoa com `awaitingFirstLogin` recebe `invitedMember`                                                                                                                                                                                                         |
| depois do vínculo                      | recibo: devolve a primeira resposta                                                                                                                                                                                        |                                                                                                                                                                                                                                                                                |

- **É um defeito que já existe** sem a chave, e o teste do passo 4.1 o reproduz.
- O critério `awaitingFirstLogin` separa os casos: `PersonProvisioning.provision(profile, true)` só é usado no convite (`Person.invited`); a pessoa criada por `POST /people` nasce com `false`. A mudança também vale para quem foi convidado a um espaço, ainda não entrou e é convidado a outro: o segundo vínculo fica pendente até o primeiro login, que ativa todos (`IdentifyPerson.activateInvitations`).
- A pessoa registrada pelo primeiro login (e não pelo convite) tem `awaitingFirstLogin` falso e entra como membro ativo, que é o certo.
- A adoção vale para `CreatePerson` também (mesma `PersonProvisioning`).
- O e-mail do convite sai na criação da conta (`desiredDeliveryMediums EMAIL`), então a adoção não o repete.
- O pool só permite criação pelo administrador quando `self_signup_enabled` é falso (`modules/cognito/main.tf:39-40`); o valor do ambiente **não foi conferido**. Com autocadastro ligado, o `email_verified` exigido acima é a proteção.
- **Duas tentativas ao mesmo tempo no convite:** a segunda recebe `UsernameExists`, adota, o `register` condicional devolve a pessoa já ligada, e a transação do vínculo recusa pelo recibo.

### 2.2 BFF e painel

- **BFF: nada a mudar no repasse.** Ele já passa `Idempotency-Key` (`backoffice-bff/internal/relay/relay.go:69`), e a rota do `access` usa o mesmo `relayer` (`access_routes.go:46`). O `401` do serviço vira renovação e nova tentativa (`relay.go:101`): com a chave, essa repetição é segura.
- **Painel:** `HttpClient` já tem `idempotencyKey` (`UI/shared/api/http-client.ts:16-17` e `:119-120`). Faltam `UI/shared/api/access-api.ts`, `access-directory-api.ts`, `UI/app/(painel)/administracao/access-api-default.ts` (o frontend confere) e as telas em `UI/app/(painel)/administracao/{pessoas,espacos}`.
- **A mesma chave na nova tentativa:** a chave nasce quando a pessoa confirma a ação (diálogo aberto ou formulário enviado) e só é trocada depois de sucesso ou de mudança no conteúdo; erro e novo clique reusam (molde: `analysis-step-start-batch.ts:36-39`). **Proposta:** um hook `useIntentKey(conteúdo)` em `UI/shared/hooks`, para as telas não repetirem a regra.

## 3. A rota nova da #365

`PUT /me/recent-workspaces/{workspaceId}` (`desenho-espaco-ativo.md`) **leva a chave** (decisão do mantenedor, entrada 18 do relatório da GH-313). Cabe sem mudança na lib: o `owner` é a pessoa, a resposta é `204` (o recibo guarda só o hash) e o alvo entra no hash pelo caminho. É a 19ª rota com chave (a contagem da seção 2 é a do contrato de hoje). O backend deste pacote vem antes: a #365 parte depois do passo 2 da seção 7.

## 4. Erros do `access`

### 4.1 Tradução comum

Os cinco `AccessGrants` (`board`, `integration`, `process`, `run`, `task`) fazem `UnansweredQueries.askedAgain("access", …)` e trocam qualquer falha por `IllegalStateException`, que o `CommonErrorMapper` devolve como `500`.

**Onde mora (D7):** `packages/rest-errors`, que os cinco já usam: `AccessFailures.translated(Throwable)` produz `AccessRefused`, e o `CommonErrorMapper` ganha o `@ServerExceptionMapper` dela. **Não conferido** como cada serviço registra o `CommonErrorMapper`; o backend confere nos cinco.

| Resposta do `access` depois da repetição                                                                                        | Sai como | `code`                         |
| ------------------------------------------------------------------------------------------------------------------------------- | -------- | ------------------------------ |
| `401`                                                                                                                           | `401`    | `unauthenticated`              |
| `403` (`PERSON_INACTIVE`: `MeResource.me` → `IdentifyPerson.identify` → `Person.requireActive`; `access/…/ErrorMapper.java:31`) | `403`    | o `code` que o `access` mandou |
| `404` (`IDENTITY_NOT_FOUND`; **não conferido** se o `/me` chega a ele: identidade nova é registrada pelo próprio `/me`)         | `403`    | `forbidden`                    |
| `502`, `503`, `504`, `500`, conexão recusada, prazo estourado, corpo ilegível                                                   | `503`    | `access_unavailable`           |

`access_unavailable` é novo, para não se confundir com o `identity_unavailable` do provedor de identidade. O corpo segue `{"error":{"code","message","requestId"}}`. A repetição da #332 (`UnansweredQueries.isUnanswered`) não muda.

### 4.2 Consumidores de fila

Nenhum consumidor nem o `run/worker` usa `AccessGrants`: o `board/consumer` injeta um `Grants` que recusa pessoa (`config/UseCases.java:179`, `noPersonGrants`). Quem consulta o `access` sem pessoa:

- **`run/worker`** (`EngineActivities.resolveCandidates`): a atividade tem no máximo **5 tentativas** (`RunActivityCalls.java:71-76`) e, esgotadas, o workflow segue com a lista vazia (`:253-264`), que vira "candidatos não resolvidos". Ou seja, `access` fora por mais que as tentativas **não** é repetido até voltar. A duração das 5 tentativas **não foi conferida**.
- **Consumidores do pacote 1** (situação do espaço): sem resposta, a fila repete.

O critério da #326 ("consumidor de fila repete quando o `access` está fora") já vale para os segundos; o caso do `run/worker` é a Q5.

### 4.3 O pedido em voo durante a saída

- O que se sabe: o `500` nunca foi reproduzido (`GH-78-relatorio-de-decisoes.md`, 22/12/2026); os serviços validam o JWT por JWKS (`board/…/application.properties:46-53`), sem perguntar ao Cognito se o token foi revogado. Depois do logout, um pedido já repassado tende a passar; **o mecanismo do `500` não foi determinado por leitura**.
- Passo 4.1: o qa reproduz no Floci ou em teste (o `access` falhando no meio). Se não reproduzir o caso do logout, registra na issue com a prova, e a tradução da 4.1 cobre o `500` por qualquer falha.
- **Voltar ao login:** hoje o `401` só troca o texto (`UI/shared/api/panel-api.ts:62-75`). O `panel-api.ts` não é hook e não alcança o `recheck`. **Proposta:** `withSessionExpiry` (e o `access-api.ts`) emite um evento de sessão expirada, e o `useBffSession` o escuta e chama `recheck`, que já leva ao `/entrar` quem está sem sessão (`UI/shared/hooks/use-bff-session.ts:113-121` e `:148-154`).

### 4.4 Texto na tela

| Caso                     | Texto                                                                          |
| ------------------------ | ------------------------------------------------------------------------------ |
| `401`                    | o de sessão expirada (`SESSION_EXPIRED_MESSAGE`) e volta ao `/entrar`          |
| `403`                    | a mensagem do servidor, como hoje                                              |
| `503 access_unavailable` | "Não foi possível conferir suas permissões agora. Tente de novo em instantes." |

O texto do `503` mora num ponto só (o envoltório do `panel-api.ts`), e não nos vários `*-errors.ts`; o frontend confere se algum deles sobrescreve a mensagem por status.

## 5. Checagem da esteira

- **Arquivo:** `tools/ai/check-idempotency.mjs` e `.spec.mjs`, no padrão do `check-floci-only`: no `lint` do `package.json` e no job `Format` do `ci.yml`.
- Lê os `apps/backend/<svc>/openapi/openapi.yaml` como YAML e, em cada `post`, `put`, `patch` e `delete`, exige o **parâmetro** `Idempotency-Key` (`in: header`, `required: true`), direto ou por `$ref`, ou a extensão `x-idempotency-exempt` com motivo. Descrição que cita o nome não conta.
- **Quem ainda não cumpre (D8).** Opções: reprovar já; lista `PENDING` por **rota** com motivo, em que a entrada que passou a cumprir também reprova. **Escolhida: a lista.** Contagem por busca de texto (o implementador refaz pela regra acima): `process` 16, `run` 3, `task` 1, BFF 5 (4 de `/auth` e `/v1/client-events`), `board` 0, `integration` 0. O `process` sai da lista no pacote 2; `run` e `task` (cálculo, planos e cancelamento de lote) precisam de decisão (Q3).
- **BFF:** as 5 rotas são de login, senha e telemetria do navegador, e não gravam registro de domínio. **Proposta:** fora da checagem (Q4).

## 6. Observabilidade

| Sinal                                                                                             | Onde                                                                                                                                                                                     | Campos                              |
| ------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ----------------------------------- |
| `Access unavailable service=<quem chama> reason=<status_NNN ou exceção>` WARN, uma vez por pedido | `AccessFailures`                                                                                                                                                                         | motivo, `requestId`                 |
| Medida `AccessUnavailable`                                                                        | interface `AccessFailureCounter` em `rest-errors`, no molde do `RefusalCounter` (o `rest-errors` não depende do `outbox`); cada serviço implementa com a constante nova em `MetricLines` | `Service`, `Application`            |
| `403` e `401`                                                                                     | `RequestRefusals`, já existente (`MetricLines.java:103`)                                                                                                                                 |                                     |
| `Request replayed operation=…` INFO e medida `ReplayedRequests`                                   | adaptador de entrada do `access`                                                                                                                                                         | operação; sem a chave e sem o corpo |
| `idempotency_key_reused`                                                                          | `RequestRefusals` (`409`)                                                                                                                                                                |                                     |
| Alerta `access-indisponivel`                                                                      | `observability-stack/config/grafana-alerts.yaml`, LogQL sobre a linha WARN                                                                                                               |                                     |

O alerta `access-instancia-fora` já existe e só vê a falta de instância; o novo vê o que os chamadores sentem (prazo, `5xx`, rede). Cada sinal tem teste, no padrão do vizinho.

## 7. Divisão do trabalho

### Ordem

```text
0  devops : packages/idempotency (projeto Gradle e Nx), settings.gradle
1  backend: lib e portas (assinaturas)        | qa: testes que falham (criação repetida, convite com queda, saída em voo)
2  backend: access (adaptadores, rotas, contrato)
3  backend: AccessGrants dos cinco + rest-errors
4  frontend: chave e erros no painel          | devops: checagem, smokes, alerta
5  arquiteto: ADRs, guias, rule de erros
```

| Passo | Papel     | Arquivos (exclusivos)                                                                                                                                                                                                                        | Validação (orquestrador)               |
| ----- | --------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------- |
| 0     | devops    | `packages/idempotency/{build.gradle,project.json,gradle.lockfile}`, `settings.gradle`, `access{,/core}/build.gradle`                                                                                                                         | `:idempotency:testClasses`             |
| 1     | backend   | `packages/idempotency/src/main`; `ACC-core/domain/port/out` e `application/service`                                                                                                                                                          | `testClasses`                          |
| 1     | qa        | `access{,/core}/src/test`, `packages/idempotency/src/test`                                                                                                                                                                                   | testes falham na asserção              |
| 2     | backend   | `ACC`, `access/openapi`, `access/src/main/resources`                                                                                                                                                                                         | `:access-core:test`, `:access:test`    |
| 3     | backend   | `packages/rest-errors/src/main`, `packages/outbox/…/MetricLines.java`; `AccessGrants`, `ErrorMapper`, `config/` e `openapi.yaml` de `board`, `integration`, `process`, `run`, `task`                                                         | testes dos tocados                     |
| 3     | qa        | `packages/rest-errors/src/test`, testes dos cinco                                                                                                                                                                                            | idem                                   |
| 4     | frontend  | `UI/shared/api/{access-api,access-directory-api,panel-api}.ts` e os `*-errors.ts` que sobrescrevem o `503`, `UI/shared/hooks`, `UI/core/session`, `UI/app/(painel)/administracao`, `apps/frontend/backoffice-e2e/src/support/access-service` | testes afetados, `typecheck`           |
| 4     | devops    | `tools/ai/check-idempotency.{mjs,spec.mjs}`, `package.json`, `ci.yml`, `apps/backend/*/scripts/*.sh`, `grafana-alerts.yaml`                                                                                                                  | um arquivo do Vitest, `terraform test` |
| 5     | arquiteto | ADR 0032 (lib, `access`, validade), ADR 0033 (`503`), rule `services-errors`, guia da API                                                                                                                                                    | `check-instructions`                   |

**Chamadores que a chave obrigatória quebra** (todos na divisão): `access/scripts/smoke-local.sh` (dezenas de chamadas) e `smoke-workspace-deletion.sh`; os `smoke*.sh` de `backoffice-bff`, `board`, `integration`, `process`, `run` e `task` onde gravam no `access`; o `access` simulado do e2e; o painel. A conta de administração do ambiente local **não foi conferida** quanto a passar por rota do `access` (o smoke do BFF usa o Cognito direto, linha 217): o devops confirma.

**Implantação:** painel, BFF e `access` sobem juntos; `access` novo com painel antigo recusa toda gravação.

### Cruzamento com o pacote 1 (entra antes)

| Onde                                                                       | Pacote 1                                                 | Este pacote              |
| -------------------------------------------------------------------------- | -------------------------------------------------------- | ------------------------ |
| `access/openapi` e `access_directory_test.go`                              | rota `GET /workspaces/{id}/status` e a exclusão no teste | parâmetro nas 18 rotas   |
| `ACC` (`application.properties`, config)                                   | `client-ids`, `status-scope`                             | recibos e mapper         |
| `packages/machine-client`                                                  | `WorkspaceStatusClient`                                  | não toca                 |
| `packages/rest-errors`                                                     | só usa o `UnansweredQueries`                             | `AccessFailures`         |
| `AccessGrants`                                                             | não toca                                                 | os cinco                 |
| `MetricLines.java`, `observability-stack/config`, `ci.yml`, `package.json` | medida, coletor, checagem                                | medida, alerta, checagem |
| `envs/local/observability`                                                 | inputs do teste                                          | não toca                 |

Este pacote parte da `main` já com o pacote 1; a #332 também toca `observability-stack/config`.

## Decisões (formato do relatório)

| Id  | Questão e opções                                                                                         | Escolhida | Por quê                                                                     | Fonte                         |
| --- | -------------------------------------------------------------------------------------------------------- | --------- | --------------------------------------------------------------------------- | ----------------------------- |
| D2  | erro da lib: (a) uma recusa da lib, traduzida no `ErrorMapper`; (b) fábrica de erro injetada por serviço | a         | menos uma peça; a tradução já é do entrypoint                               | rule `services-errors`        |
| D3  | escopo do recibo: (a) pessoa; (b) espaço e pessoa, com um valor fixo nas rotas sem espaço                | a         | o caminho já leva o espaço ao hash                                          | `access/openapi/openapi.yaml` |
| D5  | resposta repetida: (a) imagem guardada; (b) `resultId` e releitura                                       | a         | "recibo da resposta" e "o primeiro resultado"; custo: dado pessoal por 24 h | ADR 0032:23; #325             |
| D7  | tradução dos erros: (a) `rest-errors`; (b) cópia em cada `AccessGrants`                                  | a         | os cinco já usam a lib; a #326 pede lib comum                               | #326                          |
| D9  | desativação repetida: (a) devolver o recibo; (b) refazer os efeitos do Cognito e devolver o recibo       | b         | (a) deixaria sessão aberta depois de queda                                  | `DeactivatePerson`            |

D1, D4, D6 e D8 estão no texto, com as opções.

## 8. Dúvidas que só o mantenedor resolve

**Q1. Validade do recibo do `access`.** 1) 24 h, como `process` e `integration` **(recomendada)**; 2) 30 dias, como `board`, `run` e `task`, ao custo de guardar nome e e-mail por mais tempo.

**Q2. Conta criada no Cognito e não registrada.** 1) adotar pelo e-mail confirmado, na própria repetição **(recomendada)**; 2) deixar o `409` e resolver à mão no provedor.

**Q3. Quem migra `board`, `run`, `task` e `integration` para a lib e fecha as 4 rotas de `run` e `task`?** 1) issue nova, depois do pacote 2; a checagem as mantém em `PENDING` **(recomendada)**; 2) entrar neste pacote.

**Q4. A checagem cobre o BFF?** 1) não: são rotas de login, senha e telemetria do navegador **(recomendada)**; 2) sim, com as 5 marcadas como dispensadas no contrato.

**Q5. O `run/worker` com o `access` fora.** Hoje desiste depois de 5 tentativas e segue sem candidatos. 1) distinguir a indisponibilidade e repetir sem limite de tentativas só para ela, mantendo as 5 para o resto **(recomendada: cumpre o critério da #326; a etapa espera em vez de abrir sem candidatos)**; 2) manter as 5 tentativas e registrar que a #326 vale só para consumidores de fila (redução de escopo).
