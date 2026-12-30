import { fireEvent, screen, waitFor, within } from '@testing-library/react';

import { failed } from '@/shared/api/api-result';
import { fakeProcessApi } from '@/shared/api/process-api-fake';
import { fakeRun, fakeRunApi } from '@/shared/api/run-api-fake';
import { fakeChildActivation, fakeChildRun } from '@/shared/api/run-child-fake';
import type { RunData } from '@/shared/api/run-contract';

import { payloadOfText } from '../document-payload';
import { DOCUMENT_VERSION } from '../model/document';
import { serializeDocument } from '../model/draft';
import { block, link } from '../model/test-graph';
import { mockReactFlow } from '../react-flow-test-setup';
import { renderRunScreen } from './run-screen-test-kit';
import { RunsView } from './runs-view';

vi.mock('next/navigation', () => ({
  useSearchParams: () => new URLSearchParams(window.location.search),
}));

mockReactFlow();

const MOTHER_DRAWING = payloadOfText(
  serializeDocument({
    version: DOCUMENT_VERSION,
    lanes: [],
    graph: {
      nodes: [
        block({ id: 'start', type: 'start', data: { label: 'Início' } }),
        block({
          id: 'sub-1',
          type: 'subprocess',
          data: { label: 'Cobrança' },
        }),
        block({ id: 'end', type: 'end', data: { label: 'Fim' } }),
      ],
      edges: [
        link({ source: 'start', target: 'sub-1' }),
        link({ source: 'sub-1', target: 'end' }),
      ],
    },
  }),
);
const CHILD_DRAWING = payloadOfText(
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
const WAITING_MOTHER = fakeRun({ activations: [fakeChildActivation()] });

function openAddress(runId: string): void {
  window.history.replaceState(null, '', `/processos/execucao?run=${runId}`);
}

function renderRuns(runs: readonly RunData[], failChildren = false) {
  const api = fakeRunApi(runs);
  if (failChildren) {
    api.failNext('listChildren', failed({ kind: 'server', status: 500 }));
  }
  renderRunScreen({
    runs: api,
    processes: fakeProcessApi([
      {
        id: 'p-1',
        name: 'Compras',
        versions: [{ document: MOTHER_DRAWING ?? {} }],
      },
      {
        id: 'p-2',
        name: 'Cobrança',
        versions: [{ document: CHILD_DRAWING ?? {} }],
      },
    ]),
    children: <RunsView />,
  });
  return api;
}

afterEach(() => window.history.replaceState(null, '', '/processos/execucao'));

describe('RunsView: execução mãe, com a etapa que espera a filha', () => {
  it('mostra no painel do bloco de subprocesso o estado da filha e o link para abri-la', async () => {
    openAddress('run-1');
    renderRuns([WAITING_MOTHER, fakeChildRun({ lifecycle: 'paused' })]);

    fireEvent.click(
      await screen.findByRole('group', { name: /Cobrança, etapa atual$/ }),
    );

    const section = await screen.findByRole('region', {
      name: 'Execução filha',
    });
    await waitFor(() =>
      expect(
        within(section).getByText(
          'Espera a execução filha terminar. Estado da filha: Pausada.',
        ),
      ).toBeTruthy(),
    );
    expect(
      within(section)
        .getByRole('link', { name: 'Abrir a execução filha' })
        .getAttribute('href'),
    ).toBe('/processos/execucao?run=run-2&espaco=w-1');
  });

  it('sem conseguir ler a filha, diz só que a etapa a espera e mantém o link', async () => {
    openAddress('run-1');
    renderRuns([WAITING_MOTHER, fakeChildRun()], true);

    fireEvent.click(
      await screen.findByRole('group', { name: /Cobrança, etapa atual$/ }),
    );

    const section = await screen.findByRole('region', {
      name: 'Execução filha',
    });
    expect(
      within(section).getByText('Espera a execução filha terminar.'),
    ).toBeTruthy();
    expect(
      within(section).getByRole('link', { name: 'Abrir a execução filha' }),
    ).toBeTruthy();
  });

  it('não traz o link da execução mãe nem o selo de filha', async () => {
    openAddress('run-1');
    renderRuns([WAITING_MOTHER, fakeChildRun()]);

    await screen.findByRole('group', { name: /Cobrança, etapa atual$/ });

    expect(screen.queryByRole('link', { name: 'Execução mãe' })).toBeNull();
    expect(screen.queryByText('Execução filha')).toBeNull();
    expect(
      screen.getByRole('button', { name: 'Pausar processo' }),
    ).toBeTruthy();
  });
});

describe('RunsView: execução filha', () => {
  it('leva à execução mãe ao lado de "Todas as execuções" e se diz filha', async () => {
    openAddress('run-2');
    renderRuns([WAITING_MOTHER, fakeChildRun()]);

    const mother = await screen.findByRole('link', { name: 'Execução mãe' });

    expect(mother.getAttribute('href')).toBe(
      '/processos/execucao?run=run-1&espaco=w-1',
    );
    expect(
      screen.getByRole('link', { name: 'Todas as execuções' }),
    ).toBeTruthy();
    expect(await screen.findByText('Execução filha')).toBeTruthy();
  });

  it('não oferece pausar nem retomar e deixa cancelar com o aviso de que vira intervenção na mãe', async () => {
    openAddress('run-2');
    const api = renderRuns([WAITING_MOTHER, fakeChildRun()]);

    const cancel = await screen.findByRole('button', {
      name: 'Cancelar processo',
    });

    expect(
      screen.queryByRole('button', { name: 'Pausar processo' }),
    ).toBeNull();
    expect(
      screen.queryByRole('button', { name: 'Retomar processo' }),
    ).toBeNull();
    expect(
      screen.getByText(/Esta é uma execução filha: pausar e retomar/),
    ).toBeTruthy();
    fireEvent.click(cancel);
    const dialog = await screen.findByRole('dialog');
    expect(
      within(dialog).getByText(
        /o cancelamento abre uma intervenção na execução mãe/,
      ),
    ).toBeTruthy();
    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Cancelar processo' }),
    );
    await waitFor(() =>
      expect(api.interventions).toMatchObject([
        { runId: 'run-2', kind: 'cancel' },
      ]),
    );
  });

  it('mantém o link da execução mãe mesmo quando a execução da mãe não está mais no espaço', async () => {
    openAddress('run-2');
    renderRuns([fakeChildRun()]);

    expect(
      (await screen.findByRole('link', { name: 'Execução mãe' })).getAttribute(
        'href',
      ),
    ).toBe('/processos/execucao?run=run-1&espaco=w-1');
  });
});
