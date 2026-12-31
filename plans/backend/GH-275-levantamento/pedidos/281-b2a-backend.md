# B2a (#281, backend): assinaturas de "Ajudar a preencher"

Leia `../desenho-ajuda-e-piloto.md` inteiro, `regras-comuns.md`, as entradas 125, 129 e 130 do relatório `../../GH-275-relatorio-de-decisoes.md` e o `AGENTS.md` do backoffice. A worktree é a GH-279. `fe/` é `apps/frontend/backoffice/src/`.

**Arquivos**: `SuggestionIntent`, `AssistancePermission`, os tipos e as portas novas de `fillField` no `assistance-core` (`src/main`). Nada de teste nem do OpenAPI (quem orquestra o regrava).

**Fazer**: só tipos e assinaturas, com `UnsupportedOperationException("GH-281")` onde houver comportamento, sem quebrar as intenções que existem: todo `switch` sobre a intenção continua completo. A leitura do pedido passa a ser só do autor, como no desenho. Diga no retorno a semântica de cada método.

**Retorno**: `../retornos/backend-281b2a.md`.
