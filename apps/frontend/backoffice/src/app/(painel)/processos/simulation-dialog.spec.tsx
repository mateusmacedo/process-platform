import {
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from '@testing-library/react';
import { failed } from '@/shared/api/api-result';
import type { SimulationRun } from '@/shared/api/process-params';
import type { SimulationResult } from '@/shared/api/process-simulation-contract';
import { DOCUMENT_VERSION, type ProcessDocument } from './model/document';
import { block, link } from './model/test-graph';
import { mockReactFlow } from './react-flow-test-setup';
import { SimulationDialog } from './simulation-dialog';
import {
  openStep,
  resultOf,
  type SimulatorKit,
  simulatorAnswering,
} from './simulation-test-kit';

mockReactFlow();

const document: ProcessDocument = {
  version: DOCUMENT_VERSION,
  lanes: [],
  graph: {
    nodes: [
      block({ id: 'start', type: 'start', data: { label: 'Início' } }),
      block({
        id: 'review',
        type: 'task',
        data: {
          label: 'Revisar',
          fields: [
            { id: 'f1', label: 'Parecer', type: 'text', required: true },
          ],
        },
      }),
      block({
        id: 'choice',
        type: 'decision',
        data: {
          label: 'Aprovado?',
          branches: [
            { id: 'yes', label: 'Sim' },
            { id: 'no', label: 'Não' },
          ],
        },
      }),
      block({ id: 'ok', type: 'end', data: { label: 'Aprovado' } }),
      block({ id: 'nok', type: 'end', data: { label: 'Recusado' } }),
    ],
    edges: [
      link({ source: 'start', target: 'review' }),
      link({ source: 'review', target: 'choice' }),
      link({ source: 'choice', target: 'ok', sourceHandle: 'yes' }),
      link({ source: 'choice', target: 'nok', sourceHandle: 'no' }),
    ],
  },
};

const OPENED_REVIEW: SimulationResult = resultOf({
  trail: [
    { type: 'process-started' },
    {
      type: 'step-opened',
      step: 'review',
      token: 't-review',
      kind: 'task',
      name: 'Revisar',
      waiting: 'person',
    },
  ],
  open: [
    openStep({
      token: 't-review',
      step: 'review',
      name: 'Revisar',
      fields: [{ id: 'f1', label: 'Parecer', type: 'text', required: true }],
    }),
  ],
  states: new Map([
    ['start', 'done'],
    ['review', 'active'],
  ]),
  takenExits: new Set(['start:out']),
});

const OPENED_CHOICE: SimulationResult = resultOf({
  applied: 1,
  trail: [
    ...OPENED_REVIEW.trail,
    {
      type: 'step-resolved',
      step: 'review',
      name: 'Revisar',
      by: 'person',
      exits: [],
      entries: [{ label: 'Parecer', text: 'ok' }],
      note: null,
    },
  ],
  open: [
    openStep({
      token: 't-choice',
      step: 'choice',
      kind: 'decision',
      name: 'Aprovado?',
      resolution: 'choose',
      choices: [
        { id: 'yes', name: 'Sim' },
        { id: 'no', name: 'Não' },
      ],
    }),
  ],
  states: new Map([
    ['start', 'done'],
    ['review', 'done'],
    ['choice', 'active'],
  ]),
});

const FINISHED: SimulationResult = resultOf({
  status: 'completed',
  applied: 2,
  outcome: { kind: 'completed', label: 'Concluído' },
  trail: [
    ...OPENED_CHOICE.trail,
    {
      type: 'decision-taken',
      step: 'choice',
      name: 'Aprovado?',
      exits: [{ id: 'yes', name: 'Sim', condition: null }],
      byDefault: false,
    },
    {
      type: 'process-finished',
      outcome: { kind: 'completed', label: 'Concluído' },
    },
  ],
  states: new Map([
    ['start', 'done'],
    ['review', 'done'],
    ['choice', 'done'],
    ['ok', 'done'],
  ]),
});

const REVIEW_REFUSED: SimulationResult = {
  ...OPENED_REVIEW,
  issues: [
    {
      code: 'required-field',
      step: 'review',
      nodeId: 'review',
      answer: 0,
      message: 'Preencha o campo Parecer.',
    },
  ],
};

/** O serviço de mentira: do Início à revisão, à escolha e ao fim, recusando a revisão sem o parecer. */
function respond(run: SimulationRun): SimulationResult {
  const [first, second] = run.answers;
  if (first === undefined) {
    return OPENED_REVIEW;
  }
  if (first.type !== 'complete' || first.values?.f1 === undefined) {
    return REVIEW_REFUSED;
  }
  return second === undefined ? OPENED_CHOICE : FINISHED;
}

function renderDialog(kit: SimulatorKit, onClose = vi.fn()) {
  render(
    <SimulationDialog
      document={document}
      simulator={kit.simulator}
      onClose={onClose}
    />,
  );
}

function steps(): HTMLElement {
  return screen.getByRole('list', { name: 'Etapas ativas' });
}

async function waitForSteps(): Promise<HTMLElement> {
  return screen.findByRole('list', { name: 'Etapas ativas' });
}

describe('SimulationDialog', () => {
  it('ensaia o processo etapa por etapa, com a recusa do serviço e o fim', async () => {
    renderDialog(simulatorAnswering(respond));
    await waitForSteps();

    expect(screen.getByRole('status').textContent).toContain('em andamento');
    fireEvent.click(within(steps()).getByRole('button', { name: 'Concluir' }));
    expect((await screen.findByRole('alert')).textContent).toBe(
      'Preencha o campo Parecer.',
    );
    fireEvent.change(within(steps()).getByLabelText('Parecer (obrigatório)'), {
      target: { value: 'ok' },
    });
    fireEvent.click(within(steps()).getByRole('button', { name: 'Concluir' }));
    await waitFor(() => expect(screen.queryByRole('alert')).toBeNull());
    fireEvent.click(
      await within(steps()).findByRole('button', { name: 'Seguir: Sim' }),
    );

    await waitFor(() =>
      expect(screen.getByRole('status').textContent).toContain(
        'Fim do processo: Concluído.',
      ),
    );
    expect(screen.queryByRole('list', { name: 'Etapas ativas' })).toBeNull();
  });

  it('manda ao serviço o desenho em edição e todas as respostas aceitas até a ação', async () => {
    const kit = simulatorAnswering(respond);
    const spy = vi.spyOn(kit.api, 'simulateProcess');
    renderDialog(kit);
    await waitForSteps();
    fireEvent.change(within(steps()).getByLabelText('Parecer (obrigatório)'), {
      target: { value: 'ok' },
    });
    fireEvent.click(within(steps()).getByRole('button', { name: 'Concluir' }));
    fireEvent.click(
      await within(steps()).findByRole('button', { name: 'Seguir: Não' }),
    );
    await waitFor(() => expect(spy).toHaveBeenCalledTimes(3));

    const [first, , third] = spy.mock.calls.map(([run]) => run);
    expect(first).toMatchObject({
      workspaceId: 'w-1',
      processId: 'p-1',
      input: {},
      answers: [],
      document: { version: DOCUMENT_VERSION },
    });
    expect(third.answers).toEqual([
      {
        type: 'complete',
        step: 'review',
        token: 't-review',
        values: { f1: 'ok' },
        note: undefined,
      },
      {
        type: 'choose',
        step: 'choice',
        token: 't-choice',
        exits: ['no'],
        values: {},
        note: undefined,
      },
    ]);
  });

  it('mostra a trilha com o que cada etapa produziu e os problemas por etapa', async () => {
    const withProblem: SimulationResult = {
      ...OPENED_CHOICE,
      issues: [
        {
          code: 'rule-undecided',
          step: 'choice',
          nodeId: 'choice',
          answer: null,
          message: 'Aprovado?: Nenhuma condição foi atendida.',
        },
      ],
    };
    renderDialog(simulatorAnswering(() => withProblem));
    await waitForSteps();

    const trail = within(screen.getByRole('list', { name: 'Trilha' }));
    expect(trail.getByText('Processo iniciado.')).toBeTruthy();
    expect(trail.getByText('Revisar: concluída por uma pessoa.')).toBeTruthy();
    expect(trail.getByText('Parecer: ok')).toBeTruthy();
    const problems = screen.getByRole('list', {
      name: 'Problemas da simulação',
    });
    expect(problems.textContent).toBe(
      'Aprovado?: Nenhuma condição foi atendida.',
    );
  });

  it('recomeça do Início e fecha', async () => {
    const onClose = vi.fn();
    renderDialog(simulatorAnswering(respond), onClose);
    await waitForSteps();
    fireEvent.change(within(steps()).getByLabelText('Parecer (obrigatório)'), {
      target: { value: 'ok' },
    });
    fireEvent.click(within(steps()).getByRole('button', { name: 'Concluir' }));
    await within(steps()).findByRole('button', { name: 'Seguir: Sim' });

    fireEvent.click(screen.getByRole('button', { name: 'Recomeçar' }));

    expect(
      await within(await waitForSteps()).findByRole('heading', {
        name: 'Revisar',
      }),
    ).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: 'Fechar' }));
    expect(onClose).toHaveBeenCalled();
  });

  it('mostra por que o desenho não começa', async () => {
    renderDialog(
      simulatorAnswering(() =>
        resultOf({
          status: 'not-started',
          issues: [
            {
              code: 'missing-start',
              step: null,
              nodeId: null,
              answer: null,
              message: 'O processo não tem um bloco Início.',
            },
          ],
        }),
      ),
    );

    expect((await screen.findByRole('alert')).textContent).toBe(
      'O processo não tem um bloco Início.',
    );
    expect(screen.queryByRole('list', { name: 'Etapas ativas' })).toBeNull();
  });

  it('mostra a espera enquanto o serviço não responde a primeira vez', async () => {
    const kit = simulatorAnswering(respond);
    let release: () => void = () => {};
    const gate = new Promise<void>((resolve) => {
      release = resolve;
    });
    renderDialog({
      ...kit,
      simulator: async (body) => {
        await gate;
        return kit.simulator(body);
      },
    });

    expect((await screen.findByRole('status')).textContent).toBe(
      'Preparando a simulação…',
    );
    release();
    await waitForSteps();
    expect(screen.getByRole('status').textContent).toContain('em andamento');
  });

  it('mostra a falha de rede e tenta de novo a pedido', async () => {
    const kit = simulatorAnswering(respond);
    kit.api.failNext('simulateProcess', failed({ kind: 'network' }));
    renderDialog(kit);

    expect((await screen.findByRole('alert')).textContent).toContain(
      'Não foi possível falar com o servidor.',
    );
    fireEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }));

    await waitForSteps();
    expect(screen.queryByRole('alert')).toBeNull();
  });
});

function renderExpectations() {
  const { simulator } = simulatorAnswering(() => OPENED_REVIEW);
  render(
    <SimulationDialog
      document={document}
      simulator={simulator}
      onClose={() => undefined}
    />,
  );
}

describe('SimulationDialog expectations', () => {
  it('oferece as expectativas ao lado do percurso', () => {
    renderExpectations();

    expect(screen.getByRole('region', { name: 'Expectativas' })).toBeTruthy();
  });
});
