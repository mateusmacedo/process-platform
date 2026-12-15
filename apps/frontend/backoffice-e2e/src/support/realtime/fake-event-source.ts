/** Os nomes que a página e o e2e combinam para o canal de tempo real simulado. */
export interface RealtimeBridge {
  /** O caminho do canal na origem do painel: só ele é simulado; outro `EventSource` segue o do navegador. */
  readonly streamPath: string;
  /** A função que o e2e expõe na página para abrir, e reabrir depois de uma queda, uma conexão. */
  readonly connectBinding: string;
  /** A função que o e2e expõe na página para saber que a tela fechou a conexão. */
  readonly closeBinding: string;
  /** Onde a página guarda o controle que o e2e usa para entregar blocos e derrubar as conexões. */
  readonly controlName: string;
}

/**
 * Um bloco do fluxo SSE como chega ao `EventSource`. Sem `event`, é o bloco só com `id:`, que move o `Last-Event-ID`
 * sem disparar evento.
 */
export interface StreamBlock {
  readonly event?: string;
  readonly id: string;
  readonly data?: string;
}

/** O pedido de conexão da página: o endereço e, ao reconectar, o `Last-Event-ID`, que o navegador manda no cabeçalho. */
export interface ConnectRequest {
  readonly streamId: string;
  readonly url: string;
  readonly lastEventId: string | null;
}

/** A resposta do BFF simulado: recusada (sem sessão) ou aceita, com os primeiros blocos do fluxo. */
export interface ConnectAnswer {
  readonly accepted: boolean;
  readonly blocks: readonly StreamBlock[];
}

/** Uma conexão de pé na página, pelo endereço que ela pediu. */
export interface OpenStream {
  readonly workspaceId: string | null;
  readonly resources: readonly string[];
}

/** O controle que a página guarda para o e2e, pelo id de cada conexão. */
export interface StreamControl {
  readonly deliver: (targets: Readonly<Record<string, StreamBlock>>) => void;
  readonly drop: () => void;
  readonly open: () => readonly OpenStream[];
}

interface BrowserScope {
  EventSource: typeof EventSource;
  readonly location: { readonly href: string };
  [name: string]: unknown;
}

/**
 * Roda na página antes do painel: troca o `EventSource` do canal de tempo real por um falso, que abre a conexão pelo
 * BFF simulado no e2e e recebe dele os blocos do fluxo. O falso faz o que o painel usa do navegador: `readyState`,
 * `open`, `error` na queda (com `CONNECTING`, e a reconexão com o `Last-Event-ID`) ou na recusa (com `CLOSED`), os
 * eventos com o `data` e o `lastEventId`, e `close`.
 *
 * NOTE: o Playwright manda a função à página pelo texto dela; nada de fora do corpo pode ser usado aqui.
 */
export function installFakeEventSource(bridge: RealtimeBridge): void {
  const CONNECTING = 0;
  const OPEN = 1;
  const CLOSED = 2;
  const scope = globalThis as unknown as BrowserScope;
  const documentId = Math.random().toString(36).slice(2);
  const streams = new Map<string, FakeStream>();
  let created = 0;

  function callServer<Asked, Answer>(
    name: string,
    asked: Asked,
  ): Promise<Answer> {
    const binding = scope[name] as (value: Asked) => Promise<Answer>;
    return binding(asked);
  }

  /**
   * WHY: os campos só são atribuídos no construtor, sem inicializador na declaração, porque o transform de campos de
   * classe do Playwright poria um helper fora da função, que não chega à página.
   */
  class FakeStream extends EventTarget {
    readonly url: string;
    readonly withCredentials: boolean;
    readonly streamId: string;
    readyState: number;
    lastEventId: string;
    /** A resposta da abertura ainda não chegou: o que o BFF manda enquanto isso espera por ela. */
    awaitingAnswer: boolean;
    held: StreamBlock[];

    constructor(url: string) {
      super();
      created += 1;
      this.url = url;
      this.withCredentials = false;
      this.streamId = `${documentId}-${created}`;
      this.readyState = CONNECTING;
      this.lastEventId = '';
      this.awaitingAnswer = true;
      this.held = [];
      streams.set(this.streamId, this);
      this.connect();
    }

    connect(): void {
      this.awaitingAnswer = true;
      const request: ConnectRequest = {
        streamId: this.streamId,
        url: this.url,
        lastEventId: this.lastEventId === '' ? null : this.lastEventId,
      };
      void callServer<ConnectRequest, ConnectAnswer>(
        bridge.connectBinding,
        request,
      ).then((answer) => this.answered(answer));
    }

    answered(answer: ConnectAnswer): void {
      if (this.readyState === CLOSED) {
        return;
      }
      if (!answer.accepted) {
        this.refused();
        return;
      }
      this.awaitingAnswer = false;
      this.readyState = OPEN;
      this.dispatchEvent(new Event('open'));
      const held = this.held;
      this.held = [];
      for (const block of answer.blocks) {
        this.receive(block);
      }
      for (const block of held) {
        this.receive(block);
      }
    }

    receive(block: StreamBlock): void {
      if (this.awaitingAnswer) {
        this.held.push(block);
        return;
      }
      if (this.readyState !== OPEN) {
        return;
      }
      this.lastEventId = block.id;
      if (block.event === undefined) {
        return;
      }
      const message = new MessageEvent(block.event, {
        data: block.data ?? '',
        lastEventId: block.id,
      });
      this.dispatchEvent(message);
    }

    drop(): void {
      if (this.readyState !== OPEN) {
        return;
      }
      this.readyState = CONNECTING;
      this.dispatchEvent(new Event('error'));
      if (this.readyState === CONNECTING) {
        this.connect();
      }
    }

    refused(): void {
      this.readyState = CLOSED;
      streams.delete(this.streamId);
      this.dispatchEvent(new Event('error'));
    }

    close(): void {
      if (this.readyState === CLOSED) {
        return;
      }
      this.readyState = CLOSED;
      streams.delete(this.streamId);
      void callServer(bridge.closeBinding, this.streamId);
    }
  }

  function openStreams(): OpenStream[] {
    const open: OpenStream[] = [];
    for (const stream of streams.values()) {
      if (stream.readyState === OPEN) {
        const query = new URL(stream.url).searchParams;
        open.push({
          workspaceId: query.get('workspaceId'),
          resources: query.getAll('resource'),
        });
      }
    }
    return open;
  }

  const control: StreamControl = {
    deliver(targets) {
      for (const [streamId, block] of Object.entries(targets)) {
        streams.get(streamId)?.receive(block);
      }
    },
    drop() {
      for (const stream of [...streams.values()]) {
        stream.drop();
      }
    },
    open: openStreams,
  };
  scope[bridge.controlName] = control;

  const NativeEventSource = scope.EventSource;
  scope.EventSource = new Proxy(NativeEventSource, {
    construct(target, args) {
      const address = new URL(String(args[0]), scope.location.href);
      if (address.pathname !== bridge.streamPath) {
        return Reflect.construct(target, args);
      }
      return new FakeStream(address.href);
    },
  });
}
