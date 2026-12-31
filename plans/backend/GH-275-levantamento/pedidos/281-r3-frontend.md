# R3 (#281, frontend): rótulo da fonte e aviso de releitura barrada

Leia `281-r1-qa.md`, `regras-comuns.md` e `../retornos/qa-281r1.md`. A worktree é a GH-279.

**Arquivos**: `apps/frontend/backoffice/src/shared/process/**`, `src/shared/api/client-event-types.ts` e `client-events.ts`. Nada de teste.

**Fazer**: deixar verdes os testes da R1. A fonte só é afirmada quando o trecho é encontrado nela.

**Retorno**: `../retornos/frontend-281r3.md`.

Acréscimo de quem orquestra: o README do painel (`apps/frontend/backoffice/README.md`, seção "Operação assistida") também é seu. Ele precisa descrever, no padrão dos parágrafos vizinhos e pelo código que existe: "Descrever a regra" e o ajuste de prazo (`processos/assisted-rule/`), "Testar antes de aplicar" e a tabela de expectativas com o diagnóstico (`processos/expectations/`), "Explicar caminho" (`quadro/details/path-explanation*`) e "Ajudar a preencher" (`shared/process/field-help.tsx`), e os avisos `simulation_verified` e `recheck_blocked` no trecho dos avisos ao BFF.
