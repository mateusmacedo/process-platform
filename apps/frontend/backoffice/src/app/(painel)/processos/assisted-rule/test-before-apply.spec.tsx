import { act, fireEvent, waitFor, within } from '@testing-library/react';
import { reportMeasure } from '@/shared/api/client-events';
import { fakeProcessApi } from '@/shared/api/process-api-fake';
import {
  body,
  openWorkspace,
  operation,
  press,
  pressNow,
  reveal,
  saves,
} from '../description/description-test-kit';
import {
  ABOVE,
  FROM,
  payloadOf,
  referenceDocument,
  referenceProcess,
} from '../expectations/reference-flow.spec.fixture';
import { mockReactFlow } from '../react-flow-test-setup';

vi.mock('@/shared/api/client-events', async (importOriginal) => ({
  ...(await importOriginal<typeof import('@/shared/api/client-events')>()),
  reportMeasure: vi.fn(),
}));

mockReactFlow();

const TEST_BEFORE = 'Testar antes de aplicar';
const SIMULATION_ONLY = 'Isto é uma simulação. Nada foi gravado nem publicado.';

async function proposeFrom() {
  const processes = fakeProcessApi([
    { name: 'Compras', document: payloadOf(referenceDocument(ABOVE)) },
  ]);
  const sent: string[] = [];
  processes.respondSimulation((run) => {
    sent.push(JSON.stringify(run.document));
    return referenceProcess(run);
  });
  const screen = await openWorkspace({ processes });
  const canvas = body().getByLabelText('Canvas do processo');
  const title = await within(canvas).findByText('Alçada');
  fireEvent.keyDown(title.closest('.react-flow__node') as HTMLElement, {
    key: 'Enter',
  });
  const [describeRule] = await body().findAllByRole('button', {
    name: 'Descrever a regra',
  });
  vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout', 'Date'] });
  await act(() =>
    Promise.resolve(fireEvent.click(describeRule as HTMLElement)),
  );
  fireEvent.change(body().getByRole('textbox', { name: /^descrev/i }), {
    target: { value: 'a partir de mil' },
  });
  await press('Pedir');
  screen.fake.addPart('s-1', {
    kind: 'operation',
    sourceExcerpt: 'a partir de mil',
    content: {
      operations: [
        operation({
          type: 'setBranchComparison',
          nodeId: 'alcada',
          branchId: 'alto',
          dataNodeId: 'pedir',
          dataKey: 'valor',
          operator: '>=',
          value: '1000',
        }),
      ],
      openQuestions: [],
    },
  });
  screen.fake.finish('s-1', { status: 'ready' });
  await reveal(1);
  vi.useRealTimers();
  return { screen, processes, sent };
}

const table = () => body().getByRole('region', { name: 'Expectativas' });

const rowOf = (name: RegExp) => within(table()).getByRole('row', { name });

async function testBeforeApplying() {
  const asked = await proposeFrom();
  await pressNow(TEST_BEFORE);
  await body().findByRole('region', { name: 'Expectativas' });
  await pressNow('Rodar expectativas', within(table()));
  await waitFor(() => expect(table().textContent).toContain('6 de 6'));
  return asked;
}

afterEach(() => {
  vi.useRealTimers();
});

describe('testing a proposed rule before applying it', () => {
  it('destaca só a linha de R$ 1.000,00, de Compras para Diretoria', async () => {
    await testBeforeApplying();

    const changed = within(table())
      .getAllByRole('row')
      .filter((row) => row.textContent?.includes('muda o percurso'));

    expect(changed).toEqual([rowOf(/1\.000,00/)]);
    expect(changed[0]?.textContent).toContain('Compras');
    expect(changed[0]?.textContent).toContain('Diretoria');
    expect(table().textContent).toContain(SIMULATION_ONLY);
  });

  it('simula os dois desenhos, que só diferem na condição, sem gravar', async () => {
    const { processes, sent } = await testBeforeApplying();

    const documents = [...new Set(sent)].filter(
      (document) => !document.includes('etapas.pedido.total'),
    );
    const proposed = documents.find((document) => document.includes(FROM));
    const current = documents.find((document) => document.includes(ABOVE));

    expect(proposed?.replace(FROM, ABOVE)).toBe(current);
    expect(saves(processes)).toEqual([]);
  });

  it('mede a verificação como assistida depois de aplicar a sugestão', async () => {
    await proposeFrom();
    await pressNow('Aplicar');
    await pressNow('Simular');
    await body().findByRole('region', { name: 'Expectativas' });
    const select = within(rowOf(/1\.000,00/)).getByRole('combobox', {
      name: /^Esperado/,
    });
    const chosen = within(select).getByRole('option', {
      name: 'Diretoria',
    }) as HTMLOptionElement;
    fireEvent.change(select, { target: { value: chosen.value } });

    await pressNow('Rodar expectativas', within(table()));

    await waitFor(() =>
      expect(
        vi
          .mocked(reportMeasure)
          .mock.calls.map(([, measureOf]) => measureOf('/processos')),
      ).toContainEqual(
        expect.objectContaining({
          kind: 'simulation_verified',
          boundary: 'matched',
          origin: 'assisted',
        }),
      ),
    );
  });
});
