# Pedido ao devops: a checagem da chave, o alerta do acesso e os documentos (#325 e #326, passo 6)

Leia antes `regras-comuns.md`, `desenho-acesso.md` (seções 5, 6 e 7), as entradas 42 a 68 do relatório da worktree GH-322 e a rule `observability-delivery`.

## O que entregar

1. **`tools/ai/check-idempotency.mjs`**, como a seção 5 do desenho descreve, no molde do `check-workspace-deletion.mjs` do pacote 1 (já nesta worktree): no `lint` do `package.json` e no passo do `ci.yml`. O spec é escrito antes, com repositório falso, e visto vermelho. Para cada recusa, uma prova de que a checagem não passa por vacuidade: rota de gravação nova sem chave, dispensa sem motivo, contrato que sumiu.
   - A dispensa é uma lista curta com o motivo de cada rota. O que ainda grava sem chave e tem issue própria (`POST` de processo, na #325) entra nela com o número da issue, e não escondido.
2. **Alerta `access-indisponivel`** e a medida `AccessUnavailable` nos painéis dos serviços que a gravam (`board`, `integration`, `process`, `run`, `run-worker`, `task`), no molde do `DeletedWorkspaceRefusals`: `grafana-alerts.yaml`, os `grafana-dashboard-*.json` e o `terraform test` do módulo. Confira o nome e as dimensões no código, e não no desenho. O `run-worker` espera em vez de recusar: o alerta dele diz isso.
   - `WorkspaceSwitches` e as repetições do `access`: no painel que já mostra o `access`, se ele existir; senão, diga no retorno onde ficam.
3. **Documentos**: `docs/adr/0032` e `0033` ganham a seção do que mudou (a chave e o recibo no `access`, pela lib `packages/idempotency`; `403`, `400` e `503` para a falha do `access`; o worker que espera), sem reescrever a decisão antiga; `docs/guides/observabilidade-de-recurso-novo.md`, `observabilidade-local.md` e o `README.md` de `packages/idempotency`.
4. Os `apps/backend/*/scripts/*.sh` que gravam no `access` mandam a chave (`bash -n` em cada um).

## Limites, e por quê

- Só `tools/`, `infra/`, `package.json` da raiz, `.github/`, `apps/backend/*/scripts/`, `docs/` e o README da lib. Ninguém mais edita esses arquivos nesta worktree, menos `docs/guides/backoffice-nova-pagina.md`, que é do frontend.
- Um arquivo do Vitest, `terraform fmt`, `validate` e `test` e os `node tools/ai/*` podem rodar. Nada de container nem `apply`.

Retorno: `../retornos/acesso-devops-2.md`, com as decisões, as sabotagens feitas e o que não foi rodado.
