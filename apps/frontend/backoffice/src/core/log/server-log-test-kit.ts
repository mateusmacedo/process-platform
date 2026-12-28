/** O que o código escreveu no log do servidor durante um teste. */
export interface CapturedServerLog {
  readonly text: () => string;
  readonly lines: () => readonly unknown[];
}

/** Só para testes: segura a saída do processo e devolve as linhas que ela recebeu. */
export function captureServerLog(): CapturedServerLog {
  const write = vi.spyOn(process.stdout, 'write').mockReturnValue(true);
  onTestFinished(() => write.mockRestore());
  const text = () => write.mock.calls.map(([chunk]) => String(chunk)).join('');
  return {
    text,
    lines: () =>
      text()
        .split('\n')
        .filter((line) => line !== '')
        .map((line) => JSON.parse(line)),
  };
}
