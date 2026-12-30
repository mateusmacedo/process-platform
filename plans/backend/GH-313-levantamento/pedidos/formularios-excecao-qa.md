# Pedido ao qa: testes da conferência comum e da exceção no incidente (passo D3 da #352)

Valem as `regras-comuns.md` e as `formularios-regras.md` desta pasta. Worktree `GH-352`. Leia os retornos `../retornos/formularios-lib-backend.md` e `../retornos/formularios-excecao-backend.md`: as listas "para o qa" deles são o escopo.

## Arquivos exclusivos

`src/test/**` de: `packages/field-check-client`, `packages/process-graph`, `packages/run-persistence`, `packages/task-persistence`, `apps/backend/task/**`, `apps/backend/run/**` e `apps/backend/access/**`. Código de produção não é seu: o defeito que achar vai no retorno, com o arquivo e a linha.

## O que entregar

1. `DistinctChecks` e `FieldCheckCalls`, com todos os casos da lista (a lib está sem teste).
2. A rota do incidente, o `ResolutionInput` pelo conversor do Temporal, com e sem o campo novo, e o replay de um histórico antigo.
3. O workflow: `confirm` marca o campo do topo e a célula, une as voltas no "para cada" e no Laço; `skip`, `retry` e erro sem captura não marcam.
4. A exceção: sem permissão é recusada; justificativa curta e longa demais; só cita campo barrado; o fato leva os campos, quem e a justificativa; repetição com a mesma chave não duplica.
5. `PermissionsResourceTest`, `ValueObjectsTest` e `PermissionMatrixTest` com `executions:override-check`.
6. A decisão da tarefa com célula sem conferência, que agora aparece no dado.

Java não se roda: escreva, diga que não rodou e liste, por teste, a sabotagem de uma linha (arquivo, texto antigo, texto novo) que o derruba.

Retorno: `../retornos/formularios-excecao-qa.md`, com as decisões e o que não foi provado.
