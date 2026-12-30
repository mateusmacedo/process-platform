import { fireEvent } from '@testing-library/react';

/** Se o navegador perguntaria antes de sair da página: é a mesma pergunta que a troca de espaço e o voltar fazem. */
export function browserWouldAsk(): boolean {
  const event = new Event('beforeunload', { cancelable: true });
  window.dispatchEvent(event);
  return event.defaultPrevented;
}

/** Preenche um campo de um formulário ainda limpo e confere que só então há o que perder. */
export function expectAsksOnceFilled(field: HTMLElement, value: string): void {
  expect(browserWouldAsk()).toBe(false);
  fireEvent.change(field, { target: { value } });
  expect(browserWouldAsk()).toBe(true);
}

/** Marca ou escolhe com um clique num formulário ainda limpo e confere que só então há o que perder. */
export function expectAsksOnceClicked(control: HTMLElement): void {
  expect(browserWouldAsk()).toBe(false);
  fireEvent.click(control);
  expect(browserWouldAsk()).toBe(true);
}
