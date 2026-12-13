/**
 * Por que o quadro não levou o cartão ao marco, pelo código que o `board` grava na resposta do marco e no fim da espera
 * por vaga.
 */
const MILESTONE_REFUSALS: Readonly<Record<string, string>> = {
  card_archived: 'o cartão foi arquivado',
  column_removed: 'a coluna do marco foi removida',
  column_locked: 'a coluna do marco está travada',
  card_blocked:
    'o cartão tem bloqueios ou filhos pendentes para entrar na coluna de conclusão',
  milestone_superseded: 'outro marco do mesmo processo tomou o lugar do pedido',
};

/** O motivo da recusa do marco em palavras; `undefined` para o código que o painel não conhece. */
export function milestoneRefusalText(code: string): string | undefined {
  return Object.hasOwn(MILESTONE_REFUSALS, code)
    ? MILESTONE_REFUSALS[code]
    : undefined;
}
