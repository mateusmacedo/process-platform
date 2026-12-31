# T4 (#280, devops): gráfico da verificação da regra

Leia `../desenho-regras-e-teste.md` (3.7), `regras-comuns.md` e `../retornos/backend-280t2.md`. A worktree é a GH-279.

**Arquivos**: `infra/terraform/modules/observability-stack/**`.

**Fazer**: o gráfico de `ClientSimulationVerified` (por fronteira e por origem, e a duração), no painel em que ficam os avisos do cliente ou no da operação assistida, como o vizinho mais parecido; a medida na lista e a asserção no teste do módulo, com a falha vista antes. Alerta só se o desenho pedir.

`terraform fmt`, `validate` e `test` do módulo, um por vez.

**Retorno**: `../retornos/devops-280t4.md`.
