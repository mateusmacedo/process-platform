import {
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from '@testing-library/react';

import { failed } from '@/shared/api/api-result';
import {
  type FakeProcessApi,
  fakeProcessApi,
} from '@/shared/api/process-api-fake';
import type { VersionSummary } from '@/shared/api/process-contract';

import { payloadOfText } from './document-payload';
import { DOCUMENT_VERSION } from './model/document';
import { serializeDocument } from './model/draft';
import { block } from './model/test-graph';
import { RevisionCompare } from './revision-compare';

const WORKSPACE_ID = 'w-1';

function documentWith(label: string) {
  const text = serializeDocument({
    version: DOCUMENT_VERSION,
    lanes: [],
    graph: {
      nodes: [block({ id: 'review', type: 'task', data: { label } })],
      edges: [],
    },
  });
  return payloadOfText(text) ?? {};
}

function setup() {
  const api = fakeProcessApi([
    {
      name: 'Compras',
      document: documentWith('Revisar o contrato'),
      versions: [
        { document: documentWith('Revisar') },
        { document: documentWith('Revisar') },
      ],
    },
  ]);
  return api;
}

function summaries(api: FakeProcessApi): readonly VersionSummary[] {
  return api.versionsOf('p-1');
}

function renderCompare(
  api: FakeProcessApi,
  versions: readonly VersionSummary[] = summaries(api),
) {
  return render(
    <RevisionCompare
      source={{ api, workspaceId: WORKSPACE_ID }}
      processId="p-1"
      versions={versions}
    />,
  );
}

/** Abre a comparação, que começa recolhida atrás do botão. */
function openCompare() {
  fireEvent.click(screen.getByRole('button', { name: 'Comparar revisões' }));
}

function compareButton() {
  return screen.getByRole('button', { name: 'Comparar' }) as HTMLButtonElement;
}

describe('RevisionCompare', () => {
  it('compara a última versão com o rascunho pelo serviço e mostra o que mudou, com os nomes', async () => {
    const api = setup();
    api.respondComparison(({ from, to }) => ({
      from,
      to,
      nodes: {
        added: [],
        removed: [],
        changed: [{ id: 'review', fields: ['título'] }],
      },
      edges: { added: [], removed: [], changed: [] },
    }));
    renderCompare(api);
    openCompare();

    expect((screen.getByLabelText('Comparar') as HTMLSelectElement).value).toBe(
      '2',
    );
    expect((screen.getByLabelText('com') as HTMLSelectElement).value).toBe(
      'draft',
    );
    fireEvent.click(compareButton());

    const blocks = await screen.findByRole('region', { name: 'Blocos (1)' });
    expect(within(blocks).getByText('Alterado')).toBeTruthy();
    expect(within(blocks).getByText('Revisar o contrato')).toBeTruthy();
    expect(within(blocks).getByText('Mudou: título')).toBeTruthy();
    expect(api.calls).toContain('compareRevisions');
  });

  it('diz quando as duas revisões têm o mesmo processo', async () => {
    renderCompare(setup());
    openCompare();

    fireEvent.click(compareButton());

    expect(await screen.findByText(/mesmo processo/)).toBeTruthy();
  });

  it('mostra as definições que mudaram', async () => {
    const api = setup();
    api.respondComparison(({ from, to }) => ({
      from,
      to,
      nodes: { added: [], removed: [], changed: [] },
      edges: { added: [], removed: [], changed: [] },
      declarations: {
        added: [{ declarationId: 'e-1', name: 'Recusado', kindLabel: 'Erro' }],
        removed: [{ declarationId: 'i-1', name: 'i-1', kindLabel: '' }],
        changed: [],
      },
    }));
    renderCompare(api);
    openCompare();

    fireEvent.click(compareButton());

    const definitions = await screen.findByRole('region', {
      name: 'Definições (2)',
    });
    expect(within(definitions).getByText('Recusado')).toBeTruthy();
    expect(within(definitions).getByText('· Erro')).toBeTruthy();
  });

  it('mostra a interface que mudou e a lista das que o processo oferece', async () => {
    const api = setup();
    api.respondComparison(({ from, to }) => ({
      from,
      to,
      nodes: { added: [], removed: [], changed: [] },
      edges: { added: [], removed: [], changed: [] },
      declarations: {
        added: [
          {
            declarationId: 'i-estoque',
            name: 'Estoque',
            kindLabel: 'Interface',
          },
        ],
        removed: [],
        changed: [
          {
            declarationId: 'supportedInterfaceRefs',
            name: 'Interfaces oferecidas',
            kindLabel: 'Processo',
          },
        ],
      },
    }));
    renderCompare(api);
    openCompare();

    fireEvent.click(compareButton());

    const definitions = await screen.findByRole('region', {
      name: 'Definições (2)',
    });
    const [added, changed] = within(definitions).getAllByRole('listitem');
    expect(added?.textContent).toContain('Estoque · Interface');
    expect(changed?.textContent).toContain('Interfaces oferecidas · Processo');
  });

  it('mostra a conexão que mudou com os nomes das pontas', async () => {
    const api = setup();
    api.respondComparison(({ from, to }) => ({
      from,
      to,
      nodes: { added: [], removed: [], changed: [] },
      edges: { added: ['e-9'], removed: [], changed: [] },
    }));
    renderCompare(api);
    openCompare();

    fireEvent.click(compareButton());

    const connections = await screen.findByRole('region', {
      name: 'Conexões (1)',
    });
    expect(within(connections).getByText('Acrescentado')).toBeTruthy();
    expect(within(connections).getByText('Conexão e-9')).toBeTruthy();
  });

  it('não deixa comparar a revisão com ela mesma e limpa o resultado ao trocar a escolha', async () => {
    renderCompare(setup());
    openCompare();
    fireEvent.click(compareButton());
    await screen.findByText(/mesmo processo/);

    fireEvent.change(screen.getByLabelText('com'), { target: { value: '2' } });

    expect(screen.queryByText(/mesmo processo/)).toBeNull();
    expect(compareButton().disabled).toBe(true);
    fireEvent.change(screen.getByLabelText('Comparar'), {
      target: { value: '1' },
    });
    expect(compareButton().disabled).toBe(false);
  });

  it('mostra a mensagem do serviço quando a comparação falha', async () => {
    const api = setup();
    api.failNext('compareRevisions', failed({ kind: 'timeout' }));
    renderCompare(api);
    openCompare();

    fireEvent.click(compareButton());

    await waitFor(() =>
      expect(screen.getByRole('alert').textContent).toBe(
        'O servidor demorou demais para responder. Tente de novo.',
      ),
    );
  });

  it('marca no seletor a versão desativada', async () => {
    const api = setup();
    await api.deactivateVersion({
      idempotencyKey: 'k-1',
      workspaceId: WORKSPACE_ID,
      processId: 'p-1',
      version: 1,
    });
    renderCompare(api);
    openCompare();

    const options = Array.from(
      (screen.getByLabelText('Comparar') as HTMLSelectElement).options,
    ).map((option) => option.textContent);

    expect(options).toEqual([
      'Versão 1 (desativada)',
      'Versão 2',
      'Rascunho salvo',
    ]);
  });

  it('some quando o processo não tem versão publicada', () => {
    const { container } = renderCompare(setup(), []);

    expect(container.textContent).toBe('');
  });
});
