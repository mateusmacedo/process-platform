import { renderHook } from '@testing-library/react';

import { useIntentKey } from './use-intent-key';

interface Content {
  readonly name: string;
}

function renderKey(name = 'Vendas') {
  return renderHook((content: Content) => useIntentKey(content), {
    initialProps: { name },
  });
}

describe('useIntentKey', () => {
  it('entrega a mesma chave a cada nova tentativa', () => {
    const { result, rerender } = renderKey();
    const first = result.current.current();

    rerender({ name: 'Vendas' });

    expect(first).toBeTruthy();
    expect(result.current.current()).toBe(first);
  });

  it('troca a chave quando o conteúdo muda', () => {
    const { result, rerender } = renderKey();
    const first = result.current.current();

    rerender({ name: 'Jurídico' });

    expect(result.current.current()).not.toBe(first);
  });

  it('troca a chave depois do sucesso', () => {
    const { result } = renderKey();
    const first = result.current.current();

    result.current.renew();

    expect(result.current.current()).not.toBe(first);
  });

  it('dá a cada ação a sua chave', () => {
    const one = renderKey().result.current.current();
    const other = renderKey().result.current.current();

    expect(other).not.toBe(one);
  });
});
