import { act, renderHook, waitFor } from '@testing-library/react';
import type { ReactNode } from 'react';

import { failed } from '@/shared/api/api-result';
import {
  connectionRefusal,
  type FakeConnectionApi,
  fakeConnectionApi,
} from '@/shared/api/connection-api-fake';
import { PanelApiProvider } from '@/shared/api/panel-api-context';
import {
  type FakeProcessApi,
  fakeProcessApi,
} from '@/shared/api/process-api-fake';
import { panelApiOf } from '@/shared/process/process-providers-test-kit';

import {
  EMAIL_SEND_V1,
  ERP_CONNECTION,
  HTTP_REQUEST_V1,
  MAIL_CONNECTION,
} from './activity-choices-test-kit';
import { useActivityChoices } from './use-activity-choices';

const WORKSPACE_ID = 'w-1';

interface Services {
  readonly processes: FakeProcessApi;
  readonly connections: FakeConnectionApi;
}

function services(): Services {
  const processes = fakeProcessApi();
  processes.setActivityTypes([HTTP_REQUEST_V1, EMAIL_SEND_V1]);
  const connections = fakeConnectionApi([ERP_CONNECTION, MAIL_CONNECTION]);
  return { processes, connections };
}

interface WrapperProps {
  readonly children: ReactNode;
}

function renderChoices({ processes, connections }: Services) {
  const value = { ...panelApiOf(processes), connections };
  const source = { api: processes, workspaceId: WORKSPACE_ID };
  function wrapper({ children }: Readonly<WrapperProps>) {
    return <PanelApiProvider value={value}>{children}</PanelApiProvider>;
  }
  return renderHook(() => useActivityChoices(source), { wrapper });
}

describe('useActivityChoices', () => {
  it('lê o catálogo de atividades e as conexões do espaço', async () => {
    const { result } = renderChoices(services());

    expect(result.current.activities).toEqual({ kind: 'loading' });
    await waitFor(() => {
      expect(result.current.activities.kind).toBe('ready');
      expect(result.current.connections.kind).toBe('ready');
    });
    expect(result.current).toEqual({
      activities: { kind: 'ready', value: [HTTP_REQUEST_V1, EMAIL_SEND_V1] },
      connections: {
        kind: 'ready',
        value: [ERP_CONNECTION, MAIL_CONNECTION],
      },
    });
  });

  it('mostra a recusa das conexões sem derrubar o catálogo, e lê de novo a pedido', async () => {
    const fakes = services();
    fakes.connections.failNext(
      'listConnections',
      connectionRefusal({ status: 403, code: 'forbidden' }),
    );
    const { result } = renderChoices(fakes);

    await waitFor(() => expect(result.current.connections.kind).toBe('failed'));
    expect(result.current.activities.kind).toBe('ready');
    expect(result.current.connections).toMatchObject({
      message:
        'Você não tem permissão para esta operação nas conexões deste espaço.',
    });
    act(() => {
      const { connections } = result.current;
      if (connections.kind === 'failed') {
        connections.retry();
      }
    });

    await waitFor(() => expect(result.current.connections.kind).toBe('ready'));
  });

  it('mostra a falha do catálogo com o texto do serviço de processos', async () => {
    const fakes = services();
    fakes.processes.failNext('listActivityTypes', failed({ kind: 'timeout' }));
    const { result } = renderChoices(fakes);

    await waitFor(() => expect(result.current.activities.kind).toBe('failed'));
    expect(result.current.activities).toMatchObject({
      message: 'O servidor demorou demais para responder. Tente de novo.',
    });
  });

  it('fica em leitura enquanto não há espaço de trabalho', () => {
    const { result } = renderHook(() => useActivityChoices(null));

    expect(result.current).toEqual({
      activities: { kind: 'loading' },
      connections: { kind: 'loading' },
    });
  });
});
