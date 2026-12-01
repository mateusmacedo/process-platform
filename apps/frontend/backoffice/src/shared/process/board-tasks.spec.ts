import { storedPlan, testBoard } from './board-runs-test-kit';
import {
  type BoardTask,
  boardTasksOf,
  collectTasks,
  filterTasks,
  knownTaskFilter,
  NO_TASK_FILTER,
  sortTasks,
  taskAssignees,
  taskRoles,
  UNASSIGNED,
} from './board-tasks';
import {
  begin,
  end,
  planOf,
  resolve,
  STARTED_AT,
  step,
} from './engine-test-kit';
import { parallelPlan } from './engine-test-plans';
import type { ProcessPlan } from './plan';
import type { ProcessRun } from './run';

/** Meia hora depois do início: dentro do prazo de 1 hora de "Separar". */
const IN_TIME = '2026-11-26T10:30:00.000Z';
/** Duas horas depois do início: o prazo de "Separar" já passou. */
const LATE = '2026-11-26T12:00:00.000Z';

/** Roteiro de teste: Início > Separar (papel Estoque, prazo de 1 hora) > Entregar > Fim. */
const plan: ProcessPlan = planOf([
  step({ id: 'start', kind: 'start', to: 'pick' }),
  step({
    id: 'pick',
    to: 'ship',
    data: {
      label: 'Separar',
      role: 'Estoque',
      dueIn: { amount: 1, unit: 'hours' },
    },
  }),
  step({ id: 'ship', to: 'end', data: { label: 'Entregar' } }),
  end({ id: 'end' }),
]);

interface TasksParams {
  readonly process: ProcessRun;
  readonly plan?: ProcessPlan;
  readonly at?: string;
  readonly assigneeId?: string;
}

/** As tarefas de um quadro com um card só, o `QD-7 Atender o pedido`, e a pessoa Ana Souza cadastrada. */
function tasksOf(params: TasksParams): readonly BoardTask[] {
  const { process, at = IN_TIME, assigneeId } = params;
  const card = {
    id: 'card-1',
    number: 7,
    title: 'Atender o pedido',
    assigneeId,
    process,
  };
  const board = testBoard({
    cards: [card],
    processes: [storedPlan(params.plan ?? plan)],
  });
  return boardTasksOf({
    boardId: 'board-1',
    boardName: 'Vendas',
    board: {
      ...board,
      config: { keyPrefix: 'QD', people: [{ id: 'p1', name: 'Ana Souza' }] },
    },
    at,
  });
}

interface TaskParams {
  readonly id: string;
  readonly role?: string;
  readonly assignee?: string;
  readonly overdue?: boolean;
  readonly since?: string;
}

function task(params: TaskParams): BoardTask {
  const { id, role, assignee, overdue = false, since = STARTED_AT } = params;
  return {
    id,
    boardName: 'Vendas',
    cardLabel: `QD-1 ${id}`,
    cardHref: '/quadro',
    processName: 'Processo',
    version: 1,
    step: 'Separar',
    role,
    assignee,
    since,
    overdue,
    paused: false,
    delegated: false,
  };
}

describe('boardTasksOf', () => {
  it('descreve a etapa que espera uma ação: card, quadro, processo, papel, responsável, espera e prazo', () => {
    const process = begin(plan);

    expect(tasksOf({ process, assigneeId: 'p1' })).toEqual([
      {
        id: `board-1:card-1:${process.tokens[0]?.id}`,
        boardName: 'Vendas',
        cardLabel: 'QD-7 Atender o pedido',
        cardHref: '/quadro?quadro=board-1&card=QD-7',
        processName: 'Processo',
        version: 1,
        step: 'Separar',
        role: 'Estoque',
        assignee: 'Ana Souza',
        since: STARTED_AT,
        dueAt: '2026-11-26T11:00:00.000Z',
        overdue: false,
        paused: false,
        delegated: false,
      },
    ]);
  });

  it('deixa sem papel, sem responsável e sem prazo o que a etapa e o card não dizem', () => {
    const atShip = resolve({ plan, run: begin(plan), stepRef: 'pick' });

    const [found] = tasksOf({ process: atShip, assigneeId: 'gone' });

    expect(found).toMatchObject({ step: 'Entregar', overdue: false });
    expect(found?.role).toBeUndefined();
    expect(found?.assignee).toBeUndefined();
    expect(found?.dueAt).toBeUndefined();
  });

  it('marca a tarefa atrasada, a pausada e a entregue a um card filho', () => {
    const run = begin(plan);
    const delegated = {
      ...run,
      pausedAt: IN_TIME,
      tokens: run.tokens.map((token) => ({ ...token, delegateId: 'child' })),
    };

    const [found] = tasksOf({ process: delegated, at: LATE });

    expect(found).toMatchObject({
      overdue: true,
      paused: true,
      delegated: true,
    });
  });

  it('não lista a etapa parada numa junção, só a que ainda espera uma pessoa', () => {
    const atJoin = resolve({
      plan: parallelPlan,
      run: begin(parallelPlan),
      stepRef: 'a',
    });

    const found = tasksOf({ process: atJoin, plan: parallelPlan });

    expect(found.map((item) => item.step)).toEqual(['b']);
  });
});

describe('collectTasks', () => {
  it('junta as tarefas dos quadros lidos, com as atrasadas primeiro, e cita os que não deu para ler', () => {
    const late = begin(plan);
    const card = { id: 'card-1', number: 1, title: 'Em dia', process: late };
    const old = {
      id: 'card-2',
      number: 2,
      title: 'Antiga',
      process: resolve({ plan, run: begin(plan), stepRef: 'pick' }),
    };
    const processes = [storedPlan(plan)];

    const reading = collectTasks({
      entries: [
        {
          id: 'board-1',
          name: 'Vendas',
          content: {
            kind: 'read',
            board: testBoard({ cards: [old], processes }),
          },
        },
        {
          id: 'board-2',
          name: 'Suporte',
          content: {
            kind: 'read',
            board: testBoard({ cards: [card], processes }),
          },
        },
        { id: 'board-3', name: 'Financeiro', content: { kind: 'unread' } },
        { id: 'board-4', name: 'Pessoas', content: { kind: 'absent' } },
      ],
      at: LATE,
    });

    expect(reading.kind).toBe('loaded');
    expect(reading.tasks.map((item) => item.cardLabel)).toEqual([
      'QD-1 Em dia',
      'QD-2 Antiga',
    ]);
    expect(reading.unreadBoards).toEqual(['Financeiro']);
  });

  it('entre as que estão em dia, põe primeiro a que espera há mais tempo', () => {
    const recent = task({ id: 'recent', since: '2026-11-26T10:20:00.000Z' });
    const old = task({ id: 'old', since: '2026-11-26T09:00:00.000Z' });
    const late = task({ id: 'late', since: IN_TIME, overdue: true });

    expect(sortTasks([recent, old, late]).map((item) => item.id)).toEqual([
      'late',
      'old',
      'recent',
    ]);
  });
});

describe('filtros da caixa de tarefas', () => {
  const stock = task({ id: 'a', role: 'Estoque', assignee: 'Ana Souza' });
  const finance = task({ id: 'b', role: 'Financeiro', overdue: true });
  const free = task({ id: 'c', assignee: 'Bruno Lima' });
  const tasks = [stock, finance, free];

  function ids(filter: Partial<typeof NO_TASK_FILTER>): readonly string[] {
    const found = filterTasks({
      tasks,
      filter: { ...NO_TASK_FILTER, ...filter },
    });
    return found.map((item) => item.id);
  }

  it('sem filtro, mostra todas', () => {
    expect(ids({})).toEqual(['a', 'b', 'c']);
  });

  it('filtra por papel, por responsável, pelas sem responsável e pelas atrasadas', () => {
    expect(ids({ role: 'Estoque' })).toEqual(['a']);
    expect(ids({ assignee: 'Bruno Lima' })).toEqual(['c']);
    expect(ids({ assignee: UNASSIGNED })).toEqual(['b']);
    expect(ids({ overdueOnly: true })).toEqual(['b']);
    expect(ids({ role: 'Financeiro', assignee: 'Ana Souza' })).toEqual([]);
  });

  it('lista os papéis e os responsáveis das tarefas em ordem alfabética, sem repetição', () => {
    const more = [
      ...tasks,
      task({ id: 'd', role: 'Estoque', assignee: 'Ana Souza' }),
    ];

    expect(taskRoles(more)).toEqual(['Estoque', 'Financeiro']);
    expect(taskAssignees(more)).toEqual(['Ana Souza', 'Bruno Lima']);
  });

  it('esquece o papel e o responsável lembrados que não aparecem mais nas tarefas', () => {
    const roles = taskRoles(tasks);
    const assignees = taskAssignees(tasks);

    expect(
      knownTaskFilter({
        filter: { role: 'Compras', assignee: 'Carla', overdueOnly: true },
        roles,
        assignees,
      }),
    ).toEqual({ role: '', assignee: '', overdueOnly: true });
    expect(
      knownTaskFilter({
        filter: { role: 'Estoque', assignee: UNASSIGNED, overdueOnly: false },
        roles,
        assignees,
      }),
    ).toEqual({ role: 'Estoque', assignee: UNASSIGNED, overdueOnly: false });
  });
});
