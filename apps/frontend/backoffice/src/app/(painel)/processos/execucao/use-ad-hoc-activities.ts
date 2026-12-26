import { usePanelApi } from '@/shared/api/panel-api-context';
import type { AdHocActivity } from '@/shared/api/run-ad-hoc-api';
import type { RunActivation } from '@/shared/api/run-contract';
import { adHocErrorMessage } from '@/shared/api/run-errors';
import {
  type Registration,
  useRegistration,
} from '@/shared/process/use-registration';

const ADDED_TEXT =
  'Atividade avulsa pedida. Ela aparece nesta tela e nas tarefas de quem a faz em instantes.';
const CANCELLED_TEXT =
  'Cancelamento da atividade avulsa pedido. Ela sai das tarefas em instantes.';

/** O que a pessoa preenche na janela de adicionar. */
export type AdHocDraft = Pick<
  AdHocActivity,
  'name' | 'instructions' | 'dueAt' | 'candidates'
>;

export interface UseAdHocActivitiesParams {
  readonly workspaceId: string;
  readonly runId: string;
  /** O serviço aceitou o pedido: a janela fecha, e a tela mostra o aviso e lê de novo. */
  readonly onDone: (message: string) => void;
}

export interface AdHocActivities {
  readonly adding: Registration<true, AdHocDraft>;
  readonly cancelling: Registration<RunActivation, null>;
}

/** Adicionar uma atividade avulsa à execução e cancelar uma aberta, pelo serviço `run`. */
export function useAdHocActivities(
  params: UseAdHocActivitiesParams,
): AdHocActivities {
  const { workspaceId, runId, onDone } = params;
  const { runs: api } = usePanelApi();
  const adding = useRegistration<true, AdHocDraft>({
    send: ({ payload, idempotencyKey }) =>
      api.openAdHoc({ workspaceId, runId, idempotencyKey, ...payload }),
    errorText: adHocErrorMessage,
    onAccepted: () => onDone(ADDED_TEXT),
  });
  const cancelling = useRegistration<RunActivation, null>({
    send: ({ wait: activation, idempotencyKey }) =>
      api.cancelAdHoc({
        workspaceId,
        runId,
        idempotencyKey,
        activationId: activation.activationId,
      }),
    errorText: adHocErrorMessage,
    onAccepted: () => onDone(CANCELLED_TEXT),
  });
  return { adding, cancelling };
}
