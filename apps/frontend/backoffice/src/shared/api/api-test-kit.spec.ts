import { sentRequest } from './api-test-kit';

const ADDRESS = 'http://painel.test/panel-api/boards';

describe('sentRequest', () => {
  it.each([
    ['texto', ADDRESS],
    ['URL', new URL(ADDRESS)],
    ['Request', new Request(ADDRESS)],
  ])('lê o endereço da chamada feita com %s', (_form, input) => {
    expect(sentRequest([input]).url).toBe(ADDRESS);
  });
});
