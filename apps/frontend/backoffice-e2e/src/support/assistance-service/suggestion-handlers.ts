import { ServiceRefusal } from '../service-refusal';
import type {
  ServiceHandler,
  ServiceHandlers,
  ServiceRequest,
} from '../service-types';
import type { AssistanceWorld } from './assistance-world';
import type { RequestedSuggestion, StoredSuggestion } from './suggestion-store';

type Handler = ServiceHandler<AssistanceWorld>;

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
  if (!world.settings(workspaceId).enabled) {
    throw new ServiceRefusal({
      status: 409,
      code: 'assistance_disabled',
      message: 'A operação assistida está desligada neste espaço.',
    });
  }
  const request = body as RequestedSuggestion;
  const id = world.suggestions.create({ workspaceId, request });
  return { status: 202, body: { id } };
};

const readSuggestion: Handler = (request) => {
  const { id, status, partial, revision, parts, failure, unguaranteedData } =
    suggestionOf(request);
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

export const SUGGESTION_HANDLERS: ServiceHandlers<AssistanceWorld> = {
  'post /assistance/suggestions': requestSuggestion,
  'get /assistance/suggestions/{suggestionId}': readSuggestion,
  'post /assistance/suggestions/{suggestionId}/stop': stopSuggestion,
  'post /assistance/suggestions/{suggestionId}/cancel': cancelSuggestion,
  'post /assistance/suggestions/{suggestionId}/resolution': resolveSuggestion,
};
