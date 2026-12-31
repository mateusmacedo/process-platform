# Pedido: política e posse

Leia antes `comum.md`, nesta pasta. Retorno em `plans/backend/GH-285-levantamento/retornos/posse.md`.

Partes: 2 (#287), 3 (#288) e 4 (#289). Correções da milestone 38: #324 e #327.

Confira em especial:

- no `process` e em `packages/process-graph`: onde a política da etapa entra no modelo versionado, na validação, na publicação, no editor, na importação e exportação e na proposta da operação assistida, que agora gera e altera processos (uma proposta poderia ligar um agente numa etapa?);
- no `run`: como a política chega ao despacho da tarefa;
- no `task` e em `packages/task-persistence`: `TaskClaim`, `Actor`, `TaskAssignee`, a herança na migração, as gravações condicionais, os recibos, o rascunho do formulário e as rotas de assumir, soltar, reatribuir e devolver;
- no painel: ações da tarefa, cartão e lista de tarefas; e a ajuda para preencher da operação assistida, que também escreve valores no formulário;
- na #324 e na #327: cada caso descrito, o ponto exato no código, o que já foi corrigido desde 29/12, e o que de fato toca a posse pela pessoa ou pelo agente.
