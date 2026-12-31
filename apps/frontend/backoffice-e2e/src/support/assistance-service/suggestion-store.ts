import { randomUUID } from 'node:crypto';

/** Uma parte como o contrato a entrega (`PartView`), sem o `seq`, que o mundo dá na chegada. */
export interface ProposedPart {
  readonly kind: 'understanding' | 'operation' | 'question' | 'explanation';
  readonly understanding: string;
  readonly sourceExcerpt: string;
  readonly content: Readonly<Record<string, unknown>>;
}

export interface SuggestionPartView extends ProposedPart {
  readonly seq: number;
  readonly replaces: number;
  readonly reason: string;
  readonly explained: boolean;
}

export interface SuggestionAnswerRecord {
  readonly question: string;
  readonly answer: string;
}

/** O pedido como o painel o mandou. */
export interface RequestedSuggestion {
  readonly text: string;
  readonly answers: readonly SuggestionAnswerRecord[];
  readonly base: { readonly processId?: string };
  readonly intent: string;
  /** Só na ajuda a preencher um campo de tarefa. */
  readonly target?: { readonly taskId: string; readonly fieldId: string };
  /** Só no ajuste de um elemento. */
  readonly selection?: Readonly<Record<string, string>>;
}

export type SuggestionStatus = 'pending' | 'ready' | 'failed' | 'cancelled';

export interface StoredSuggestion {
  readonly id: string;
  readonly workspaceId: string;
  readonly request: RequestedSuggestion;
  readonly status: SuggestionStatus;
  readonly partial: boolean;
  readonly revision: number;
  readonly parts: readonly SuggestionPartView[];
  readonly failure?: string;
  readonly unknownData?: string;
  readonly unguaranteedData?: readonly UnguaranteedDataView[];
}

/** Um dado que a comparação cita e que pode faltar (`UnguaranteedDataView`). */
export interface UnguaranteedDataView {
  readonly nodeId: string;
  readonly branchId: string;
  readonly dataNodeId: string;
  readonly dataKey: string;
}

/** O que o encerramento diz além das partes. */
export interface FinishedProposal {
  readonly unguaranteedData?: readonly UnguaranteedDataView[];
}

export interface RecordedResolution {
  readonly suggestionId: string;
  readonly resolution: string;
}

export interface SuggestionChange {
  readonly id: string;
  readonly workspaceId: string;
  readonly revision: number;
}

/** Quem leva o aviso de mudança ao canal de tempo real. */
export type PublishChange = (change: SuggestionChange) => Promise<void>;

export interface NewSuggestion {
  readonly workspaceId: string;
  readonly request: RequestedSuggestion;
}

export interface Resolving {
  readonly id: string;
  readonly resolution: string;
}

/**
 * Os pedidos de sugestão do `assistance` simulado. O pedido nasce pendente e vazio: o teste entrega as partes uma a uma
 * (`deliver`) e encerra (`finish` ou `fail`), e cada mudança sai no canal de tempo real.
 */
export class SuggestionStore {
  private readonly byId = new Map<string, StoredSuggestion>();
  private readonly order: string[] = [];
  private readonly resolved = new Map<string, string>();

  constructor(private readonly publish: PublishChange) {}

  create({ workspaceId, request }: NewSuggestion): string {
    const id = randomUUID();
    this.byId.set(id, {
      id,
      workspaceId,
      request,
      status: 'pending',
      partial: false,
      revision: 1,
      parts: [],
    });
    this.order.push(id);
    return id;
  }

  find(id: string): StoredSuggestion | undefined {
    return this.byId.get(id);
  }

  /** Os pedidos recebidos do painel, na ordem. */
  requests(): readonly RequestedSuggestion[] {
    return this.order.map((id) => this.stored(id).request);
  }

  latest(): StoredSuggestion {
    return this.stored(this.order.at(-1) ?? '');
  }

  resolutions(): readonly RecordedResolution[] {
    return [...this.resolved].map(([suggestionId, resolution]) => ({
      suggestionId,
      resolution,
    }));
  }

  /** Entrega a próxima parte do pedido mais novo. */
  async deliver(part: ProposedPart): Promise<void> {
    const current = this.latest();
    const view: SuggestionPartView = {
      ...part,
      seq: current.parts.length + 1,
      replaces: 0,
      reason: '',
      explained: false,
    };
    await this.announce({ ...current, parts: [...current.parts, view] });
  }

  async finish(proposal: FinishedProposal = {}): Promise<void> {
    await this.announce({ ...this.latest(), ...proposal, status: 'ready' });
  }

  async fail(failure: string): Promise<void> {
    await this.announce({ ...this.latest(), status: 'failed', failure });
  }

  /** A falha pelo dado que a proposta citou e que não existe. */
  async failByUnknownData(unknownData: string): Promise<void> {
    const failure = 'unknown_data';
    await this.announce({
      ...this.latest(),
      status: 'failed',
      failure,
      unknownData,
    });
  }

  /** Parar guarda o que já veio; sem nenhuma operação, o pedido é cancelado. */
  stop(id: string): StoredSuggestion {
    const current = this.stored(id);
    if (current.status !== 'pending') {
      return current;
    }
    const kept = current.parts.some((part) => part.kind === 'operation');
    return this.save({
      ...current,
      status: kept ? 'ready' : 'cancelled',
      partial: kept,
    });
  }

  cancel(id: string): StoredSuggestion {
    const current = this.stored(id);
    if (current.status !== 'pending') {
      return current;
    }
    return this.save({ ...current, status: 'cancelled' });
  }

  /** `false` quando o pedido já tem outro desfecho registrado. */
  resolve({ id, resolution }: Resolving): boolean {
    const registered = this.resolved.get(id);
    if (registered !== undefined && registered !== resolution) {
      return false;
    }
    this.resolved.set(id, resolution);
    return true;
  }

  private stored(id: string): StoredSuggestion {
    const suggestion = this.byId.get(id);
    if (suggestion === undefined) {
      throw new Error(`O assistance simulado não tem o pedido "${id}".`);
    }
    return suggestion;
  }

  private save(suggestion: StoredSuggestion): StoredSuggestion {
    const saved = { ...suggestion, revision: suggestion.revision + 1 };
    this.byId.set(saved.id, saved);
    return saved;
  }

  private async announce(suggestion: StoredSuggestion): Promise<void> {
    const { id, workspaceId, revision } = this.save(suggestion);
    await this.publish({ id, workspaceId, revision });
  }
}
