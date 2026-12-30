# Retorno: backend, passo 1 do pacote do acesso (lib da chave e portas)

Worktree `GH-326`. **Nada foi compilado, formatado nem testado.** Sem commit, container ou subagente.

## Decisão em aberto: dado pessoal na imagem do recibo

O pedido diz que o recibo não guarda dado pessoal além do que a resposta já devolve. `NewReceipt.result` leva o tipo do núcleo, e `WorkspaceMember.groups` é `List<DirectoryGroup>`, com os ids de **todos** os membros de cada grupo; a resposta de membro leva só a referência do grupo (`adapters/in/rest/MemberResponse.java:18-20`).

- (a) **Recomendada:** o caso de uso monta a imagem com o mesmo tipo `T` e os grupos sem membros. Não muda o contrato, e o adaptador de persistência não precisa conhecer a resposta REST. O qa pode afirmar que a imagem não traz os outros membros.
- (b) o adaptador de persistência filtra campo a campo ao serializar: passa a depender do formato REST.
- (c) guardar ids e reler o recurso: contraria a D5 (imagem guardada).

## Assinaturas (o que o qa usa)

Lib `packages/idempotency`, pacote `dev.processplatform.idempotency`, como na seção 1.3 do desenho:

```java
record IdempotencyKey(String value)
final class RequestHash { static String of(String method, String path, byte[] body) }
record Receipt(String requestHash, Object result) { <T> T result(Class<T> type) }
record ReceiptScope(String owner, IdempotencyKey key)
record NewReceipt(ReceiptScope scope, String requestHash, Object result)
interface Receipts { Duration DEFAULT_LIFETIME /* 24 h */; Uni<Receipt> find(ReceiptScope scope) }
final class Replay { static Uni<Receipt> find(Receipts r, ReceiptScope s, String requestHash) }
final class IdempotencyRefusal extends RuntimeException {
  enum Code { INVALID_KEY, KEY_REUSED }
  IdempotencyRefusal(Code code, String message); Code code()
}
```

Núcleo do `access`:

```java
// domain/port/out
interface CommandReceipts extends Receipts { Uni<Void> save(NewReceipt receipt) }
final class ReceiptContended extends RuntimeException { ReceiptContended(Throwable cause) }
// sobrecargas default, com NewReceipt no último parâmetro:
Workspaces.create, save, delete
Roles.save, delete
Groups.add, replace, delete
Memberships.save, remove
People.register, changeActive
// porta da adoção da conta
IdentityAdministration: Uni<ProviderAccount> findByEmail(String email)
  record ProviderAccount(ExternalIdentity identity, boolean emailVerified)
// application/service
record CommandKey(IdempotencyKey key, String requestHash)
record Replayable<T>(T value, boolean replayed)
```

Nos 18 casos de uso das rotas com chave: um construtor a mais, com `Receipts` no último parâmetro (`CommandReceipts` em `GrantPlatformAdmin` e `RevokePlatformAdmin`), e um `execute` a mais, com `CommandKey` no último parâmetro, que devolve `Uni<Replayable<T>>`.

| Caso de uso                                                                                                          | `T`                              |
| -------------------------------------------------------------------------------------------------------------------- | -------------------------------- |
| `CreateWorkspace`, `RenameWorkspace`                                                                                 | `WorkspaceAccess`                |
| `CreatePerson`                                                                                                       | `Person`                         |
| `CreateRole`, `UpdateRole`                                                                                           | `Role`                           |
| `CreateGroup`, `UpdateGroup`, `DeleteGroup`                                                                          | `DirectoryGroup`                 |
| `InvitePerson`, `AssignMember`                                                                                       | `WorkspaceMember`                |
| `ChangeMemberAttributes`                                                                                             | `ChangeMemberAttributes.Changed` |
| `RemoveMember`                                                                                                       | `List<DirectoryGroup>`           |
| `DeleteWorkspace`, `DeactivatePerson`, `ReactivatePerson`, `GrantPlatformAdmin`, `RevokePlatformAdmin`, `DeleteRole` | `Void`                           |

Os construtores e os `execute` antigos continuam iguais, então `UseCases`, recursos, adaptadores e fakes atuais não precisam mudar (**não compilado**). Por busca no `access`: nenhuma referência de método fica ambígua com as sobrecargas, o adaptador do provedor e os testes não têm `findByEmail` de identidade, e ninguém implementa ainda `Receipts`.

**Chave inválida:** o desenho dá o formato (1 a 128 ASCII visíveis) e não o ponto. Escolhida: o construtor de `IdempotencyKey` lança `IdempotencyRefusal(INVALID_KEY, …)` (a alternativa era validar na entrada, repetindo a regra por serviço). Teste esperado: `assertThrows(IdempotencyRefusal.class, () -> new IdempotencyKey(""))`, que hoje falha na asserção.

## O que cada corpo mínimo devolve hoje

| Corpo                                | Devolve                                       |
| ------------------------------------ | --------------------------------------------- |
| `IdempotencyKey`                     | aceita qualquer texto, sem validar            |
| `RequestHash.of`                     | `""`                                          |
| `Receipt.result(type)`               | `null`                                        |
| `Replay.find`                        | item `null` (nunca acha recibo, nunca recusa) |
| `default` das portas                 | chama a forma antiga e ignora o recibo        |
| `IdentityAdministration.findByEmail` | item `null`                                   |
| construtores novos                   | exigem o `Receipts` e o descartam             |
| `execute` novo                       | executa o antigo e devolve `replayed = false` |

`records`, `IdempotencyRefusal` e `ReceiptContended` só carregam dados. `Receipts` e `CommandReceipts` são interfaces.

O teste da adoção da conta falha hoje pelo erro `identity_exists` (comportamento atual), e não numa asserção, a menos que o qa o afirme como resultado.

## O que o passo 2 precisa fazer (andaime deste passo)

- Tirar o `default` das 12 sobrecargas de gravação e do `findByEmail`: com ele, um adaptador que esqueça uma delas descarta o recibo em silêncio. Os fakes do qa precisam implementar todas.
- Guardar o `Receipts` nos casos de uso e passar o `CommandKey` até a gravação. Enquanto isso, há dois `execute` públicos por caso de uso, contra a regra da `services-java`. O antigo sai quando os recursos usarem só o novo (mexe em teste existente: decisão de quem orquestra).
- `PersonProvisioning` levar o recibo até o `People.register`. Se o `register` devolver outra pessoa (identidade já ligada), o recibo não pode ser gravado.
- `ErrorMapper`: `IdempotencyRefusal` e `ReceiptContended`.

## Os quatro cenários (contrato; o comportamento ainda não existe)

1. **Dois pedidos simultâneos com a mesma chave.** Os dois não acham recibo e executam. A transação com "ausente ou vencido" deixa um gravar. O outro recebe `ReceiptContended` da porta (condição recusada ou `TransactionConflict`), o caso de uso relê: com recibo, repete a resposta (`replayed = true`); sem recibo, deixa a falha seguir, que vira `409 conflict` ("ainda em andamento"). Não há reserva.
   - **Lacuna do desenho:** a perdedora pode falhar antes da gravação, numa regra que já vê o efeito da ganhadora (`404` depois de excluir, `already_member`, `group_name_taken`, versão velha). Opções: (a) reler o recibo em qualquer falha do comando antes de responder o erro; (b) deixar o erro de domínio. **Recomendada: (a)**, no passo 2. O qa pode cobrir.
2. **Mesma chave, corpo diferente** (ou outra rota ou espaço, porque o caminho entra no hash): `KEY_REUSED`, `409 idempotency_key_reused`, sem executar. Na corrida, a perdedora relê e recusa, mas numa rota com Cognito o efeito dela já pode ter acontecido.
3. **Queda entre o efeito no Cognito e o recibo:**
   - convite e `POST /people`: a repetição recebe `identity_exists`, adota a conta pelo e-mail confirmado (`findByEmail`), registra e grava o recibo;
   - desativação: o recibo é gravado antes do Cognito; a repetição acha o recibo e refaz desativar e encerrar sessões (D9);
   - reativação: o Cognito vem antes; a repetição o refaz (idempotente) e grava;
   - conceder e retirar administração: o efeito é só no Cognito e é idempotente; a repetição o refaz e grava o recibo.
4. **Recibo vencido:** `find` devolve `null` e a gravação sobrescreve (`putIfAbsentOrExpired`); o pedido é tratado como novo. O adaptador precisa conferir `expiresAt` na leitura, porque o TTL apaga com atraso.

## Recibo: campos e prazo

- `pk = RECEIPT#<pessoa que pede>`, `sk = KEY#<chave>`, `requestHash`, imagem do resultado, `expiresAt`. Prazo: **24 h** (`Receipts.DEFAULT_LIFETIME`; a Q1 segue aberta).
- Dado pessoal: nome e e-mail em `POST /people`, no convite, no `PUT` de membro e no de atributos (com os valores dos atributos). Grupos levam ids de pessoas. Rota sem corpo de resposta guarda só o hash. O desenho (D5) cita só pessoa e convite: as rotas de membro também devolvem nome e e-mail.
- **Atenção no passo 2:** o tipo do núcleo tem mais que a resposta. `WorkspaceMember.groups` é `List<DirectoryGroup>`, com os ids de **todos** os membros de cada grupo, e `MemberResponse` leva só a referência do grupo. Recomendada: o adaptador grava apenas os campos que a resposta usa, para o recibo não guardar além dela.
- **Versão na imagem:** quem monta o `NewReceipt` é o caso de uso, com o resultado já na versão nova (`savedAs(version + 1)`, o mesmo cálculo dos adaptadores, por exemplo `DynamoMemberships.java:86`).

## Log e medida

Nada é registrado neste passo: o núcleo é puro e os três desfechos aparecem para o adaptador de entrada assim:

| Desfecho                   | Sinal no contrato                 | A escrever no passo 2                                                                                 |
| -------------------------- | --------------------------------- | ----------------------------------------------------------------------------------------------------- |
| repetição reconhecida      | `Replayable.replayed()`           | INFO `Request replayed operation=…`, medida `ReplayedRequests`                                        |
| recusada (corpo diferente) | `IdempotencyRefusal` `KEY_REUSED` | `RequestRefusals` (`409`), já existente                                                               |
| ainda em andamento         | `ReceiptContended` que sobrou     | **proposta**, ausente da seção 6: INFO `Request in progress operation=…`, medida `RequestsInProgress` |

`DELETE` de membro e de grupo respondem `204` (`WorkspaceMembersResource.java:141`, `WorkspaceGroupsResource.java:130`), mas `RemoveMember` e `DeleteGroup` devolvem objetos que o recurso usa no log do diretório. Na repetição, o recibo não precisa guardá-los, `value` vem `null` e a entrada **não** repete as linhas do diretório.

Sem chave nem corpo nas linhas. As constantes de medida ficam em `packages/outbox/…/MetricLines.java`, que a seção 7 põe no passo 3: o passo 2 precisa dele.

## Moldes do repositório

| Peça nova                            | O que já existe                                                                                                                                                                                    | Diferença                                                                               |
| ------------------------------------ | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------- |
| `Replay.find`                        | `IdempotentReplay.find` do `process` (`process/core/…/application/service/IdempotentReplay.java:15`): item `null` com chave nova e recusa com impressão diferente                                  | mesmo formato, agora na lib                                                             |
| porta com recibo no último parâmetro | `WebhookSubscriptions.add(subscription, receipt)` do `integration` (`domain/port/out/WebhookSubscriptions.java:26`)                                                                                | igual                                                                                   |
| `ReceiptContended`                   | `CommandRecords.settle` e `disputedOr` do `board` (`packages/board-persistence/…/CommandRecords.java:206-224`): lá o adaptador relê na condição recusada e devolve pré-condição falhada na disputa | aqui o caso de uso relê, porque o adaptador não sabe montar o resultado de cada comando |
| `Replayable`                         | o `integration` sinaliza repetição pelo segredo `null` em `Created` (`CreateWebhook.java:40` e `:114`)                                                                                             | não há sinal genérico; é peça nova                                                      |
| `CommandKey`                         | `CommandContext` do `process` leva chave e impressão junto do ator                                                                                                                                 | aqui o ator já está no comando                                                          |

`CommandReceipts.save` não se chama `record` por ser identificador restrito do Java.

## Decisões

| Questão e opções                                                                                                                                       | Escolhida             | Por quê                                                                             | Fonte                                                  |
| ------------------------------------------------------------------------------------------------------------------------------------------------------ | --------------------- | ----------------------------------------------------------------------------------- | ------------------------------------------------------ |
| Portas: (a) trocar a assinatura; (b) sobrecarga `default`                                                                                              | b                     | (a) quebraria `Dynamo*` (passo 2) e fakes (qa), e o `testClasses` não compilaria    | pedido; desenho 7                                      |
| Como a entrada sabe que foi repetição: (a) `Replayable<T>`; (b) porta de observação; (c) envolver o `Receipts` na entrada                              | a                     | explícito e testável no núcleo; (b) e (c) escondem o desfecho                       | desenho 6; pedido                                      |
| Quem compõe o dono do recibo: (a) entrada; (b) o caso de uso, pela pessoa do `Actor` (entrada passa `CommandKey`)                                      | b                     | garante no núcleo que a pessoa só recebe recibo dela                                | desenho 1.4 (D3) e 1.5                                 |
| Administração da plataforma, sem gravação na tabela: (a) porta `CommandReceipts.save`; (b) dispensar o recibo; (c) item próprio em `Roles` ou `People` | a                     | o desenho exige a chave na rota e não diz onde o recibo é gravado; (b) reduz escopo | desenho 2; `GrantPlatformAdmin`, `RevokePlatformAdmin` |
| Disputa na gravação: (a) exceção `ReceiptContended`, e o caso de uso relê; (b) o adaptador relê e devolve o valor                                      | a                     | o adaptador não sabe montar o tipo de cada comando nem marcar `replayed`            | desenho 1.4                                            |
| "Em andamento": (a) reserva; (b) a perdedora sem recibo                                                                                                | b                     | o desenho recusou a reserva                                                         | desenho 1.4                                            |
| Prazo do recibo: (a) constante na lib; (b) campo em `NewReceipt`                                                                                       | a                     | mantém a API da 1.3; o adaptador calcula `expiresAt`                                | desenho 1.3 e 1.4 (D4)                                 |
| Adoção: `ProviderAccount` com (a) identidade e `emailVerified`; (b) também o perfil                                                                    | a                     | o perfil gravado é o do pedido                                                      | desenho 2.1                                            |
| Lib e `outbox`                                                                                                                                         | lib sem a dependência | decidido por quem orquestra                                                         | pedido                                                 |

## Arquivos

- Novos em `packages/idempotency/src/main/java/dev/processplatform/idempotency/`: `IdempotencyKey`, `RequestHash`, `Receipt`, `ReceiptScope`, `NewReceipt`, `Receipts`, `Replay`, `IdempotencyRefusal`.
- Novos em `access/core`: `domain/port/out/{CommandReceipts,ReceiptContended}`, `application/service/{CommandKey,Replayable}`.
- Alterados em `access/core`: `domain/port/out/{Workspaces,Roles,Groups,Memberships,People,IdentityAdministration}` e os 18 casos de uso.

## Não testado e a rodar por quem orquestra

1. `./gradlew --no-daemon :idempotency:resolveAndLockAll :access-core:resolveAndLockAll :access:resolveAndLockAll :access-consumer:resolveAndLockAll --write-locks` (do devops, ainda sem `gradle.lockfile` na lib).
2. `./gradlew --no-daemon :idempotency:spotlessApply :access-core:spotlessApply` (quebras de linha e ordem de import foram feitas à mão).
3. `./gradlew --no-daemon :idempotency:testClasses :access-core:testClasses :access:testClasses`.
4. Os testes atuais do `access` e do `access-core`, que devem seguir verdes.
