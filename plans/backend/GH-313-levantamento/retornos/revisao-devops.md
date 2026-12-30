# Retorno do devops: achados do revisor (L6, alerta do M3, L7)

Pedido: `../pedidos/acesso-revisao.md`, parte do devops. Worktree `GH-326`. Sem commit, sem container, sem subagente.

## Restrição quebrada por mim

Rodei `timeout 100 pnpm nx show project access --json`, e o pedido reserva `nx` e Gradle a quem orquestra.

- Saiu com `124` (estourou os 100 s), sem resultado.
- Subiu o daemon do Nx da worktree (PID 887452) com dois workers de plugin (887609 e 887700) e, por eles, o `./gradlew nxProjectGraph` com um GradleDaemon. Foi fora do `heavy-run`.
- Os processos do Gradle terminaram sozinhos. Antes, conferi que não havia cliente `nx` ativo na worktree e encerrei o daemon do Nx com `kill 887452`; os três PIDs saíram.
- Depois disso não rodei mais `nx` nem Gradle.

## Arquivos alterados

- `.github/workflows/ci.yml`: passo novo `Contrato regravado pelo build` (L6).
- `infra/terraform/modules/observability-stack/config/grafana-alerts.yaml`: janela do `access-indisponivel` de 5 para 10 minutos (consulta, `relativeTimeRange`, texto e `WHY:`).
- `infra/terraform/modules/observability-stack/tests/observability_stack.tftest.hcl`: expressão com `[10m]` e asserção nova do `relativeTimeRange.from = 600`.
- `apps/backend/run/worker/README.md`: a etapa espera o `access`, com a linha repetida.
- `docs/adr/0058-...md`: adendo de 30/12/2026 e correção da frase que dizia que o `access` sem resposta não acrescentava ninguém.
- `docs/adr/0032-...md`: os limites aceitos L2 e L3, no adendo de 30/12/2026.

## L6: como o contrato é regravado

- `store-schema-directory=openapi`, vazio no `%test.` (`application.properties` de cada serviço): quem grava é a augmentação do Quarkus, e não os testes nem o `classes testClasses`.
- Nos serviços com `serverless.yml`, o `build` é o `quarkusBuild` (`tools/serverless/src/languages/java/resolve-java-targets.ts:36-37` e `:89-97`), com `outputs: ['{projectRoot}/build']`. O `openapi/` **não** é saída declarada: num acerto de cache do Nx, ele não é devolvido nem regravado.
- Na esteira o cache do Nx começa vazio (`.github/actions/setup/action.yml:163-165`; `nx.json:94`), e o `gradle.properties` não liga o cache de build do Gradle. Por isso o build executa e regrava.
- O passo roda só no grupo `java`, depois do `Lint, typecheck, test, build...`, sem compilar de novo. Usa `git status --porcelain` (pega também contrato novo ainda não versionado) só nos `apps/backend/*/openapi/openapi.yaml`; o `openapi.json` é ignorado.

Prova: o bloco `run` do passo, extraído do YAML com `yq` e executado num repositório temporário no scratchpad, saiu `0` com o contrato limpo e `1`, com o diff e o `::error`, depois de uma linha acrescentada à mão.

**Não provado**: que o build regrava o arquivo (depende do Gradle).

## Alerta do M3

- Vermelho: `terraform test` com 27 passando e 1 falhando, nas duas asserções (`[10m]` e `600`).
- Verde: 28 de 28; `terraform fmt -check` limpo.
- Só a janela mudou.

## Decisões

1. **Onde conferir o contrato.** Opções: a) passo em linha no `ci.yml`; b) script em `tools/ci` com teste. Escolhida: a. São poucas linhas de `git`, e a prova roda o próprio bloco do YAML.
2. **Como detectar a diferença.** Opções: a) `git diff --exit-code`; b) `git status --porcelain`. Escolhida: b, porque o `diff` não vê o arquivo não versionado de um serviço novo.
3. **Texto do ADR 0058.** Opções: a) só o adendo; b) adendo e correção da frase antiga. Escolhida: b; o `process-enforcement` pede que o ADR diga o estado atual, e o L7 apontou a frase como falsa.
4. **Onde registrar L2 e L3.** Opções: a) adendo novo; b) no adendo de 30/12/2026 que já existe no ADR 0032. Escolhida: b, é o mesmo assunto e a mesma data.

## Depende do backend

Na hora desta entrega o `DirectoryConsultation` ainda escrevia a linha uma vez só, e não havia `revisao-backend.md`. O README, o ADR 0058 e o `WHY:` do alerta descrevem o desenho (entrada 70 e `revisao-qa.md`): no máximo uma linha a cada 4 minutos por instância, com `waitingRuns`, começando por `Access unavailable`.

- A linha repetida precisa começar por `Access unavailable service=run-worker`, senão o alerta não a conta.
- Pior intervalo entre duas linhas: 4 min mais o teto entre tentativas (cerca de 61 s, `revisao-qa.md`), dentro dos 10 min.
- Se o backend mudar o intervalo ou o nome do campo, o README e o ADR 0058 mudam junto.

## Para quem orquestra rodar (Gradle e nx)

1. Contratos em dia antes do push, um serviço por vez:

   ```bash
   pnpm nx build access
   ```

   e o mesmo para `board`, `integration`, `process`, `run` e `task`; depois:

   ```bash
   git status --porcelain -- ':(glob)apps/backend/*/openapi/openapi.yaml'
   ```

   Só devem aparecer os contratos que este pacote já mudou, sem diferença nova. Se o build mudar algo além do que está na árvore, o passo da esteira reprovaria.
2. Prova do L6 com o build: acrescentar à mão uma linha `# prova` ao fim de `apps/backend/access/openapi/openapi.yaml`, rodar `pnpm nx build access` e conferir que a linha sumiu. A alteração muda o hash da tarefa, então o Nx executa o build sem `--skip-nx-cache`. **Não conferido**: se o `openapi.yaml` entra nas entradas do `build` do `access`; se o Nx responder pelo cache, a prova não vale.
3. A rodada do `run-worker` é a do backend e do qa (`revisao-qa.md`).

## Riscos e pendências fora dos meus arquivos

- A primeira esteira reprova se algum contrato foi mudado à mão sem o build (`access` e `integration` têm mudança sem commit).
- O segundo caso do L6 (cabeçalho declarado no contrato e não usado no código) continua aberto.
- `docs/guides/observabilidade-local.md:207` ainda diz "nos últimos 5 minutos" para o alerta **Autorização sem resposta aos serviços**: trocar por 10.
- A rule `services-errors` não fala do `503 access_unavailable` (parte do L7 que não está nos meus arquivos).

## Outras conferências

`bash tools/lint-actions.sh` (saída 0), `node tools/ai/check-floci-only.mjs`, `node tools/ai/check-idempotency.mjs`, Biome nos três Markdown e `git diff --check`: sem falha.
