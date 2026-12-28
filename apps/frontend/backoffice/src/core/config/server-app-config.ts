import { connection } from 'next/server';

import { type AppConfig, readAppConfig } from './app-config';

/**
 * A configuração do ambiente em que o servidor está rodando.
 *
 * WHY: o `connection()` deixa a leitura para a hora do pedido. Sem ele, o build leria as variáveis da máquina que
 * construiu a imagem e as gravaria nas telas prontas.
 */
export async function requestAppConfig(): Promise<AppConfig> {
  await connection();
  return readAppConfig(process.env);
}
