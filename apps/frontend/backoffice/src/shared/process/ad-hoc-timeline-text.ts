import type { TimelineEntry } from '@/shared/api/run-contract';

import { isFilledText } from './stored-values';

const REJECTIONS: Readonly<Record<string, string>> = {
  run_closed: 'a execução já estava encerrada',
  run_paused: 'a execução estava pausada',
  activation_not_waiting: 'a atividade já não estava aberta',
};

function requestedText({ body }: TimelineEntry): string {
  return isFilledText(body.name)
    ? `Atividade avulsa pedida: ${body.name}`
    : 'Atividade avulsa pedida';
}

function rejectedText({ body }: TimelineEntry): string {
  const asked = isFilledText(body.name)
    ? `Atividade avulsa "${body.name}" recusada`
    : 'Cancelamento da atividade avulsa recusado';
  const reason = isFilledText(body.reason)
    ? REJECTIONS[body.reason]
    : undefined;
  return reason === undefined ? asked : `${asked}: ${reason}`;
}

/** O texto dos pedidos sobre atividades avulsas e da recusa deles, pelo tipo do fato. */
export const AD_HOC_TEXTS: Readonly<
  Record<string, (entry: TimelineEntry) => string>
> = {
  'run.ad-hoc-activity-requested.v1': requestedText,
  'run.ad-hoc-activity-cancel-requested.v1': () =>
    'Cancelamento da atividade avulsa pedido',
  'run.ad-hoc-activity-rejected.v1': rejectedText,
};
