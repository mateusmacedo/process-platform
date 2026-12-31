import { act, renderHook } from '@testing-library/react';
import { Activity, type ReactNode } from 'react';

import { failed, kindOfStatus } from '@/shared/api/api-result';
import {
  createFakeAssistanceApi,
  type FakeAssistanceApi,
  type FakeProgress,
} from '@/shared/api/assistance-api-fake';
import { ASSISTANCE_DISABLED_MESSAGE } from '@/shared/api/assistance-errors';
import { RealtimeProvider } from '@/shared/api/realtime-context';
import { changeOf, createFakeChannel } from '@/shared/api/realtime-test-kit';

import { POLL_LIMIT_MS } from './suggestion-reading';
import { CATCH_UP_MS, REVEAL_INTERVAL_MS } from './suggestion-reveal';
import { announcementOf } from './suggestion-tracking';
import { useSuggestion } from './use-suggestion';

const REQUEST = {
  intent: 'describeProcess',
  text: 'Triar o pedido',
  answers: [],
  base: { processId: 'p-1', draftRevision: 1, editorChange: 0, levelPath: [] },
} as const;

function setup(api: FakeAssistanceApi = createFakeAssistanceApi()) {
  api.enable('w-1');
  const channel = createFakeChannel();
  const readSuggestion = vi.spyOn(api, 'readSuggestion');
  const wrapper = ({ children }: { readonly children: ReactNode }) => (
    <RealtimeProvider value={channel}>{children}</RealtimeProvider>
  );
  const hook = renderHook(() => useSuggestion({ workspaceId: 'w-1', api }), {
    wrapper,
  });
  return { api, channel, hook, readSuggestion };
}

type Setup = ReturnType<typeof setup>;

async function elapse(ms: number) {
  await act(() => vi.advanceTimersByTimeAsync(ms));
}

const DISABLED = failed({
  kind: kindOfStatus(409),
  status: 409,
  problem: {
    type: 'assistance_disabled',
    title: 'assistance_disabled',
    status: 409,
  },
});

/** O pedido acabou na tela: sem etapa, sem partes, sem pausa e com um aviso só. */
function expectEndedByDisabling({ hook }: Setup) {
  expect(hook.result.current).toMatchObject({
    phase: 'idle',
    phaseLabel: '',
    suggestionId: null,
    parts: [],
    paused: false,
    testAnswer: false,
    errorMessage: ASSISTANCE_DISABLED_MESSAGE,
    failureMessage: undefined,
  });
}

const STEP_MS = 10;

// WHY: cada parte agenda a seguinte depois de renderizar, o que só acontece quando o `act` termina.
async function elapseInSteps(ms: number) {
  for (let passed = 0; passed < ms; passed += STEP_MS) {
    await elapse(STEP_MS);
  }
}

async function requested(context: Setup = setup()) {
  await act(() => context.hook.result.current.request(REQUEST));
  return context;
}

async function connect({ channel }: Setup) {
  await act(async () => channel.listener().status('open'));
}

let revision = 0;

async function notify({ channel }: Setup, id = 's-1') {
  revision += 1;
  await act(async () =>
    channel.listener().change(changeOf('suggestion', id, revision)),
  );
}

const seqs = ({ hook }: Setup) =>
  hook.result.current.parts.map((part) => part.seq);

describe('useSuggestion', () => {
  beforeEach(() => {
    vi.useFakeTimers({
      toFake: ['setTimeout', 'clearTimeout', 'Date'],
    });
  });

  afterEach(() => {
    vi.useRealTimers();
  });

  it('começa parada e só assina o canal quando há pedido', async () => {
    const context = setup();

    expect(context.hook.result.current.phase).toBe('idle');
    expect(context.channel.opened).toHaveLength(0);

    await requested(context);

    expect(context.channel.opened.at(-1)?.resources).toEqual(['suggestions']);
    expect(context.hook.result.current.phase).toBe('queued');
  });

  it('diz que está lendo o processo enquanto o pedido não voltou', async () => {
    const api = createFakeAssistanceApi();
    vi.spyOn(api, 'requestSuggestion').mockReturnValue(new Promise(() => {}));
    const context = setup(api);

    act(() => {
      void context.hook.result.current.request(REQUEST);
    });

    expect(context.hook.result.current.phase).toBe('sending');
    expect(context.hook.result.current.announcement.text).toBe(
      'Lendo o processo',
    );
  });

  it('entrega as partes em ordem a cada aviso do canal', async () => {
    const context = await requested();
    await connect(context);
    context.api.addPart('s-1', { kind: 'understanding' });
    await notify(context);
    expect(seqs(context)).toEqual([1]);
    expect(context.hook.result.current.phase).toBe('assembling');

    context.api.addPart('s-1', { kind: 'operation' });
    await notify(context);
    await elapse(REVEAL_INTERVAL_MS);

    expect(seqs(context)).toEqual([1, 2]);
    expect(context.readSuggestion).toHaveBeenLastCalledWith({
      workspaceId: 'w-1',
      suggestionId: 's-1',
      afterPart: 1,
    });
  });

  it('segura a parte adiantada e ignora a repetida', async () => {
    const context = await requested();
    await connect(context);
    const part = (seq: number) => ({
      seq,
      kind: 'operation' as const,
      understanding: '',
      sourceExcerpt: '',
      replaces: 0,
      reason: '',
      explained: false,
      content: {},
    });
    const answer = (...received: number[]) =>
      context.readSuggestion.mockResolvedValueOnce({
        ok: true,
        value: {
          id: 's-1',
          status: 'pending',
          partial: false,
          testAnswer: false,
          parts: received.map(part),
        },
      });

    answer(2);
    await notify(context);
    expect(seqs(context)).toEqual([]);

    answer(2, 1, 1);
    await notify(context);
    await elapse(REVEAL_INTERVAL_MS);

    expect(seqs(context)).toEqual([1, 2]);
  });

  it('ignora o aviso de outra sugestão', async () => {
    const context = await requested();
    await connect(context);
    const before = context.readSuggestion.mock.calls.length;

    await notify(context, 's-99');

    expect(context.readSuggestion.mock.calls).toHaveLength(before);
  });

  it('relê em 1, 2 e 4 s com o canal caído', async () => {
    const context = await requested();
    await connect(context);
    await act(async () => context.channel.listener().status('reconnecting'));
    const before = context.readSuggestion.mock.calls.length;
    const reads = () => context.readSuggestion.mock.calls.length - before;

    await elapse(1_000);
    expect(reads()).toBe(1);
    await elapse(1_999);
    expect(reads()).toBe(1);
    await elapse(1);
    expect(reads()).toBe(2);
    await elapse(4_000);
    expect(reads()).toBe(3);
  });

  it('não relê por tempo com o canal aberto, até o prazo', async () => {
    const context = await requested();
    await connect(context);
    const before = context.readSuggestion.mock.calls.length;

    await elapse(30_000);
    expect(context.readSuggestion.mock.calls).toHaveLength(before);

    await elapse(POLL_LIMIT_MS);

    expect(context.readSuggestion.mock.calls).toHaveLength(before + 1);
    expect(context.hook.result.current.stalled).toBe(true);
  });

  it('congela a exibição na pausa e retoma a fila uma a uma', async () => {
    const context = await requested();
    await connect(context);
    context.api.addPart('s-1', { kind: 'operation' });
    await notify(context);
    act(() => context.hook.result.current.pause());

    context.api.addPart('s-1', { kind: 'operation' });
    await notify(context);

    expect(seqs(context)).toEqual([1]);
    expect(context.hook.result.current.heldCount).toBe(1);
    act(() => context.hook.result.current.unpause());
    await elapse(REVEAL_INTERVAL_MS);
    expect(seqs(context)).toEqual([1, 2]);
  });

  it('cancela e deixa de mostrar as partes', async () => {
    const context = await requested();
    await connect(context);
    context.api.addPart('s-1', { kind: 'operation' });
    await notify(context);

    await act(() => context.hook.result.current.cancel());

    expect(context.hook.result.current.phase).toBe('cancelled');
    expect(seqs(context)).toEqual([]);
  });

  it('para e fica com o que existe', async () => {
    const context = await requested();
    await connect(context);
    context.api.addPart('s-1', { kind: 'operation' });
    await notify(context);

    await act(() => context.hook.result.current.stop());

    expect(context.hook.result.current.phase).toBe('ready');
    expect(context.hook.result.current.partial).toBe(true);
    expect(seqs(context)).toEqual([1]);
  });

  it('termina em falha com o motivo e fecha o canal', async () => {
    const context = await requested();
    await connect(context);
    context.api.finish('s-1', { status: 'failed', failure: 'timed_out' });

    await notify(context);

    expect(context.hook.result.current.phase).toBe('failed');
    expect(context.hook.result.current.failureMessage).toBe(
      'A resposta demorou mais que o prazo.',
    );
    expect(context.channel.closed).toContain(0);
  });

  it('mostra a recusa do pedido e repete a mesma chave na nova tentativa', async () => {
    const api = createFakeAssistanceApi();
    const create = vi.spyOn(api, 'requestSuggestion').mockResolvedValue({
      ok: false,
      error: { kind: 'network', message: 'sem rede' },
    });
    const context = setup(api);

    await requested(context);
    await requested(context);

    expect(context.hook.result.current.phase).toBe('idle');
    expect(context.hook.result.current.errorMessage).toBe('sem rede');
    expect(create.mock.calls[0]?.[0].idempotencyKey).toBe(
      create.mock.calls[1]?.[0].idempotencyKey,
    );
  });

  it('encerra o acompanhamento quando a leitura diz que o pedido não existe', async () => {
    const context = await requested();
    await connect(context);
    context.readSuggestion.mockResolvedValueOnce({
      ok: false,
      error: { kind: 'not-found', status: 404, message: 'sumiu' },
    });

    await notify(context);

    expect(context.hook.result.current.phase).toBe('failed');
    expect(context.channel.closed).toContain(0);
  });

  it('encerra o pedido em andamento quando a operação é desligada e não relê mais', async () => {
    const context = await requested();
    context.api.addPart('s-1', { kind: 'understanding' });
    await elapse(1_000);
    act(() => context.hook.result.current.pause());
    context.readSuggestion.mockResolvedValue(DISABLED);

    await elapse(2_000);
    const reads = context.readSuggestion.mock.calls.length;
    await elapse(POLL_LIMIT_MS * 2);

    expectEndedByDisabling(context);
    expect(context.readSuggestion).toHaveBeenCalledTimes(reads);
    expect(vi.getTimerCount()).toBe(0);
  });

  it('fecha o canal do pedido que o desligar da operação invalidou', async () => {
    const context = await requested();
    await connect(context);
    context.readSuggestion.mockResolvedValue(DISABLED);

    await notify(context);

    expectEndedByDisabling(context);
    expect(context.channel.closed).toContain(0);
  });

  it('encerra o pedido retomado com a operação desligada', async () => {
    const context = setup();
    context.readSuggestion.mockResolvedValue(DISABLED);

    await act(() => context.hook.result.current.resume('s-1'));

    expectEndedByDisabling(context);
  });

  it.each([
    ['cancel', 'cancelSuggestion'],
    ['stop', 'stopSuggestion'],
  ] as const)(
    'encerra o pedido quando o %s é recusado pela operação desligada',
    async (command, call) => {
      const context = await requested();
      vi.spyOn(context.api, call).mockResolvedValue(DISABLED);

      await act(() => context.hook.result.current[command]());

      expectEndedByDisabling(context);
    },
  );

  it('para de acompanhar ao sair da tela', async () => {
    const context = await requested();
    context.hook.unmount();
    const before = context.readSuggestion.mock.calls.length;

    await elapse(60_000);

    expect(context.readSuggestion.mock.calls).toHaveLength(before);
    expect(context.channel.closed).toContain(0);
  });

  it('anuncia uma vez a etapa e o lote de partes', async () => {
    const context = await requested();
    await connect(context);
    context.api.addPart('s-1', { kind: 'understanding' });
    context.api.addPart('s-1', { kind: 'operation' });
    await notify(context);
    expect(context.hook.result.current.announcement.text).toBe(
      'Montando a sugestão: 2 itens novos',
    );
    const { turn } = context.hook.result.current.announcement;

    await notify(context);

    expect(context.hook.result.current.announcement.turn).toBe(turn);
  });

  it('retoma um pedido aberto e lê o que já existe assim que o canal abre', async () => {
    const context = setup();
    const made = await context.api.requestSuggestion({
      workspaceId: 'w-1',
      request: REQUEST,
      idempotencyKey: 'k',
    });
    const id = made.ok ? made.value.id : '';
    await act(() => context.hook.result.current.resume(id));
    context.api.addPart(id, { kind: 'operation' });

    await connect(context);

    expect(seqs(context)).toEqual([1]);
  });

  it('relê quando o canal pede para recarregar', async () => {
    const context = await requested();
    await connect(context);
    context.api.addPart('s-1', { kind: 'operation' });

    await act(async () => context.channel.listener().reset());

    expect(seqs(context)).toEqual([1]);
  });

  it('volta a reler quando a pessoa tenta de novo depois do prazo', async () => {
    const context = await requested();
    await connect(context);
    await elapse(POLL_LIMIT_MS);
    context.api.addPart('s-1', { kind: 'operation' });

    await act(() => context.hook.result.current.retry());

    expect(context.hook.result.current.stalled).toBe(false);
    expect(seqs(context)).toEqual([1]);
  });

  it('esquece o pedido e fecha o canal no reset', async () => {
    const context = await requested();

    act(() => context.hook.result.current.reset());

    expect(context.hook.result.current.phase).toBe('idle');
    expect(context.channel.closed).toContain(0);
  });

  describe('partes que chegam juntas', () => {
    async function arrived(count: number) {
      const context = await requested();
      await connect(context);
      for (let index = 0; index < count; index += 1) {
        context.api.addPart('s-1', { kind: 'operation' });
      }
      await notify(context);
      return context;
    }

    it('entrega uma a uma, em ordem, com o intervalo curto', async () => {
      const context = await arrived(3);
      expect(seqs(context)).toEqual([1]);

      await elapse(REVEAL_INTERVAL_MS - 1);
      expect(seqs(context)).toEqual([1]);
      await elapse(1);
      expect(seqs(context)).toEqual([1, 2]);
      await elapse(REVEAL_INTERVAL_MS);
      expect(seqs(context)).toEqual([1, 2, 3]);
    });

    it('acelera com a fila grande e alcança o que chegou dentro do limite', async () => {
      const context = await arrived(60);

      await elapseInSteps(CATCH_UP_MS / 2);
      expect(seqs(context).length).toBeGreaterThan(
        CATCH_UP_MS / 2 / REVEAL_INTERVAL_MS + 1,
      );
      expect(seqs(context).length).toBeLessThan(60);
      await elapseInSteps(CATCH_UP_MS / 2 + 100);

      expect(seqs(context)).toHaveLength(60);
    });

    it('só mostra o desfecho depois da última parte', async () => {
      const context = await requested();
      await connect(context);
      context.api.addPart('s-1', { kind: 'operation' });
      context.api.addPart('s-1', { kind: 'operation' });
      context.api.finish('s-1', { status: 'ready', partial: true });
      await notify(context);

      expect(context.hook.result.current.phase).toBe('assembling');
      expect(context.hook.result.current.partial).toBe(false);
      expect(context.hook.result.current.announcement.text).toBe(
        'Montando a sugestão: 2 itens novos',
      );
      await elapse(REVEAL_INTERVAL_MS);

      expect(context.hook.result.current.phase).toBe('ready');
      expect(context.hook.result.current.partial).toBe(true);
      expect(context.hook.result.current.announcement.text).toBe(
        'Sugestão pronta',
      );
      expect(vi.getTimerCount()).toBe(0);
    });

    it('só mostra o motivo da falha depois da última parte', async () => {
      const context = await requested();
      await connect(context);
      context.api.addPart('s-1', { kind: 'operation' });
      context.api.addPart('s-1', { kind: 'operation' });
      context.api.finish('s-1', { status: 'failed', failure: 'timed_out' });
      await notify(context);

      expect(context.hook.result.current.failureMessage).toBeUndefined();
      await elapse(REVEAL_INTERVAL_MS);

      expect(context.hook.result.current.failureMessage).toBe(
        'A resposta demorou mais que o prazo.',
      );
    });

    it('cancela no meio da fila sem deixar temporizador', async () => {
      const context = await arrived(5);

      await act(() => context.hook.result.current.cancel());

      expect(context.hook.result.current.phase).toBe('cancelled');
      expect(seqs(context)).toEqual([]);
      expect(vi.getTimerCount()).toBe(0);
    });

    it('cancela a fila de um pedido que o serviço já tinha concluído', async () => {
      const context = await requested();
      await connect(context);
      context.api.addPart('s-1', { kind: 'operation' });
      context.api.addPart('s-1', { kind: 'operation' });
      context.api.finish('s-1', { status: 'ready' });
      await notify(context);

      await act(() => context.hook.result.current.cancel());

      expect(context.hook.result.current.phase).toBe('cancelled');
      expect(seqs(context)).toEqual([]);
      expect(vi.getTimerCount()).toBe(0);
    });

    it('para no meio da fila e segue entregando o que o serviço guardou', async () => {
      const context = await arrived(3);

      await act(() => context.hook.result.current.stop());
      expect(context.hook.result.current.phase).toBe('assembling');
      await elapse(REVEAL_INTERVAL_MS);
      await elapse(REVEAL_INTERVAL_MS);

      expect(context.hook.result.current.phase).toBe('ready');
      expect(seqs(context)).toEqual([1, 2, 3]);
    });

    it('não entrega nada na pausa e retoma uma a uma', async () => {
      const context = await arrived(4);
      act(() => context.hook.result.current.pause());

      await elapse(CATCH_UP_MS * 2);
      expect(seqs(context)).toEqual([1]);
      expect(context.hook.result.current.heldCount).toBe(3);

      act(() => context.hook.result.current.unpause());
      await elapse(REVEAL_INTERVAL_MS);
      expect(seqs(context)).toEqual([1, 2]);
      expect(context.hook.result.current.heldCount).toBe(0);
    });

    it('não deixa temporizador ao esquecer o pedido', async () => {
      const context = await arrived(5);

      act(() => context.hook.result.current.reset());

      expect(seqs(context)).toEqual([]);
      expect(vi.getTimerCount()).toBe(0);
    });

    it('não deixa temporizador ao sair da tela', async () => {
      const context = await arrived(5);

      context.hook.unmount();

      expect(vi.getTimerCount()).toBe(0);
    });
  });

  describe('pausa, anúncio e tela escondida', () => {
    async function pausedWith(count: number) {
      const context = await requested();
      await connect(context);
      for (let index = 0; index < count; index += 1) {
        context.api.addPart('s-1', { kind: 'operation' });
      }
      await notify(context);
      act(() => context.hook.result.current.pause());
      return context;
    }

    it('não despeja a fila ao retomar uma pausa longa', async () => {
      const context = await pausedWith(10);
      await elapse(CATCH_UP_MS * 2);

      act(() => context.hook.result.current.unpause());
      await elapseInSteps(REVEAL_INTERVAL_MS * 2);

      expect(seqs(context).length).toBeLessThanOrEqual(4);
    });

    it('não anuncia de novo na pausa o que já tinha anunciado', async () => {
      const context = await pausedWith(3);
      const { turn } = context.hook.result.current.announcement;

      act(() => context.hook.result.current.unpause());

      expect(context.hook.result.current.announcement.turn).toBe(turn);
    });

    it('anuncia ao retomar o que chegou durante a pausa', async () => {
      const context = await pausedWith(2);
      context.api.addPart('s-1', { kind: 'operation' });
      await notify(context);

      act(() => context.hook.result.current.unpause());

      expect(context.hook.result.current.announcement.text).toBe(
        'Montando a sugestão: 1 item novo',
      );
    });

    it('não anuncia quando nem a etapa nem a contagem sobem', () => {
      const state = { label: 'Montando a sugestão', count: 3 };

      expect(announcementOf({ before: state, after: state })).toBeNull();
    });

    it('encerra o acompanhamento quando o Next esconde a tela', async () => {
      const api = createFakeAssistanceApi();
      api.enable('w-1');
      const channel = createFakeChannel();
      let mode: 'visible' | 'hidden' = 'visible';
      const hook = renderHook(
        () => useSuggestion({ workspaceId: 'w-1', api }),
        {
          wrapper: ({ children }: { readonly children: ReactNode }) => (
            <RealtimeProvider value={channel}>
              <Activity mode={mode}>{children}</Activity>
            </RealtimeProvider>
          ),
        },
      );
      await act(() => hook.result.current.request(REQUEST));

      mode = 'hidden';
      hook.rerender();
      mode = 'visible';
      hook.rerender();

      expect(hook.result.current.phase).toBe('idle');
    });
  });

  describe('etapas do serviço', () => {
    async function at(progress: FakeProgress) {
      const context = await requested();
      await connect(context);
      context.api.advance('s-1', progress);
      await notify(context);
      return context;
    }

    it.each([
      ['queued', undefined, 'Na fila'],
      ['reading', undefined, 'Preparando os dados do processo'],
      ['consulting', 'read_decision', 'Lendo a decisão'],
      ['consulting', 'read_form', 'Lendo o formulário'],
      ['consulting', 'read_step', 'Lendo um bloco'],
      ['consulting', 'read_field', 'Lendo um campo'],
      ['consulting', 'list_data_before', 'Lendo os dados anteriores'],
      ['consulting', 'nova_leitura', 'Consultando o processo'],
      ['assembling', undefined, 'Montando a sugestão'],
      ['checking', undefined, 'Conferindo a sugestão'],
    ] as const)('na etapa %s (%s) diz "%s"', async (stage, tool, label) => {
      const context = await at({ stage, stageTool: tool, revision: 1 });

      expect(context.hook.result.current.phase).toBe(stage);
      expect(context.hook.result.current.phaseLabel).toBe(label);
    });

    it('anuncia a troca de leitura dentro da mesma etapa', async () => {
      const context = await at({
        stage: 'consulting',
        stageTool: 'read_decision',
        revision: 1,
      });

      context.api.advance('s-1', { stageTool: 'read_form', revision: 2 });
      await notify(context);

      expect(context.hook.result.current.announcement.text).toBe(
        'Lendo o formulário',
      );
    });

    it('não volta a etapa com uma leitura de revisão anterior', async () => {
      const context = await at({ stage: 'checking', revision: 7 });

      context.api.advance('s-1', { stage: 'reading', revision: 3 });
      await notify(context);

      expect(context.hook.result.current.phase).toBe('checking');
    });

    it('para de reler 10 s depois do prazo do serviço', async () => {
      const deadline = new Date(Date.now() + 20_000).toISOString();
      const context = await at({ deadline });

      await elapse(29_999);
      expect(context.hook.result.current.stalled).toBe(false);
      await elapse(1);

      expect(context.hook.result.current.stalled).toBe(true);
    });

    it('ainda espera 10 s quando o relógio do navegador já passou do prazo', async () => {
      const deadline = new Date(Date.now() - 600_000).toISOString();
      const context = await at({ deadline });

      await elapse(9_999);
      expect(context.hook.result.current.stalled).toBe(false);
      await elapse(1);

      expect(context.hook.result.current.stalled).toBe(true);
    });

    it('não espera além do limite com um prazo muito distante', async () => {
      const deadline = new Date(Date.now() + 3_600_000).toISOString();
      const context = await at({ deadline });

      await elapse(POLL_LIMIT_MS);

      expect(context.hook.result.current.stalled).toBe(true);
    });
  });
});
