/** O que um evento de borda faz, em palavras: as mesmas na simulação, na linha do tempo e no diagrama da execução. */

/** O disparo termina a atividade ou só abre um caminho a mais. */
export function reachText(interrupting: boolean): string {
  return interrupting ? 'interrompe a atividade' : 'a atividade continua';
}

const TRIGGER_CAUSES: Readonly<Record<string, string>> = {
  timer: 'pelo tempo',
  message: 'por uma mensagem',
  signal: 'por um sinal',
  error: 'por um erro',
  escalation: 'por uma escalação',
  person: 'por uma pessoa',
};

/** O que dispara o evento, "pelo tempo" ou "por um sinal"; `null` quando o painel não conhece o gatilho. */
export function triggerCause(trigger: string): string | null {
  return TRIGGER_CAUSES[trigger] ?? null;
}

/** Os itens do "para cada" que o disparo cancelou; `null` quando nenhum. */
export function cancelledItemsText(count: number): string | null {
  if (count === 0) {
    return null;
  }
  return count === 1
    ? '1 item do "para cada" foi cancelado.'
    : `${count} itens do "para cada" foram cancelados.`;
}

export interface OccurrenceParams {
  readonly occurrence: number | null | undefined;
  /** O total de ocorrências, quando a repetição tem fim. */
  readonly total?: number | null;
}

/** O número da ocorrência da repetição, "ocorrência 2 de 5"; `null` no tempo que não se repete. */
export function occurrenceText({
  occurrence,
  total,
}: OccurrenceParams): string | null {
  if (occurrence === null || occurrence === undefined) {
    return null;
  }
  const reach = total === null || total === undefined ? '' : ` de ${total}`;
  return `ocorrência ${occurrence}${reach}`;
}

/** Quantas ocorrências faltam depois da que o relógio espera; `null` sem repetição ou sem fim. */
export function remainingText({
  occurrence,
  total,
}: OccurrenceParams): string | null {
  if (
    occurrence === null ||
    occurrence === undefined ||
    total === null ||
    total === undefined
  ) {
    return null;
  }
  const remaining = total - occurrence;
  if (remaining <= 0) {
    return 'é a última';
  }
  return remaining === 1
    ? 'falta 1 depois desta'
    : `faltam ${remaining} depois desta`;
}
