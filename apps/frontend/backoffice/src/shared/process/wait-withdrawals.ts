import { COMPLETION_CONDITION } from './repetition-text';
import { isFilledText } from './stored-values';

const WITHDRAWALS: Readonly<Record<string, string>> = {
  interrupted: 'a etapa foi interrompida por um evento de borda ou pelo prazo',
  path_ended: 'o caminho da etapa terminou',
  terminated: 'um Fim com término encerrou o que ainda estava aberto',
  [COMPLETION_CONDITION]: 'a condição de conclusão encerrou a etapa',
};

/** O texto com o motivo por que a espera foi retirada; o motivo que o painel não conhece fica de fora. */
export function withdrawalText(text: string, reason: unknown): string {
  const known = isFilledText(reason) ? WITHDRAWALS[reason] : undefined;
  return known === undefined ? text : `${text}: ${known}`;
}
