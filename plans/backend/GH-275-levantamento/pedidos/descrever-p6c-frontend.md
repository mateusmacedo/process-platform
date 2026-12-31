# Pedido P6c: o que falta nas telas de "Descrever processo" (#278, frontend)

Leia inteiros: `regras-comuns.md`, `../desenho-descrever-processo.md` (seções 3 e 4), `../retornos/descrever-p6-frontend.md` e `../retornos/descrever-p6b-qa.md` (os testes que você deixa verdes).

## Arquivos exclusivos

`apps/frontend/backoffice/src/app/(painel)/processos/description/**` (sem `*.spec.*`), `src/shared/hooks/use-suggestion.ts` e, só se um teste exigir, `process-editor.tsx`, `editor-layout.tsx`, `process-canvas.tsx` e `src/scss/_process-editor.scss`. Precisando de outro arquivo, pare nele e relate, em vez de editar.

## Entregar

1. Deixar verdes os testes vermelhos do P6b, sem mudá-los: retomar depois de recarregar, "antes e depois" do que a proposta altera, aviso de acompanhamento parado com "Tentar de novo".
2. Corrigir o que o P6b relatar como defeito.
3. Dividir `use-description-flow.ts` (339 linhas) em `use-proposal-selection` (o que fica de fora e os responsáveis) e `use-apply-proposal` (conferir o rascunho, validar, aplicar e registrar o desfecho), sem mudar comportamento: os testes de tela passam antes e depois.

## Regras

- O texto da descrição não vai para `localStorage`, `sessionStorage`, console nem endereço.
- Vitest só pelo `~/.claude/bin/heavy-run`, um arquivo por chamada. Sem `tsc`, `nx`, build nem e2e.
- Retorno em `../retornos/descrever-p6c-frontend.md`, gravado antes de encerrar.

## Definido depois do P6b

- O "antes e depois" segue o formato dos testes: `Antes` com o valor antigo e `Depois` com o novo, em texto que o leitor de tela lê na ordem, e não só por cor.
- Ao retomar, a pessoa confere-se pelo serviço (a lista dos pedidos abertos dela neste rascunho), e a guarda da aba só ajuda a escolher qual; a guarda leva a chave e o processo, nunca o texto. Sem o id da pessoa na sessão, nada é guardado.
- Defeitos a corrigir: a proposta sem bloco novo não aparece (`hasProposal`), e o responsável de bloco existente sai com o identificador, e não com o nome.
- `use-description-flow.ts` já omite `validation` quando nada foi validado; mantenha assim.
