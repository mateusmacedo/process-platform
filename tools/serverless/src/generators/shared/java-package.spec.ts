import { describe, expect, it } from 'vitest';

import { resolveJavaPackage, resolveLibJavaPackage } from './java-package.js';

describe('resolveJavaPackage', () => {
  it('junta o pacote base ao nome do serviço sem hífens', () => {
    const javaPackage = resolveJavaPackage({
      serviceName: 'order-events',
      basePackage: 'dev.processplatform',
    });

    expect(javaPackage).toEqual({
      name: 'dev.processplatform.orderevents',
      path: 'dev/processplatform/orderevents',
    });
  });

  it('recusa pacote base fora do formato', () => {
    expect(() =>
      resolveJavaPackage({ serviceName: 'orders', basePackage: 'Dev.Play' }),
    ).toThrow('Pacote base "Dev.Play" inválido');
  });

  it('recusa nome de serviço que é palavra reservada', () => {
    expect(() =>
      resolveJavaPackage({
        serviceName: 'new',
        basePackage: 'dev.processplatform',
      }),
    ).toThrow('"new" é palavra reservada do Java');
  });

  it('recusa palavra reservada no pacote base', () => {
    expect(() =>
      resolveJavaPackage({ serviceName: 'orders', basePackage: 'dev.int' }),
    ).toThrow('"int" é palavra reservada do Java');
  });
});

describe('resolveLibJavaPackage', () => {
  it('transforma cada palavra do nome da lib num segmento do pacote', () => {
    const javaPackage = resolveLibJavaPackage({
      libName: 'rest-errors',
      basePackage: 'dev.processplatform',
    });

    expect(javaPackage).toEqual({
      name: 'dev.processplatform.rest.errors',
      path: 'dev/processplatform/rest/errors',
    });
  });

  it.each(['Rest-errors', 'rest-2fa', 'rest--errors', 'rest-', ''])(
    'recusa o nome de lib "%s", que não vira pacote Java',
    (libName) => {
      expect(() =>
        resolveLibJavaPackage({ libName, basePackage: 'dev.processplatform' }),
      ).toThrow(`Nome de lib inválido "${libName}"`);
    },
  );

  it('recusa palavra do nome que é reservada no Java', () => {
    expect(() =>
      resolveLibJavaPackage({
        libName: 'rest-default',
        basePackage: 'dev.processplatform',
      }),
    ).toThrow('"default" é palavra reservada do Java');
  });
});
