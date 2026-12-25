/**
 * Configuração pública do painel, lida das variáveis `NEXT_PUBLIC_*` no build. Só entra aqui o que pode ir para o
 * navegador: segredos ficam no servidor.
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
  /** A versão publicada, que o relato de erro leva ao log; `local` quando o build não a informa. */
  readonly appVersion: string;
  /** Crédito do rodapé: quem mantém o painel e o endereço dele. */
  readonly credit: { readonly name: string; readonly url: string };
  /**
   * A origem pública do serviço de integrações, para montar o endereço de envio completo. Sem ela, a tela mostra o
   * caminho relativo. Não passa pelo BFF: é o endereço que quem envia o evento alcança.
   */
  readonly integrationEventsOrigin: string | null;
}

function isAppStage(value: string): value is AppStage {
  return (Object.values(AppStage) as string[]).includes(value);
}

/**
 * Sem valor, o ambiente é `local`. Um valor fora da lista falha na hora: um erro de digitação em `NEXT_PUBLIC_STAGE`
 * deixaria o painel dizendo um ambiente que não é o dele, sem ninguém notar.
 */
export function parseAppStage(value: string | undefined): AppStage {
  if (!value) {
    return AppStage.Local;
  }
  if (!isAppStage(value)) {
    throw new Error(
      `NEXT_PUBLIC_STAGE inválido: "${value}". Use um destes: ${Object.values(AppStage).join(', ')}.`,
    );
  }
  return value;
}

export const appConfig: AppConfig = {
  appName: process.env.NEXT_PUBLIC_APP_NAME || 'Backoffice',
  appStage: parseAppStage(process.env.NEXT_PUBLIC_STAGE),
  appVersion: process.env.NEXT_PUBLIC_APP_VERSION || 'local',
  credit: { name: 'Mateus Macedo', url: 'https://github.com/mateusmacedo' },
  integrationEventsOrigin:
    process.env.NEXT_PUBLIC_INTEGRATION_EVENTS_ORIGIN || null,
};
