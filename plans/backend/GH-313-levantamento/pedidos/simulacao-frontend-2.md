# Pedido ao frontend: pacote 2, fecho do painel

Leia antes `regras-comuns.md` e os retornos `simulacao-frontend-1.md` e `simulacao-backend-3.md`.

1. **Chave nas quatro gravações que passaram a exigi-la**: criar plano de migração, trocar o mapa, cancelar lote (`shared/api/migration-api.ts`) e conferir campo (`shared/api/task-api.ts`, perto da linha 245). Mesma intenção com nova tentativa leva a mesma chave; outra intenção, outra chave. Na conferência de campo, a intenção é (tarefa, campo, valor): a mesma conferência refeita depois de uma falha repete a chave; mudar o valor gera outra. O `409` de conferência em andamento não vira erro na tela: espera e tenta de novo com a mesma chave, com limite de tentativas; siga o que a tela já faz com `UNAVAILABLE` quando esgotar.
2. **Tela pronta** no início (`/`) e no diagrama de uma execução.
3. **Medidas dentro do limite**: duração e valores saem no máximo com 600000, o limite do BFF; acima disso, o valor é cortado no limite, e o relato inteiro não é recusado.
4. **Arquivos grandes**: separe, sem mudar comportamento, o que passou de ~300 linhas (`process-editor.tsx`, `client-events.ts`, `process-workspace.tsx`, `process-api.ts`) e as funções acima de ~80 (`useSampleSets`, `SamplesBlock`, `DraftHistoryDialog`), pela proposta do seu antecessor.
5. **Depois de "Recomeçar"**, a recusa de uma resposta manual não pode ser atribuída ao conjunto carregado antes: limpe a origem.
6. O README do painel, na parte da simulação, do rascunho e das medidas.

Fluxo vermelho, verde, refatoração, com specs **novos** seus. Os specs que já existem são do `qa-353e`, que trabalha ao mesmo tempo: diga no retorno quais passam a falhar por causa da chave. Rode o Vitest de um arquivo por vez e o `biome check` dos seus arquivos, sempre pelo `~/.claude/bin/heavy-run`. Retorno: `../retornos/simulacao-frontend-2.md`.
