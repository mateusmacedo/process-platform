# Retorno do qa: achados do Sonar nos testes do PR #368

Os 97 achados de teste da `pedidos/sonar-368-lista.md` foram corrigidos na causa: 75 `S2699`, 10 `S5778`, 4 `S1130`, 2 `S1172`, 2 `S1612` e 1 de cada: `S2925`, `S6204`, `S3415` e `S5906`. Nada foi marcado nem suprimido.

## Validação

- **Vitest**: um arquivo por vez, pelo `heavy-run`, com o `vitest` da raiz. Os 9 specs passaram, 90 testes no total: 13, 5, 13, 18, 5, 11, 10, 3 e 12.
- **Biome**: `biome check --write` nos 11 arquivos do painel, sem erro.
- **Não rodado**: compilação e testes Java, `spotlessApply` (formatei à mão e conferi que nenhuma linha adicionada passa de 80 colunas), `typecheck` do painel e a análise do Sonar.
- **Sabotagens**: descritas abaixo por raciocínio; **nenhuma foi exercitada**, porque pedem mudar código de produção.

## O que rodar

- Gradle: `:access-core:test`, `:access:test`, `:board:test`, `:integration:test`, `:process:test`, `:run:test`, o projeto do `run/worker`, `:task:test` e o do `packages/idempotency`, mais o `spotlessApply` deles.
- Atenção especial (mudaram o fake `InMemoryGroups`): `UpdateGroupTest`, `CreateGroupTest`, `DeleteGroupTest`, `MemberCommandReplayTest`, `RevokedPermissionReplayTest`, os testes de `resource` do `access` e o `PermissionMatrixTest`.
- `FailingAccessServer`: o `AccessFailureRoutesTest` do `task`, caso `slow, 1`.
- `nx affected -t typecheck` (ou o `typecheck` do `backoffice`).

## S2699: o que mudou e com que sabotagem cada arquivo falha

No painel, o auxiliar passou a devolver o que observou e cada `it` afirma no próprio corpo.

| Auxiliar antigo                | Novo                  | Afirmação no teste             |
| ------------------------------ | --------------------- | ------------------------------ |
| `expectAsksOnceFilled`         | `askingAroundFilling` | `toEqual(ASKS_ONLY_AFTER)`     |
| `expectAsksOnceClicked`        | `askingAroundClick`   | `toEqual(ASKS_ONLY_AFTER)`     |
| `expectAsksOnceChosen` (local) | `askingAroundChoice`  | `toEqual(ASKS_ONLY_AFTER)`     |
| `expectSameKeyOnRetry`         | `keysSentByRetry`     | `toEqual([SOME_KEY, keys[0]])` |

| Arquivo                                                                                                                                                                                          | Sabotagem que o derruba                                                                                                                                     |
| ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ | ----------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `administracao/espacos/intent-keys.spec.tsx` e `pessoas/intent-keys.spec.tsx`                                                                                                                    | a gravação sai sem `Idempotency-Key` (`SOME_KEY` não aceita `null` nem vazio) ou a nova tentativa gera outra chave                                          |
| `administracao/leaving-forms.spec.tsx`, `quadro/leaving-forms.spec.tsx`, `processos/leaving-forms.spec.tsx`, `processos/leaving-forms-pieces.spec.tsx` e `shared/process/leaving-forms.spec.tsx` | o formulário não se inscreve no `useFormGuard` (`after` falso) ou pede confirmação mesmo limpo (`before` verdadeiro)                                        |
| `processos/execucao/ad-hoc-activities.spec.tsx`                                                                                                                                                  | o mesmo, no rascunho da atividade avulsa                                                                                                                    |
| `MemberCommandReplayTest`, `RevokedPermissionReplayTest`, `SaveRecentWorkspaceTest` e `WorkspaceCommandReplayTest`                                                                               | o caso de uso não responde pelo recibo na repetição: `answered` falha se vier erro, e `assertTrue(repeated.replayed())` falha se o comando executar de novo |

## Decisões

1. **Kits de teste fora da lista** (`core/session/leaving-test-kit.ts` e `administracao/wire-access-test-kit.ts`). Opções: (a) mudá-los e os consumidores; (b) manter os auxiliares e acrescentar uma afirmação redundante em cada `it`. Escolhida: (a). Porquê: o pedido manda o auxiliar devolver o observado; (b) seria afirmação que nunca falha. Todos os consumidores são arquivos deste pedido.
2. **Afirmação da chave.** Opções: (a) `expect(first).toBeTruthy()` e `expect(second).toBe(first)` em cada um dos 18 testes; (b) um `toEqual([SOME_KEY, keys[0]])`. Escolhida: (b). Porquê: derruba com as duas sabotagens em uma linha; só a igualdade passaria com `null === null`.
3. **`replayed(...)` no Java.** Opções: (a) mudar o `replayed` do `KeyedLegalWorkspace`; (b) nos 10 testes acusados, `answered(...)` e `assertTrue(...replayed())`. Escolhida: (b). Porquê: o arquivo não está na lista e os outros chamadores continuam com a mesma checagem.
4. **`S1172` nos dois `InMemoryGroups`.** O `DynamoGroups.replace` (linhas 83-96) usa `read` para saber se o nome mudou: só então reserva o novo e libera o antigo. Opções: (a) o fake fazer o mesmo (só confere nome livre quando renomeia); (b) conferir outra coisa com `read`, como a versão. Escolhida: (a). Porquê: é o uso do real. A versão continua conferida nos dois caminhos.
5. **`S2925` no `FailingAccessServer`.** Opções: (a) trava (`CountDownLatch`) solta no fechamento; (b) o handler retornar sem responder nem fechar a troca, sem trava. Escolhida: (a), como o pedido diz. O servidor não tinha fechamento, então ele entrou como gancho de desligamento da JVM (`close` solta a trava e para o servidor). A (b) é menor, se preferir; não conferi o comportamento dela no `HttpServer` do JDK.
6. **`S3415` no `ReplayTest`.** O Sonar toma a constante `DEFAULT_LIFETIME` pelo valor esperado. Opções: (a) inverter os argumentos, o que poria o valor real no lugar do esperado; (b) comparar `toHours()`, que trunca; (c) comparar o texto `PT24H`, exato. Escolhida: (c).
7. **`S5778`.** Em cada caso, o que não lança a exceção esperada saiu do lambda (o `Uni` é montado antes; os caminhos conferidos são preguiçosos: `KeyedCommand.answer`, `InMemoryReceipts.commit` e `DynamoReceipts.save`). No `InvitePersonTest`, o `NullPointerException` é ansioso, e só o `fresh()` saiu.
8. **Biome no painel.** Rodei o binário direto, só nos meus arquivos, sem `nx`: é validação leve pela rule `agent-orchestration`.

## Arquivos alterados

- `apps/frontend/backoffice/src`: `app/(painel)/administracao/{wire-access-test-kit.ts,leaving-forms.spec.tsx}`, `administracao/espacos/intent-keys.spec.tsx`, `administracao/pessoas/intent-keys.spec.tsx`, `quadro/leaving-forms.spec.tsx`, `processos/{leaving-forms.spec.tsx,leaving-forms-pieces.spec.tsx,execucao/ad-hoc-activities.spec.tsx}`, `core/session/{leaving-test-kit.ts,panel-address.spec.ts}` e `shared/process/leaving-forms.spec.tsx`.
- `apps/backend/access/core/src/test`: `InMemoryGroups`, `InvitePersonTest`, `MemberCommandReplayTest`, `RevokedPermissionReplayTest`, `SaveRecentWorkspaceTest` e `WorkspaceCommandReplayTest`.
- `apps/backend/access/src/test`: `RecentWorkspacesResourceTest`, `DynamoReceiptWritesTest`, `DynamoReceiptsTest`, `DynamoRecentWorkspacesTest` e `InMemoryGroups`.
- `AccessFailureRoutesTest` de `board`, `integration`, `process` e `run`.
- `apps/backend/run/worker/src/test`: `InterpreterWorkflowAccessOutageTest`.
- `apps/backend/task/src/test`: `FailingAccessServer`.
- `packages/idempotency/src/test`: `ReplayTest`.

As demais mudanças da worktree (produção, `use-board-address*` e outros testes do `run/worker`) são de outros papéis, e não mexi nelas.

## Depende de outro papel

Nada além das rodadas de Gradle e do `typecheck`, de quem orquestra.
