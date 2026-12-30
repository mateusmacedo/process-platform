# Retorno do devops: checagem da chave, alerta do acesso e documentos (#325 e #326, passo 6)

Worktree GH-326, 30/12/2026. Sem commit, sem container, sem `apply`.

## Arquivos

- **Checagem:** `tools/ai/check-idempotency.mjs` e `.spec.mjs` (novos), `tools/ai/vitest.config.mts`, `package.json` (`lint` e `yaml: catalog:`), `.github/workflows/ci.yml` (passo no job `Format`).
- **`pnpm-lock.yaml`:** 3 linhas do `yaml` na raiz. Não fui eu que rodei o `pnpm install` (mudou às 07:39, depois do meu pedido ao team-lead).
- **Alerta e painéis:** `grafana-alerts.yaml` (`access-indisponivel`), `grafana-dashboard-{access,board,integrations,runs,tasks}.json`, `tests/observability_stack.tftest.hcl`.
- **Documentos:** ADR 0032 e 0033 (adendos), `observabilidade-de-recurso-novo.md`, `observabilidade-local.md`, `packages/idempotency/README.md`.
- **Smokes (item 4):** as chaves já estavam nos scripts quando cheguei (alterados às 05:18). Conferi as gravações no `access` por busca e rodei `bash -n` em todos, sem falha. Os smokes não foram executados.

## Validação

- Spec visto vermelho com um módulo vazio (28 falhas de asserção, 7 verdes) e depois 35/35.
- `terraform test` do módulo visto vermelho e depois 28/28; `terraform fmt -check` limpo.
- `check-idempotency`, `check-instructions`, `check-floci-only`, `check-legacy-name` e `check-workspace-deletion`: ok.
- Sabotagens sobre cópia dos contratos reais: chave do `access` opcional, dispensa sem motivo e contrato sumido reprovam; o controle passa. No spec, também: rota nova sem chave, entrada de `PENDING` vencida ou sem motivo, contrato ilegível ou sem gravação.

## Não rodado

- **`biome ci` nos arquivos alterados:** o gancho `heavy-guard` recusou o comando, porque o chamei direto. Parei, como o pedido manda, e não repeti. Rodar: `~/.claude/bin/heavy-run 'cd <worktree> && ../../../node_modules/.bin/biome ci package.json tools/ai infra/terraform/modules/observability-stack/config'`.
- `pnpm nx sync:check`, `lint`, a suíte inteira do `ai-instructions` (cobertura), Gradle e a pilha local: os painéis e o alerta não foram vistos no Grafana.

## Decisões

1. **`yaml` para ler o contrato.** Opções: ler como texto (parser próprio, frágil); pegar o `yaml` do `tools/serverless` por `createRequire` (contorno); declarar na raiz. Escolhida: declarar, já está no catálogo; o lock foi levado ao team-lead.
2. **Formato da lista.** Uma entrada por rota, com motivo, em `PENDING` (desenho, D8); a que passa a cumprir ou some reprova. Contratos obrigatórios em lista explícita, para o contrato apagado reprovar; contrato novo entra sozinho.
3. **BFF fora** (entrada de Q4 no relatório). **Dispensa definitiva** só no contrato (`x-idempotency-exempt`).
4. **`integration` em `PENDING`** (7 rotas). O serviço recusa o pedido sem a chave (`IdempotencyKey`, `core/domain/model`), mas o contrato não marca `required: true`. O desenho contava 0. Opções: pendente com motivo; aceitar o parâmetro opcional (afrouxa a regra). Escolhida: pendente.
5. **Onde fica o gráfico do `process`,** que não tem painel de domínio. Opções: painel novo; juntar no de Execução; painel por serviço no da Autorização. Escolhida: o da Autorização mostra todos, inclusive o `process`.
6. **Repetições e trocas de espaço** foram para o painel `access`, que já existe (ids 8 e 9).
7. **Um alerta só,** por `service_name`, lendo a linha `Access unavailable service=` dos últimos 5 min, limiar acima de 0; o texto diz que o `run-worker` espera. Opção recusada: uma regra para o worker. Sem template `$labels`, que o provisionamento do Grafana expandiria como variável de ambiente (não conferido nesta versão).

## Depende de outro papel

- **backend:** marcar `Idempotency-Key` como `required: true` no contrato do `integration` e tirar as 7 entradas de `PENDING`.
- **mantenedor:** 5 rotas sem chave e sem issue (`board` `test-runs`, `run` 3, `task` `field-checks`). A #325 cita 4 entre `run`, `task` e `board`. As 16 do `process` citam a #325.
- **arquiteto:** a rule `services-errors` ainda não fala do `503` de dependência (desenho, passo 5; está em `.agents/`, fora do meu escopo).
- O gancho de higiene acusou `migration-plans` em `check-idempotency.mjs` como citação efêmera. É caminho de rota, falso positivo.
