import { COMPLETION_CONDITION } from './repetition-text';
import { isFilledText } from './stored-values';

/** O motivo da espera que perdeu a corrida de uma Decisão por evento. */
export const EVENT_RACE_LOST = 'event_race_lost';

const WITHDRAWALS: Readonly<Record<string, string>> = {
  interrupted: 'a etapa foi interrompida por um evento de borda ou pelo prazo',
  path_ended: 'o caminho da etapa terminou',
  terminated: 'um Fim com término encerrou o que ainda estava aberto',
  [COMPLETION_CONDITION]: 'a condição de conclusão encerrou a etapa',
  [EVENT_RACE_LOST]: 'outro evento da decisão ocorreu primeiro',
};

/** O texto com o motivo por que a espera foi retirada; o motivo que o painel não conhece fica de fora. */
export function withdrawalText(text: string, reason: unknown): string {
  const known = isFilledText(reason) ? WITHDRAWALS[reason] : undefined;
  return known === undefined ? text : `${text}: ${known}`;
}
