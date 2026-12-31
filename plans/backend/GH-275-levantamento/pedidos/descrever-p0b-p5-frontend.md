# Pedido P0b e P5: modelo de "Descrever processo" no painel (#278, frontend)

Leia inteiros: `regras-comuns.md`, `../desenho-descrever-processo.md` (seções 3, 4 e 8), `../levantamento-editor.md`, `../retornos/descrever-p0a-backend.md`, os `AGENTS.md` do `backoffice` e de `apps/frontend`, e a skill `skill-react-best-practices`.

## Etapa P0b

Só tipos e assinaturas: `src/shared/api/assistance-contract.ts` e os módulos de `src/app/(painel)/processos/description/model/**` que o qa vai testar, com `throw new Error('#278')` em função nova sem corpo. Grave `../retornos/descrever-p0b-frontend.md` com cada função, tipo e exemplo de entrada e saída, e encerre: o qa escreve os testes antes de você continuar.

## Etapa P5 (depois, em outra rodada)

O modelo: `shared/api/assistance-{contract,contract-readers,api,api-fake}.ts`, `client-event-routes.ts`, `description/model/**`, `use-document-history.ts`, `api-draft-store.ts`, `use-draft.ts`.

## Regras

- O desenho aparece parte por parte, blocos, ligações e parâmetros, e nunca de uma vez. Bloco na tela não se move.
- `materialize` é função pura e a mesma para a prévia e para o aplicar.
- Um arquivo do Vitest por chamada, pelo `heavy-run`. Nada de `tsc`, `nx`, build, e2e, commit, `git add` ou subagente. Biome: `~/.claude/bin/heavy-run 'pnpm biome check --write <arquivos>'`.
- Comentário só acima da declaração. Arquivos só os citados.
- No P5 entra também `shared/api/assistance-errors.ts` (texto do `resolution_conflict`), e vale a entrada 112 do relatório: tarefa ou aprovação nova sem `setAssignee` sai com `candidates: []` e a pendência.
- Leia também `../retornos/descrever-p4-qa.md` e `../retornos/descrever-p2-backend.md`. Você faz: `automatic = true` na decisão criada que recebe comparação ou ramo padrão; `resolveSuggestion` na API e na falsa; `declarations` só com listas vazias conta como vazio.
- Faz também a troca de `assistance: {}` por `createFakeAssistanceApi()` em `src/shared/process/process-providers-test-kit.tsx`.
- Não mude spec nenhum. Spec que pareça errado vai no retorno, com o motivo. Retorno: `../retornos/descrever-p5-frontend.md`.
