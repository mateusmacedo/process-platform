import { describe, expect, it } from 'vitest';
import {
  endpointUrl,
  inboundKindLabel,
  shellQuote,
  usageExampleText,
} from './inbound-view';

describe('endpointUrl', () => {
  it('é nulo sem a origem pública configurada', () => {
    expect(
      endpointUrl({ origin: null, eventsPath: '/v1/inbound/in-1/events' }),
    ).toBeNull();
  });

  it('junta a origem e o caminho sem barra dupla', () => {
    expect(
      endpointUrl({
        origin: 'https://eventos.exemplo.com/',
        eventsPath: '/v1/inbound/in-1/events',
      }),
    ).toBe('https://eventos.exemplo.com/v1/inbound/in-1/events');
  });

  it('põe a barra quando o caminho vem sem ela', () => {
    expect(
      endpointUrl({
        origin: 'https://eventos.exemplo.com',
        eventsPath: 'v1/inbound/in-1/events',
      }),
    ).toBe('https://eventos.exemplo.com/v1/inbound/in-1/events');
  });
});

describe('usageExampleText', () => {
  it('usa o endereço completo e o do token quando existem', () => {
    const text = usageExampleText({
      endpoint: 'https://eventos.exemplo.com/v1/inbound/in-1/events',
      tokenUrl: 'https://auth.exemplo.com/token',
      kind: 'CREATE_CARD',
    });
    expect(text).toContain("'https://auth.exemplo.com/token'");
    expect(text).toContain(
      "'https://eventos.exemplo.com/v1/inbound/in-1/events'",
    );
    expect(text).toContain("'Idempotency-Key: <chave-unica-do-evento>'");
  });

  it('marca os endereços que faltam em vez de inventá-los', () => {
    const text = usageExampleText({
      endpoint: null,
      tokenUrl: null,
      kind: 'CREATE_CARD',
    });
    expect(text).toContain("'<endereço do token>'");
    expect(text).toContain("'<endereço de envio>'");
  });

  it('não deixa o shell expandir $ dentro de aspas duplas', () => {
    const text = usageExampleText({
      endpoint:
        'https://eventos.exemplo.com/e887b2b98e$default/v1/inbound/in-1/events',
      tokenUrl: 'https://auth.exemplo.com/token$default',
      kind: 'CREATE_CARD',
    });
    expect(text).toContain(
      "'https://eventos.exemplo.com/e887b2b98e$default/v1/inbound/in-1/events'",
    );
    expect(text).not.toMatch(/"[^"\n]*\$[^"\n]*"/);
  });

  it('leva o corpo de cada tipo, entre aspas simples', () => {
    const card = usageExampleText({
      endpoint: null,
      tokenUrl: null,
      kind: 'CREATE_CARD',
    });
    expect(card).toContain(
      `-d '{"title":"Título do cartão","description":"Texto opcional"}'`,
    );
    const signal = usageExampleText({
      endpoint: null,
      tokenUrl: null,
      kind: 'SIGNAL_RUN',
    });
    expect(signal).toContain(
      `-d '{"runId":"<id da execução>","eventName":"<nome do evento>"}'`,
    );
    expect(signal).not.toContain('"data"');
    const message = usageExampleText({
      endpoint: null,
      tokenUrl: null,
      kind: 'PUBLISH_MESSAGE',
    });
    expect(message).toContain(
      `-d '{"messageName":"<nome da mensagem>","values":{"<campo>":"<valor>"}}'`,
    );
  });
});

describe('shellQuote', () => {
  it('escapa a aspa simples do próprio valor', () => {
    expect(shellQuote("a'b")).toBe(`'a'\\''b'`);
  });

  it('deixa um valor sem aspas inteiro entre aspas simples', () => {
    expect(shellQuote('https://x.exemplo.com/$default')).toBe(
      "'https://x.exemplo.com/$default'",
    );
  });
});

describe('inboundKindLabel', () => {
  it('traduz o tipo conhecido para o rótulo da tela', () => {
    expect(inboundKindLabel('SIGNAL_RUN')).toBe('Sinaliza execução');
    expect(inboundKindLabel('PUBLISH_MESSAGE')).toBe('Publica mensagem');
  });

  it('mostra traço sem tipo e o texto do serviço quando o tipo é desconhecido', () => {
    expect(inboundKindLabel(null)).toBe('—');
    expect(inboundKindLabel('NOVO_TIPO')).toBe('NOVO_TIPO');
  });
});
