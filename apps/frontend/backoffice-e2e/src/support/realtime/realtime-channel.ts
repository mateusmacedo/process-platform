import { join } from 'node:path';

import { workspaceRoot } from '@nx/devkit';
import { expect, type Page } from '@playwright/test';

import { loadOpenApiContract, type OpenApiContract } from '../openapi-contract';
import {
  type ConnectAnswer,
  type ConnectRequest,
  installFakeEventSource,
  type OpenStream,
  type RealtimeBridge,
  type StreamBlock,
  type StreamControl,
} from './fake-event-source';
import {
  type RealtimeChangeData,
  type WatchedResource,
  wants,
  watchedOf,
} from './stream-filter';

const CONTRACT_FILE = {
  path: join(
    workspaceRoot,
    'apps',
    'backend',
    'backoffice-bff',
    'openapi',
    'openapi.yaml',
  ),
  id: 'backoffice-bff',
};
const BFF_PREFIX = '/panel-api';
const BRIDGE: RealtimeBridge = {
  streamPath: `${BFF_PREFIX}/v1/realtime/stream`,
  connectBinding: '__e2eRealtimeConnect',
  closeBinding: '__e2eRealtimeClose',
  controlName: '__e2eRealtime',
};
const EMPTY_DATA = {};
const CURSOR_PREFIX = 'e2e-';
const REFUSED: ConnectAnswer = { accepted: false, blocks: [] };

let sharedContract: OpenApiContract | null = null;

function contractOnce(): OpenApiContract {
  if (sharedContract === null) {
    sharedContract = loadOpenApiContract(CONTRACT_FILE);
  }
  return sharedContract;
}

/** O aviso `change` que o teste manda: o recurso que mudou e onde ele vive; sem `workspaceId`, o workspace do e2e. */
export interface RealtimeChange extends RealtimeChangeData {
  readonly workspaceId?: string;
}

/** Uma mudança no registro dos donos, na ordem em que foi gravada: um aviso `change`, ou a perda da continuidade. */
interface Notice {
  readonly seq: number;
  readonly workspaceId: string;
  readonly change: RealtimeChangeData | null;
}

type StreamState = 'open' | 'dropped' | 'closed';

interface StreamRecord {
  readonly streamId: string;
  readonly workspaceId: string;
  readonly watched: readonly WatchedResource[];
  readonly state: StreamState;
}

/** Uma conexão que o BFF simulado aceitou: o workspace, os recursos e o `Last-Event-ID` com que ela chegou. */
export interface AcceptedConnection {
  readonly workspaceId: string;
  readonly resources: readonly string[];
  readonly lastEventId: string | null;
}

function cursorOf(seq: number): string {
  return `${CURSOR_PREFIX}${seq}`;
}

/** WHY: como no BFF, um `Last-Event-ID` que não é cursor vale como ausente, e a conexão começa do fim do registro. */
function seqOf(lastEventId: string | null): number | null {
  if (lastEventId === null || !lastEventId.startsWith(CURSOR_PREFIX)) {
    return null;
  }
  const seq = Number(lastEventId.slice(CURSOR_PREFIX.length));
  return Number.isInteger(seq) && seq >= 0 ? seq : null;
}

export interface RealtimeChannelParams {
  readonly page: Page;
  /** O workspace dos avisos que não dizem o seu. */
  readonly workspaceId: string;
  /** Há sessão: sem ela, o BFF recusa a conexão (`401`) e o `EventSource` fecha de vez. */
  readonly signedIn: () => boolean;
}

/**
 * O canal de tempo real do BFF (`GET /panel-api/v1/realtime/stream`), simulado: guarda o registro de mudanças que o
 * teste manda, as conexões que a página abre e a queda. A conexão abre com `ready`; a que volta depois de uma queda
 * chega com o `Last-Event-ID`, recebe o `ready` do ponto em que parou e depois os avisos que perdeu, como o BFF.
 */
export class RealtimeChannelFake {
  /** Pedidos e eventos que não batem com o OpenAPI do BFF; o teste falha se sobrar algum. */
  readonly violations: string[] = [];
  private readonly page: Page;
  private readonly contract: OpenApiContract;
  private readonly workspaceId: string;
  private readonly signedIn: () => boolean;
  private readonly streams = new Map<string, StreamRecord>();
  private readonly notices: Notice[] = [];
  private readonly accepted: AcceptedConnection[] = [];
  private down = false;
  private waitingRestore: (() => void)[] = [];

  constructor({ page, workspaceId, signedIn }: RealtimeChannelParams) {
    this.page = page;
    this.contract = contractOnce();
    this.workspaceId = workspaceId;
    this.signedIn = signedIn;
  }

  /** O recurso mudou em outro lugar: o aviso vai a cada conexão de pé que o acompanha. */
  async change(change: RealtimeChange): Promise<void> {
    const data: RealtimeChangeData = {
      resource: change.resource,
      scope: change.scope,
    };
    this.checkData({ name: 'RealtimeChangeData', value: data });
    await this.publish({
      workspaceId: change.workspaceId ?? this.workspaceId,
      change: data,
    });
  }

  /** A continuidade se perdeu (cursor vencido no dono): toda conexão de pé recebe `reset` e a tela relê tudo. */
  async reset(workspaceId: string = this.workspaceId): Promise<void> {
    await this.publish({ workspaceId, change: null });
  }

  /**
   * A conexão cai: cada uma de pé passa a reconectar (o painel mostra "Reconectando…") e o BFF fica fora até
   * `restore`. O que mudar enquanto isso fica no registro e chega na volta.
   */
  async drop(): Promise<void> {
    this.down = true;
    for (const record of this.streams.values()) {
      if (record.state === 'open') {
        this.streams.set(record.streamId, { ...record, state: 'dropped' });
      }
    }
    await this.page.evaluate(
      (name) =>
        (globalThis as unknown as Record<string, StreamControl>)[name].drop(),
      BRIDGE.controlName,
    );
  }

  /** O BFF volta: as reconexões pendentes abrem, com o `ready` e os avisos perdidos na queda. */
  restore(): void {
    this.down = false;
    const waiting = this.waitingRestore;
    this.waitingRestore = [];
    for (const resume of waiting) {
      resume();
    }
  }

  /** Espera a tela acompanhar o recurso (`board:<id>`), com a conexão aberta no workspace; sem ele, o do e2e. */
  async waitUntilWatching(
    resource: string,
    workspaceId: string = this.workspaceId,
  ): Promise<void> {
    await expect
      .poll(() => this.watchedIn(workspaceId), {
        message: `a tela acompanhar ${resource} pelo canal de tempo real`,
      })
      .toContain(resource);
  }

  /** As conexões que o BFF simulado aceitou, na ordem, inclusive as reconexões. */
  connections(): readonly AcceptedConnection[] {
    return [...this.accepted];
  }

  /** Abre, ou reabre depois de uma queda, a conexão que a página pediu. */
  async connect(request: ConnectRequest): Promise<ConnectAnswer> {
    const url = new URL(request.url);
    this.checkRequest({ url, lastEventId: request.lastEventId });
    if (this.down) {
      await new Promise<void>((resume) => this.waitingRestore.push(resume));
    }
    if (!this.signedIn()) {
      return REFUSED;
    }
    const resources = url.searchParams.getAll('resource');
    const record: StreamRecord = {
      streamId: request.streamId,
      workspaceId: url.searchParams.get('workspaceId') ?? '',
      watched: watchedOf(resources),
      state: 'open',
    };
    this.streams.set(record.streamId, record);
    this.accepted.push({
      workspaceId: record.workspaceId,
      resources,
      lastEventId: request.lastEventId,
    });
    const blocks = this.openingBlocks({
      record,
      lastEventId: request.lastEventId,
    });
    return { accepted: true, blocks };
  }

  /** A tela fechou a conexão. */
  close(streamId: string): void {
    const record = this.streams.get(streamId);
    if (record !== undefined) {
      this.streams.set(streamId, { ...record, state: 'closed' });
    }
  }

  private async publish(notice: Omit<Notice, 'seq'>): Promise<void> {
    const logged: Notice = { ...notice, seq: this.notices.length + 1 };
    this.notices.push(logged);
    const targets: Record<string, StreamBlock> = {};
    for (const record of this.streams.values()) {
      if (record.state === 'open') {
        targets[record.streamId] = this.blockFor({ record, notice: logged });
      }
    }
    if (Object.keys(targets).length === 0) {
      return;
    }
    await this.page.evaluate(
      ({ name, delivered }) =>
        (globalThis as unknown as Record<string, StreamControl>)[name].deliver(
          delivered,
        ),
      { name: BRIDGE.controlName, delivered: targets },
    );
  }

  private openingBlocks({ record, lastEventId }: OpeningParams): StreamBlock[] {
    const resumeSeq = seqOf(lastEventId);
    const startSeq = resumeSeq ?? this.notices.length;
    this.checkData({ name: 'RealtimeEmptyData', value: EMPTY_DATA });
    const blocks: StreamBlock[] = [
      {
        event: 'ready',
        id: cursorOf(startSeq),
        data: JSON.stringify(EMPTY_DATA),
      },
    ];
    for (const notice of this.notices) {
      if (notice.seq > startSeq) {
        blocks.push(this.blockFor({ record, notice }));
      }
    }
    return blocks;
  }

  /** O bloco do aviso para a conexão: o evento, quando ela o acompanha, ou só o `id:`, que move o ponto de retomada. */
  private blockFor({ record, notice }: NoticeForStream): StreamBlock {
    const id = cursorOf(notice.seq);
    if (notice.workspaceId !== record.workspaceId) {
      return { id };
    }
    if (notice.change === null) {
      return { event: 'reset', id, data: JSON.stringify(EMPTY_DATA) };
    }
    if (!wants({ watched: record.watched, change: notice.change })) {
      return { id };
    }
    return { event: 'change', id, data: JSON.stringify(notice.change) };
  }

  private async watchedIn(workspaceId: string): Promise<string[]> {
    const open = await this.openInPage();
    const resources: string[] = [];
    for (const stream of open) {
      if (stream.workspaceId === workspaceId) {
        resources.push(...stream.resources);
      }
    }
    return resources;
  }

  /** WHY: no meio de uma navegação a página ainda não tem o controle, e a leitura vale como nenhuma conexão. */
  private async openInPage(): Promise<readonly OpenStream[]> {
    try {
      return await this.page.evaluate(
        (name) =>
          (globalThis as unknown as Record<string, StreamControl | undefined>)[
            name
          ]?.open() ?? [],
        BRIDGE.controlName,
      );
    } catch {
      return [];
    }
  }

  private checkRequest({ url, lastEventId }: StreamAddress): void {
    const path = url.pathname.slice(BFF_PREFIX.length);
    const operation = this.contract.match({ method: 'GET', path });
    if (operation === null) {
      this.violations.push(`fora do contrato: GET ${path}`);
      return;
    }
    const headers: Record<string, string> =
      lastEventId === null ? {} : { 'last-event-id': lastEventId };
    const request = { operation, headers, query: url.searchParams };
    const problems = [
      ...this.contract.checkRequest({ ...request, body: undefined }),
      ...this.contract.checkParameters(request),
    ];
    for (const problem of problems) {
      this.violations.push(`pedido GET ${path}: ${problem}`);
    }
  }

  private checkData({ name, value }: EventData): void {
    for (const problem of this.contract.checkSchema({ name, value })) {
      this.violations.push(`evento ${name}: ${problem}`);
    }
  }
}

interface OpeningParams {
  readonly record: StreamRecord;
  readonly lastEventId: string | null;
}

interface NoticeForStream {
  readonly record: StreamRecord;
  readonly notice: Notice;
}

interface StreamAddress {
  readonly url: URL;
  readonly lastEventId: string | null;
}

interface EventData {
  readonly name: string;
  readonly value: unknown;
}

/**
 * WHY: o e2e não sobe o BFF, e o `route.fulfill` do Playwright entrega um corpo inteiro e fecha a conexão, o que faria
 * de cada aviso uma queda. O `EventSource` do canal vira um falso na página, ligado a este BFF simulado por duas
 * funções expostas (abrir e fechar); os avisos chegam pelo controle que a página guarda.
 */
export async function installRealtimeChannel(
  params: RealtimeChannelParams,
): Promise<RealtimeChannelFake> {
  const { page } = params;
  const channel = new RealtimeChannelFake(params);
  await page.exposeBinding(
    BRIDGE.connectBinding,
    (_source, request: ConnectRequest) => channel.connect(request),
  );
  await page.exposeBinding(BRIDGE.closeBinding, (_source, streamId: string) =>
    channel.close(streamId),
  );
  await page.addInitScript(installFakeEventSource, BRIDGE);
  return channel;
}
