import { correlationName } from '../model/correlation';
import type { CorrelationKey, Declarations } from '../model/declarations';
import {
  type MessageCriterion,
  messageCriterion,
} from '../model/message-criterion';

/** "a chave "A"" ou "as chaves "A", "B"", para caber no meio da frase. */
function keysText(keys: readonly CorrelationKey[]): string {
  const names = keys.map((key) => `"${correlationName(key)}"`).join(', ');
  return keys.length === 1 ? `a chave ${names}` : `as chaves ${names}`;
}

function predicateText({
  calculatedKeys,
  learnedKeys,
}: MessageCriterion): string {
  const reach = `Esta espera é por predicado: os dados do processo calculam ${keysText(calculatedKeys)}, e a mesma mensagem chega a todas as esperas que casarem.`;
  return learnedKeys.length === 0
    ? `${reach} Enquanto o dado não existir, só chega a mensagem endereçada à etapa.`
    : `${reach} A mensagem leva também ${keysText(learnedKeys)}: com valor na execução, ele precisa ser o mesmo.`;
}

function criterionText(found: MessageCriterion): string {
  switch (found.criterion) {
    case 'predicate':
      return predicateText(found);
    case 'key':
      return `Esta espera é por chave: a mensagem chega a uma execução só, a que tiver o mesmo valor para ${keysText(found.learnedKeys)}.`;
    case 'name':
      return 'Esta espera casa só pelo nome: a mensagem não leva nenhuma chave de correlação e só é entregue quando uma única execução a espera.';
  }
}

export interface MessageCriterionNoteProps {
  readonly messageRef: string | undefined;
  readonly declarations: Declarations;
}

/**
 * Como a mensagem encontra a espera de um evento ou de uma tarefa de recebimento.
 *
 * NOTE: não há o que marcar aqui; o critério sai das chaves e das assinaturas da aba Correlação das definições.
 */
export function MessageCriterionNote({
  messageRef,
  declarations,
}: Readonly<MessageCriterionNoteProps>) {
  const message = declarations.messages.find(({ id }) => id === messageRef);
  if (message === undefined) {
    return null;
  }
  const found = messageCriterion({ messageRef: message.id, declarations });
  return <p className="form-text">{criterionText(found)}</p>;
}
