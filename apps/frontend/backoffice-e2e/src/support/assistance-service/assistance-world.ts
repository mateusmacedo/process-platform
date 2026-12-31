import { type PublishChange, SuggestionStore } from './suggestion-store';

/** Os fornecedores que o serviço aceita. */
export type AssistanceProvider = 'anthropic' | 'openai';

/** A configuração gravada de um espaço; `revision` 0 é a de quem nunca gravou. */
export interface StoredSettings {
  readonly enabled: boolean;
  readonly provider?: AssistanceProvider;
  readonly revision: number;
}

/** O teto e o gasto do mês, nos nomes do contrato. */
export interface StoredSpend {
  readonly spendLimitMicrosUsd: number;
  readonly spendCommittedMicrosUsd: number;
  readonly spendMonth: string;
}

/** Uma gravação aceita, com a chave de repetição que veio nela. */
export interface SettingsWrite extends StoredSettings {
  readonly workspaceId: string;
  readonly idempotencyKey: string | null;
}

const NEVER_WRITTEN: StoredSettings = { enabled: false, revision: 0 };

const DEFAULT_SPEND: StoredSpend = {
  spendLimitMicrosUsd: 50_000_000,
  spendCommittedMicrosUsd: 5_000_000,
  spendMonth: '2026-12',
};

/** Uma leitura de "Explicar caminho" que o painel pediu. */
export interface ExplanationRequest {
  readonly cardId: string;
  readonly runId: string | null;
}

/** A explicação no formato do contrato (`PathExplanationResponse`): quem a escreve é o teste. */
export type SeededExplanation = Readonly<Record<string, unknown>>;

/**
 * O estado do `assistance` simulado, por espaço. Todo espaço começa nunca configurado e administrado por quem pede;
 * `revokeManagement` tira o `workspace:manage` de quem pede, como o serviço o vê a cada pedido.
 */
export class AssistanceWorld {
  private readonly settingsById = new Map<string, StoredSettings>();
  private readonly spendById = new Map<string, StoredSpend | null>();
  private readonly pendingById = new Map<string, readonly string[]>();
  private readonly notManaged = new Set<string>();
  private readonly withoutList = new Set<string>();
  private readonly withoutExplanation = new Set<string>();
  /** As gravações aceitas, na ordem. */
  readonly writes: SettingsWrite[] = [];
  /** Os espaços de cada leitura pedida pelo painel, da configuração ou dos pedidos em andamento. */
  readonly reads: string[] = [];
  readonly suggestions: SuggestionStore;
  private readonly explanationsByCard = new Map<string, SeededExplanation>();
  /** As explicações pedidas pelo painel, na ordem. */
  readonly explanationRequests: ExplanationRequest[] = [];

  constructor(publish: PublishChange) {
    this.suggestions = new SuggestionStore(publish);
  }

  settings(workspaceId: string): StoredSettings {
    return this.settingsById.get(workspaceId) ?? NEVER_WRITTEN;
  }

  seedSettings(
    workspaceId: string,
    settings: Omit<StoredSettings, 'revision'>,
  ): void {
    this.settingsById.set(workspaceId, { ...settings, revision: 1 });
  }

  /** Outra pessoa grava com a tela aberta: a revisão anda e a próxima gravação do painel recebe `412`. */
  changeElsewhere(
    workspaceId: string,
    settings: Omit<StoredSettings, 'revision'>,
  ): void {
    const revision = this.settings(workspaceId).revision + 1;
    this.settingsById.set(workspaceId, { ...settings, revision });
  }

  write(write: SettingsWrite): void {
    const { enabled, provider, revision } = write;
    this.settingsById.set(write.workspaceId, { enabled, provider, revision });
    this.writes.push(write);
  }

  /** `null` é o gasto que o serviço não conseguiu ler: a resposta sai sem os três campos. */
  seedSpend(workspaceId: string, spend: StoredSpend | null): void {
    this.spendById.set(workspaceId, spend);
  }

  spend(workspaceId: string): StoredSpend | null {
    const seeded = this.spendById.get(workspaceId);
    return seeded === undefined ? DEFAULT_SPEND : seeded;
  }

  seedPending(workspaceId: string, ids: readonly string[]): void {
    this.pendingById.set(workspaceId, ids);
  }

  /** Os pedidos que aguardam resposta; com a operação desligada, nenhum conta como pendente. */
  pending(workspaceId: string): readonly string[] {
    if (!this.settings(workspaceId).enabled) {
      return [];
    }
    return this.pendingById.get(workspaceId) ?? [];
  }

  /** A lista de pedidos passa a responder `503`; a configuração continua respondendo. */
  loseSuggestionList(workspaceId: string): void {
    this.withoutList.add(workspaceId);
  }

  listsSuggestions(workspaceId: string): boolean {
    return !this.withoutList.has(workspaceId);
  }

  /** A explicação do cartão passa a responder `503`, como o serviço sem conseguir ler o que ela precisa. */
  loseExplanation(cardId: string): void {
    this.withoutExplanation.add(cardId);
  }

  explains(cardId: string): boolean {
    return !this.withoutExplanation.has(cardId);
  }

  seedExplanation(cardId: string, explanation: SeededExplanation): void {
    this.explanationsByCard.set(cardId, explanation);
  }

  explanation(cardId: string): SeededExplanation | undefined {
    return this.explanationsByCard.get(cardId);
  }

  revokeManagement(workspaceId: string): void {
    this.notManaged.add(workspaceId);
  }

  manages(workspaceId: string): boolean {
    return !this.notManaged.has(workspaceId);
  }
}
