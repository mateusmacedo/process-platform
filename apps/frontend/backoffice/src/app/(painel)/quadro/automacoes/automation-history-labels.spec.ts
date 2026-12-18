import { describe, expect, it } from 'vitest';

import {
  actionKindLabel,
  eventLabel,
  formatInstant,
  outcomeLabel,
  reasonLabel,
  statusLabel,
} from './automation-history-labels';

describe('statusLabel', () => {
  it('traduz as situações que o board grava', () => {
    expect(statusLabel('RAN')).toBe('Rodou');
    expect(statusLabel('SKIPPED')).toBe('Não rodou');
    expect(statusLabel('FAILED')).toBe('Falhou');
  });

  it('mostra uma situação desconhecida sem traduzir', () => {
    expect(statusLabel('PAUSED')).toBe('PAUSED');
  });
});

describe('outcomeLabel', () => {
  it('traduz o resultado de cada ação', () => {
    expect(outcomeLabel('APPLIED')).toBe('Aplicada');
    expect(outcomeLabel('IGNORED')).toBe('Ignorada');
    expect(outcomeLabel('SKIPPED')).toBe('Pulada');
    expect(outcomeLabel('FAILED')).toBe('Falhou');
  });

  it('mostra um resultado desconhecido sem traduzir', () => {
    expect(outcomeLabel('UNKNOWN')).toBe('UNKNOWN');
  });
});

describe('reasonLabel', () => {
  it('explica o corte do encadeamento e os motivos de condição', () => {
    expect(reasonLabel('automation_chain_limit')).toContain(
      'limite de encadeamento',
    );
    expect(reasonLabel('automation_self_trigger')).toBe(
      'A automação não reage ao próprio efeito.',
    );
    expect(reasonLabel('condition_false')).toContain('deu falso');
    expect(reasonLabel('condition_failed')).toContain('não pôde ser calculada');
  });

  it('mostra um motivo desconhecido como veio', () => {
    expect(reasonLabel('quota_full')).toBe('quota_full');
  });
});

describe('eventLabel', () => {
  it('traduz o evento que a tela conhece', () => {
    expect(eventLabel('card.moved')).toBe('Cartão movido');
  });

  it('mostra o tipo de um evento que a tela não conhece', () => {
    expect(eventLabel('card.restored')).toBe('card.restored');
  });
});

describe('actionKindLabel', () => {
  it('traduz o tipo de ação como o editor o mostra', () => {
    expect(actionKindLabel('move_card')).toBe('Mover cartão');
  });

  it('mostra um tipo de ação desconhecido como veio', () => {
    expect(actionKindLabel('send_mail')).toBe('send_mail');
  });
});

describe('formatInstant', () => {
  it('formata um instante válido em data e hora', () => {
    const formatted = formatInstant('2026-12-17T12:00:00.000Z');

    expect(formatted).not.toBe('2026-12-17T12:00:00.000Z');
    expect(formatted).toMatch(/\d/);
  });

  it('devolve o texto como veio quando ele não é um instante', () => {
    expect(formatInstant('ontem')).toBe('ontem');
  });
});
