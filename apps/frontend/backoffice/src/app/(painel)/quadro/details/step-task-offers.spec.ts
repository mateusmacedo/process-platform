import { fakeTask } from '@/shared/api/task-api-fake';
import type { TaskViewer } from '@/shared/process/task-handling';

import type { ProcessPermissions } from '../card-process-scope';
import { stepTaskOffers } from './step-task-offers';
import type { StepTaskReading } from './use-step-tasks';

const NOW = new Date('2026-12-12T12:00:00.000Z');

const PERMISSIONS: ProcessPermissions = {
  read: true,
  start: true,
  manage: true,
  decide: true,
  delegate: true,
  updateBoard: true,
};

const RESPONDS: TaskViewer = {
  personId: 'p-1',
  completes: true,
  assigns: false,
};

const ASSIGNS: TaskViewer = { ...RESPONDS, assigns: true };

const READY: StepTaskReading = { kind: 'ready', task: fakeTask() };

const OF_ANOTHER_PERSON: StepTaskReading = {
  kind: 'ready',
  task: fakeTask({
    candidates: [{ kind: 'person', id: 'p-2' }],
    eligible: false,
  }),
};

describe('stepTaskOffers: delegar a um cartão filho', () => {
  it('oferece a quem responde pela tarefa lida', () => {
    const offers = stepTaskOffers({
      reading: READY,
      viewer: RESPONDS,
      permissions: PERMISSIONS,
      now: NOW,
    });

    expect(offers.delegate).toBe(true);
  });

  it('sem tasks:assign, não oferece a etapa escondida, a que ainda está sendo lida nem a de leitura com falha', () => {
    const readings: readonly StepTaskReading[] = [
      { kind: 'hidden' },
      { kind: 'loading' },
      { kind: 'failed', message: 'O servidor encontrou um problema.' },
    ];

    for (const reading of readings) {
      const offers = stepTaskOffers({
        reading,
        viewer: RESPONDS,
        permissions: PERMISSIONS,
        now: NOW,
      });
      expect(offers.delegate).toBe(false);
    }
  });

  it('com tasks:assign, oferece a etapa de outra pessoa, mesmo antes de lê-la', () => {
    const read = stepTaskOffers({
      reading: OF_ANOTHER_PERSON,
      viewer: ASSIGNS,
      permissions: PERMISSIONS,
      now: NOW,
    });
    const loading = stepTaskOffers({
      reading: { kind: 'loading' },
      viewer: ASSIGNS,
      permissions: PERMISSIONS,
      now: NOW,
    });

    expect(read.delegate).toBe(true);
    expect(loading.delegate).toBe(true);
  });

  it('sem a permissão de delegar, não oferece, mesmo a quem responde', () => {
    const offers = stepTaskOffers({
      reading: READY,
      viewer: ASSIGNS,
      permissions: { ...PERMISSIONS, delegate: false },
      now: NOW,
    });

    expect(offers.delegate).toBe(false);
  });
});

describe('stepTaskOffers: decidir e reatribuir', () => {
  it('oferece decidir a quem responde e reatribuir só com tasks:assign', () => {
    const responds = stepTaskOffers({
      reading: READY,
      viewer: RESPONDS,
      permissions: PERMISSIONS,
      now: NOW,
    });
    const assigns = stepTaskOffers({
      reading: OF_ANOTHER_PERSON,
      viewer: ASSIGNS,
      permissions: PERMISSIONS,
      now: NOW,
    });

    expect(responds.decision).toBe('now');
    expect(responds.reassign).toBeNull();
    expect(assigns.decision).toBe('none');
    expect(assigns.reassign?.taskId).toBe('run-1.a-1');
  });
});
