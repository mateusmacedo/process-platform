import {
  AppStage,
  panelCredit,
  parseAppStage,
  readAppConfig,
} from './app-config';

describe('parseAppStage', () => {
  it('sem valor, o ambiente é local', () => {
    expect(parseAppStage(undefined)).toBe(AppStage.Local);
    expect(parseAppStage('')).toBe(AppStage.Local);
  });

  it.each(Object.values(AppStage))('aceita o ambiente %s', (stage) => {
    expect(parseAppStage(stage)).toBe(stage);
  });

  it('falha cedo, com a lista dos valores aceitos, num valor desconhecido', () => {
    expect(() => parseAppStage('producao')).toThrow(
      'APP_STAGE inválido: "producao". Use um destes: local, dev, homolog, prod.',
    );
  });

  it('não aceita variação de caixa', () => {
    expect(() => parseAppStage('Prod')).toThrow('APP_STAGE inválido');
  });
});

describe('readAppConfig', () => {
  it('lê os quatro valores do ambiente', () => {
    const config = readAppConfig({
      APP_NAME: 'Painel do Cliente',
      APP_STAGE: 'homolog',
      APP_VERSION: '1.4.0',
      INTEGRATION_EVENTS_ORIGIN: 'https://eventos.exemplo.com',
    });

    expect(config).toEqual({
      appName: 'Painel do Cliente',
      appStage: AppStage.Homolog,
      appVersion: '1.4.0',
      integrationEventsOrigin: 'https://eventos.exemplo.com',
    });
  });

  it.each([
    ['ausentes', {}],
    [
      'vazios',
      {
        APP_NAME: '',
        APP_STAGE: '',
        APP_VERSION: '',
        INTEGRATION_EVENTS_ORIGIN: '',
      },
    ],
  ])('usa o padrão para os valores %s', (_case, environment) => {
    expect(readAppConfig(environment)).toEqual({
      appName: 'Backoffice',
      appStage: AppStage.Local,
      appVersion: 'local',
      integrationEventsOrigin: null,
    });
  });

  it('recusa o ambiente desconhecido', () => {
    expect(() => readAppConfig({ APP_STAGE: 'producao' })).toThrow(
      'APP_STAGE inválido',
    );
  });
});

describe('panelCredit', () => {
  it('traz o nome e um endereço https', () => {
    expect(panelCredit.name).not.toBe('');
    expect(panelCredit.url).toMatch(/^https:\/\//);
  });
});
