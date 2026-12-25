/**
 * A mensagem que chega a várias esperas da simulação de uma vez.
 *
 * WHY: o serviço de simulação resolve uma etapa por resposta; na execução, a mensagem que casa por uma chave calculada
 * pelos dados vai a todas as esperas que casam, e a tela repete a resposta em cada uma delas.
 */
import type {
  OpenStep,
  SimulationAnswer,
  SimulationResult,
} from '@/shared/api/process-simulation-contract';
import type { MessageWaitEffect } from '@/shared/api/process-simulation-event-contract';
import { collectionItemText } from '@/shared/process/collection-item';

import type { Declarations } from './model/declarations';
import { reachesEveryWait } from './model/message-criterion';

/** Uma mensagem que a etapa aberta espera, por ela mesma ou por uma borda. */
export type AwaitedMessage = Pick<
  MessageWaitEffect,
  'exception' | 'messageName'
>;

export interface RecipientsParams {
  readonly messageName: string;
  readonly result: SimulationResult;
  /** As mensagens que cada ficha espera agora. */
  readonly awaited: ReadonlyMap<string, readonly AwaitedMessage[]>;
  readonly declarations: Declarations;
}

/** As etapas abertas que recebem a mensagem juntas; nenhuma quando ela só vai à etapa em que foi informada. */
export function messageRecipients(
  params: RecipientsParams,
): readonly OpenStep[] {
  const { messageName, result, awaited, declarations } = params;
  const hasValue = (keyId: string) =>
    result.correlations.some(
      ({ key, step, failed }) =>
        key === keyId && step === null && failed.length === 0,
    );
  if (!reachesEveryWait({ messageName, declarations, hasValue })) {
    return [];
  }
  return result.open.filter((step) =>
    awaited
      .get(step.token)
      ?.some((candidate) => candidate.messageName === messageName),
  );
}

/** A etapa que recebe a mensagem, com o item dela quando ela se repete numa coleção. */
export function recipientText({ name, item }: OpenStep): string {
  return item === undefined ? name : `${name}, ${collectionItemText(item)}`;
}

/** Como a simulação entrega a mensagem que chega a várias esperas. */
export interface MessageDelivery {
  readonly recipientsOf: (messageName: string) => readonly OpenStep[];
  readonly deliver: (answers: readonly SimulationAnswer[]) => void;
}
