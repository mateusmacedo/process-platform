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
  } satisfies RealtimeListener;
  return listener;
}

function open() {
  const sources: FakeEventSource[] = [];
  const channel = createEventSourceChannel({
    connect: (url) => {
      const source = new FakeEventSource(url);
      sources.push(source);
      return source;
    },
  });
  const listener = listenerSpy();
  const subscription = channel.open({
    workspaceId: 'ws 1',
    resources: ['board:b1', 'tasks:mine'],
    listener,
  });
  return { source: sources[0], listener, subscription };
}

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

  it('avisa que a conexão fechou de vez', () => {
    const { source, listener } = open();

    source.closeForGood();

    expect(listener.status).toHaveBeenLastCalledWith('closed');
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
