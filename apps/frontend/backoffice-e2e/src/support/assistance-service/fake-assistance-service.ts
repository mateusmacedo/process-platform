import { join } from 'node:path';
import { workspaceRoot } from '@nx/devkit';
import type { Page } from '@playwright/test';

import { loadOpenApiContract, type OpenApiContract } from '../openapi-contract';
import { installServiceFake, type ServiceFake } from '../openapi-service';
import { isAssistanceCall } from '../panel-api-routes';
import { ServiceRefusal } from '../service-refusal';
import type {
  ServiceAnswer,
  ServiceHandler,
  ServiceHandlers,
} from '../service-types';
import type {
  AssistanceProvider,
  AssistanceWorld,
  StoredSettings,
} from './assistance-world';

const CONTRACT_FILE = {
  path: join(
    workspaceRoot,
    'apps',
    'backend',
    'assistance',
    'openapi',
    'openapi.yaml',
  ),
  id: 'assistance',
};

/** O código que o BFF devolve quando o `assistance` não responde. */
const UNAVAILABLE_CODE = 'assistance_unavailable';

const OK = 200;
const FORBIDDEN = 403;
const CONFLICT = 409;
const PRECONDITION_FAILED = 412;
const PRECONDITION_REQUIRED = 428;
const UNAVAILABLE = 503;

type Handler = ServiceHandler<AssistanceWorld>;

interface SettingsAnswer {
  readonly world: AssistanceWorld;
  readonly workspaceId: string;
  readonly settings: StoredSettings;
}

/** A configuração como o serviço a escreve: sem fornecedor escolhido, sem o campo; o gasto, só a quem administra. */
function settingsAnswer({
  world,
  workspaceId,
  settings,
}: SettingsAnswer): ServiceAnswer {
  const { enabled, provider, revision } = settings;
  const spend = world.manages(workspaceId) ? world.spend(workspaceId) : null;
  return {
    status: OK,
    revision,
    body: {
      enabled,
      ...(provider === undefined ? {} : { provider }),
      ...spend,
    },
  };
}

const readSettings: Handler = ({ world, params }) => {
  const { workspaceId } = params;
  world.reads.push(workspaceId);
  const settings = world.settings(workspaceId);
  return settingsAnswer({ world, workspaceId, settings });
};

interface SettingsBody {
  readonly enabled: boolean;
  readonly provider?: AssistanceProvider;
}

const changeSettings: Handler = (request) => {
  const { world, params, ifMatch, idempotencyKey } = request;
  const { workspaceId } = params;
  const { enabled, provider } = request.body as SettingsBody;
  if (ifMatch === null) {
    throw new ServiceRefusal({
      status: PRECONDITION_REQUIRED,
      code: 'precondition_required',
      message: 'Falta o If-Match.',
    });
  }
  if (!world.manages(workspaceId)) {
    throw new ServiceRefusal({
      status: FORBIDDEN,
      code: 'forbidden',
      message: 'Você não tem permissão neste espaço.',
    });
  }
  if (ifMatch !== world.settings(workspaceId).revision) {
    throw new ServiceRefusal({
      status: PRECONDITION_FAILED,
      code: 'precondition_failed',
      message: 'A configuração mudou depois da leitura.',
    });
  }
  if (enabled && provider === undefined) {
    throw new ServiceRefusal({
      status: CONFLICT,
      code: 'provider_required',
      message: 'Escolha um fornecedor.',
    });
  }
  const settings = { enabled, provider, revision: ifMatch + 1 };
  world.write({ ...settings, workspaceId, idempotencyKey });
  return settingsAnswer({ world, workspaceId, settings });
};

const listSuggestions: Handler = ({ world, params }) => {
  const { workspaceId } = params;
  world.reads.push(workspaceId);
  if (!world.listsSuggestions(workspaceId)) {
    throw new ServiceRefusal({
      status: UNAVAILABLE,
      code: UNAVAILABLE_CODE,
      message: 'Não foi possível conferir a permissão.',
    });
  }
  const items = world.pending(workspaceId).map((id) => ({ id }));
  return { status: OK, body: { items } };
};

// NOTE: só as operações que a tela chama; pedir, ler, cancelar e parar uma sugestão entram com a tela delas.
const HANDLERS: ServiceHandlers<AssistanceWorld> = {
  'get /assistance/settings': readSettings,
  'put /assistance/settings': changeSettings,
  'get /assistance/suggestions': listSuggestions,
};

let sharedContract: OpenApiContract | null = null;

function contractOnce(): OpenApiContract {
  if (sharedContract === null) {
    sharedContract = loadOpenApiContract(CONTRACT_FILE);
  }
  return sharedContract;
}

export interface AssistanceServiceParams {
  readonly page: Page;
  readonly world: AssistanceWorld;
  readonly admits?: (workspaceId: string) => boolean;
}

/** Liga o `assistance` simulado às rotas `/panel-api/v1/workspaces/{id}/assistance/...`, conferidas contra o contrato. */
export function installAssistanceService({
  page,
  world,
  admits,
}: AssistanceServiceParams): Promise<ServiceFake> {
  return installServiceFake({
    page,
    world,
    contract: contractOnce(),
    handlers: HANDLERS,
    owns: isAssistanceCall,
    unavailableCode: UNAVAILABLE_CODE,
    admits,
    refusesReusedKey: true,
  });
}
