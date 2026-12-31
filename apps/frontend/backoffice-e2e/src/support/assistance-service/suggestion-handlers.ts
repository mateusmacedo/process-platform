import { ServiceRefusal } from '../service-refusal';
import type {
  ServiceHandler,
  ServiceHandlers,
  ServiceRequest,
} from '../service-types';
import type { AssistanceWorld } from './assistance-world';
import type { RequestedSuggestion, StoredSuggestion } from './suggestion-store';

type Handler = ServiceHandler<AssistanceWorld>;

interface Enabled {
  readonly world: AssistanceWorld;
  readonly workspaceId: string;
}

/** A recusa do serviço com a chave do espaço desligada, no pedido e na leitura. */
export function requireEnabled({ world, workspaceId }: Enabled): void {
  if (!world.settings(workspaceId).enabled) {
    throw new ServiceRefusal({
      status: 409,
      code: 'assistance_disabled',
      message: 'A operação assistida está desligada neste espaço.',
    });
  }
}

/** A recusa do pedido novo quando o gasto semeado do mês já alcançou o teto. */
function requireSpendRoom({ world, workspaceId }: Enabled): void {
  const spend = world.spend(workspaceId);
  if (
    spend !== null &&
    spend.spendCommittedMicrosUsd >= spend.spendLimitMicrosUsd
  ) {
    throw new ServiceRefusal({
      status: 409,
      code: 'spend_limit_reached',
      message: 'O limite de gasto do mês foi atingido.',
    });
  }
}

function suggestionOf({
  world,
  params,
}: ServiceRequest<AssistanceWorld>): StoredSuggestion {
  const found = world.suggestions.find(params.suggestionId ?? '');
  if (found === undefined || found.workspaceId !== params.workspaceId) {
    throw new ServiceRefusal({
      status: 404,
      code: 'not_found',
      message: 'O pedido não existe no espaço.',
    });
  }
  return found;
}

const requestSuggestion: Handler = ({ world, params, body }) => {
  const workspaceId = params.workspaceId ?? '';
  requireEnabled({ world, workspaceId });
  requireSpendRoom({ world, workspaceId });
  const request = body as RequestedSuggestion;
  const id = world.suggestions.create({ workspaceId, request });
  return { status: 202, body: { id } };
};

const readSuggestion: Handler = (request) => {
  const suggestion = suggestionOf(request);
  const { id, status, partial, revision, parts } = suggestion;
  const { failure, unknownData, unguaranteedData } = suggestion;
  const { world, params } = request;
  requireEnabled({ world, workspaceId: params.workspaceId ?? '' });
  const afterPart = Number(request.query.get('afterPart') ?? 0);
  const delivered = status === 'cancelled' ? [] : parts;
  return {
    status: 200,
    body: {
      id,
      status,
      partial,
      testAnswer: true,
      revision,
      parts: delivered.filter((part) => part.seq > afterPart),
      ...(failure === undefined ? {} : { failure }),
      ...(unknownData === undefined ? {} : { unknownData }),
      ...(unguaranteedData === undefined
        ? {}
        : { proposal: { unguaranteedData } }),
    },
  };
};

const stopSuggestion: Handler = (request) => {
  const { id } = suggestionOf(request);
  const { status } = request.world.suggestions.stop(id);
  return { status: 200, body: { id, status } };
};

const cancelSuggestion: Handler = (request) => {
  const { id } = suggestionOf(request);
  const { status } = request.world.suggestions.cancel(id);
  return { status: 200, body: { id, status } };
};

const resolveSuggestion: Handler = (request) => {
  const { id } = suggestionOf(request);
  const { resolution } = request.body as { readonly resolution: string };
  if (!request.world.suggestions.resolve({ id, resolution })) {
    throw new ServiceRefusal({
      status: 409,
      code: 'resolution_conflict',
      message: 'Esta sugestão já tem outro desfecho registrado.',
    });
  }
  return { status: 204 };
};

const explainPath: Handler = ({ world, params, query }) => {
  requireEnabled({ world, workspaceId: params.workspaceId ?? '' });
  const cardId = query.get('cardId') ?? '';
  world.explanationRequests.push({ cardId, runId: query.get('runId') });
  if (!world.explains(cardId)) {
    throw new ServiceRefusal({
      status: 503,
      code: 'context_unavailable',
      message: 'Não foi possível ler o que o pedido precisa.',
    });
  }
  const explanation = world.explanation(cardId);
  if (explanation === undefined) {
    throw new ServiceRefusal({
      status: 404,
      code: 'not_found',
      message: 'O cartão não existe no espaço.',
    });
  }
  return { status: 200, body: explanation };
};

export const SUGGESTION_HANDLERS: ServiceHandlers<AssistanceWorld> = {
  'get /assistance/explanations': explainPath,
  'post /assistance/suggestions': requestSuggestion,
  'get /assistance/suggestions/{suggestionId}': readSuggestion,
  'post /assistance/suggestions/{suggestionId}/stop': stopSuggestion,
  'post /assistance/suggestions/{suggestionId}/cancel': cancelSuggestion,
  'post /assistance/suggestions/{suggestionId}/resolution': resolveSuggestion,
};
