import { screen, within } from '@testing-library/react';

import type { Declarations } from '../model/declarations';
import { SERVICE_DECLARATIONS } from '../model/declarations-test-kit';
import type { ProcessIssue } from '../model/issues';
import { openDefinitionsTab } from './definitions-test-kit';

const DECLARATIONS: Declarations = {
  ...SERVICE_DECLARATIONS,
  supportedInterfaceRefs: ['i-estoque', 'i-estoque', 'i-sumiu'],
};

interface ExpectIssueParams {
  readonly code: string;
  readonly message: string;
  /** O id a que o serviço prende o problema; o da lista inteira das interfaces oferecidas vem sem dono. */
  readonly itemId?: string;
  readonly place: string;
}

function expectIssueIn(params: ExpectIssueParams) {
  const { code, message, itemId, place } = params;
  const issue: ProcessIssue = {
    key: itemId === undefined ? code : `${code}:${itemId}`,
    severity: 'error',
    itemId,
    message,
  };
  openDefinitionsTab({
    tab: 'Serviços',
    initial: DECLARATIONS,
    issues: [issue],
  });

  const region = screen.getByRole('region', { name: place });
  expect(within(region).getByText(message)).toBeTruthy();
  expect(screen.getAllByText(message)).toHaveLength(1);
}

/** Cada código novo da validação do `process` sobre as interfaces, com o texto dele e o lugar em que ele aparece. */
describe('problemas das interfaces de serviço', () => {
  it.each([
    ['missing-interface-name', 'Uma interface está sem nome.'],
    ['repeated-interface-name', 'Mais de uma interface se chama "Estoque".'],
    [
      'reserved-interface-id',
      'O id "i-estoque" da interface "Estoque" é reservado às interfaces da plataforma.',
    ],
    [
      'interface-without-operations',
      'A interface "Estoque" precisa de ao menos uma operação.',
    ],
    [
      'duplicate-declaration-id',
      'O id "i-estoque" é usado por mais de uma definição.',
    ],
  ])('mostra %s no cartão da interface', (code, message) => {
    expectIssueIn({
      code,
      message,
      itemId: 'i-estoque',
      place: 'Interface Estoque',
    });
  });

  it.each([
    [
      'missing-operation-name',
      'Uma operação da interface "Estoque" está sem nome.',
    ],
    [
      'repeated-operation-name',
      'Mais de uma operação da interface "Estoque" se chama "Reservar itens".',
    ],
    [
      'reserved-operation-id',
      'O id "o-reservar" da operação "Reservar itens" é reservado às operações da plataforma.',
    ],
    [
      'missing-operation-input',
      'A operação "Reservar itens" da interface "Estoque" precisa de uma mensagem de entrada.',
    ],
    [
      'unknown-operation-input',
      'A operação "Reservar itens" da interface "Estoque" refere uma mensagem de entrada que não existe.',
    ],
    [
      'unknown-operation-output',
      'A operação "Reservar itens" da interface "Estoque" refere uma mensagem de saída que não existe.',
    ],
    [
      'unknown-operation-error',
      'A operação "Reservar itens" da interface "Estoque" refere um erro que não existe.',
    ],
    [
      'repeated-operation-error',
      'A operação "Reservar itens" da interface "Estoque" refere o mesmo erro mais de uma vez.',
    ],
    [
      'duplicate-declaration-id',
      'O id "o-reservar" é usado por mais de uma definição.',
    ],
  ])('mostra %s no cartão da operação', (code, message) => {
    expectIssueIn({
      code,
      message,
      itemId: 'o-reservar',
      place: 'Operação Reservar itens',
    });
  });

  it('mostra a oferta que não existe entre as interfaces oferecidas', () => {
    expectIssueIn({
      code: 'unknown-supported-interface',
      message: 'O processo diz oferecer uma interface que não existe.',
      itemId: 'i-sumiu',
      place: 'Interfaces oferecidas',
    });
  });

  it('mostra a oferta repetida, que vem sem dono, entre as interfaces oferecidas', () => {
    expectIssueIn({
      code: 'repeated-supported-interface',
      message: 'O processo diz oferecer a mesma interface mais de uma vez.',
      place: 'Interfaces oferecidas',
    });
  });
});
