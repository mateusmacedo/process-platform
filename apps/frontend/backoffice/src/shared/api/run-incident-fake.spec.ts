import { fakeRun, fakeRunApi } from './run-api-fake';
import { fakePending } from './run-api-fake-rules';
import { fakeIncident } from './run-incident-fake';

interface Seeded {
  readonly runs: ReturnType<typeof fakeRunApi>;
}

function seeded(run = fakeRun(), incident = fakeIncident()): Seeded {
  const runs = fakeRunApi([run]);
  runs.putIncident(incident);
  return { runs };
}

const RETRY = {
  workspaceId: 'w-1',
  runId: 'run-1',
  incidentId: 'inc-1',
  idempotencyKey: 'key-1',
  kind: 'retry',
} as const;

function code(result: { ok: boolean; error?: { problem?: { type: string } } }) {
  return result.ok ? undefined : result.error?.problem?.type;
}

describe('fakeRunApi, incidentes', () => {
  it('lista os incidentes pela situação e pagina', async () => {
    const { runs } = seeded();
    runs.putIncident(fakeIncident({ incidentId: 'inc-2' }));
    runs.putIncident(fakeIncident({ incidentId: 'inc-3', state: 'resolved' }));
    runs.setPageSize(1);

    const first = await runs.listIncidents({
      workspaceId: 'w-1',
      state: 'open',
    });
    const second = await runs.listIncidents({
      workspaceId: 'w-1',
      state: 'open',
      cursor: first.ok ? (first.value.nextCursor ?? undefined) : undefined,
    });
    const all = await runs.listIncidents({ workspaceId: 'w-1' });

    expect(
      first.ok && first.value.items.map((item) => item.incidentId),
    ).toEqual(['inc-1']);
    expect(second.ok && second.value.nextCursor).toBeNull();
    expect(all.ok && all.value.items).toHaveLength(1);
  });

  it('aceita a resolução, marca o incidente como resolvido e devolve o mesmo recibo na repetição', async () => {
    const { runs } = seeded();

    const first = await runs.resolveIncident(RETRY);
    const repeated = await runs.resolveIncident(RETRY);

    expect(first.ok && first.value.incidentId).toBe('inc-1');
    expect(repeated).toEqual(first);
    expect(runs.incidents().map((item) => item.state)).toEqual(['resolved']);
    expect(runs.resolutions).toHaveLength(2);
  });

  it('recusa a mesma chave com outro pedido', async () => {
    const { runs } = seeded();
    await runs.resolveIncident(RETRY);

    const result = await runs.resolveIncident({ ...RETRY, note: 'outra' });

    expect(code(result)).toBe('idempotency_key_reused');
  });

  it('recusa resolver de novo o incidente já resolvido, com outra chave', async () => {
    const { runs } = seeded();
    await runs.resolveIncident(RETRY);

    const result = await runs.resolveIncident({
      ...RETRY,
      idempotencyKey: 'key-2',
    });

    expect(code(result)).toBe('incident_resolved');
  });

  it('recusa a resolução que o incidente não permite', async () => {
    const { runs } = seeded(
      fakeRun(),
      fakeIncident({ allowedResolutions: ['skip'] }),
    );

    expect(code(await runs.resolveIncident(RETRY))).toBe(
      'resolution_not_allowed',
    );
  });

  it.each([
    ['encerrada', fakeRun({ lifecycle: 'closed' }), 'run_closed'],
    ['em cancelamento', fakeRun({ lifecycle: 'cancelling' }), 'run_closed'],
    ['pausada', fakeRun({ lifecycle: 'paused' }), 'run_paused'],
    [
      'com a pausa pedida',
      fakeRun({ pending: fakePending('pause') }),
      'run_paused',
    ],
  ])('recusa resolver com a execução %s', async (_name, run, expected) => {
    const { runs } = seeded(run);

    expect(code(await runs.resolveIncident(RETRY))).toBe(expected);
  });

  it('diz que não achou a execução nem o incidente', async () => {
    const { runs } = seeded();

    const noRun = await runs.resolveIncident({ ...RETRY, runId: 'run-9' });
    const noIncident = await runs.resolveIncident({
      ...RETRY,
      incidentId: 'inc-9',
    });

    expect(code(noRun)).toBe('not_found');
    expect(code(noIncident)).toBe('not_found');
  });

  it.each([
    [
      'o pulo sem o caminho, quando a etapa tem escolhas',
      { kind: 'skip' as const },
      fakeIncident({ choices: [{ id: 'x-1', name: 'Seguir' }] }),
    ],
    [
      'o pulo por um caminho que a etapa não tem',
      { kind: 'skip' as const, exit: 'x-9' },
      fakeIncident({ choices: [{ id: 'x-1', name: 'Seguir' }] }),
    ],
    ['a confirmação sem valores', { kind: 'confirm' as const }, fakeIncident()],
    [
      'a confirmação sem o caminho, quando a etapa tem escolhas',
      { kind: 'confirm' as const, values: {} },
      fakeIncident({ choices: [{ id: 'x-1', name: 'Seguir' }] }),
    ],
    [
      'a reatribuição sem responsável',
      { kind: 'reassign' as const },
      fakeIncident(),
    ],
  ])('recusa %s', async (_name, change, incident) => {
    const { runs } = seeded(fakeRun(), incident);

    const result = await runs.resolveIncident({ ...RETRY, ...change });

    expect(code(result)).toBe('invalid_input');
  });

  it('aceita o pulo pelo caminho da etapa e a próxima falha enfileirada vale uma vez', async () => {
    const { runs } = seeded(
      fakeRun(),
      fakeIncident({ choices: [{ id: 'x-1', name: 'Seguir' }] }),
    );
    runs.failNext('resolveIncident', {
      ok: false,
      error: { kind: 'network', message: 'x' },
    });

    const failed = await runs.resolveIncident({
      ...RETRY,
      kind: 'skip',
      exit: 'x-1',
    });
    const accepted = await runs.resolveIncident({
      ...RETRY,
      kind: 'skip',
      exit: 'x-1',
    });

    expect(failed.ok).toBe(false);
    expect(accepted.ok).toBe(true);
  });
});

describe('fakeRunApi, incidentes de execuções diferentes com o mesmo `incidentId`', () => {
  function twoRuns() {
    const runs = fakeRunApi([fakeRun(), fakeRun({ runId: 'run-2' })]);
    runs.putIncident(
      fakeIncident({ runId: 'run-1', incidentId: 'incident-1' }),
    );
    runs.putIncident(
      fakeIncident({
        runId: 'run-2',
        incidentId: 'incident-1',
        stepName: 'Outra etapa',
      }),
    );
    return runs;
  }

  it('guarda os dois, em vez de trocar um pelo outro', () => {
    const runs = twoRuns();

    expect(runs.incidents().map((item) => item.runId)).toEqual([
      'run-1',
      'run-2',
    ]);
  });

  it('resolve só o incidente da execução pedida', async () => {
    const runs = twoRuns();

    await runs.resolveIncident({
      ...RETRY,
      runId: 'run-2',
      incidentId: 'incident-1',
    });

    expect(runs.incidents().map((item) => [item.runId, item.state])).toEqual([
      ['run-1', 'open'],
      ['run-2', 'resolved'],
    ]);
  });
});
