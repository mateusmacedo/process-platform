import { fakeTask } from '@/shared/api/task-api-fake';
import type { TaskData } from '@/shared/api/task-contract';

import {
  assigneeText,
  claimText,
  dueText,
  eligibilityOf,
  isOverdue,
  momentText,
  ownerText,
  type TaskViewer,
  taskActionsOf,
} from './task-handling';
import { directoryOf } from './workspace-directory';

const NOW = new Date('2026-12-12T12:00:00.000Z');
const PAST = '2026-12-12T11:00:00.000Z';
const FUTURE = '2026-12-13T12:00:00.000Z';

const WORKER: TaskViewer = {
  personId: 'p-1',
  roles: ['r-dir'],
  completes: true,
  assigns: false,
};
const DISPATCHER: TaskViewer = { ...WORKER, assigns: true };

const DIRECTORY = directoryOf({
  roles: [{ id: 'r-dir', name: 'Diretoria' }],
  members: [
    { personId: 'p-1', name: 'Ana', roles: ['r-dir'] },
    { personId: 'p-2', name: '', email: 'bruno@exemplo.com' },
  ],
});

function task(overrides: Partial<TaskData>): TaskData {
  return fakeTask(overrides);
}

describe('eligibilityOf', () => {
  it('dá a tarefa sem responsável a qualquer um, e a que a lista mostra a quem não distribui tarefas', () => {
    expect(
      eligibilityOf({ task: task({}), viewer: { ...DISPATCHER, roles: null } }),
    ).toBe('eligible');
    expect(
      eligibilityOf({
        task: task({ assignee: { kind: 'role', id: 'r-x' } }),
        viewer: WORKER,
      }),
    ).toBe('eligible');
  });

  it('com tasks:assign, confere a pessoa e o papel de quem olha', () => {
    const mine = task({ assignee: { kind: 'person', id: 'p-1' } });
    const other = task({ assignee: { kind: 'person', id: 'p-2' } });
    const myRole = task({ assignee: { kind: 'role', id: 'r-dir' } });
    const otherRole = task({ assignee: { kind: 'role', id: 'r-x' } });

    expect(eligibilityOf({ task: mine, viewer: DISPATCHER })).toBe('eligible');
    expect(eligibilityOf({ task: other, viewer: DISPATCHER })).toBe(
      'not-eligible',
    );
    expect(eligibilityOf({ task: myRole, viewer: DISPATCHER })).toBe(
      'eligible',
    );
    expect(eligibilityOf({ task: otherRole, viewer: DISPATCHER })).toBe(
      'not-eligible',
    );
  });

  it('não sabe enquanto faltam a pessoa da sessão ou os papéis', () => {
    expect(
      eligibilityOf({
        task: task({ assignee: { kind: 'person', id: 'p-1' } }),
        viewer: { ...DISPATCHER, personId: undefined },
      }),
    ).toBe('unknown');
    expect(
      eligibilityOf({
        task: task({ assignee: { kind: 'role', id: 'r-dir' } }),
        viewer: { ...DISPATCHER, roles: null },
      }),
    ).toBe('unknown');
  });
});

describe('taskActionsOf', () => {
  it('oferece assumir e decidir a tarefa livre e devolver a que está com a pessoa', () => {
    const free = taskActionsOf({ task: task({}), viewer: WORKER, now: NOW });
    const mine = taskActionsOf({
      task: task({ claim: { personId: 'p-1', claimedAt: PAST } }),
      viewer: WORKER,
      now: NOW,
    });

    expect(free).toEqual({
      claim: true,
      release: false,
      decide: true,
      decideAfterResume: false,
      reassign: false,
      prioritize: false,
    });
    expect(mine).toEqual({
      claim: false,
      release: true,
      decide: true,
      decideAfterResume: false,
      reassign: false,
      prioritize: false,
    });
  });

  it('não oferece assumir nem decidir a tarefa com outra pessoa, vencida ou de quem não responde', () => {
    const others = task({ claim: { personId: 'p-2', claimedAt: PAST } });
    const late = task({ dueAt: PAST });
    const notMine = task({ assignee: { kind: 'person', id: 'p-2' } });

    expect(
      taskActionsOf({ task: others, viewer: WORKER, now: NOW }),
    ).toMatchObject({ claim: false, decide: false, release: false });
    expect(
      taskActionsOf({ task: late, viewer: WORKER, now: NOW }),
    ).toMatchObject({ claim: false, decide: false });
    expect(
      taskActionsOf({ task: notMine, viewer: DISPATCHER, now: NOW }),
    ).toEqual({
      claim: false,
      release: false,
      decide: false,
      decideAfterResume: false,
      reassign: true,
      prioritize: true,
    });
  });

  it('na pausa, deixa assumir e não decidir; e não age sobre a tarefa que terminou', () => {
    const blocked = task({ state: 'blocked' });
    const expired = task({ state: 'expired' });
    const decided = task({ state: 'decided' });

    expect(
      taskActionsOf({ task: blocked, viewer: WORKER, now: NOW }),
    ).toMatchObject({ claim: true, decide: false, decideAfterResume: true });
    expect(
      taskActionsOf({ task: expired, viewer: DISPATCHER, now: NOW }),
    ).toEqual({
      claim: false,
      release: false,
      decide: false,
      decideAfterResume: false,
      reassign: false,
      prioritize: false,
    });
    expect(
      taskActionsOf({ task: decided, viewer: DISPATCHER, now: NOW }),
    ).toMatchObject({
      claim: false,
      decide: false,
      reassign: true,
      prioritize: true,
    });
  });

  it('na pausa, não espera a retomada para a tarefa com outra pessoa, vencida ou de quem não responde', () => {
    const blockedOthers = task({
      state: 'blocked',
      claim: { personId: 'p-2', claimedAt: PAST },
    });
    const blockedLate = task({ state: 'blocked', dueAt: PAST });
    const blockedNotMine = task({
      state: 'blocked',
      assignee: { kind: 'person', id: 'p-2' },
    });

    for (const paused of [blockedOthers, blockedLate]) {
      expect(
        taskActionsOf({ task: paused, viewer: WORKER, now: NOW })
          .decideAfterResume,
      ).toBe(false);
    }
    expect(
      taskActionsOf({ task: blockedNotMine, viewer: DISPATCHER, now: NOW })
        .decideAfterResume,
    ).toBe(false);
  });

  it('sem tasks:complete, não assume, não devolve nem decide', () => {
    const viewer = { ...WORKER, completes: false };
    const mine = task({ claim: { personId: 'p-1', claimedAt: PAST } });

    expect(taskActionsOf({ task: mine, viewer, now: NOW })).toEqual({
      claim: false,
      release: false,
      decide: false,
      decideAfterResume: false,
      reassign: false,
      prioritize: false,
    });
  });
});

describe('textos da tarefa', () => {
  it('nomeia o responsável pelo papel, pela pessoa ou por qualquer membro', () => {
    const viewer = WORKER;

    expect(
      assigneeText({
        assignee: { kind: 'anyone', id: null },
        directory: DIRECTORY,
        viewer,
      }),
    ).toBe('Qualquer membro');
    expect(
      assigneeText({
        assignee: { kind: 'role', id: 'r-dir' },
        directory: DIRECTORY,
        viewer,
      }),
    ).toBe('Papel Diretoria');
    expect(
      assigneeText({
        assignee: { kind: 'role', id: 'r-dir' },
        directory: null,
        viewer,
      }),
    ).toBe('Um papel do espaço');
    expect(
      assigneeText({
        assignee: { kind: 'person', id: 'p-1' },
        directory: DIRECTORY,
        viewer,
      }),
    ).toBe('Você');
    expect(
      assigneeText({
        assignee: { kind: 'person', id: 'p-2' },
        directory: DIRECTORY,
        viewer,
      }),
    ).toBe('bruno@exemplo.com');
    expect(
      assigneeText({
        assignee: { kind: 'person', id: 'p-9' },
        directory: null,
        viewer,
      }),
    ).toBe('Uma pessoa do espaço');
  });

  it('diz com quem a tarefa está', () => {
    const viewer = WORKER;
    const other = { personId: 'p-2', claimedAt: PAST };

    expect(claimText({ claim: null, directory: DIRECTORY, viewer })).toBe(
      'Ninguém',
    );
    expect(
      claimText({
        claim: { personId: 'p-1', claimedAt: PAST },
        directory: null,
        viewer,
      }),
    ).toBe('Você');
    expect(claimText({ claim: other, directory: DIRECTORY, viewer })).toBe(
      'bruno@exemplo.com',
    );
    expect(claimText({ claim: other, directory: null, viewer })).toBe(
      'Outra pessoa',
    );
  });

  it('diz quem é o dono efetivo da tarefa', () => {
    const on = { directory: DIRECTORY, viewer: WORKER };

    expect(ownerText({ ...on, owner: null })).toBe('Ninguém');
    expect(ownerText({ ...on, owner: 'p-1' })).toBe('Você');
    expect(ownerText({ ...on, owner: 'p-2' })).toBe('bruno@exemplo.com');
    expect(ownerText({ ...on, owner: 'p-2', directory: null })).toBe(
      'Outra pessoa',
    );
  });

  it('mostra o prazo, marca o vencido e ignora o instante fora do formato', () => {
    expect(dueText({ task: task({}), now: NOW })).toBe('Sem prazo');
    expect(dueText({ task: task({ dueAt: FUTURE }), now: NOW })).toBe(
      momentText(FUTURE),
    );
    expect(dueText({ task: task({ dueAt: PAST }), now: NOW })).toBe(
      `Vencido em ${momentText(PAST)}`,
    );
    expect(isOverdue({ task: task({ state: 'expired' }), now: NOW })).toBe(
      true,
    );
    expect(isOverdue({ task: task({ dueAt: 'amanhã' }), now: NOW })).toBe(
      false,
    );
    expect(momentText('amanhã')).toBe('');
  });
});
