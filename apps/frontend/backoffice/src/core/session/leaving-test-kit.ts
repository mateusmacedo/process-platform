import { fireEvent } from '@testing-library/react';

/** Se o navegador perguntaria antes de sair da página: é a mesma pergunta que a troca de espaço e o voltar fazem. */
export function browserWouldAsk(): boolean {
  const event = new Event('beforeunload', { cancelable: true });
  window.dispatchEvent(event);
  return event.defaultPrevented;
}

/** O que o navegador responderia antes e depois de a pessoa mexer no formulário. */
export interface Asking {
  readonly before: boolean;
  readonly after: boolean;
}

/** Formulário limpo sai sem pergunta, e preenchido só sai perguntando. */
export const ASKS_ONLY_AFTER: Asking = { before: false, after: true };

/** Preenche um campo de um formulário ainda limpo. */
export function askingAroundFilling(field: HTMLElement, value: string): Asking {
  const before = browserWouldAsk();
  fireEvent.change(field, { target: { value } });
  return { before, after: browserWouldAsk() };
}

/** Marca ou escolhe com um clique num formulário ainda limpo. */
export function askingAroundClick(control: HTMLElement): Asking {
  const before = browserWouldAsk();
  fireEvent.click(control);
  return { before, after: browserWouldAsk() };
}
