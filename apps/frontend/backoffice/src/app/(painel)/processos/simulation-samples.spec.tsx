import { fireEvent, render, screen } from '@testing-library/react';
import type { ReactNode } from 'react';
import { SessionProvider } from '@/core/session/session-context';
import { failed } from '@/shared/api/api-result';
import { refusal } from '@/shared/api/process-api-fake';
import { fakeSampleSets } from '@/shared/api/sample-set-fake';
import { SimulationSamples } from './simulation-samples';
import type { SampleSetService } from './use-sample-sets';
import type { SimulationState } from './use-simulation';

const ON = { workspaceId: 'w-1', processId: 'p-1' };

const DOCUMENT = {
  graph: {
    nodes: [{ id: 'n-1', data: { label: 'Aprovar', fields: [{ id: 'ok' }] } }],
    edges: [],
  },
} as never;

function serviceOf(begin: Parameters<typeof fakeSampleSets>[0]) {
  const api = fakeSampleSets(begin, refusal);
  const service: SampleSetService = {
    list: () => api.listSampleSets(ON),
    read: (sampleSetId) => api.readSampleSet({ ...ON, sampleSetId }),
    create: (write) => api.createSampleSet({ ...ON, ...write }),
    change: (write) => api.changeSampleSet({ ...ON, ...write }),
    remove: (target) => api.removeSampleSet({ ...ON, ...target }),
  };
  return service;
}

function simulationOf(overrides: Partial<SimulationState> = {}) {
  return {
    choosing: false,
    result: { issues: [] },
    content: {
      answers: [{ type: 'complete', step: 's-1', values: { gone: 'x' } }],
    },
    replay: vi.fn(),
    ...overrides,
  } as unknown as SimulationState;
}

interface Permitted {
  readonly children: ReactNode;
  readonly permissions?: readonly string[];
}

function Session({
  children,
  permissions = ['processes:update'],
}: Readonly<Permitted>) {
  const value = { permissions: new Set(permissions) } as never;
  return <SessionProvider value={value}>{children}</SessionProvider>;
}

function show(service: SampleSetService, simulation = simulationOf()) {
  render(
    <Session>
      <SimulationSamples
        service={service}
        document={DOCUMENT}
        simulation={simulation}
      />
    </Session>,
  );
  return simulation;
}

async function saveAs(name: string) {
  fireEvent.click(
    await screen.findByRole('button', { name: 'Guardar como exemplo' }),
  );
  fireEvent.change(screen.getByRole('textbox', { name: 'Nome do conjunto' }), {
    target: { value: name },
  });
  fireEvent.click(screen.getByRole('button', { name: 'Guardar' }));
}

describe('conjuntos de exemplo na simulação', () => {
  it('mostra a espera e depois que não há conjunto, com o aviso', async () => {
    show(serviceOf(() => undefined));

    expect(
      screen.getByText('Carregando os conjuntos de exemplo…'),
    ).toBeDefined();
    expect(await screen.findByText('Nenhum conjunto guardado')).toBeDefined();
    expect(screen.getByText(/^Use dados fictícios/)).toBeDefined();
  });

  it('oferece tentar de novo quando a lista não vem', async () => {
    let fail = true;
    show(
      serviceOf(() =>
        fail ? failed({ kind: 'server', status: 500 }) : undefined,
      ),
    );
    const retry = await screen.findByRole('button', { name: 'Tentar de novo' });
    fail = false;

    fireEvent.click(retry);

    expect(await screen.findByText('Nenhum conjunto guardado')).toBeDefined();
  });

  it('guarda, carrega, avisa a resposta sem campo, atualiza e exclui', async () => {
    const simulation = show(serviceOf(() => undefined));

    await saveAs('Feliz');
    expect(await screen.findByText('Conjunto "Feliz" guardado.')).toBeDefined();

    fireEvent.click(screen.getByRole('button', { name: 'Carregar' }));
    expect(
      await screen.findByText('Respostas sem campo no desenho: gone.'),
    ).toBeDefined();
    expect(simulation.replay).toHaveBeenCalledOnce();

    fireEvent.click(screen.getByRole('button', { name: 'Atualizar exemplo' }));
    await screen.findByText('Conjunto "Feliz" atualizado.');
    fireEvent.click(screen.getByRole('button', { name: 'Excluir' }));
    fireEvent.click(screen.getByRole('button', { name: 'Excluir conjunto' }));

    expect(await screen.findByText('Conjunto "Feliz" excluído.')).toBeDefined();
    expect(screen.getByText('Nenhum conjunto guardado')).toBeDefined();
  });

  it('diz que o nome já existe', async () => {
    show(serviceOf(() => undefined));
    await saveAs('Feliz');
    await screen.findByText('Conjunto "Feliz" guardado.');

    await saveAs('Feliz');

    expect(
      await screen.findByText(
        'Já existe um conjunto de exemplo com esse nome.',
      ),
    ).toBeDefined();
  });

  it('diz que o conjunto mudou em outro lugar ao atualizar', async () => {
    const service = serviceOf(() => undefined);
    show({
      ...service,
      change: async () => refusal(412, 'precondition_failed'),
    });
    await saveAs('Feliz');
    await screen.findByText('Conjunto "Feliz" guardado.');

    fireEvent.click(screen.getByRole('button', { name: 'Atualizar exemplo' }));

    expect((await screen.findByRole('alert')).textContent).toContain(
      'Este conjunto de exemplo mudou em outro lugar depois que você o abriu. A lista foi relida: confira e tente de novo.',
    );
    expect(screen.queryByText('Conjunto "Feliz" atualizado.')).toBeNull();
  });

  it('relê a lista depois do 412 e a nova atualização grava', async () => {
    const service = serviceOf(() => undefined);
    show(service);
    await saveAs('Feliz');
    await screen.findByText('Conjunto "Feliz" guardado.');
    await service.change({
      sampleSetId: 'set-1',
      revision: 1,
      name: 'Feliz',
      answers: [],
      idempotencyKey: 'k-outra-aba',
    });

    fireEvent.click(screen.getByRole('button', { name: 'Atualizar exemplo' }));
    await screen.findByRole('alert');
    fireEvent.click(
      await screen.findByRole('button', { name: 'Atualizar exemplo' }),
    );

    expect(
      await screen.findByText('Conjunto "Feliz" atualizado.'),
    ).toBeDefined();
  });

  it('não diz que releu a lista quando a releitura falha', async () => {
    let reading = true;
    const service = serviceOf((operation) =>
      operation === 'listSampleSets' && !reading
        ? failed({ kind: 'server', status: 500 })
        : undefined,
    );
    show({
      ...service,
      change: async () => refusal(412, 'precondition_failed'),
    });
    await saveAs('Feliz');
    await screen.findByText('Conjunto "Feliz" guardado.');
    reading = false;

    fireEvent.click(screen.getByRole('button', { name: 'Atualizar exemplo' }));

    expect(
      await screen.findByRole('button', { name: 'Tentar de novo' }),
    ).toBeDefined();
    expect(screen.queryByText(/A lista foi relida/)).toBeNull();
  });

  it('não exclui sobre revisão velha e, relida a lista, exclui', async () => {
    const service = serviceOf(() => undefined);
    show(service);
    await saveAs('Feliz');
    await screen.findByText('Conjunto "Feliz" guardado.');
    await service.change({
      sampleSetId: 'set-1',
      revision: 1,
      name: 'Feliz',
      answers: [],
      idempotencyKey: 'k-outra-aba',
    });
    async function exclude() {
      fireEvent.click(await screen.findByRole('button', { name: 'Excluir' }));
      fireEvent.click(screen.getByRole('button', { name: 'Excluir conjunto' }));
    }

    await exclude();
    expect((await screen.findByRole('alert')).textContent).toContain(
      'A lista foi relida',
    );
    await exclude();

    expect(await screen.findByText('Conjunto "Feliz" excluído.')).toBeDefined();
  });

  it('mantém o conjunto quando a exclusão encontra outra revisão, e repete a chave', async () => {
    const service = serviceOf(() => undefined);
    const remove = vi.fn<SampleSetService['remove']>(async () =>
      refusal(412, 'precondition_failed'),
    );
    show({ ...service, remove });
    await saveAs('Feliz');
    await screen.findByText('Conjunto "Feliz" guardado.');

    for (const attempt of [1, 2]) {
      fireEvent.click(screen.getByRole('button', { name: 'Excluir' }));
      fireEvent.click(screen.getByRole('button', { name: 'Excluir conjunto' }));
      await screen.findByRole('alert');
      expect(remove).toHaveBeenCalledTimes(attempt);
    }

    expect(screen.getByRole('option', { name: 'Feliz' })).toBeDefined();
    const [first, retry] = remove.mock.calls.map(
      ([target]) => target.idempotencyKey,
    );
    expect(retry).toBe(first);
  });

  it.each([
    [409, 'sample_set_limit_reached', /máximo de conjuntos de exemplo/],
    [413, 'sample_set_too_large', /passa do tamanho aceito/],
  ])(
    'explica a recusa %i %s, guarda o nome e repete a chave',
    async (status, code, message) => {
      const service = serviceOf(() => undefined);
      const create = vi.fn<SampleSetService['create']>(async () =>
        refusal(status, code),
      );
      show({ ...service, create });

      await saveAs('Feliz');
      expect((await screen.findByRole('alert')).textContent).toMatch(message);
      const name = screen.getByRole('textbox', { name: 'Nome do conjunto' });
      expect(name).toHaveProperty('value', 'Feliz');
      fireEvent.click(screen.getByRole('button', { name: 'Guardar' }));
      await screen.findByRole('alert');

      const [first, retry] = create.mock.calls.map(
        ([write]) => write.idempotencyKey,
      );
      expect(create).toHaveBeenCalledTimes(2);
      expect(retry).toBe(first);
    },
  );

  it('diz qual resposta foi recusada, em qual etapa', async () => {
    const issue = { answer: 0, nodeId: 'n-1', message: 'Campo "ok" ausente.' };
    show(
      serviceOf(() => undefined),
      simulationOf({ result: { issues: [issue] } } as never),
    );
    await saveAs('Feliz');
    await screen.findByText('Conjunto "Feliz" guardado.');

    fireEvent.click(screen.getByRole('button', { name: 'Carregar' }));

    expect((await screen.findByRole('alert')).textContent).toBe(
      'A resposta 1 do conjunto não foi aceita na etapa "Aprovar": Campo "ok" ausente.',
    );
  });

  it('não aparece nem pede nada sem permissão de editar o processo', () => {
    const begin = vi.fn(() => undefined);
    const service = serviceOf(begin);
    const view = render(
      <Session permissions={['processes:read']}>
        <SimulationSamples
          service={service}
          document={DOCUMENT}
          simulation={simulationOf()}
        />
      </Session>,
    );

    expect(view.container.textContent).toBe('');
    expect(begin).not.toHaveBeenCalled();
  });
});
