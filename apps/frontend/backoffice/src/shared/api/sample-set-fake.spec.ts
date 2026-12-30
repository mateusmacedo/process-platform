import { failed } from './api-result';
import { fakeProcessApi, refusal } from './process-api-fake';

const ON = { workspaceId: 'w-1', processId: 'p-1' };
const MISSING = { ok: false, error: { status: 404 } };
const STALE = { ok: false, error: { status: 412 } };
const TAKEN = {
  ok: false,
  error: { status: 409, problem: { type: 'sample_set_name_taken' } },
};

async function withOneSet() {
  const api = fakeProcessApi([{ name: 'A' }]);
  await api.createSampleSet({
    ...ON,
    idempotencyKey: 'k-1',
    name: 'Caso',
    answers: [],
  });
  return api;
}

const on = (sampleSetId: string, revision = 1) => ({
  ...ON,
  sampleSetId,
  revision,
  idempotencyKey: 'k-2',
  name: 'Outro',
  answers: [],
});

describe('fakeSampleSets', () => {
  it('recusa o nome repetido no mesmo processo', async () => {
    const api = await withOneSet();

    const taken = await api.createSampleSet({
      ...ON,
      idempotencyKey: 'k-2',
      name: 'Caso',
      answers: [],
    });

    expect(taken).toMatchObject(TAKEN);
  });

  it('não acha o conjunto que não existe na leitura, na troca e na remoção', async () => {
    const api = await withOneSet();

    expect(await api.readSampleSet(on('set-9'))).toMatchObject(MISSING);
    expect(await api.changeSampleSet(on('set-9'))).toMatchObject(MISSING);
    expect(await api.removeSampleSet(on('set-9'))).toMatchObject(MISSING);
  });

  it('troca e remove só com a revisão lida', async () => {
    const api = await withOneSet();

    expect(await api.changeSampleSet(on('set-1', 9))).toMatchObject(STALE);
    expect(await api.removeSampleSet(on('set-1', 9))).toMatchObject(STALE);

    const changed = await api.changeSampleSet(on('set-1'));
    expect(changed).toMatchObject({
      ok: true,
      value: { name: 'Outro', revision: 2 },
    });
    expect(await api.removeSampleSet(on('set-1', 2))).toMatchObject({
      ok: true,
    });
    expect(await api.listSampleSets(ON)).toMatchObject({
      ok: true,
      value: [],
    });
  });

  it('devolve a falha combinada em cada operação, sem mudar os conjuntos', async () => {
    const api = await withOneSet();
    const failure = refusal(500, 'internal');
    api.failNext('readSampleSet', failure);
    api.failNext('changeSampleSet', failure);
    api.failNext('removeSampleSet', failure);
    api.failNext('createSampleSet', failure);

    expect(await api.readSampleSet(on('set-1'))).toEqual(failed(failure.error));
    expect(await api.changeSampleSet(on('set-1'))).toEqual(
      failed(failure.error),
    );
    expect(await api.removeSampleSet(on('set-1'))).toEqual(
      failed(failure.error),
    );
    expect(await api.createSampleSet({ ...on('set-1'), name: 'Novo' })).toEqual(
      failed(failure.error),
    );
    expect(await api.listSampleSets(ON)).toMatchObject({
      value: [{ name: 'Caso', revision: 1 }],
    });
  });
});

describe('fakeProcessApi: revisões do rascunho', () => {
  const ofRevision = { ...ON, number: 1, idempotencyKey: 'k-1' };

  it('pagina, lê e restaura a revisão como uma nova', async () => {
    const api = fakeProcessApi([{ name: 'A' }]);

    const page = await api.listRevisionPage(ON);
    const read = await api.readRevision(ofRevision);
    const restored = await api.restoreRevision({
      ...ofRevision,
      draftRevision: 'r-1',
    } as never);

    expect(page).toMatchObject({ ok: true, value: { nextCursor: null } });
    expect(read.ok && restored.ok && restored.value.revision.number).toBe(
      read.ok ? read.value.revision.number + 1 : 0,
    );
  });

  it('não acha o processo que não existe', async () => {
    const api = fakeProcessApi();

    expect(await api.listRevisionPage(ON)).toMatchObject(MISSING);
    expect(await api.readRevision(ofRevision)).toMatchObject(MISSING);
    expect(await api.restoreRevision(ofRevision as never)).toMatchObject(
      MISSING,
    );
  });
});
