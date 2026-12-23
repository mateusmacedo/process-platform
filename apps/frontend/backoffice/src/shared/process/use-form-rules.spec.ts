import { act, renderHook, waitFor } from '@testing-library/react';

import type { StepField } from './fields';
import type { FormRuleEngine } from './form-visibility';
import { type LoadFormRules, useFormRules } from './use-form-rules';

const plain: StepField = {
  id: 'tipo',
  label: 'Tipo',
  type: 'text',
  required: false,
};
const ruled: StepField = {
  id: 'cnpj',
  label: 'CNPJ',
  type: 'text',
  required: false,
  visibleWhen: 'formulario.tipo == "PJ"',
};

const RULED = [plain, ruled];
const PLAIN = [plain];
const always: FormRuleEngine = { matches: () => true };

describe('useFormRules', () => {
  it('fica pronto na hora e não carrega nada no formulário sem regra', () => {
    const load = vi.fn<LoadFormRules>();
    const { result } = renderHook(() => useFormRules(PLAIN, load));

    expect(result.current.status).toBe('ready');
    expect(result.current.visible({})).toEqual(PLAIN);
    expect(load).not.toHaveBeenCalled();
  });

  it('mostra só os campos sem regra enquanto carrega', async () => {
    const load: LoadFormRules = () => Promise.resolve(always);
    const { result } = renderHook(() => useFormRules(RULED, load));

    expect(result.current.status).toBe('loading');
    expect(result.current.visible({})).toEqual(PLAIN);
    await waitFor(() => expect(result.current.status).toBe('ready'));
    expect(result.current.visible({})).toEqual(RULED);
  });

  it('carrega o cálculo do painel quando nenhum outro é passado', async () => {
    const { result } = renderHook(() => useFormRules(RULED));

    await waitFor(() => expect(result.current.status).toBe('ready'));
    expect(result.current.visible({ tipo: 'PJ' })).toEqual(RULED);
  });

  it('avisa a falha e carrega de novo a pedido', async () => {
    const load = vi
      .fn<LoadFormRules>()
      .mockRejectedValueOnce(new Error('rede'))
      .mockResolvedValue(always);
    const { result } = renderHook(() => useFormRules(RULED, load));

    await waitFor(() => expect(result.current.status).toBe('failed'));
    expect(result.current.visible({})).toEqual(PLAIN);
    act(() => result.current.retry());
    await waitFor(() => expect(result.current.status).toBe('ready'));
    expect(load).toHaveBeenCalledTimes(2);
  });

  it('ignora a resposta que chega depois de a tela fechar', async () => {
    const failing: LoadFormRules = () => Promise.reject(new Error('rede'));
    const working: LoadFormRules = () => Promise.resolve(always);
    const first = renderHook(() => useFormRules(RULED, failing));
    const second = renderHook(() => useFormRules(RULED, working));

    first.unmount();
    second.unmount();
    await act(() => Promise.resolve());

    expect(first.result.current.status).toBe('loading');
    expect(second.result.current.status).toBe('loading');
  });
});
