import type {
  IncidentData,
  IncidentResolutionKind,
} from '@/shared/api/run-incident-contract';

import { resolutionHelp } from './incident-text';

const RETRY_EXPIRED_HELP =
  'A tarefa vencida sai como vencida e a instância abre de novo no mesmo lugar, com o mesmo item e o mesmo prazo.';

const SKIP_HELP =
  'A instância termina sem resposta, e a posição dela fica vazia nas listas da etapa. As outras instâncias seguem.';

const CONFIRM_HELP =
  'A instância conclui com os valores que você informar, como se a pessoa tivesse respondido.';

export interface IncidentHelpParams {
  readonly kind: IncidentResolutionKind;
  readonly incident: Pick<IncidentData, 'cause' | 'detail' | 'repetition'>;
}

/** O que a resolução faz só com a instância; `undefined` quando o texto da etapa inteira também serve a ela. */
function instanceHelp({
  kind,
  incident,
}: IncidentHelpParams): string | undefined {
  if (kind === 'skip') {
    return SKIP_HELP;
  }
  if (kind === 'confirm') {
    return CONFIRM_HELP;
  }
  return kind === 'retry' && incident.cause === 'task-expired'
    ? RETRY_EXPIRED_HELP
    : undefined;
}

/** O que a resolução faz com o que parou: a instância da etapa que se repete ou a etapa inteira. */
export function incidentResolutionHelp(params: IncidentHelpParams): string {
  const { kind, incident } = params;
  const { cause, detail, repetition } = incident;
  const ofInstance =
    repetition === undefined ? undefined : instanceHelp(params);
  return ofInstance ?? resolutionHelp({ kind, cause, code: detail?.code });
}
