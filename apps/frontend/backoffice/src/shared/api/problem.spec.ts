import { parseProblem } from './problem';

describe('parseProblem', () => {
  it('lê o problema completo', () => {
    const body = {
      type: 'https://api.exemplo.test/problemas/revisao-desatualizada',
      title: 'Revisão desatualizada',
      status: 412,
      detail: 'O quadro está na revisão 4.',
      instance: '/boards/board-1',
    };

    expect(parseProblem({ body, status: 412 })).toEqual(body);
  });

  it('usa o tipo padrão do formato e o status da resposta quando o corpo não os traz', () => {
    const problem = parseProblem({
      body: { title: 'Versão desatualizada' },
      status: 412,
    });

    expect(problem).toEqual({
      type: 'about:blank',
      title: 'Versão desatualizada',
      status: 412,
    });
  });

  it('fica com o status do corpo quando ele é um inteiro', () => {
    const problem = parseProblem({
      body: { title: 'Indisponível', status: 503 },
      status: 500,
    });

    expect(problem?.status).toBe(503);
  });

  it('troca pelo status da resposta o status do corpo que não é inteiro', () => {
    const problem = parseProblem({
      body: { title: 'Indisponível', status: '503' },
      status: 500,
    });

    expect(problem?.status).toBe(500);
  });

  it('deixa de fora o detalhe e a instância que não são texto', () => {
    const problem = parseProblem({
      body: { title: 'Inválido', detail: 42, instance: '' },
      status: 422,
    });

    expect(problem?.detail).toBeUndefined();
    expect(problem?.instance).toBeUndefined();
  });

  it('lê o erro dos serviços: o code vira o tipo e a mensagem, o título', () => {
    const problem = parseProblem({
      body: {
        error: {
          code: 'forbidden',
          message: 'Sem permissão para isso',
          requestId: 'r-1',
        },
      },
      status: 403,
    });

    expect(problem).toEqual({
      type: 'forbidden',
      title: 'Sem permissão para isso',
      status: 403,
    });
  });

  it('no erro dos serviços sem code, o tipo é o padrão do formato', () => {
    const problem = parseProblem({
      body: { error: { message: 'Erro interno' } },
      status: 500,
    });

    expect(problem?.type).toBe('about:blank');
  });

  it('lê os campos recusados do erro dos serviços e deixa de fora os sem nome', () => {
    const problem = parseProblem({
      body: {
        error: {
          code: 'invalid_card_fields',
          message: 'Campos inválidos.',
          fields: [
            { name: 'prazo', message: 'Data inválida.' },
            { name: 'valor' },
            { message: 'sem nome' },
            'texto',
          ],
        },
      },
      status: 422,
    });

    expect(problem?.fields).toEqual([
      { name: 'prazo', message: 'Data inválida.' },
      { name: 'valor', message: '' },
    ]);
  });

  it('não põe campos no erro dos serviços que não os lista', () => {
    const problem = parseProblem({
      body: { error: { code: 'conflict', message: 'Conflito.', fields: [] } },
      status: 409,
    });

    expect(problem).not.toHaveProperty('fields');
  });

  it('leva as issues do 422 invalid_graph como vieram, para o cliente de processos lê-las', () => {
    const issues = [{ code: 'missing_end', nodeId: 'n-1' }];

    const problem = parseProblem({
      body: {
        error: { code: 'invalid_graph', message: 'O grafo tem erros', issues },
      },
      status: 422,
    });

    expect(problem).toMatchObject({ type: 'invalid_graph', issues });
  });

  it('não põe issues no erro dos serviços que não as trazem', () => {
    const problem = parseProblem({
      body: { error: { code: 'conflict', message: 'Conflito.' } },
      status: 409,
    });

    expect(problem).not.toHaveProperty('issues');
  });

  it.each([
    ['um erro de serviço sem mensagem', { error: { code: 'internal' } }],
    ['um erro de serviço que não é objeto', { error: 'falhou' }],
    ['um objeto sem título', {}],
    ['um título vazio', { title: '  ' }],
    ['uma lista', [{ title: 'Erro' }]],
    ['um texto', 'erro'],
    ['um corpo vazio', undefined],
  ])('não lê problema de %s', (_caso, body) => {
    expect(parseProblem({ body, status: 500 })).toBeNull();
  });
});
