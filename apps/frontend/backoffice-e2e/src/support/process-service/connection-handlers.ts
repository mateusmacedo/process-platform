import { ServiceRefusal } from '../service-refusal';
import type { ServiceAnswer } from '../service-types';
import { activityCatalog } from './activity-catalog';
import { changeOf, creationOf } from './connection-input';
import type { StoredConnection } from './connections';
import {
  bodyOf,
  expectPrecondition,
  expectRevision,
  type ProcessHandlers,
  type ProcessRequest,
} from './request';
import { embeddedInterfaces } from './service-interfaces';

const OK = 200;
const CREATED = 201;
const NO_CONTENT = 204;
const CONFLICT = 409;

function refuseNameTaken(): never {
  throw new ServiceRefusal({
    status: CONFLICT,
    code: 'connection_name_taken',
    message: 'Outra conexão do workspace já tem esse nome.',
  });
}

function refuseInUse(): never {
  throw new ServiceRefusal({
    status: CONFLICT,
    code: 'connection_in_use',
    message: 'Uma versão publicada de um processo usa a conexão.',
  });
}

interface NameCheck {
  readonly request: ProcessRequest;
  readonly name: string;
  /** A conexão que está sendo alterada, que não conta como dona do nome. */
  readonly own?: StoredConnection;
}

function checkNameFree({ request, name, own }: NameCheck): void {
  const owner = request.world.connections.nameTakenBy(name);
  if (owner !== undefined && owner.connectionId !== own?.connectionId) {
    refuseNameTaken();
  }
}

/** A conexão do caminho, depois do `If-Match` (`428`), da existência (`404`) e da revisão (`412`), nessa ordem. */
function connectionToChange(request: ProcessRequest): StoredConnection {
  expectPrecondition(request);
  const stored = request.world.connections.get(request.params.connectionId);
  expectRevision({ request, current: stored.revision });
  return stored;
}

function listConnections(request: ProcessRequest): ServiceAnswer {
  return { status: OK, body: { items: request.world.connections.all() } };
}

function createConnection(request: ProcessRequest): ServiceAnswer {
  const creation = creationOf(bodyOf(request));
  checkNameFree({ request, name: creation.settings.name });
  const created = request.world.connections.create(creation);
  return { status: CREATED, body: created, revision: created.revision };
}

function viewConnection(request: ProcessRequest): ServiceAnswer {
  const stored = request.world.connections.get(request.params.connectionId);
  return { status: OK, body: stored, revision: stored.revision };
}

function changeConnection(request: ProcessRequest): ServiceAnswer {
  const current = connectionToChange(request);
  const change = changeOf({ current, body: bodyOf(request) });
  checkNameFree({ request, name: change.settings.name, own: current });
  const changed = request.world.connections.update({ current, ...change });
  return { status: OK, body: changed, revision: changed.revision };
}

function removeConnection(request: ProcessRequest): ServiceAnswer {
  const current = connectionToChange(request);
  if (request.world.connections.isInUse(current.connectionId)) {
    refuseInUse();
  }
  request.world.connections.remove(current.connectionId);
  return { status: NO_CONTENT };
}

function listActivityTypes(): ServiceAnswer {
  const items = activityCatalog();
  return { status: OK, body: { items, interfaces: embeddedInterfaces(items) } };
}

/** O catálogo das atividades automáticas e as conexões do workspace: lista, criação, leitura, alteração e remoção. */
export const CONNECTION_HANDLERS: ProcessHandlers = {
  'get /activity-types': listActivityTypes,
  'get /connections': listConnections,
  'post /connections': createConnection,
  'get /connections/{connectionId}': viewConnection,
  'patch /connections/{connectionId}': changeConnection,
  'delete /connections/{connectionId}': removeConnection,
};
