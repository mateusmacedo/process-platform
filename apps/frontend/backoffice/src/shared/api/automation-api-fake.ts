import {
  type ApiErrorKind,
  type ApiResult,
  failed,
  succeeded,
} from './api-result';
import type { AutomationApi, AutomationRecord } from './automation-api';
import type {
  AutomationData,
  AutomationDefinitionData,
  AutomationRunResultData,
  AutomationTemplateData,
} from './automation-contract';
import type { AutomationExecutionData } from './automation-execution-contract';
import type { Page } from './board-contract';
import type { Problem, ProblemField } from './problem';

/** Quando as automações do falso foram criadas e alteradas. */
export const FAKE_AUTOMATION_TIME = '2026-12-17T12:00:00.000Z';

type AutomationOperation = keyof AutomationApi;

/** Uma recusa que o teste injeta no lugar da resposta normal de uma operação. */
export interface FakeRefusal {
  readonly kind: ApiErrorKind;
  readonly status?: number;
  readonly problem?: Problem;
}

export interface FakeAutomationOptions {
  /** A recusa de uma operação, ou `null` para deixá-la responder. */
  readonly refuse?: (operation: AutomationOperation) => FakeRefusal | null;
  /** As páginas do histórico de execuções, na ordem: a primeira é a que vem sem cursor. */
  readonly executionPages?: readonly (readonly AutomationExecutionData[])[];
}

export interface FakeAutomationApi extends AutomationApi {
  /** As automações guardadas, na ordem em que entraram. */
  readonly automations: () => readonly AutomationData[];
  /** As definições recebidas em criação e alteração, como chegaram, na ordem. */
  readonly definitions: readonly AutomationDefinitionData[];
}

/** Uma automação de exemplo, ligada, que move o cartão ao concluir. */
export function fakeAutomation(
  overrides: Partial<AutomationData> = {},
): AutomationData {
  return {
    id: 'aut-1',
    boardId: 'board-1',
    name: 'Mover ao concluir',
    enabled: true,
    trigger: {
      kind: 'event',
      type: 'card.moved',
      version: 1,
      intervalSeconds: null,
      sourceColumnId: null,
    },
    condition: null,
    actions: [
      {
        type: 'move_card',
        subject: 'EVENT_CARD',
        field: null,
        value: null,
        target: { kind: 'done', id: null },
      },
    ],
    createdAt: FAKE_AUTOMATION_TIME,
    createdBy: 'pessoa-1',
    updatedAt: FAKE_AUTOMATION_TIME,
    updatedBy: 'pessoa-1',
    ...overrides,
  };
}

/** A definição de uma automação, sem os campos que só a gravação preenche. */
export function fakeDefinition(
  overrides: Partial<AutomationDefinitionData> = {},
): AutomationDefinitionData {
  const { name, enabled, trigger, condition, actions } = fakeAutomation();
  return { name, enabled, trigger, condition, actions, ...overrides };
}

/** Um modelo pré-definido de exemplo, como o `board` o devolve. */
export function fakeTemplate(
  overrides: Partial<AutomationTemplateData> = {},
): AutomationTemplateData {
  return {
    key: 'parentFollowsChildren',
    name: 'Pai acompanha os filhos',
    description: 'Move o pai quando todos os filhos chegam à conclusão.',
    definition: fakeDefinition(),
    ...overrides,
  };
}

/** O resultado do teste a seco do falso: roda quando a automação está ligada. */
export function fakeRunResult(enabled: boolean): AutomationRunResultData {
  if (enabled) {
    return {
      wouldRun: true,
      reason: null,
      plan: [{ index: 0, kind: 'move_card' }],
    };
  }
  return { wouldRun: false, reason: 'A automação está desligada.', plan: [] };
}

/** Um `422 automation_invalid` com os campos recusados, como o `board` o devolve. */
export function fakeInvalidRefusal(
  fields: readonly ProblemField[],
): FakeRefusal {
  return {
    kind: 'invalid',
    status: 422,
    problem: {
      type: 'automation_invalid',
      title: 'automation_invalid',
      status: 422,
      fields,
    },
  };
}

const NOT_FOUND: FakeRefusal = { kind: 'not-found', status: 404 };
const STALE_REVISION: FakeRefusal = {
  kind: 'conflict',
  status: 412,
  problem: {
    type: 'precondition_failed',
    title: 'precondition_failed',
    status: 412,
  },
};

/**
 * As automações de um quadro em memória, com a revisão conferida no `If-Match` e as recusas que o teste pedir. Nome
 * vazio sai como `422 automation_invalid` com o campo `name`, como no `board`.
 */
export function fakeAutomationApi(
  initial: readonly AutomationData[] = [fakeAutomation()],
  options: FakeAutomationOptions = {},
): FakeAutomationApi {
  const store = new Map<string, AutomationRecord>();
  for (const automation of initial) {
    store.set(automation.id, { automation, revision: 1 });
  }
  const definitions: AutomationDefinitionData[] = [];
  const reject = (operation: AutomationOperation): ApiResult<never> | null => {
    const refusal = options.refuse?.(operation) ?? null;
    return refusal === null ? null : failed(refusal);
  };

  const api: FakeAutomationApi = {
    automations: () => [...store.values()].map((record) => record.automation),
    definitions,
    listAutomations: async () =>
      reject('listAutomations') ?? succeeded(api.automations()),
    listTemplates: async () =>
      reject('listTemplates') ?? succeeded([fakeTemplate()]),
    getAutomation: async ({ automationId }) => {
      const record = store.get(automationId);
      if (record === undefined) {
        return failed(NOT_FOUND);
      }
      return reject('getAutomation') ?? succeeded(record);
    },
    createAutomation: async ({ definition }) => {
      definitions.push(definition);
      return reject('createAutomation') ?? createRecord(store, definition);
    },
    changeAutomation: async ({ automationId, revision, definition }) => {
      definitions.push(definition);
      const current = store.get(automationId);
      if (current === undefined) {
        return failed(NOT_FOUND);
      }
      const rejection = reject('changeAutomation');
      if (rejection !== null) {
        return rejection;
      }
      if (revision !== current.revision) {
        return failed(STALE_REVISION);
      }
      return replaceRecord(store, current, definition);
    },
    removeAutomation: async ({ automationId }) => {
      const rejection = reject('removeAutomation');
      if (rejection !== null) {
        return rejection;
      }
      store.delete(automationId);
      return succeeded(undefined);
    },
    testAutomation: async ({ automationId }) => {
      const rejection = reject('testAutomation');
      if (rejection !== null) {
        return rejection;
      }
      const record = store.get(automationId);
      if (record === undefined) {
        return failed(NOT_FOUND);
      }
      return succeeded(fakeRunResult(record.automation.enabled));
    },
    listExecutions: async ({ cursor }) =>
      reject('listExecutions') ??
      succeeded(executionPage(options.executionPages ?? [], cursor)),
  };
  return api;
}

function executionPage(
  pages: readonly (readonly AutomationExecutionData[])[],
  cursor: string | undefined,
): Page<AutomationExecutionData> {
  const index = cursor === undefined ? 0 : Number(cursor);
  const next = index + 1;
  return {
    items: pages[index] ?? [],
    nextCursor: next < pages.length ? String(next) : null,
  };
}

function createRecord(
  store: Map<string, AutomationRecord>,
  definition: AutomationDefinitionData,
): ApiResult<AutomationRecord> {
  if (definition.name.trim() === '') {
    return failed(
      fakeInvalidRefusal([
        { name: 'name', message: 'O nome da automação é obrigatório.' },
      ]),
    );
  }
  const id = `aut-${store.size + 1}`;
  const automation: AutomationData = {
    ...definition,
    id,
    boardId: 'board-1',
    createdAt: FAKE_AUTOMATION_TIME,
    createdBy: 'pessoa-1',
    updatedAt: FAKE_AUTOMATION_TIME,
    updatedBy: 'pessoa-1',
  };
  const record: AutomationRecord = { automation, revision: 1 };
  store.set(id, record);
  return succeeded(record);
}

function replaceRecord(
  store: Map<string, AutomationRecord>,
  current: AutomationRecord,
  definition: AutomationDefinitionData,
): ApiResult<AutomationRecord> {
  const automation: AutomationData = {
    ...current.automation,
    ...definition,
    updatedAt: FAKE_AUTOMATION_TIME,
  };
  const record: AutomationRecord = {
    automation,
    revision: (current.revision ?? 0) + 1,
  };
  store.set(automation.id, record);
  return succeeded(record);
}
