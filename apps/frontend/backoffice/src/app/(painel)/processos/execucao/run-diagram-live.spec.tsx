import {
  act,
  fireEvent,
  screen,
  waitFor,
  within,
} from '@testing-library/react';

import { failed } from '@/shared/api/api-result';
import { fakeProcessApi } from '@/shared/api/process-api-fake';
import { RealtimeProvider } from '@/shared/api/realtime-context';
import { changeOf, createFakeChannel } from '@/shared/api/realtime-test-kit';
import {
  fakeRun,
  fakeRunApi,
  fakeTimelineEntry,
} from '@/shared/api/run-api-fake';

import { payloadOfText } from '../document-payload';
import { DOCUMENT_VERSION } from '../model/document';
import { serializeDocument } from '../model/draft';
import { block, link } from '../model/test-graph';
import { mockReactFlow } from '../react-flow-test-setup';
import { RunDiagram } from './run-diagram';
import { renderRunScreen } from './run-screen-test-kit';

mockReactFlow();

const DRAWING = payloadOfText(
  serializeDocument({
    version: DOCUMENT_VERSION,
    lanes: [],
    graph: {
      nodes: [
        block({ id: 'start', type: 'start', data: { label: 'Início' } }),
        block({ id: 'end', type: 'end', data: { label: 'Fim' } }),
      ],
      edges: [link({ source: 'start', target: 'end' })],
    },
  }),
);

function setup() {
  const runs = fakeRunApi([fakeRun()]);
  runs.setTimeline('run-1', [
    fakeTimelineEntry({ eventId: 'e-3', occurredAt: '2026-12-10T12:00:00Z' }),
    fakeTimelineEntry({ eventId: 'e-2', occurredAt: '2026-12-10T11:00:00Z' }),
    fakeTimelineEntry({ eventId: 'e-1', occurredAt: '2026-12-10T10:00:00Z' }),
  ]);
  runs.setPageSize(1);
  const viewRun = vi.spyOn(runs, 'viewRun');
  const listTimeline = vi.spyOn(runs, 'listTimeline');
  const channel = createFakeChannel();
  renderRunScreen({
    runs,
    processes: fakeProcessApi([
      { id: 'p-1', name: 'Compras', versions: [{ document: DRAWING ?? {} }] },
    ]),
    children: (
      <RealtimeProvider value={channel}>
        <RunDiagram runId="run-1" />
      </RealtimeProvider>
    ),
  });
  return { runs, viewRun, listTimeline, channel };
}

function timelineItems() {
  const details = screen.getByText('Linha do tempo').closest('details');
  return within(details as HTMLElement).queryAllByRole('listitem');
}

describe('RunDiagram: linha do tempo e tempo real', () => {
  it('lê só a primeira página da linha do tempo e traz a seguinte quando a pessoa pede', async () => {
    const { listTimeline } = setup();
    await screen.findByRole('heading', { name: 'Compras' });

    expect(listTimeline).toHaveBeenCalledTimes(1);
    expect(timelineItems()).toHaveLength(1);

    fireEvent.click(
      screen.getByRole('button', { name: 'Ver registros mais antigos' }),
    );

    await waitFor(() => expect(timelineItems()).toHaveLength(2));
    expect(listTimeline).toHaveBeenCalledTimes(2);
  });

  it('mostra o erro da página seguinte, mantém o lido e tenta de novo', async () => {
    const { runs } = setup();
    await screen.findByRole('heading', { name: 'Compras' });
    runs.failNext('listTimeline', failed({ kind: 'server' }));

    fireEvent.click(
      screen.getByRole('button', { name: 'Ver registros mais antigos' }),
    );

    expect(await screen.findByRole('alert')).toBeTruthy();
    expect(timelineItems()).toHaveLength(1);

    fireEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }));

    await waitFor(() => expect(timelineItems()).toHaveLength(2));
    expect(screen.queryByRole('alert')).toBeNull();
  });

  it('relê a execução com as páginas que já estavam na tela', async () => {
    const { viewRun, listTimeline, channel } = setup();
    await screen.findByRole('heading', { name: 'Compras' });
    fireEvent.click(
      screen.getByRole('button', { name: 'Ver registros mais antigos' }),
    );
    await waitFor(() => expect(timelineItems()).toHaveLength(2));
    await waitFor(() => expect(channel.opened).toHaveLength(1));

    act(() => channel.listener().change(changeOf('run', 'run-1', 2)));

    await waitFor(() => expect(viewRun).toHaveBeenCalledTimes(2));
    await waitFor(() => expect(listTimeline).toHaveBeenCalledTimes(4));
    expect(timelineItems()).toHaveLength(2);
  });

  it('abre a conexão da execução e mostra "Reconectando…" enquanto ela tenta voltar', async () => {
    const { channel } = setup();
    await screen.findByRole('heading', { name: 'Compras' });

    await waitFor(() => expect(channel.opened).toHaveLength(1));
    expect(channel.opened[0]).toMatchObject({ resources: ['run:run-1'] });

    act(() => channel.listener().status('reconnecting'));
    expect(screen.getByText('Reconectando…')).toBeTruthy();

    act(() => channel.listener().status('open'));
    expect(screen.queryByText('Reconectando…')).toBeNull();
  });

  it('relê a execução no reset e na volta de uma queda, mas não numa revisão repetida', async () => {
    const { viewRun, channel } = setup();
    await screen.findByRole('heading', { name: 'Compras' });
    await waitFor(() => expect(channel.opened).toHaveLength(1));
    act(() => channel.listener().change(changeOf('run', 'run-1', 2)));
    await waitFor(() => expect(viewRun).toHaveBeenCalledTimes(2));

    act(() => channel.listener().change(changeOf('run', 'run-1', 2)));
    act(() => channel.listener().reset());
    await waitFor(() => expect(viewRun).toHaveBeenCalledTimes(3));

    act(() => channel.listener().ready({ afterDrop: true }));
    await waitFor(() => expect(viewRun).toHaveBeenCalledTimes(4));
  });
});
