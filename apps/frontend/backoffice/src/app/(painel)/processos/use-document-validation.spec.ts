import { act, renderHook } from '@testing-library/react';

import type { ApiResult } from '@/shared/api/api-result';
import { refusal } from '@/shared/api/process-api-fake';
import type {
  ProcessDocumentPayload,
  ValidationResult,
} from '@/shared/api/process-contract';

import {
  type DocumentValidator,
  type UseDocumentValidationParams,
  useDocumentValidation,
} from './use-document-validation';

const DELAY = 100;

const NO_ISSUES: ValidationResult = { issues: [], levels: [] };

const WITH_ISSUE: ValidationResult = {
  issues: [
    {
      key: 'missing-start',
      code: 'missing-start',
      severity: 'error',
      message: 'O processo não tem um bloco Início.',
    },
  ],
  levels: [],
};

function textOf(label: string): string {
  return JSON.stringify({ version: 2, lanes: [], graph: { label } });
}

function ok(value: ValidationResult): ApiResult<ValidationResult> {
  return { ok: true, value };
}

interface Deferred {
  readonly promise: Promise<ApiResult<ValidationResult>>;
  readonly resolve: (outcome: ApiResult<ValidationResult>) => void;
}

function deferred(): Deferred {
  let resolve: Deferred['resolve'] = () => undefined;
  const promise = new Promise<ApiResult<ValidationResult>>((done) => {
    resolve = done;
  });
  return { promise, resolve };
}

function renderValidation(initial: UseDocumentValidationParams) {
  return renderHook(
    (props: UseDocumentValidationParams) =>
      useDocumentValidation({ ...props, delayMs: DELAY }),
    { initialProps: initial },
  );
}

/** Avança o relógio e deixa o React aplicar o estado que as respostas mudaram. */
async function advance(ms: number): Promise<void> {
  await act(async () => {
    await vi.advanceTimersByTimeAsync(ms);
  });
}

describe('useDocumentValidation', () => {
  beforeEach(() => {
    vi.useFakeTimers();
  });

  afterEach(() => {
    vi.useRealTimers();
  });

  it('fica desligada sem validador', async () => {
    const { result } = renderValidation({
      text: textOf('a'),
      validator: undefined,
    });

    await advance(DELAY * 2);

    expect(result.current.status).toBe('off');
    expect(result.current.result).toBeNull();
  });

  it('valida o desenho na hora ao abrir e guarda a resposta', async () => {
    const validator = vi.fn<DocumentValidator>(async () => ok(WITH_ISSUE));
    const { result } = renderValidation({ text: textOf('a'), validator });

    expect(result.current.status).toBe('validating');
    await advance(0);

    expect(validator).toHaveBeenCalledTimes(1);
    expect(validator).toHaveBeenCalledWith({
      version: 2,
      lanes: [],
      graph: { label: 'a' },
    } satisfies ProcessDocumentPayload);
    expect(result.current.status).toBe('ready');
    expect(result.current.result).toEqual(WITH_ISSUE);
    expect(result.current.failure).toBeNull();
  });

  it('espera a edição acalmar e valida só o último texto', async () => {
    const validator = vi.fn<DocumentValidator>(async () => ok(NO_ISSUES));
    const { rerender } = renderValidation({ text: textOf('a'), validator });
    await advance(0);

    rerender({ text: textOf('ab'), validator });
    await advance(DELAY - 1);
    rerender({ text: textOf('abc'), validator });
    await advance(DELAY - 1);
    expect(validator).toHaveBeenCalledTimes(1);

    await advance(1);

    expect(validator).toHaveBeenCalledTimes(2);
    expect(validator).toHaveBeenLastCalledWith(
      expect.objectContaining({ graph: { label: 'abc' } }),
    );
  });

  it('descarta a resposta de um texto que já mudou', async () => {
    const first = deferred();
    const validator = vi
      .fn<DocumentValidator>()
      .mockReturnValueOnce(first.promise)
      .mockResolvedValueOnce(ok(NO_ISSUES));
    const { result, rerender } = renderValidation({
      text: textOf('a'),
      validator,
    });
    await advance(0);

    rerender({ text: textOf('b'), validator });
    await advance(DELAY);
    expect(result.current.result).toEqual(NO_ISSUES);

    await act(async () => {
      first.resolve(ok(WITH_ISSUE));
      await first.promise;
    });

    expect(result.current.result).toEqual(NO_ISSUES);
  });

  it('mostra a falha sem perder a resposta anterior e tenta de novo na hora', async () => {
    const validator = vi
      .fn<DocumentValidator>()
      .mockResolvedValueOnce(ok(WITH_ISSUE))
      .mockResolvedValueOnce(refusal(500, 'internal'))
      .mockResolvedValueOnce(ok(NO_ISSUES));
    const { result, rerender } = renderValidation({
      text: textOf('a'),
      validator,
    });
    await advance(0);

    rerender({ text: textOf('b'), validator });
    await advance(DELAY);

    expect(result.current.status).toBe('failed');
    expect(result.current.failure).not.toBeNull();
    expect(result.current.result).toEqual(WITH_ISSUE);

    act(() => result.current.retry());
    await advance(0);

    expect(validator).toHaveBeenCalledTimes(3);
    expect(result.current.status).toBe('ready');
    expect(result.current.result).toEqual(NO_ISSUES);
    expect(result.current.failure).toBeNull();
  });

  it('põe como problemas do desenho os que a publicação recusada devolveu, mantendo os de dentro dos subprocessos', async () => {
    const level = {
      path: ['sub-1'],
      issues: [{ ...WITH_ISSUE.issues[0], key: 'inner', nodeId: 'in-1' }],
    };
    const validator = vi.fn<DocumentValidator>(async () =>
      ok({ issues: [], levels: [level] }),
    );
    const { result } = renderValidation({ text: textOf('a'), validator });
    await advance(0);

    act(() =>
      result.current.adopt({ text: textOf('a'), issues: WITH_ISSUE.issues }),
    );

    expect(result.current.status).toBe('ready');
    expect(result.current.result).toEqual({
      issues: WITH_ISSUE.issues,
      levels: [level],
    });
  });

  it('depois de uma falha na validação, mostra os problemas da publicação sem os níveis de um texto antigo', async () => {
    const validator = vi
      .fn<DocumentValidator>()
      .mockResolvedValueOnce(
        ok({ issues: [], levels: [{ path: ['sub-1'], issues: [] }] }),
      )
      .mockResolvedValueOnce(refusal(500, 'internal'));
    const { result, rerender } = renderValidation({
      text: textOf('a'),
      validator,
    });
    await advance(0);
    rerender({ text: textOf('b'), validator });
    await advance(DELAY);
    expect(result.current.status).toBe('failed');

    act(() =>
      result.current.adopt({ text: textOf('b'), issues: WITH_ISSUE.issues }),
    );

    expect(result.current.status).toBe('ready');
    expect(result.current.failure).toBeNull();
    expect(result.current.result).toEqual({
      issues: WITH_ISSUE.issues,
      levels: [],
    });
  });

  it('ignora os problemas de um desenho que a pessoa já mudou', async () => {
    const validator = vi.fn<DocumentValidator>(async () => ok(NO_ISSUES));
    const { result, rerender } = renderValidation({
      text: textOf('a'),
      validator,
    });
    await advance(0);
    rerender({ text: textOf('b'), validator });
    await advance(DELAY);

    act(() =>
      result.current.adopt({ text: textOf('a'), issues: WITH_ISSUE.issues }),
    );

    expect(result.current.result).toEqual(NO_ISSUES);
  });
});
