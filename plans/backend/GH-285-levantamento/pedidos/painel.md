# Agente do painel (#323: painel, simulado do e2e, checagem e roteiros)

Leia `construcao-comum.md` e `contrato-revisao.md` desta pasta, e a seção 6.4 e 6.5 de `../retornos/identidade.md`. Os serviços mudam ao mesmo tempo, por outros agentes: trabalhe sobre o contrato, e não sobre o `openapi.yaml` do momento.

**Seus arquivos**: `apps/frontend/backoffice/src/app/(painel)/administracao/**`, `src/shared/api/access-*`, `src/shared/api/task-api.ts`, `task-contract.ts` e leitores da tarefa, `card-extras-api.ts`, os componentes que chamam prioridade, devolver e reatribuir, `quadro/details/comments-section.tsx`; no `backoffice-e2e`, os serviços simulados do acesso, da tarefa e do conteúdo do cartão e os testes deles; `tools/ai/check-if-match.mjs` com o teste e a ligação em `package.json`, `.github/workflows/ci.yml` e `tools/ai/vitest.config.mts`; os testes do BFF que cubram o repasse; `docs/guides/backoffice-api.md`; e os roteiros `apps/backend/*/scripts/*.sh` e `apps/backend/run/worker/scripts/*.sh`.

**Não toque** (outra sessão edita agora): `processos/description/**`, `processos/process-canvas.tsx`, `quadro/details/path-explanation*`, `shared/api/explanation-*`, `apps/backend/assistance/**` (inclusive o roteiro dele), `infra/local/**` e os testes do e2e de `process-description` e `process-card-explanation`.

1. Mande a revisão em toda rota do contrato. Diálogos de grupo, membro e papel guardam hoje uma cópia do item: depois de reler, a nova tentativa mandaria a revisão velha para sempre. Guarde o identificador e tire a revisão da lista relida.
2. Na recusa (`412`): a tela diz que o registro mudou, mostra o valor atual, conserva o que a pessoa digitou e deixa tentar de novo. `espaco/stale-reading.ts` só trata `409` e `404`. Renomear e excluir o espaço, papel, atributos e prioridade precisam do mesmo cuidado.
3. Pessoa que ainda não participa: `If-Match: "0"`.
4. Simulado do e2e: sai o conflito forçado de `access-world.ts` e entra a comparação de revisão, com o `428` e o `412`. Cenário de duas pessoas editando o mesmo registro no e2e.
5. `check-if-match.mjs`, no molde do `check-idempotency.mjs`: todo `PUT`, `PATCH` e `DELETE` dos contratos dos sete serviços declara `If-Match` ou `x-revision-exempt` com motivo, e os `POST` do contrato (`assignments`) também. Rode-a no fim e diga no retorno o que ela acusa.
6. Roteiros: leia linha a linha cada chamada das rotas do contrato e mande a revisão lida. Nenhum teste os roda; o erro só apareceria na conferência final no Floci.

Next.js 16: siga a rule `nextjs-16` do escopo. Tela acessível: foco, `aria-live` na mensagem de conflito e contraste.
