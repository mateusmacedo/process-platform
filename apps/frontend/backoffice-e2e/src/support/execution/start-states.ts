/** Onde fica o que o `run` simulado sabe de um Início inscrito: o vínculo e o nome do Início no desenho. */
export interface SubscribedStartKey {
  readonly bindingKey: string;
  readonly startName: string;
}

export type StartRefusalCode = 'version-inactive' | 'chain-too-deep';

export interface StartOccurrenceRecord {
  readonly occurredAt: string;
  /** `null` quando a ocorrência não começou execução nenhuma. */
  readonly runId: string | null;
  /** Por que a ocorrência não pediu o cartão. */
  readonly refusal?: StartRefusalCode;
}

/** O que o motor calcula e o falso só repete: o próximo disparo, o problema da definição e a última ocorrência. */
export interface StartState {
  readonly nextAt?: string;
  readonly problem?: string;
  readonly lastOccurrence?: StartOccurrenceRecord;
}

export interface StartStateReport extends SubscribedStartKey, StartState {}

function keyOf({ bindingKey, startName }: SubscribedStartKey): string {
  return JSON.stringify([bindingKey, startName]);
}

/** O estado dos Inícios inscritos de um teste, que o teste informa e cada ocorrência atualiza. */
export class StartStates {
  private readonly states = new Map<string, StartState>();

  report({ bindingKey, startName, ...state }: StartStateReport): void {
    const key = keyOf({ bindingKey, startName });
    this.states.set(key, { ...this.states.get(key), ...state });
  }

  of(key: SubscribedStartKey): StartState {
    return this.states.get(keyOf(key)) ?? {};
  }
}
