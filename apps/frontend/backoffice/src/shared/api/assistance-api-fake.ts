import { type ApiResult, failed, kindOfStatus, succeeded } from './api-result';
import type { AssistanceApi } from './assistance-api';
import {
  type AssistanceSettings,
  type AssistanceSpend,
  RESOLUTION_CONFLICT_CODE,
  type SuggestionData,
  type SuggestionPart,
  type SuggestionPartKind,
  type SuggestionResolution,
  type SuggestionStatus,
} from './assistance-contract';

export type FakePart = Partial<Omit<SuggestionPart, 'seq' | 'kind'>> & {
  readonly kind: SuggestionPartKind;
};

export interface FakeOutcome {
  readonly status: SuggestionStatus;
  readonly partial?: boolean;
  readonly failure?: string;
  readonly unknownData?: string;
}

export type FakeProgress = Pick<
  SuggestionData,
  'stage' | 'stageTool' | 'revision' | 'deadline'
>;

/** O `assistance` em memória, com o que o teste usa para fazer o consumidor andar. */
export interface FakeAssistanceApi extends AssistanceApi {
  readonly enable: (workspaceId: string) => void;
  readonly addPart: (suggestionId: string, part: FakePart) => void;
  readonly finish: (suggestionId: string, outcome: FakeOutcome) => void;
  readonly advance: (suggestionId: string, progress: FakeProgress) => void;
  readonly spend: (workspaceId: string, spend: AssistanceSpend) => void;
}

interface Stored {
  readonly workspaceId: string;
  readonly processId?: string;
  data: SuggestionData;
  resolution?: SuggestionResolution;
}

const UNTOUCHED: AssistanceSettings = { enabled: false, revision: 0 };

function refused(status: number, code: string): ApiResult<never> {
  return failed({
    kind: kindOfStatus(status),
    status,
    problem: { type: code, title: code, status },
  });
}

export function createFakeAssistanceApi(): FakeAssistanceApi {
  const settings = new Map<string, AssistanceSettings>();
  const suggestions = new Map<string, Stored>();
  const settingsOf = (workspaceId: string) =>
    settings.get(workspaceId) ?? UNTOUCHED;

  function stored(suggestionId: string): Stored {
    const found = suggestions.get(suggestionId);
    if (found === undefined) {
      throw new Error(`sugestão desconhecida: ${suggestionId}`);
    }
    return found;
  }

  function end(item: Stored, outcome: FakeOutcome): void {
    item.data = { ...item.data, ...outcome };
  }

  const stateOf = (item: Stored) =>
    succeeded({ id: item.data.id, status: item.data.status });

  return {
    enable: (workspaceId) => {
      const current = settingsOf(workspaceId);
      settings.set(workspaceId, {
        enabled: true,
        provider: 'anthropic',
        revision: current.revision + 1,
      });
    },
    addPart: (suggestionId, part) => {
      const item = stored(suggestionId);
      const added: SuggestionPart = {
        understanding: '',
        sourceExcerpt: '',
        replaces: 0,
        reason: '',
        explained: false,
        content: {},
        ...part,
        seq: item.data.parts.length + 1,
      };
      item.data = {
        ...item.data,
        stage: 'assembling',
        stageTool: undefined,
        parts: [...item.data.parts, added],
      };
    },
    finish: (suggestionId, outcome) => end(stored(suggestionId), outcome),
    advance: (suggestionId, progress) => {
      const item = stored(suggestionId);
      item.data = { ...item.data, ...progress };
    },
    spend: (workspaceId, spend) => {
      settings.set(workspaceId, { ...settingsOf(workspaceId), spend });
    },
    readSettings: async ({ workspaceId }) => succeeded(settingsOf(workspaceId)),
    changeSettings: async (change) => {
      const current = settingsOf(change.workspaceId);
      if (current.revision !== change.revision) {
        return refused(412, 'precondition_failed');
      }
      if (change.enabled && change.provider === undefined) {
        return refused(409, 'provider_required');
      }
      const next: AssistanceSettings = {
        enabled: change.enabled,
        ...(change.provider === undefined ? {} : { provider: change.provider }),
        revision: current.revision + 1,
        ...(current.spend === undefined ? {} : { spend: current.spend }),
      };
      settings.set(change.workspaceId, next);
      return succeeded(next);
    },
    requestSuggestion: async ({ workspaceId, request }) => {
      if (!settingsOf(workspaceId).enabled) {
        return refused(409, 'assistance_disabled');
      }
      const id = `s-${suggestions.size + 1}`;
      suggestions.set(id, {
        workspaceId,
        processId: request.base.processId,
        data: {
          id,
          status: 'pending',
          partial: false,
          testAnswer: true,
          parts: [],
        },
      });
      return succeeded({ id });
    },
    readSuggestion: async ({ suggestionId, afterPart }) => {
      const found = suggestions.get(suggestionId);
      if (found === undefined) {
        return refused(404, 'not_found');
      }
      const { data } = found;
      const parts =
        data.status === 'cancelled'
          ? []
          : data.parts.filter((part) => part.seq > afterPart);
      return succeeded({ ...data, parts });
    },
    listOpenSuggestions: async ({ workspaceId, processId }) => {
      const open = [...suggestions.values()].filter(
        (item) =>
          item.workspaceId === workspaceId &&
          item.data.status === 'pending' &&
          (processId === undefined || item.processId === processId),
      );
      return succeeded(open.map((item) => item.data.id));
    },
    cancelSuggestion: async ({ suggestionId }) => {
      const item = stored(suggestionId);
      if (item.data.status === 'pending') {
        end(item, { status: 'cancelled' });
      }
      return stateOf(item);
    },
    stopSuggestion: async ({ suggestionId }) => {
      const item = stored(suggestionId);
      if (item.data.status === 'pending') {
        const hasOperation = item.data.parts.some(
          (part) => part.kind === 'operation',
        );
        end(
          item,
          hasOperation
            ? { status: 'ready', partial: true }
            : { status: 'cancelled' },
        );
      }
      return stateOf(item);
    },
    resolveSuggestion: async ({ suggestionId, body }) => {
      const item = suggestions.get(suggestionId);
      if (item === undefined) {
        return refused(404, 'not_found');
      }
      const recorded = item.resolution ?? body.resolution;
      if (recorded !== body.resolution) {
        return refused(409, RESOLUTION_CONFLICT_CODE);
      }
      item.resolution = recorded;
      return succeeded(undefined);
    },
  };
}
