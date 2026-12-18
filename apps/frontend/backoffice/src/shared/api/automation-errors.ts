import type { ApiError } from './api-result';

/** O motivo de cada campo recusado, pelo nome que o `board` deu: `name`, `trigger`, `condition`, `actions[0].target`. */
export type AutomationFieldMessages = Readonly<Record<string, string>>;

/**
 * Os campos que o `board` recusou no `422 automation_invalid`, cada um com o motivo. Um erro sem `fields` (um `409`,
 * um `403`) não marca campo nenhum, e a mensagem geral da tela é quem o explica.
 */
export function automationFieldMessages(
  error: ApiError,
): AutomationFieldMessages {
  const fields = error.problem?.fields ?? [];
  const messages: Record<string, string> = {};
  for (const field of fields) {
    messages[field.name] = field.message.trim();
  }
  return messages;
}
