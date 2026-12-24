import { fakeTask } from '@/shared/api/task-api-fake';
import type { TaskData } from '@/shared/api/task-contract';

import {
  claimText,
  dueText,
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
  completes: true,
  assigns: false,
};
const DISPATCHER: TaskViewer = { ...WORKER, assigns: true };

const DIRECTORY = directoryOf({
  members: [
    { personId: 'p-1', name: 'Ana' },
    { personId: 'p-2', name: '', email: 'bruno@exemplo.com' },
  ],
});

function task(overrides: Partial<TaskData>): TaskData {
  return fakeTask(overrides);
}

describe('taskActionsOf', () => {
  it('segue o task em quem responde pela tarefa, sem conferir os candidatos', () => {
    const others = task({
      candidates: [{ kind: 'person', id: 'p-2' }],
      eligible: true,
    });
    const mine = task({
      candidates: [{ kind: 'person', id: 'p-1' }],
      eligible: false,
    });

    expect(
      taskActionsOf({ task: others, viewer: DISPATCHER, now: NOW }),
    ).toMatchObject({ claim: true, decide: true });
    expect(
      taskActionsOf({ task: mine, viewer: DISPATCHER, now: NOW }),
    ).toMatchObject({ claim: false, decide: false, reassign: true });
  });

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
    const notMine = task({ eligible: false });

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
    const blockedNotMine = task({ state: 'blocked', eligible: false });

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
