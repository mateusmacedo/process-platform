# Pedido P6b: testes do que falta nas telas de "Descrever processo" (#278, qa)

Leia inteiros: `regras-comuns.md`, `../desenho-descrever-processo.md` (seções 3 e 4), `../retornos/descrever-p6-frontend.md` e o código em `apps/frontend/backoffice/src/app/(painel)/processos/description/`.

## Arquivos exclusivos

`*.spec.ts` e `*.spec.tsx` de `apps/frontend/backoffice/src/app/(painel)/processos/**`. Nenhum código de produção.

## Entregar

1. **Corrigir a suposição do `description-screen.spec.tsx`** (aprovado por quem orquestra): as partes chegam uma por passo, e um `act` só não revela várias. Trocar a espera pelo laço em passos descrito no retorno, sem mudar nenhuma expectativa de comportamento. Dividir o arquivo se ele passar do tempo padrão, em vez de aumentar o tempo limite.
2. **Vermelho**, um arquivo por tema:
   - retomar depois de recarregar: o pedido aberto pela pessoa neste rascunho volta à tela com as partes já recebidas; pedido de outra pessoa, de outro espaço ou vencido não volta; a guarda não leva o texto da descrição;
   - "antes e depois" de cada coisa existente que a proposta altera (nome, campo, condição, ramo padrão, prazo, responsável);
   - aviso de acompanhamento parado (`suggestion.stalled`), com "Tentar de novo" lendo o mesmo pedido, sem criar outro.
3. **Verde esperado** (se algum falhar, é defeito: relate): aplicar dentro de um subprocesso; `prefers-reduced-motion` sem animação e ainda gradual; foco que não se move com a chegada; anúncio por parte na região `role="status"`; o desenho cresce de um em um, com cada bloco parado onde nasceu; o rótulo "Proposta" em cada bloco da prévia.

Cada teste novo diz no retorno a falha esperada ou a sabotagem que o derruba (faça as sabotagens, uma por vez, e confira com `cmp` que o arquivo voltou).

## Regras

- Vitest só pelo `~/.claude/bin/heavy-run`, um arquivo por chamada. Sem `tsc`, `nx`, build nem e2e.
- Outro agente escreve em `apps/frontend/backoffice-e2e` e outro em `apps/backend/assistance/consumer/src/test`: não toque lá.
- Retorno em `../retornos/descrever-p6b-qa.md`, gravado antes de encerrar.
