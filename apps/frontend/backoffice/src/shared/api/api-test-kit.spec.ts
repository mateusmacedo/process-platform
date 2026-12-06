import {
  apiResponse,
  blobText,
  clientAnswering,
  sentRequest,
} from './api-test-kit';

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

describe('clientAnswering', () => {
  it('responde cada chamada com uma resposta nova e guarda a última chamada', async () => {
    const { client, fetchMock, lastSent } = clientAnswering(() =>
      apiResponse({ body: { ok: true } }),
    );

    await client.request({ method: 'GET', path: '/boards' });
    await client.request({
      method: 'POST',
      path: '/boards',
      body: { name: 'A' },
    });

    expect(fetchMock).toHaveBeenCalledTimes(2);
    expect(lastSent()).toMatchObject({
      url: '/panel-api/boards',
      method: 'POST',
      body: { name: 'A' },
    });
  });
});

describe('blobText', () => {
  it('lê o texto do arquivo, com acento', async () => {
    const blob = new Blob(['relatório']);

    expect(await blobText(blob)).toBe('relatório');
  });
});
