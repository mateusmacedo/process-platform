import {
  type ApiFailure,
  type ApiResult,
  failed,
  kindOfStatus,
  succeeded,
} from './api-result';
import type {
  BindingActivation,
  BindingApi,
  BindingRemoval,
} from './binding-api';
import type { BindingData } from './binding-contract';
import type { ProblemField } from './problem';

/** Quando a versão nova de um vínculo do falso foi ativada, e por quem. */
export const FAKE_BINDING_TIME = '2026-12-10T12:00:00.000Z';
const FAKE_AUTHOR = 'person-1';

type BindingOperation = keyof BindingApi;

/**
 * O serviço `board` simulado só nos vínculos, em memória, para os testes da tela de configuração: a remoção tira o
 * vínculo da lista e guarda a versão inativa, de onde a reativação da mesma chave continua a numeração.
 */
export interface FakeBindingApi extends BindingApi {
  /** Os vínculos guardados, cada um na versão em uso. */
  readonly bindings: () => readonly BindingData[];
  /** As ativações recebidas, como chegaram, na ordem. */
  readonly activations: readonly BindingActivation[];
  /** As remoções recebidas, como chegaram, na ordem. */
  readonly removals: readonly BindingRemoval[];
  /** As operações chamadas, na ordem, cada uma como `operação` ou `operação:chave`. */
  readonly calls: readonly string[];
  /** A próxima chamada da operação falha com `failure`; as seguintes voltam ao normal. */
  readonly failNext: (operation: BindingOperation, failure: ApiFailure) => void;
}

/** O `422 binding_invalid` do `board`, com os campos recusados. */
export function bindingInvalid(fields: readonly ProblemField[]): ApiFailure {
  return failed({
    kind: 'invalid',
    status: 422,
    problem: {
      type: 'binding_invalid',
      title: 'O vínculo não pode ser ativado: confira os campos recusados.',
      status: 422,
      fields,
    },
  });
}

export interface RefusalParams {
  readonly status: number;
  readonly code: string;
}

/** Uma recusa do `board` com o `code` e o status dados. */
export function bindingRefusal({ status, code }: RefusalParams): ApiFailure {
  return failed({
    kind: kindOfStatus(status),
    status,
    problem: { type: code, title: code, status },
  });
}

interface VersionParams {
  readonly activation: BindingActivation;
  readonly version: number;
}

function versionOf({ activation, version }: VersionParams): BindingData {
  return {
    bindingKey: activation.bindingKey,
    version,
    trigger: {
      kind: activation.trigger,
      columnId: activation.triggerColumnId,
      cardTypeMatch: activation.cardTypeMatch ?? 'default',
      cardTypeId: activation.cardTypeId ?? null,
      ...(activation.startNodeId !== undefined && {
        startNodeId: activation.startNodeId,
      }),
    },
    processId: activation.processId,
    processVersion: activation.processVersion,
    milestones: activation.milestones,
    guardedColumnIds: activation.guardedColumnIds,
    manualColumnChangesDuringRun: activation.manualColumnChangesDuringRun,
    onAutomatedMoveAtCapacity: activation.onAutomatedMoveAtCapacity,
    activatedBy: FAKE_AUTHOR,
    activatedAt: FAKE_BINDING_TIME,
  };
}

export function fakeBindingApi(
  seeds: readonly BindingData[] = [],
): FakeBindingApi {
  const store = new Map<string, BindingData>();
  for (const seed of seeds) {
    store.set(seed.bindingKey, seed);
  }
  const removed = new Map<string, BindingData>();
  const failures = new Map<BindingOperation, ApiFailure>();
  const activations: BindingActivation[] = [];
  const removals: BindingRemoval[] = [];
  const calls: string[] = [];

  function failure(operation: BindingOperation): ApiFailure | undefined {
    const queued = failures.get(operation);
    failures.delete(operation);
    return queued;
  }

  function activate(activation: BindingActivation): ApiResult<BindingData> {
    const current = store.get(activation.bindingKey);
    const inUse = current?.version ?? 0;
    if (activation.revision !== undefined && activation.revision !== inUse) {
      return bindingRefusal({ status: 412, code: 'precondition_failed' });
    }
    const last = current ?? removed.get(activation.bindingKey);
    const next = versionOf({ activation, version: (last?.version ?? 0) + 1 });
    store.set(activation.bindingKey, next);
    removed.delete(activation.bindingKey);
    return succeeded(next);
  }

  function outdated(removal: BindingRemoval, inUse: number): boolean {
    return removal.revision !== undefined && removal.revision !== inUse;
  }

  function remove(removal: BindingRemoval): ApiResult<BindingData> {
    const current = store.get(removal.bindingKey);
    if (current === undefined) {
      const inactive = removed.get(removal.bindingKey);
      if (inactive === undefined) {
        return bindingRefusal({ status: 404, code: 'not_found' });
      }
      return outdated(removal, 0)
        ? bindingRefusal({ status: 412, code: 'precondition_failed' })
        : succeeded(inactive);
    }
    if (outdated(removal, current.version)) {
      return bindingRefusal({ status: 412, code: 'precondition_failed' });
    }
    const next: BindingData = { ...current, version: current.version + 1 };
    store.delete(removal.bindingKey);
    removed.set(removal.bindingKey, next);
    return succeeded(next);
  }

  return {
    bindings: () => [...store.values()],
    activations,
    removals,
    calls,
    failNext: (operation, refusal) => failures.set(operation, refusal),
    listBindings: async () => {
      calls.push('listBindings');
      return failure('listBindings') ?? succeeded([...store.values()]);
    },
    activateBinding: async (activation) => {
      calls.push(`activateBinding:${activation.bindingKey}`);
      activations.push(activation);
      return failure('activateBinding') ?? activate(activation);
    },
    removeBinding: async (removal) => {
      calls.push(`removeBinding:${removal.bindingKey}`);
      removals.push(removal);
      return failure('removeBinding') ?? remove(removal);
    },
  };
}
