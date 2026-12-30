# Retorno do backend: a repetição respeita a permissão atual (acesso, passo 3)

Código escrito. **Nada foi compilado, formatado nem testado**: o Gradle é de quem orquestra.

## O que mudou

- **Um lugar só** (`KeyedCommand`): o antigo `run(stored, command)` deixou de existir.
  - `run(permission, stored, command)`: comando com resposta. A permissão é obrigatória e roda só quando há recibo, antes de ler o resultado guardado. Vale para a repetição e para a releitura da corrida perdida.
  - `runWithoutResponse(command)`: comando sem resposta. Não recebe leitor de recibo, e a repetição sai sempre com valor nulo.
- **Desativação**: a repetição só refaz os passos no provedor quando `actor.platformAdmin()`; para os demais, `204` sem efeito.
- **`Grants`**: portas públicas novas `requireWorkspaceManagement` e `requireRoleManagement`.

| Comando                                                                  | Permissão na repetição                            |
| ------------------------------------------------------------------------ | ------------------------------------------------- |
| renomear espaço                                                          | `workspace:manage` no espaço                      |
| criar e alterar agrupamento, atributos de membro                         | `workspace:manage` (`requireDirectoryManagement`) |
| criar e alterar papel                                                    | `roles:manage`                                    |
| atribuir e convidar membro                                               | `members:manage`                                  |
| criar espaço e criar pessoa                                              | administrar a plataforma                          |
| exclusões, remoção, desativação, reativação, dar e retirar administração | sem resposta: sai direto                          |

## Arquivos (todos em `apps/backend/access/core/src/main/java/dev/processplatform/access/core`)

- `domain/model/Grants.java`
- `application/service/`: `KeyedCommand`, `AssignMember`, `ChangeMemberAttributes`, `CreateGroup`, `CreatePerson`, `CreateRole`, `CreateWorkspace`, `DeactivatePerson`, `DeleteGroup`, `DeleteRole`, `DeleteWorkspace`, `GrantPlatformAdmin`, `InvitePerson`, `ReactivatePerson`, `RemoveMember`, `RenameWorkspace`, `RevokePlatformAdmin`, `UpdateGroup`, `UpdateRole`

`src/main` da aplicação e os testes não mudaram. Cópia anterior do núcleo: `/tmp/claude-backups/20261230_053728/core-main`.

## Decisões

### D1. O que é "a permissão" na repetição

- **Opções**: 1) só a porta do comando (a permissão que ele exige); ganha: a repetição não revalida contra o estado que a primeira tentativa já mudou; perde: não repete a regra "só concede o que tem". 2) as pré-condições inteiras do comando (`changedRole`, `requireAssignable`); perde: devolveria `404`, `400` ou `409` a quem ainda tem a permissão (o defeito que a entrada 51 corrigiu).
- **Escolhida**: 1.
- **Fonte**: entradas 51 e 53; `Grants.java` (`changedRole`, `requireAssignable`).

### D2. Como obrigar o caso de uso a dizer a permissão

- **Opções**: 1) duas entradas, uma com permissão obrigatória e outra sem leitor de recibo; ganha: não há como tirar dado do recibo sem declarar a permissão, e o compilador cobra; perde: `Replay.find` continua público na lib, e um caso de uso que o chame direto escapa. 2) um `run` só com a permissão opcional; perde: dá para esquecer.
- **Escolhida**: 1.

### D3. Sessão sem permissão na desativação repetida

- **Opções e escolha**: as da entrada 56 (opção 3). A condição é `actor.platformAdmin()`, em `DeactivatePerson.reapplied`. A "consequência aceita" (`403` para quem tira a própria permissão) não pediu código novo.

## Efeitos que quem orquestra deve saber

- Comando com resposta, repetido depois de o **espaço ser excluído**: quem administra a plataforma recebe `404`, e os demais `403`, no lugar da resposta guardada. Vem do `ResolveGrants`.
- Renomear repetido por quem ainda tem `workspace:manage`, mas perdeu outras permissões: o campo de permissões da resposta é o da primeira tentativa (`RenameWorkspace` guarda `grants.held()`). Vale o mesmo para a resposta de criar espaço.

## Para o qa (ainda sem teste)

1. **Entrada 56, sem teste vermelho**: `repeatsTheDeactivationToWhoNoLongerAdministersThePlatform` passa antes e depois, porque não olha o provedor. Falta: desativar com `ROOT`, limpar `identities.disabled` e `identities.signedOut`, repetir com `FORMER_ROOT` e exigir os dois vazios. Sabotagem: tirar `!actor.platformAdmin()` de `reapplied`.
2. O mesmo com `legal.receipts.missNext()`: o comando falha em `FORBIDDEN`, a releitura acha o recibo e nada é refeito.
3. Alvo apagado por outra pessoa, permissão mantida: alterar um papel, excluí-lo e repetir a alteração; a resposta guardada tem de sair (protege a D1).
4. `RevokedPermissionReplayTest` já cobre a corrida perdida só em criar papel e criar espaço; os demais comandos passam pelo mesmo caminho do `KeyedCommand`.

## Pendências

- **Observabilidade**: a repetição recusada sai como `403` comum (a linha do `ErrorMapper` não foi conferida). O passo pulado no provedor **não aparece em log**: a repetição conta como `Request replayed operation=deactivate_person`, igual à que refaz. Para mostrar, é preciso marcar o `Replayable` e registrar no `KeyedRequests` (`src/main`, fora do que o pedido liberou, que é a montagem), com teste do qa. Decisão sua.
- **Arquiteto**: `desenho-acesso.md` ainda diz que a leitura do recibo vem antes de tudo (entradas 53 e 56 o mudam).

## Rodar

```bash
~/.claude/bin/heavy-run './gradlew --no-daemon :access-core:spotlessApply'
~/.claude/bin/heavy-run './gradlew --no-daemon :access-core:test'
~/.claude/bin/heavy-run './gradlew --no-daemon :access:testClasses'
```

Esperado, por leitura do código: os 13 testes hoje vermelhos passam, os 5 das exclusões continuam verdes e o resto do `access-core` não muda.
