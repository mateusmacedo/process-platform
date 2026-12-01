import { createCelExpressions } from './cel-expressions';
import type { ExpressionScope } from './expression';

const scope: ExpressionScope = {
  etapas: {
    pedido: {
      valor: 1500,
      quantidade: 3,
      urgente: true,
      nome: 'Notebook',
      prazo: '2026-12-10',
      categoria: 'equipamento',
    },
    aprovacao: { saida: 'Aprovado', parecer: 'ok' },
  },
  entrada: { limite: 1000 },
};

function resultOf(expression: string): unknown {
  const evaluation = createCelExpressions().evaluate({ expression, scope });
  return evaluation.ok ? evaluation.value : `falha: ${evaluation.message}`;
}

describe('createCelExpressions', () => {
  it('calcula condições com os dados das etapas e as entradas', () => {
    expect(
      resultOf('etapas.pedido.valor > 1000 && etapas.pedido.urgente'),
    ).toBe(true);
    expect(resultOf('etapas.pedido.valor <= entrada.limite')).toBe(false);
    expect(resultOf('etapas.aprovacao.saida == "Aprovado"')).toBe(true);
    expect(
      resultOf('etapas.pedido.categoria in ["equipamento", "servico"]'),
    ).toBe(true);
    expect(resultOf('etapas.pedido.prazo < "2026-12-31"')).toBe(true);
  });

  it('trata o inteiro escrito na expressão como decimal, para a conta com os campos funcionar', () => {
    expect(resultOf('etapas.pedido.valor * 2')).toBe(3000);
    expect(resultOf('etapas.pedido.quantidade + 1 == 4')).toBe(true);
    expect(resultOf('etapas.pedido.valor / 4 > 300')).toBe(true);
    expect(resultOf('1 + 2')).toBe(3);
  });

  it('monta texto e escolhe entre dois valores', () => {
    expect(
      resultOf('etapas.pedido.nome + " (" + etapas.pedido.categoria + ")"'),
    ).toBe('Notebook (equipamento)');
    expect(resultOf('etapas.pedido.urgente ? "hoje" : "na fila"')).toBe('hoje');
  });

  it('devolve o tamanho de um texto como número comum', () => {
    expect(resultOf('size(etapas.pedido.nome)')).toBe(8);
  });

  it('confere se um dado existe sem falhar quando ele falta', () => {
    expect(resultOf('has(etapas.pedido.valor)')).toBe(true);
    expect(resultOf('has(etapas.pedido.observacao)')).toBe(false);
  });

  it('explica o dado que não existe, os tipos que não combinam e a divisão por zero', () => {
    expect(resultOf('etapas.pedido.observacao == "x"')).toBe(
      'falha: O dado "observacao" não existe ou ainda não foi preenchido.',
    );
    expect(resultOf('etapas.pedido.valor > "mil"')).toBe(
      'falha: A operação ">" não aceita número e texto.',
    );
    expect(resultOf('etapas.pedido.quantidade % 0')).toMatch(/^falha: /);
  });

  it('devolve o erro de escrita como falha de cálculo, sem lançar', () => {
    expect(resultOf('etapas.pedido.valor >')).toBe(
      'falha: A expressão tem um erro de escrita perto da posição 21.',
    );
  });

  it('aponta a posição do erro de escrita ao conferir', () => {
    const check = createCelExpressions().check('etapas.pedido.valor >');

    expect(check).toEqual({
      ok: false,
      message: 'A expressão tem um erro de escrita perto da posição 21.',
      column: 21,
    });
  });

  it('lista, sem repetir, os dados que a expressão lê', () => {
    const check = createCelExpressions().check(
      'etapas.pedido.valor > entrada.limite && (has(etapas.pedido.obs) || etapas.pedido.valor > 10)',
    );

    expect(check).toEqual({
      ok: true,
      references: [
        ['etapas', 'pedido', 'valor'],
        ['entrada', 'limite'],
        ['etapas', 'pedido', 'obs'],
      ],
    });
  });

  it('guarda a expressão preparada e recomeça o cache ao passar do limite', () => {
    const expressions = createCelExpressions();
    for (let index = 0; index < 320; index += 1) {
      const evaluation = expressions.evaluate({
        expression: `etapas.pedido.quantidade + ${index}`,
        scope,
      });
      expect(evaluation).toEqual({ ok: true, value: 3 + index });
    }

    expect(
      expressions.evaluate({
        expression: 'etapas.pedido.quantidade + 0',
        scope,
      }),
    ).toEqual({ ok: true, value: 3 });
  });
});
