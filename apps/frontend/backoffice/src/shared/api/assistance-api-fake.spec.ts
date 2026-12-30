import { createFakeAssistanceApi } from './assistance-api-fake';

const AT = { workspaceId: 'w-1' };
const REQUEST = {
  intent: 'describeProcess',
  text: 'Triar',
  answers: [],
  base: { processId: 'p-1', draftRevision: 1, editorChange: 0, levelPath: [] },
} as const;

async function requested() {
  const api = createFakeAssistanceApi();
  api.enable('w-1');
  const created = await api.requestSuggestion({
    ...AT,
    request: REQUEST,
    idempotencyKey: 'k',
  });
  if (!created.ok) {
    throw new Error('o pedido foi recusado');
  }
  return { api, id: created.value.id };
}

describe('createFakeAssistanceApi', () => {
  it('nasce desligada, na revisão 0, e recusa o pedido', async () => {
    const api = createFakeAssistanceApi();

    const settings = await api.readSettings(AT);
    const refused = await api.requestSuggestion({
      ...AT,
      request: REQUEST,
      idempotencyKey: 'k',
    });

    expect(settings).toEqual({
      ok: true,
      value: { enabled: false, revision: 0 },
    });
    expect(!refused.ok && refused.error.problem?.type).toBe(
      'assistance_disabled',
    );
  });

  it('recusa com 412 a gravação sobre uma revisão antiga', async () => {
    const api = createFakeAssistanceApi();
    api.enable('w-1');

    const stale = await api.changeSettings({
      ...AT,
      enabled: false,
      revision: 0,
      idempotencyKey: 'k',
    });

    expect(!stale.ok && stale.error.status).toBe(412);
  });

  it('entrega só as partes depois de afterPart', async () => {
    const { api, id } = await requested();
    api.addPart(id, { kind: 'understanding' });
    api.addPart(id, { kind: 'operation' });

    const read = await api.readSuggestion({
      ...AT,
      suggestionId: id,
      afterPart: 1,
    });

    expect(read.ok && read.value.parts.map((part) => part.seq)).toEqual([2]);
  });

  it('para com o que existe e cancela sem entregar as partes', async () => {
    const stopping = await requested();
    stopping.api.addPart(stopping.id, { kind: 'operation' });
    const cancelling = await requested();
    cancelling.api.addPart(cancelling.id, { kind: 'operation' });

    await stopping.api.stopSuggestion({
      ...AT,
      suggestionId: stopping.id,
      idempotencyKey: 's',
    });
    await cancelling.api.cancelSuggestion({
      ...AT,
      suggestionId: cancelling.id,
      idempotencyKey: 'c',
    });

    const stopped = await stopping.api.readSuggestion({
      ...AT,
      suggestionId: stopping.id,
      afterPart: 0,
    });
    const cancelled = await cancelling.api.readSuggestion({
      ...AT,
      suggestionId: cancelling.id,
      afterPart: 0,
    });
    expect(stopped.ok && stopped.value).toMatchObject({
      status: 'ready',
      partial: true,
    });
    expect(cancelled.ok && cancelled.value).toMatchObject({
      status: 'cancelled',
      parts: [],
    });
  });

  it('deixa de listar o pedido encerrado', async () => {
    const { api, id } = await requested();

    api.finish(id, { status: 'ready' });
    const open = await api.listOpenSuggestions(AT);

    expect(open).toEqual({ ok: true, value: [] });
  });
});
