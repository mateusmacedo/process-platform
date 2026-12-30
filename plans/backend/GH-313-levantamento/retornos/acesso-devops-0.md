# Retorno: devops, passo 0 do pacote do acesso

Worktree `GH-326`. Nada de Gradle, `nx`, teste, container ou commit. **Nada foi compilado.**

## Atenção: existe gerador para lib Java

O desenho (1.2) dava o gerador como não conferido. Ele existe: `./tools/serverless:lib-java` (`tools/serverless/src/generators/lib-java/generator.ts:26-73`), e o `AGENTS.md` da raiz diz que lib nova nasce de gerador. **Não o rodei**: `nx` é de quem orquestra, a worktree não tem `node_modules` e, sem `--skipGradle`, ele roda o Gradle. Os arquivos foram escritos à mão pelo que os templates dele produzem, sem os `Greeter.java` e `GreeterTest.java`. Se preferir o gerador, é preciso desfazer antes o bloco do `settings.gradle` e a pasta, porque ele recusa projeto que já existe: `pnpm nx g ./tools/serverless:lib-java idempotency --skipGradle` (`tools/serverless/README.md:268`; o `--skipGradle` está na linha 201) e mandar os `Greeter*` para a lixeira.

## Arquivos

Novos, em `packages/idempotency/`:

- `project.json`: igual ao do `machine-client`, com as tags `type:lib`, `scope:shared`, `stack:java`.
- `build.gradle`: `api` do BOM do Quarkus e `api 'io.smallrye.reactive:mutiny'`.
- `README.md` e `.gitignore`: dos templates do gerador. Não estão na lista da seção 7 do desenho.
- `gradle.lockfile`: **não existe ainda** (abaixo).

Alterados:

- `settings.gradle`: bloco `include ':idempotency'` no fim.
- `apps/backend/access/core/build.gradle`: `api project(':idempotency')`.
- `apps/backend/access/build.gradle`: `implementation project(':idempotency')`.

## Lockfiles

```bash
# na raiz da worktree GH-326
~/.claude/bin/heavy-run './gradlew --no-daemon :idempotency:resolveAndLockAll :access-core:resolveAndLockAll :access:resolveAndLockAll :access-consumer:resolveAndLockAll --write-locks'
```

Esperado (**não conferido**): só nasce `packages/idempotency/gradle.lockfile`. Os de `access-core`, `access` e `access-consumer` não devem mudar, porque dependência de projeto não entra no lock e o `mutiny:3.3.0` já está no do `access-core` (linha 7). O `access-consumer` entra porque depende do `access-core` (`consumer/build.gradle:18`).

Depois: `:idempotency:testClasses` (sem `.java` ainda, sai como `NO-SOURCE`), `node tools/ai/check-legacy-name.mjs` e `pnpm format:check`.

## Decisões

| Questão e opções                                                                                     | Escolhida | Por quê                                                                                                                                                                                                                                       | Fonte                                                       |
| ---------------------------------------------------------------------------------------------------- | --------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------- |
| Criar a lib: (a) gerador pelo `nx`; (b) à mão, no padrão do vizinho e dos templates                  | b         | o pedido manda o padrão do vizinho; `nx` não é meu; o gerador criaria `.java`, que o pedido veda                                                                                                                                              | pedido; `regras-comuns.md`                                  |
| Dependências: (a) copiar as do `machine-client` (Quarkus); (b) só BOM e Mutiny, como o `access-core` | b         | o desenho pede Java puro, sem AWS e sem Jakarta, com `Uni` na API                                                                                                                                                                             | desenho 1.2 e 1.3; `access/core/build.gradle`               |
| Dependência da `outbox`: (a) declarar; (b) não declarar                                              | b         | a linha 30 do desenho diz que a lib "usa" `IdempotencyRecord` e `TransactionActions`, mas 1.2 (opção b) e 1.3 a querem sem AWS. Leio o uso como sendo do adaptador, que já depende da `outbox`. **Para o arquiteto ou o backend confirmarem** | desenho 1.1 (linha 30), 1.2, 1.3                            |
| `access-core`: `api` ou `implementation`                                                             | `api`     | as portas expõem `NewReceipt` ao adaptador                                                                                                                                                                                                    | desenho 1.5; mesmo padrão em `process/core/build.gradle:19` |
| `access`: (a) receber transitiva; (b) declarar                                                       | b         | o desenho lista o arquivo, e o repositório declara a lib mesmo vindo pelo núcleo                                                                                                                                                              | desenho 7; `process/build.gradle:42`                        |

## Conta de administração do ambiente local

**Não passa por rota do `access` que grava com chave.**

- O Terraform cria a conta direto no Cognito (`infra/terraform/envs/local/backoffice/admin.tf:9-20`) e a põe no grupo `platform-admins` (`admin.tf:22-26`).
- O smoke do env que o `dev` roda não grava no `access`: faz um `POST /auth/sign-in` vazio no BFF (`envs/local/backoffice/scripts/smoke.sh:61`) e espera `401` em `GET /access/me` (linha 58).
- O registro da pessoa no `access` acontece no primeiro `GET /me` (`MeResource.java:41-49` → `Caller.java:48-50`; `IdentifyPerson.java:55-67`). É uma leitura que grava (registro e perfil), fora das rotas de gravação do contrato: não leva chave.

## Smokes que gravam no `access` (entrada do passo 4)

Linha do começo do comando. Todos precisam de `Idempotency-Key`; chave nova a cada intenção, e a mesma só onde o roteiro quiser provar a repetição.

`apps/backend/access/scripts/smoke-local.sh` (39): 178 (`PATCH` em `curl` direto, 5 em paralelo, uma chave para cada), 295, 298, 317, 323, 324, 333, 336, 341, 351, 353, 356, 360, 363, 366, 369, 371, 377, 396, 400, 405, 408, 415, 430, 431, 440, 441, 446, 450, 453, 456, 460, 462, 468, 471, 472, 479, 481, 482.

Atenção no passo 4: há pares que repetem o pedido de propósito e esperam erro ou efeito (por exemplo 396 e 400, 430 e 431, 440 e 441, 479 e 481). Com a **mesma** chave, a repetição devolve a primeira resposta e o teste passa a falhar; eles pedem chaves diferentes.

| Roteiro                                      | Linhas                                                              |
| -------------------------------------------- | ------------------------------------------------------------------- |
| `access/scripts/smoke-workspace-deletion.sh` | 281 (`POST /workspaces`), 285 (`PUT` membro), 357 (`DELETE` espaço) |
| `backoffice-bff/scripts/smoke-local.sh`      | 244 (`POST /access/workspaces`, pelo BFF)                           |
| `board/scripts/smoke-local.sh`               | 229, 237                                                            |
| `integration/scripts/smoke-local.sh`         | 269, 275                                                            |
| `process/scripts/smoke-local.sh`             | 233, 239                                                            |
| `task/scripts/smoke-local.sh`                | 125, 131                                                            |
| `run/scripts/smoke-local.sh`                 | 150, 156                                                            |
| `run/scripts/smoke-journey.sh`               | 278, 282, 286, 289, 298, 300                                        |
| `run/scripts/smoke-migration.sh`             | 253, 257, 261, 264, 273, 275                                        |
| `run/worker/scripts/prove-start.sh`          | 179, 183                                                            |
| `run/worker/scripts/smoke-activities.sh`     | 199, 203                                                            |

(caminhos relativos a `apps/backend/`)

- Os dois de `run/worker/scripts` não entram no padrão `smoke*.sh` de um nível citado no desenho (seção 7, linhas 237 e devops do passo 4 `apps/backend/*/scripts/*.sh`): **o passo 4 precisa incluí-los**.
- Só leem o `access`: `envs/local/access/scripts/smoke.sh:23`, `envs/local/access/scripts/prove-no-loss.sh:20` (nenhum verbo de escrita achado), `backoffice-bff/scripts/local-env.sh:18` (só exporta o endereço).
- Método da busca: `git grep` de `access_url`, `access/api/base-url` e `/access/` em `*.sh` e `*.mjs`, mais leitura das linhas com `POST`, `PUT`, `PATCH` e `DELETE`. Chamada que monte o verbo em variável escaparia.

## Depende de outro papel

- `README.md:98` da raiz (árvore de `packages/`): falta a linha do `idempotency`. Fora do meu escopo.
- Backend: os `.java` em `packages/idempotency/src/main/java/dev/processplatform/idempotency/`.

## Não testado

Build, resolução de dependências, lock, Spotless e as checagens do repositório.
