import { join } from 'node:path';

import { workspaceRoot } from '@nx/devkit';
import type { Page } from '@playwright/test';

import { loadOpenApiContract, type OpenApiContract } from './openapi-contract';
import { installServiceFake, type ServiceFake } from './openapi-service';
import type { ServiceHandlers } from './service-types';

const CONTRACT_FILE = {
  path: join(
    workspaceRoot,
    'apps',
    'backend',
    'backoffice-bff',
    'openapi',
    'openapi.yaml',
  ),
  id: 'backoffice-bff-client-events',
};
const CLIENT_EVENTS_PATH = '/panel-api/v1/client-events';
const UNAVAILABLE_CODE = 'identity_unavailable';

/** Um evento do relato, com os campos do tipo dele. */
export type ClientEventRecord = Readonly<Record<string, unknown>>;

interface ClientEventReport {
  readonly events: readonly ClientEventRecord[];
}

/** O que o painel relatou ao BFF, na ordem em que chegou. */
export class ClientEventLog {
  readonly events: ClientEventRecord[] = [];

  record(report: ClientEventReport): void {
    this.events.push(...report.events);
  }

  ofKind(kind: string): readonly ClientEventRecord[] {
    return this.events.filter((event) => event.kind === kind);
  }
}

const HANDLERS: ServiceHandlers<ClientEventLog> = {
  'post /v1/client-events': ({ world, body }) => {
    world.record(body as ClientEventReport);
    return { status: 204 };
  },
};

let sharedContract: OpenApiContract | null = null;

function contractOnce(): OpenApiContract {
  if (sharedContract === null) {
    sharedContract = loadOpenApiContract(CONTRACT_FILE);
  }
  return sharedContract;
}

export interface ClientEventsParams {
  readonly page: Page;
  readonly log: ClientEventLog;
}

/** O relato de erro do navegador simulado: guarda o que a página mandou, conferido no OpenAPI do BFF. */
export function installClientEvents({
  page,
  log,
}: ClientEventsParams): Promise<ServiceFake> {
  return installServiceFake({
    page,
    world: log,
    contract: contractOnce(),
    handlers: HANDLERS,
    owns: ({ url }) => url.pathname === CLIENT_EVENTS_PATH,
    unavailableCode: UNAVAILABLE_CODE,
  });
}
