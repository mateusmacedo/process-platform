import {
  AppStage,
  appConfig,
  parseAppStage,
  parsePanelApiFlag,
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
      'NEXT_PUBLIC_STAGE inválido: "producao". Use um destes: local, dev, homolog, prod.',
    );
  });

  it('não aceita variação de caixa', () => {
    expect(() => parseAppStage('Prod')).toThrow('NEXT_PUBLIC_STAGE inválido');
  });
});

describe('parsePanelApiFlag', () => {
  it('sem valor, a API do painel fica desligada', () => {
    expect(parsePanelApiFlag(undefined)).toBe(false);
    expect(parsePanelApiFlag('')).toBe(false);
  });

  it('on liga a API do painel', () => {
    expect(parsePanelApiFlag('on')).toBe(true);
  });

  it.each(['off', 'true', '1', 'ON', ' on', 'http://127.0.0.1:4010'])(
    'falha cedo, dizendo o valor aceito, com %j',
    (value) => {
      expect(() => parsePanelApiFlag(value)).toThrow(
        `NEXT_PUBLIC_PANEL_API inválido: "${value}". Use on para ligar a API do painel ou deixe sem valor.`,
      );
    },
  );
});

describe('appConfig', () => {
  afterEach(() => {
    vi.unstubAllEnvs();
    vi.resetModules();
  });

  it('traz o crédito do rodapé com nome e endereço https', () => {
    expect(appConfig.credit.name).not.toBe('');
    expect(appConfig.credit.url).toMatch(/^https:\/\//);
  });

  it('sem NEXT_PUBLIC_PANEL_API, fica com a API do painel desligada', async () => {
    vi.stubEnv('NEXT_PUBLIC_PANEL_API', '');
    vi.resetModules();

    const loaded = await import('./app-config');

    expect(loaded.appConfig.panelApiEnabled).toBe(false);
  });

  it('liga a API do painel com NEXT_PUBLIC_PANEL_API=on', async () => {
    vi.stubEnv('NEXT_PUBLIC_PANEL_API', 'on');
    vi.resetModules();

    const loaded = await import('./app-config');

    expect(loaded.appConfig.panelApiEnabled).toBe(true);
  });
});
