import {
  act,
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from '@testing-library/react';
import { succeeded } from '@/shared/api/api-result';
import { reportMeasure } from '@/shared/api/client-events';
import type { ProcessDocument } from '../model/document';
import { mockReactFlow } from '../react-flow-test-setup';
import { SimulationDialog } from '../simulation-dialog';
import type { ProcessSimulator } from '../use-simulation';
import {
  ABOVE,
  referenceDocument,
  referenceProcess,
} from './reference-flow.spec.fixture';

vi.mock('@/shared/api/client-events', async (importOriginal) => ({
  ...(await importOriginal<typeof import('@/shared/api/client-events')>()),
  reportMeasure: vi.fn(),
}));

mockReactFlow();

const RUN = 'Rodar expectativas';

const answering = () =>
  vi.fn<ProcessSimulator>((body) =>
    Promise.resolve(succeeded(referenceProcess(body))),
  );

function open(
  document: ProcessDocument = referenceDocument(ABOVE),
  simulator: ProcessSimulator = answering(),
) {
  return render(
    <SimulationDialog
      document={document}
      simulator={simulator}
      onClose={() => undefined}
    />,
  );
}

const table = () => screen.getByRole('region', { name: 'Expectativas' });

const rowOf = (name: RegExp) => within(table()).getByRole('row', { name });

function expecting(row: RegExp, option: string) {
  const select = within(rowOf(row)).getByRole('combobox', {
    name: /^Esperado/,
  });
  const chosen = within(select).getByRole('option', {
    name: option,
  }) as HTMLOptionElement;
  fireEvent.change(select, { target: { value: chosen.value } });
}

async function runTable() {
  fireEvent.click(within(table()).getByRole('button', { name: RUN }));
  await waitFor(() => expect(table().textContent).toContain('6 de 6'));
}

function measures() {
  return vi
    .mocked(reportMeasure)
    .mock.calls.map(([, measureOf]) => measureOf('/processos'));
}

const verifications = () =>
  measures().filter((item) => String(item.kind) === 'simulation_verified');

describe('expectations of a rule in the simulation', () => {
  beforeEach(() => {
    vi.mocked(reportMeasure).mockClear();
  });

  it('propõe os seis casos, com o esperado vazio', () => {
    open();

    for (const name of [
      /999,99/,
      /1\.000,00/,
      /1\.000,01/,
      /sem justificativa/i,
      /valor ausente/i,
      /erro de avaliação/i,
    ]) {
      const select = within(rowOf(name)).getByRole('combobox', {
        name: /^Esperado/,
      }) as HTMLSelectElement;
      expect(select.value).toBe('');
    }
  });

  it('mostra como esperado, divergência e sem expectativa em texto', async () => {
    open();
    expecting(/999,99/, 'Compras');
    expecting(/1\.000,00/, 'Diretoria');
    expecting(/valor ausente/i, 'Recusado no formulário');

    await runTable();

    expect(rowOf(/999,99/).textContent).toContain('como esperado');
    expect(rowOf(/1\.000,00/).textContent).toContain('divergência');
    expect(rowOf(/1\.000,00/).textContent).toContain('Compras');
    expect(rowOf(/valor ausente/i).textContent).toContain('como esperado');
    expect(rowOf(/1\.000,01/).textContent).toContain('sem expectativa');
    expect(rowOf(/1\.000,01/).textContent).not.toContain('como esperado');
  });

  it('mostra o resultado linha a linha, sem esperar a última', async () => {
    const waiting: (() => void)[] = [];
    const held: ProcessSimulator = (body) =>
      new Promise((resolve) => {
        waiting.push(() => resolve(succeeded(referenceProcess(body))));
      });
    open(referenceDocument(ABOVE), held);
    for (const answer of waiting.splice(0)) {
      answer();
    }

    fireEvent.click(within(table()).getByRole('button', { name: RUN }));
    await waitFor(() => expect(waiting).toHaveLength(3));
    while (!table().textContent?.includes('1 de 6')) {
      await waitFor(() => expect(waiting.length).toBeGreaterThan(0));
      await act(async () => waiting.shift()?.());
    }

    expect(waiting.length).toBeGreaterThan(0);
    expect(table().textContent).not.toContain('6 de 6');
  });

  it('mostra a falha do serviço na linha e a conta como divergência', async () => {
    const unreachable: ProcessSimulator = async () => ({
      ok: false,
      error: {
        kind: 'unexpected',
        message: 'Não foi possível falar com o serviço.',
        status: 500,
      },
    });
    open(referenceDocument(ABOVE), unreachable);
    expecting(/999,99/, 'Compras');

    await runTable();

    expect(rowOf(/999,99/).textContent).toContain(
      'Não foi possível falar com o serviço.',
    );
    expect(rowOf(/999,99/).textContent).toContain('divergência');
    expect(rowOf(/1\.000,00/).textContent).toContain('sem expectativa');
  });

  it('mostra na linha que a simulação não chegou à decisão', async () => {
    const alwaysAsking: ProcessSimulator = async (body) =>
      succeeded(referenceProcess({ ...body, answers: [] }));
    open(referenceDocument(ABOVE), alwaysAsking);
    expecting(/999,99/, 'Compras');

    await runTable();

    expect(rowOf(/999,99/).textContent).toContain(
      'A simulação não chegou à decisão',
    );
    expect(rowOf(/999,99/).textContent).toContain('divergência');
  });

  it('diz que o erro de avaliação não se aplica quando a condição não pode falhar', async () => {
    open(referenceDocument(''));

    fireEvent.click(within(table()).getByRole('button', { name: RUN }));

    await waitFor(() =>
      expect(rowOf(/erro de avaliação/i).textContent).toContain(
        'não se aplica a este desenho',
      ),
    );
  });

  it('mede uma vez quando todas as linhas com expectativa batem, com a do limite', async () => {
    const simulator = answering();
    open(referenceDocument(ABOVE), simulator);
    expecting(/1\.000,00/, 'Compras');

    await runTable();
    const afterFirstRun = simulator.mock.calls.length;
    fireEvent.click(within(table()).getByRole('button', { name: RUN }));
    await waitFor(() =>
      expect(simulator).toHaveBeenCalledTimes(2 * afterFirstRun - 1),
    );
    await waitFor(() => expect(table().textContent).toContain('6 de 6'));

    expect(verifications()).toEqual([
      {
        kind: 'simulation_verified',
        route: '/processos',
        durationMs: expect.any(Number),
        boundary: 'matched',
        origin: 'manual',
      },
    ]);
  });

  it('mede a divergência no limite', async () => {
    open();
    expecting(/1\.000,00/, 'Diretoria');

    await runTable();

    expect(verifications()).toEqual([
      expect.objectContaining({ boundary: 'diverged', origin: 'manual' }),
    ]);
  });

  it('não mede o sucesso sem a linha do limite', async () => {
    open();
    expecting(/999,99/, 'Compras');

    await runTable();

    expect(verifications()).toEqual([]);
  });

  it('conta o abandono da verificação ao fechar sem chegar ao resultado', () => {
    const view = open();
    expecting(/1\.000,00/, 'Diretoria');

    view.unmount();

    expect(measures()).toContainEqual(
      expect.objectContaining({
        kind: 'action_abandoned',
        action: 'verify_rule',
      }),
    );
  });
});
