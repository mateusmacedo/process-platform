import { describe, expect, it } from 'vitest';

import { resolveJavaPackage } from './java-package.js';

describe('resolveJavaPackage', () => {
  it('junta o pacote base ao nome do serviço sem hífens', () => {
    const javaPackage = resolveJavaPackage({
      serviceName: 'order-events',
      basePackage: 'dev.playground',
    });

    expect(javaPackage).toEqual({
      name: 'dev.playground.orderevents',
      path: 'dev/playground/orderevents',
    });
  });

  it('recusa pacote base fora do formato', () => {
    expect(() =>
      resolveJavaPackage({ serviceName: 'orders', basePackage: 'Dev.Play' }),
    ).toThrow('Pacote base "Dev.Play" inválido');
  });

  it('recusa nome de serviço que é palavra reservada', () => {
    expect(() =>
      resolveJavaPackage({ serviceName: 'new', basePackage: 'dev.playground' }),
    ).toThrow('"new" é palavra reservada do Java');
  });

  it('recusa palavra reservada no pacote base', () => {
    expect(() =>
      resolveJavaPackage({ serviceName: 'orders', basePackage: 'dev.int' }),
    ).toThrow('"int" é palavra reservada do Java');
  });
});
