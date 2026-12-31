# Pedido P6d: cobertura do que o P6c escreveu (#278, qa)

Leia inteiros: `regras-comuns.md`, `../retornos/descrever-p6c-frontend.md` e o código em `apps/frontend/backoffice/src/app/(painel)/processos/description/` (a retomada mudou depois do retorno: lê o pedido guardado direto, e não a lista dos abertos).

## Arquivos exclusivos

`*.spec.ts` e `*.spec.tsx` **novos** em `src/app/(painel)/processos/description/**`. Nenhum código de produção e nenhum spec que já existe.

## Entregar

Um arquivo por tema, com a sabotagem que derruba cada teste (uma por vez, conferida com `cmp`):

1. `model/proposal-changes.ts`: ligações, condição vazia, candidato por expressão, bloco dentro de subprocesso, nada mudado.
2. `request-guard.ts`: armazenamento bloqueado (`sessionStorage` que lança), conteúdo estragado, sessão sem `personId`, uma guarda por espaço, processo e pessoa.
3. `use-resumable-description.ts`: falha de rede ao ler (retoma, com o aviso de tentar de novo), pedido que não existe mais (guarda apagada), pedido cancelado ou que falhou (não volta), guarda sem id (não volta e é apagada).
4. Retomada de pedido feito com desenho não salvo: aparece como obsoleta, com "Pedir de novo".
5. `use-proposal-selection.ts` e `use-apply-proposal.ts`: os ramos que os testes de tela não passam (meça com `--coverage` no arquivo, pelo `heavy-run`): tirar um item que leva outro junto, rascunho mudado no servidor durante a conferência, validação que não responde.

Meta: linhas e ramos acima de 90% nos arquivos de `description/`; diga no retorno o número de cada um que ficar abaixo.

## Regras

- Vitest só pelo `~/.claude/bin/heavy-run`, um arquivo por chamada. Sem `tsc`, `nx`, build nem e2e.
- Defeito de produção se relata, com o teste vermelho deixado no arquivo e marcado no retorno.
- Retorno em `../retornos/descrever-p6d-qa.md`, gravado antes de encerrar.
