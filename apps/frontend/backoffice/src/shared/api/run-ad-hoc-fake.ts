import { type ApiFailure, type ApiResult, succeeded } from './api-result';
import type {
  AdHocActivity,
  AdHocCancellation,
  AdHocReceipt,
} from './run-ad-hoc-api';
import { NOT_FOUND, runRefusal } from './run-api-fake-rules';
import type { RunActivation, RunData } from './run-contract';

/** A atividade avulsa aberta, com o que o teste não informar: o endereço dela é a própria ativação. */
export function fakeAdHocActivation(
  overrides: Partial<RunActivation> = {},
): RunActivation {
  return {
    activationId: 'ad-hoc-1',
    taskId: 'run-1.ad-hoc-1',
    step: 'ad-hoc-1',
    stepName: 'Ligar para o fornecedor',
    waiting: 'person',
    milestone: null,
    adHoc: true,
    ...overrides,
  };
}

/** Os pedidos de atividade avulsa recebidos e o que o `run` simulado responde a cada um. */
export interface FakeAdHoc {
  /** Os pedidos recebidos, aceitos ou não, na ordem em que chegaram. */
  readonly openings: readonly AdHocActivity[];
  readonly cancellations: readonly AdHocCancellation[];
  readonly open: (activity: AdHocActivity) => ApiResult<AdHocReceipt>;
  readonly cancel: (cancellation: AdHocCancellation) => ApiResult<AdHocReceipt>;
}

function lifecycleRefusal(run: RunData): ApiFailure | null {
  if (run.lifecycle === 'closed' || run.lifecycle === 'cancelling') {
    return runRefusal({ status: 409, code: 'run_closed' });
  }
  return run.lifecycle === 'paused' || run.pending?.kind === 'pause'
    ? runRefusal({ status: 409, code: 'run_paused' })
    : null;
}

export function fakeAdHoc(
  findRun: (runId: string) => RunData | undefined,
): FakeAdHoc {
  const openings: AdHocActivity[] = [];
  const cancellations: AdHocCancellation[] = [];
  return {
    openings,
    cancellations,
    open: (activity) => {
      openings.push(activity);
      const run = findRun(activity.runId);
      if (run === undefined) {
        return NOT_FOUND;
      }
      return (
        lifecycleRefusal(run) ??
        succeeded({ requestId: activity.idempotencyKey })
      );
    },
    cancel: (cancellation) => {
      cancellations.push(cancellation);
      const run = findRun(cancellation.runId);
      if (run === undefined) {
        return NOT_FOUND;
      }
      const isOpen = run.activations.some(
        (item) =>
          item.adHoc === true &&
          item.activationId === cancellation.activationId,
      );
      return (
        lifecycleRefusal(run) ??
        (isOpen
          ? succeeded({ requestId: cancellation.idempotencyKey })
          : runRefusal({ status: 409, code: 'activation_not_waiting' }))
      );
    },
  };
}
