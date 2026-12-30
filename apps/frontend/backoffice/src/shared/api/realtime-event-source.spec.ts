import type { RealtimeListener } from './realtime-channel';
import {
  createEventSourceChannel,
  realtimeStreamUrl,
} from './realtime-event-source';
import { FakeEventSource } from './realtime-test-kit';

function listenerSpy() {
  const listener = {
    change: vi.fn(),
    reset: vi.fn(),
    ready: vi.fn(),
    status: vi.fn(),
    closed: vi.fn(),
  } satisfies RealtimeListener;
  return listener;
}

/** Sem variação na espera: cada reabertura acontece no fim do degrau (2 s, 4 s, 8 s, 16 s e, no teto, 30 s). */
const WHOLE_STEP = () => 1;
const GIVE_UP_AFTER_MS = 60_000;

function open(random: () => number = WHOLE_STEP) {
  const sources: FakeEventSource[] = [];
  const channel = createEventSourceChannel({
    connect: (url) => {
      const source = new FakeEventSource(url);
      sources.push(source);
      return source;
    },
    random,
  });
  const listener = listenerSpy();
  const subscription = channel.open({
    workspaceId: 'ws 1',
    resources: ['board:b1', 'tasks:mine'],
    listener,
  });
  return { source: sources[0], sources, listener, subscription };
}

function latest(sources: readonly FakeEventSource[]): FakeEventSource {
  const source = sources.at(-1);
  if (source === undefined) {
    throw new Error('Nenhuma conexão aberta.');
  }
  return source;
}

/** Fecha de vez a conexão mais recente e devolve quanto tempo passou até o canal abrir a seguinte. */
function reopenDelayAfterClose(sources: FakeEventSource[]): number {
  const before = sources.length;
  latest(sources).closeForGood();
  let elapsed = 0;
  while (sources.length === before && elapsed < GIVE_UP_AFTER_MS) {
    vi.advanceTimersByTime(1_000);
    elapsed += 1_000;
  }
  return elapsed;
}

describe('canal de tempo real e as sugestões', () => {
  it('entrega a mudança de uma sugestão', () => {
    const { source, listener } = open();
    const change = {
      resource: { type: 'suggestion', id: 's-1', revision: 3 },
      scope: {},
    };

    source?.emit('change', JSON.stringify(change));

    expect(listener.change).toHaveBeenCalledWith(change);
  });
});

describe('realtimeStreamUrl', () => {
  it('monta o endereço na própria origem, com um resource por recurso', () => {
    expect(
      realtimeStreamUrl({
        workspaceId: 'ws 1',
        resources: ['board:b1', 'run:r1'],
      }),
    ).toBe(
      '/panel-api/v1/realtime/stream?workspaceId=ws+1&resource=board%3Ab1&resource=run%3Ar1',
    );
  });
});

describe('createEventSourceChannel', () => {
  it('abre a conexão com os recursos da tela e avisa que está conectando', () => {
    const { source, listener } = open();

    expect(source.url).toContain('workspaceId=ws+1');
    expect(source.url).toContain('resource=board%3Ab1');
    expect(source.url).toContain('resource=tasks%3Amine');
    expect(listener.status).toHaveBeenCalledWith('connecting');
  });

  it('traduz o evento change com o recurso, a revisão e o escopo', () => {
    const { source, listener } = open();

    source.emit(
      'change',
      JSON.stringify({
        resource: { type: 'card', id: 'c1', revision: 4 },
        scope: { boardId: 'b1', cardId: 'c1', extra: 'x' },
      }),
    );

    expect(listener.change).toHaveBeenCalledWith({
      resource: { type: 'card', id: 'c1', revision: 4 },
      scope: { boardId: 'b1', cardId: 'c1' },
    });
  });

  it.each([
    ['texto que não é JSON', 'não-json'],
    ['sem recurso', JSON.stringify({ scope: {} })],
    [
      'tipo desconhecido',
      JSON.stringify({ resource: { type: 'x', id: '1', revision: 1 } }),
    ],
    [
      'revisão que não é número',
      JSON.stringify({ resource: { type: 'run', id: '1', revision: '1' } }),
    ],
  ])('ignora o change %s', (_name, data) => {
    const { source, listener } = open();

    source.emit('change', data);
    source.emit('change');

    expect(listener.change).not.toHaveBeenCalled();
  });

  it('avisa o reset e a conexão aberta, sem queda antes', () => {
    const { source, listener } = open();

    source.emit('ready', '{}');
    source.emit('reset', '{}');

    expect(listener.ready).toHaveBeenCalledWith({ afterDrop: false });
    expect(listener.status).toHaveBeenLastCalledWith('open');
    expect(listener.reset).toHaveBeenCalledTimes(1);
  });

  it('marca o ready seguinte a uma queda como volta depois da queda', () => {
    const { source, listener } = open();
    source.emit('ready', '{}');

    source.drop();
    source.emit('ready', '{}');
    source.emit('ready', '{}');

    expect(listener.status).toHaveBeenCalledWith('reconnecting');
    expect(listener.ready.mock.calls.map(([call]) => call.afterDrop)).toEqual([
      false,
      true,
      false,
    ]);
  });

  describe('quando o servidor recusa a conexão de vez', () => {
    beforeEach(() => {
      vi.useFakeTimers();
    });

    afterEach(() => {
      vi.useRealTimers();
    });

    it('avisa, segue reconectando e reabre a mesma conexão depois da espera', () => {
      const { source, sources, listener } = open();

      source.closeForGood();

      expect(listener.closed).toHaveBeenCalledTimes(1);
      expect(listener.status).toHaveBeenLastCalledWith('reconnecting');
      vi.advanceTimersByTime(1_999);
      expect(sources).toHaveLength(1);
      vi.advanceTimersByTime(1);
      expect(sources).toHaveLength(2);
      expect(sources[1].url).toBe(source.url);
    });

    it('espera mais a cada recusa seguida e para no teto de 30 s', () => {
      const { sources } = open();

      const delays: number[] = [];
      for (let attempt = 0; attempt < 6; attempt += 1) {
        delays.push(reopenDelayAfterClose(sources));
      }

      expect(delays).toEqual([2_000, 4_000, 8_000, 16_000, 30_000, 30_000]);
    });

    it('sorteia a espera entre a metade e o total do degrau', () => {
      const { sources } = open(() => 0);

      expect(reopenDelayAfterClose(sources)).toBe(1_000);
      expect(reopenDelayAfterClose(sources)).toBe(2_000);
    });

    it('no ready da reabertura, volta a aberto, pede a releitura e recomeça a espera do início', () => {
      const { sources, listener } = open();
      reopenDelayAfterClose(sources);
      reopenDelayAfterClose(sources);

      latest(sources).emit('ready', '{}');

      expect(listener.status).toHaveBeenLastCalledWith('open');
      expect(listener.ready).toHaveBeenLastCalledWith({ afterDrop: true });
      expect(reopenDelayAfterClose(sources)).toBe(2_000);
    });

    it('fechar a assinatura cancela a reabertura pendente', () => {
      const { source, sources, subscription } = open();
      source.closeForGood();

      subscription.close();
      vi.advanceTimersByTime(GIVE_UP_AFTER_MS);

      expect(sources).toHaveLength(1);
    });

    it('fechar a assinatura fecha a conexão reaberta', () => {
      const { sources, subscription } = open();
      reopenDelayAfterClose(sources);

      subscription.close();

      expect(latest(sources).close).toHaveBeenCalledTimes(1);
    });
  });

  it('fecha o EventSource ao fechar a assinatura', () => {
    const { source, subscription } = open();

    subscription.close();

    expect(source.close).toHaveBeenCalledTimes(1);
  });

  it('não abre nada quando o ambiente não tem EventSource', () => {
    vi.stubGlobal('EventSource', undefined);
    const listener = listenerSpy();

    const subscription = createEventSourceChannel().open({
      workspaceId: 'ws',
      resources: ['board:b1'],
      listener,
    });
    subscription.close();

    expect(listener.status).not.toHaveBeenCalled();
    vi.unstubAllGlobals();
  });
});
