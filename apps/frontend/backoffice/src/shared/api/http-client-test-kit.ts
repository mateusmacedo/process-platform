/** O endereço base que os testes dão ao cliente. */
export const BASE_URL = 'http://127.0.0.1:4010';

/** `fetch` que nunca responde e rejeita quando a chamada é abortada, como o do navegador. */
export const hangingFetch: typeof fetch = (_input, init) =>
  new Promise((_resolve, reject) => {
    init?.signal?.addEventListener('abort', () => {
      reject(new DOMException('A chamada foi abortada.', 'AbortError'));
    });
  });
