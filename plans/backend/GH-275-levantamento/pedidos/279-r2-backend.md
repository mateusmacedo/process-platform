# R2 (#279, backend): o servidor das regras assistidas

Leia `../desenho-regras-e-teste.md` inteiro (seções 2, 5 e 6 mandam), `regras-comuns.md`, `../retornos/backend-279a.md` (assinaturas), `../retornos/qa-279r1.md` (o que os testes fixam) e a entrada 126 do relatório. A worktree é a GH-279.

**Arquivos**: `src/main/**` do `assistance`, `assistance-core`, `assistance-consumer`, `packages/process-graph` e `packages/assistance-persistence`; `packages/contracts/openapi/` do `assistance` não se edita à mão (quem orquestra regrava). Nada de teste, de `build.gradle` nem do painel.

**Fazer**: tirar todo `UnsupportedOperationException("GH-279")` e deixar verdes os testes da R1 e os quatro existentes que ela lista:

- `BrazilianAmount` e a normalização do valor na entrada por partes e na resposta inteira.
- `ConditionWriting` (escrever e ler), idêntico ao painel nos casos de `packages/contracts/conformance/condition-writing-cases.json`, inclusive números sem expoente nem `.0`.
- `ProposalReview` com o motor (porta `ExpressionEngine`), `out_of_dialect`, duas comparações no mesmo ramo, duas regras no mesmo campo, `setDeadline` com os limites e os blocos aceitos.
- `RequestSuggestion` com `advanced_expression` (422), sem gravar e sem gasto.
- `editDeadline`: seleção, recorte, instrução ao modelo, ferramenta `set_deadline`; instruções de `editBranch` e `editField` pedindo a mudança mínima.
- `GraphPaths.alwaysBefore` e `unguaranteedData` na proposta, na persistência e na resposta da API (`ProposalView`, com o esquema anotado).
- Observabilidade da seção 6: linhas e medidas das recusas novas, sem texto, valor nem expressão.
- As raízes de composição passam o `CelExpressionEngine` aos casos de uso.

Um comportamento que um teste fixe e pareça errado não se contorna: relate com a evidência.

**Retorno**: `../retornos/backend-279r2.md`, com cada decisão e suas opções, e o que não pôde conferir.
