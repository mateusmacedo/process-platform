/**
 * Configuração pública do painel. O servidor a lê das variáveis de ambiente na partida e a entrega ao navegador; por
 * isso só entra aqui o que pode ser visto por qualquer pessoa, e segredo nenhum.
 *
 * NOTE: os nomes não levam o prefixo `NEXT_PUBLIC_`. O Next grava no JavaScript, durante o build, o valor de toda
 * variável com ele, e cada ambiente passaria a pedir uma imagem própria.
 */

export enum AppStage {
  Local = 'local',
  Dev = 'dev',
  Homolog = 'homolog',
  Prod = 'prod',
}

export interface AppConfig {
  readonly appName: string;
  readonly appStage: AppStage;
  /** A versão publicada, que o relato de erro leva ao log; `local` quando o ambiente não a informa. */
  readonly appVersion: string;
  /**
   * A origem pública do serviço de integrações, para montar o endereço de envio completo. Sem ela, a tela mostra o
   * caminho relativo. Não passa pelo BFF: é o endereço que quem envia o evento alcança.
   */
  readonly integrationEventsOrigin: string | null;
}

/** Crédito do rodapé: quem mantém o painel e o endereço dele. É do código, igual em todo ambiente. */
export const panelCredit = {
  name: 'Mateus Macedo',
  url: 'https://github.com/mateusmacedo',
} as const;

function isAppStage(value: string): value is AppStage {
  return (Object.values(AppStage) as string[]).includes(value);
}

/**
 * Sem valor, o ambiente é `local`. Um valor fora da lista falha na hora: um erro de digitação em `APP_STAGE` deixaria o
 * painel dizendo um ambiente que não é o dele, sem ninguém notar.
 */
export function parseAppStage(value: string | undefined): AppStage {
  if (!value) {
    return AppStage.Local;
  }
  if (!isAppStage(value)) {
    throw new Error(
      `APP_STAGE inválido: "${value}". Use um destes: ${Object.values(AppStage).join(', ')}.`,
    );
  }
  return value;
}

/** As variáveis de ambiente, como o Node as entrega em `process.env`. */
export type Environment = Readonly<Record<string, string | undefined>>;

export function readAppConfig(environment: Environment): AppConfig {
  return {
    appName: environment.APP_NAME || 'Backoffice',
    appStage: parseAppStage(environment.APP_STAGE),
    appVersion: environment.APP_VERSION || 'local',
    integrationEventsOrigin: environment.INTEGRATION_EVENTS_ORIGIN || null,
  };
}
