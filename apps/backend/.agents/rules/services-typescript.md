---
paths:
  - "**/*.ts"
---

# TypeScript nos serviços

Complementa a rule `typescript` da raiz (imports `nodenext` e estilo). Referência viva: o template HTTP do gerador `service-ts` (`tools/serverless/src/generators/service-ts/files/http`), já que hoje não há serviço TypeScript.

**Obrigatório:** concorrência e event-driven conforme a rule global `~/.claude/rules/reactive-event-driven.md` do mantenedor (princípios e seção TypeScript): não bloquear o event loop, streams com `pipeline` para fluxo de dados, concorrência limitada e nenhum global mutável entre invocações.

- No núcleo, `type` e arrow `const`.
- Sem `enum` em código novo de serviço: prefira união de literais.
- Nos testes, importe `describe`, `it` e `expect` de `vitest`. Exemplos: os `*.spec.ts__tmpl__` desse template.
