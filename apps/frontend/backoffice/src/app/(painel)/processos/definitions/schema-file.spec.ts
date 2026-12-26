import { readSchemaFile } from './schema-file';

const LIMIT = 512_000;

function fileOf(text: string): File {
  return new File([text], 'pedido.json', { type: 'application/json' });
}

describe('readSchemaFile', () => {
  it('lê o texto do arquivo até o limite de caracteres', async () => {
    expect(await readSchemaFile(fileOf('{"type":"object"}'))).toEqual({
      ok: true,
      text: '{"type":"object"}',
    });
    expect(await readSchemaFile(fileOf('é'.repeat(LIMIT)))).toMatchObject({
      ok: true,
    });
  });

  it('recusa o arquivo com mais caracteres do que o serviço aceita', async () => {
    expect(await readSchemaFile(fileOf('x'.repeat(LIMIT + 1)))).toEqual({
      ok: false,
      message:
        'O arquivo tem mais de 512.000 caracteres. Escolha um arquivo menor.',
    });
  });

  it('recusa o arquivo enorme pelo tamanho, sem ler o conteúdo', async () => {
    const file = fileOf('{}');
    const text = vi.spyOn(file, 'text');
    Object.defineProperty(file, 'size', { value: LIMIT * 3 + 1 });

    expect(await readSchemaFile(file)).toMatchObject({ ok: false });
    expect(text).not.toHaveBeenCalled();
  });

  it('recusa o arquivo vazio', async () => {
    expect(await readSchemaFile(fileOf(' \n'))).toEqual({
      ok: false,
      message: 'O arquivo pedido.json está vazio.',
    });
  });

  it('diz que não leu o arquivo que o navegador não abre', async () => {
    const file = fileOf('{}');
    vi.spyOn(file, 'text').mockRejectedValue(new Error('sem leitura'));

    expect(await readSchemaFile(file)).toEqual({
      ok: false,
      message: 'Não foi possível ler o arquivo pedido.json.',
    });
  });
});
