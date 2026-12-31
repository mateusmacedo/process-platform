# B1a (#281, backend): assinaturas de "Explicar caminho"

Leia `../desenho-ajuda-e-piloto.md` inteiro (a parte 6 manda), `regras-comuns.md`, a entrada 125 do relatório `../../GH-275-relatorio-de-decisoes.md` (decisões M1 e seguintes da parte 6) e, no `apps/backend`, as rules `services-java` e `services-errors`. A worktree é a GH-279.

**Arquivos**: só os novos do `assistance-core` em `src/main` (`PathExplanation*`, `ExplainPath`, portas de leitura do `run`, do `task`, do `board` e da versão do `process`), as permissões novas em `AssistancePermission` e os tipos de resposta em `apps/backend/assistance/src/main` (sem recurso ainda). Nada de teste, painel, BFF, `build.gradle` nem do contrato `openapi` (quem orquestra o regrava).

**Fazer**: tipos, portas e assinaturas, sem comportamento (`UnsupportedOperationException("GH-281")`), tudo compilando por leitura. "Explicar caminho" não usa modelo nem gasto. O resultado separa: valor registrado, com a referência (execução, versão, evento), condição da saída, o que os registros não demonstram (com o texto da limitação) e execuções ligadas. Diga no retorno a semântica de cada método, para o teste.

**Retorno**: `../retornos/backend-281b1a.md`, com cada decisão e as opções.
