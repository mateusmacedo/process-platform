# R0a (#279, backend): assinaturas

Leia `../desenho-regras-e-teste.md` inteiro (seções 2, 5, 6 e 8 mandam) e `regras-comuns.md`. A worktree é a GH-279.

**Arquivos**: `apps/backend/assistance/core/src/main/**`, `apps/backend/assistance/openapi/openapi.yaml` (só se for inevitável; ele é gerado pelo build) e `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/GraphPaths.java`. Nada de teste, `build.gradle`, painel ou `consumer/`.

**Fazer**: só tipos, assinaturas e constantes, sem o comportamento novo: `editDeadline`, `setDeadline`, `BrazilianAmount`, `ConditionWriting`, `alwaysBefore`, o campo `unguaranteedData`, os motivos de recusa (`out_of_dialect`, `advanced_expression`) e as portas que o desenho pede. O método ainda sem comportamento lança `UnsupportedOperationException("GH-279")` e **não é chamado** pelo código existente, para nada do que funciona hoje mudar. O que um `switch` exaustivo obrigar a tratar recebe o tratamento mais fechado (recusa). Leia todos os usos de cada enum antes.

**Pronto quando**: por leitura, tudo compila, inclusive `assistance`, `assistance-consumer` e `assistance-persistence`. O Gradle roda por quem orquestra.

**Retorno**: `../retornos/backend-279a.md`, com cada assinatura (arquivo:linha) e a semântica que o qa precisa para escrever o teste, cada decisão com opções, e o que muda em outros papéis.
