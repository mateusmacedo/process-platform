import type { AutomationFieldMessages } from '@/shared/api/automation-errors';
import type { AutomationDraft } from './automation-draft';

/** O motivo que o `board` deu a um campo nomeado, ou `undefined` quando ele não recusou esse campo. */
export function fieldMessage(
  messages: AutomationFieldMessages,
  name: string,
): string | undefined {
  return messages[name];
}

/**
 * Os motivos de uma ação da lista: os do próprio índice (`actions[2]`) e os dos campos dela (`actions[2].target`).
 * O `board` não manda a ação pela chave da tela, então a posição é o que liga o motivo à linha.
 */
export function actionMessages(
  messages: AutomationFieldMessages,
  index: number,
): string[] {
  const own = `actions[${index}]`;
  const prefix = `${own}.`;
  return Object.entries(messages)
    .filter(([name]) => name === own || name.startsWith(prefix))
    .map(([, message]) => message);
}

export function FieldMessage({ text }: Readonly<{ text: string | undefined }>) {
  if (text === undefined) {
    return null;
  }
  return <div className="text-danger small mt-1">{text}</div>;
}

/** O que cada parte do formulário recebe: o rascunho, os motivos do `board` e a mudança de um trecho dele. */
export interface FormPartProps {
  readonly draft: AutomationDraft;
  readonly messages: AutomationFieldMessages;
  readonly onChange: (patch: Partial<AutomationDraft>) => void;
}
