# R4 (#279, frontend): modelo do ajuste assistido

Leia `../desenho-regras-e-teste.md` inteiro, `regras-comuns.md` e a entrada 126 do relatório `../../GH-275-relatorio-de-decisoes.md`. A worktree é a GH-279.

Leia também `../retornos/frontend-279c.md` (assinaturas) e `../retornos/qa-279r3.md` (o que os testes fixam), e o `AGENTS.md` do backoffice.

**Arquivos**: `apps/frontend/backoffice/src/app/(painel)/processos/description/model/**`, `processos/assisted-rule/model/**`, `processos/model/condition-builder.ts`, `processos/model/field-visibility-rule.ts` e `src/shared/api/assistance-*.ts`. Nada de `.tsx` nem de teste.

**Fazer**: tirar todo `Error('GH-279')` e deixar verdes os testes de modelo e de contrato da R3. Estreitar o nome do dado em `readPresence` e `readFieldRule` (expressão avançada nunca passa por simples). Ligar o prazo na materialização da descrição. Ler `proposal.unguaranteedData` em `toSuggestion`.

Pode rodar um arquivo do Vitest por vez, pelo `~/.claude/bin/heavy-run`. Teste que pareça errado se relata, não se contorna.

**Retorno**: `../retornos/frontend-279r4.md`.
