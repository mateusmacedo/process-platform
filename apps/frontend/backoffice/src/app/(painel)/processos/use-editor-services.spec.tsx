import { renderHook } from '@testing-library/react';
import { fakeProcessApi } from '@/shared/api/process-api-fake';
import { useEditorServices } from './use-editor-services';

const DOCUMENT = { version: 2 };

function render(params: Parameters<typeof useEditorServices>[0]) {
  return renderHook((props) => useEditorServices(props), {
    initialProps: params,
  });
}

describe('useEditorServices', () => {
  it('não oferece nada sem espaço ativo ou sem processo aberto', () => {
    const api = fakeProcessApi([{ id: 'p-1', name: 'A' }]);

    expect(render({ source: null, processId: 'p-1' }).result.current).toEqual(
      {},
    );
    expect(
      render({ source: { api, workspaceId: 'w-1' }, processId: undefined })
        .result.current,
    ).toEqual({});
  });

  it('valida e simula o desenho do processo aberto, no espaço ativo', async () => {
    const api = fakeProcessApi([{ id: 'p-1', name: 'A' }]);
    const { result } = render({
      source: { api, workspaceId: 'w-1' },
      processId: 'p-1',
    });

    await result.current.validator?.(DOCUMENT);
    await result.current.simulator?.({
      document: DOCUMENT,
      input: {},
      answers: [],
    });

    expect(api.calls).toEqual(['validateDocument', 'simulateProcess:p-1']);
  });

  it('mantém as mesmas funções enquanto o processo e o espaço não mudam', () => {
    const api = fakeProcessApi([{ id: 'p-1', name: 'A' }]);
    const source = { api, workspaceId: 'w-1' };
    const { result, rerender } = render({ source, processId: 'p-1' });
    const before = result.current;

    rerender({ source, processId: 'p-1' });

    expect(result.current).toBe(before);
  });
});
