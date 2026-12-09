import { API_ERROR_MESSAGES, failed } from '@/shared/api/api-result';
import {
  FAKE_PROCESS_TIME,
  type FakeProcessApi,
  fakeProcessApi,
} from '@/shared/api/process-api-fake';

import {
  FAKE_WORKSPACE_ID,
  type FakeBoardService,
  fakeBoardService,
} from './board-service-fake';
import { type FakeServiceBoard, serviceCard } from './board-service-records';
import type { ProcessVersion } from './catalog';
import { begin } from './engine-test-kit';
import { linearPlan } from './engine-test-plans';
import {
  loadRemoteRunView,
  type PlanOfDocument,
  type RemoteRunView,
  type RunViewApi,
} from './run-view-http';

const AT = '2026-11-26T12:00:00.000Z';

/** Execução parada na primeira etapa do roteiro em linha. */
const run = begin(linearPlan);

const DOCUMENT = { version: 2, marca: 'desenho publicado' };

const version: ProcessVersion = {
  version: run.version,
  publishedAt: FAKE_PROCESS_TIME,
  documentText: JSON.stringify(DOCUMENT),
  plan: linearPlan,
};

const planOf: PlanOfDocument = (document) =>
  document.marca === undefined ? null : linearPlan;

const board: FakeServiceBoard = {
  id: 'board-1',
  name: 'Quadro principal',
  codePrefix: 'VD',
  columns: [
    {
      id: 'doing',
      cards: [
        serviceCard({
          id: 'card-1',
          title: 'Atender o pedido',
          number: 1,
          process: run,
        }),
        serviceCard({ id: 'card-2', title: 'Sem processo', number: 2 }),
      ],
    },
  ],
  archived: [
    serviceCard({
      id: 'card-3',
      title: 'Pedido antigo',
      number: 3,
      process: run,
    }),
  ],
};

const otherBoard: FakeServiceBoard = {
  id: 'board-2',
  name: 'Suporte',
  columns: [
    {
      id: 'todo',
      cards: [serviceCard({ id: 'card-7', title: 'Noutro quadro', number: 7 })],
    },
  ],
};

interface Server extends RunViewApi {
  readonly service: FakeBoardService;
  readonly processes: FakeProcessApi;
}

function server(versionCount = 1): Server {
  const service = fakeBoardService({ boards: [board, otherBoard] });
  return {
    service,
    board: service.board,
    cards: service.cards,
    processes: fakeProcessApi([
      {
        id: run.definitionId,
        name: run.name,
        document: DOCUMENT,
        versions: Array.from({ length: versionCount }, () => ({
          document: DOCUMENT,
        })),
      },
    ]),
  };
}

interface LoadParams {
  readonly api: Server;
  readonly boardId?: string;
  readonly cardId?: string;
  readonly workspaceId?: string;
}

function load(params: LoadParams): Promise<RemoteRunView> {
  const {
    api,
    boardId = 'board-1',
    cardId = 'card-1',
    workspaceId = FAKE_WORKSPACE_ID,
  } = params;
  return loadRemoteRunView({
    api,
    workspaceId,
    ref: { boardId, cardId },
    at: AT,
    planOf,
  });
}

describe('loadRemoteRunView', () => {
  it('monta a situação com o card do serviço, o prefixo do quadro e o desenho da versão do processo', async () => {
    const result = await load({ api: server() });

    expect(result).toEqual({
      kind: 'ready',
      view: {
        ref: 'board-1:card-1',
        definitionId: run.definitionId,
        version: run.version,
        processName: run.name,
        cardLabel: 'VD-1 Atender o pedido',
        backHref: '/quadro?quadro=board-1&card=VD-1',
        run,
        savedAt: AT,
      },
      version,
    });
  });

  it('lê o quadro e o card no workspace ativo, e depois só a versão do processo da execução', async () => {
    const api = server();

    await load({ api });

    expect(api.service.calls).toEqual([
      { operation: 'viewBoard', target: 'board-1' },
      { operation: 'viewCard', target: 'card-1' },
    ]);
    expect(api.processes.calls).toEqual([
      `readVersion:${run.definitionId}@${run.version}`,
    ]);
  });

  it('acha também o card arquivado', async () => {
    const result = await load({ api: server(), cardId: 'card-3' });

    expect(result).toMatchObject({
      kind: 'ready',
      view: { cardLabel: 'VD-3 Pedido antigo' },
    });
  });

  it('diz que o quadro não existe', async () => {
    expect(await load({ api: server(), boardId: 'board-9' })).toEqual({
      kind: 'no-board',
    });
  });

  it('não acha o quadro de outro workspace', async () => {
    expect(await load({ api: server(), workspaceId: 'ws-2' })).toEqual({
      kind: 'no-board',
    });
  });

  it('devolve a falha com a mensagem da API quando o quadro não pode ser lido', async () => {
    const api = server();
    api.service.failNext({ operation: 'viewBoard', kind: 'network' });

    expect(await load({ api })).toEqual({
      kind: 'failed',
      message: API_ERROR_MESSAGES.network,
    });
  });

  it('diz que o card não está no quadro, com a volta ao quadro', async () => {
    expect(await load({ api: server(), cardId: 'card-9' })).toEqual({
      kind: 'no-card',
      boardHref: '/quadro?quadro=board-1',
    });
  });

  it('diz que o card não está no quadro quando ele é de outro quadro', async () => {
    expect(await load({ api: server(), cardId: 'card-7' })).toEqual({
      kind: 'no-card',
      boardHref: '/quadro?quadro=board-1',
    });
  });

  it('devolve a falha com a mensagem da API quando o card não pode ser lido', async () => {
    const api = server();
    api.service.failNext({ operation: 'viewCard', kind: 'timeout' });

    expect(await load({ api })).toEqual({
      kind: 'failed',
      message: API_ERROR_MESSAGES.timeout,
    });
  });

  it('diz que o card não tem processo, sem ler versão nenhuma', async () => {
    const api = server();

    const result = await load({ api, cardId: 'card-2' });

    expect(result).toEqual({
      kind: 'no-run',
      cardLabel: 'VD-2 Sem processo',
      backHref: '/quadro?quadro=board-1&card=VD-2',
    });
    expect(api.processes.calls).toEqual([]);
  });

  it('diz que falta o desenho quando o servidor não tem o processo', async () => {
    const api = server();
    api.processes.drop(run.definitionId);

    const result = await load({ api });

    expect(result).toMatchObject({
      kind: 'no-version',
      view: { processName: run.name, version: run.version },
    });
  });

  it('diz que falta o desenho quando o processo não tem a versão da execução', async () => {
    const api = server(0);

    expect(await load({ api })).toMatchObject({ kind: 'no-version' });
  });

  it('diz que falta o desenho quando o serviço devolve um desenho que o roteiro não lê', async () => {
    const api = server();

    const result = await loadRemoteRunView({
      api,
      workspaceId: FAKE_WORKSPACE_ID,
      ref: { boardId: 'board-1', cardId: 'card-1' },
      at: AT,
      planOf: () => null,
    });

    expect(result).toMatchObject({ kind: 'no-version' });
  });

  it('devolve a falha com a mensagem da API quando a versão não pode ser lida', async () => {
    const api = server();
    api.processes.failNext('readVersion', failed({ kind: 'timeout' }));

    expect(await load({ api })).toEqual({
      kind: 'failed',
      message: API_ERROR_MESSAGES.timeout,
    });
  });
});
