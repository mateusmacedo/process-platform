import { type ApiFailure, type ApiResult, succeeded } from './api-result';
import type {
  OnPartner,
  PartnerApi,
  PartnerChange,
  PartnerCreation,
  PartnerRemoval,
} from './partner-api';
import type {
  PartnerData,
  PartnerDetails,
  UsingProcess,
} from './partner-contract';
import { refusal } from './process-api-fake';

/** Quando os parceiros do falso foram criados e alterados. */
export const FAKE_PARTNER_TIME = '2026-12-25T12:00:00.000Z';

type PartnerOperation = keyof PartnerApi;

/**
 * O serviço `process` simulado só nos parceiros, em memória: nome único por tipo no espaço, sem diferença de
 * maiúsculas, revisão conferida no `If-Match` e a remoção recusada enquanto um processo usa o parceiro.
 */
export interface FakePartnerApi extends PartnerApi {
  /** Os parceiros guardados, na ordem em que entraram. */
  readonly partners: () => readonly PartnerData[];
  /** Os pedidos recebidos, como chegaram, na ordem. */
  readonly creations: readonly PartnerCreation[];
  readonly changes: readonly PartnerChange[];
  readonly removals: readonly PartnerRemoval[];
  /** Os processos passam a usar o parceiro, como depois de publicar uma versão que o cita. */
  readonly markUsed: (
    partnerId: string,
    processes: readonly UsingProcess[],
  ) => void;
  /** A próxima chamada da operação falha com `failure`; as seguintes voltam ao normal. */
  readonly failNext: (operation: PartnerOperation, failure: ApiFailure) => void;
}

/** Uma empresa do espaço do teste, com os campos trocados pelos de `overrides`. */
export function fakePartner(overrides: Partial<PartnerData> = {}): PartnerData {
  return {
    partnerId: 'partner-1',
    workspaceId: 'w-1',
    type: 'entity',
    name: 'Papelaria Aurora',
    description: null,
    extensionElements: {},
    createdAt: FAKE_PARTNER_TIME,
    updatedAt: FAKE_PARTNER_TIME,
    revision: 1,
    ...overrides,
  };
}

function nameKeyOf({ name }: Pick<PartnerData, 'name'>): string {
  return name.trim().toLowerCase();
}

/** Outro parceiro do mesmo tipo e do mesmo espaço já tem o nome. */
function repeatsName(partner: PartnerData): (other: PartnerData) => boolean {
  return (other) =>
    other.partnerId !== partner.partnerId &&
    other.workspaceId === partner.workspaceId &&
    other.type === partner.type &&
    nameKeyOf(other) === nameKeyOf(partner);
}

export function fakePartnerApi(
  seeds: readonly PartnerData[] = [],
): FakePartnerApi {
  const store = new Map(seeds.map((seed) => [seed.partnerId, seed]));
  const uses = new Map<string, readonly UsingProcess[]>();
  const failures = new Map<PartnerOperation, ApiFailure>();
  const creations: PartnerCreation[] = [];
  const changes: PartnerChange[] = [];
  const removals: PartnerRemoval[] = [];
  let nextId = seeds.length + 1;

  function failureOf(operation: PartnerOperation): ApiFailure | undefined {
    const queued = failures.get(operation);
    failures.delete(operation);
    return queued;
  }

  function save(partner: PartnerData): ApiResult<PartnerData> {
    if ([...store.values()].some(repeatsName(partner))) {
      return refusal(409, 'conflict');
    }
    store.set(partner.partnerId, partner);
    return succeeded(partner);
  }

  /** O parceiro na revisão pedida, ou a recusa do serviço. */
  function stored(request: PartnerRemoval): ApiResult<PartnerData> {
    const current = store.get(request.partnerId);
    if (current === undefined) {
      return refusal(404, 'not_found');
    }
    return request.revision === current.revision
      ? succeeded(current)
      : refusal(412, 'precondition_failed');
  }

  function usesOf(partnerId: string): readonly UsingProcess[] {
    return uses.get(partnerId) ?? [];
  }

  function read({ partnerId }: OnPartner): ApiResult<PartnerDetails> {
    const partner = store.get(partnerId);
    return partner === undefined
      ? refusal(404, 'not_found')
      : succeeded({ ...partner, usedBy: usesOf(partnerId) });
  }

  function create(creation: PartnerCreation): ApiResult<PartnerData> {
    const partnerId = `partner-${nextId}`;
    nextId += 1;
    const { workspaceId, type, name, description = null } = creation;
    return save(
      fakePartner({ partnerId, workspaceId, type, name, description }),
    );
  }

  function change(request: PartnerChange): ApiResult<PartnerData> {
    const found = stored(request);
    if (!found.ok) {
      return found;
    }
    return save({
      ...found.value,
      name: request.name,
      description: request.description === '' ? null : request.description,
      revision: found.value.revision + 1,
    });
  }

  function remove(request: PartnerRemoval): ApiResult<void> {
    const found = stored(request);
    if (!found.ok) {
      return found;
    }
    if (usesOf(request.partnerId).length > 0) {
      return refusal(409, 'partner_in_use');
    }
    store.delete(request.partnerId);
    return succeeded(undefined);
  }

  return {
    partners: () => [...store.values()],
    creations,
    changes,
    removals,
    markUsed: (partnerId, processes) => uses.set(partnerId, processes),
    failNext: (operation, failure) => failures.set(operation, failure),
    listPartners: async ({ workspaceId, type }) => {
      const items = [...store.values()].filter(
        (partner) =>
          partner.workspaceId === workspaceId &&
          (type === undefined || partner.type === type),
      );
      return (
        failureOf('listPartners') ?? succeeded({ items, nextCursor: null })
      );
    },
    readPartner: async (on) => failureOf('readPartner') ?? read(on),
    createPartner: async (creation) => {
      creations.push(creation);
      return failureOf('createPartner') ?? create(creation);
    },
    changePartner: async (request) => {
      changes.push(request);
      return failureOf('changePartner') ?? change(request);
    },
    removePartner: async (request) => {
      removals.push(request);
      return failureOf('removePartner') ?? remove(request);
    },
  };
}
