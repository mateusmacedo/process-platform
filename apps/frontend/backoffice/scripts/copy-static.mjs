/**
 * Copia os arquivos estáticos desta versão para a pasta que as cópias do painel dividem na tarefa.
 *
 * WHY: durante a troca de versão, a página de uma versão pede arquivos que só ela tem. A tarefa nova roda este script com
 * a imagem anterior e com a dela, e o servidor entrega os arquivos das duas (módulo `service-ecs`, `static_assets`).
 */
import { cpSync, readdirSync } from 'node:fs';
import { fileURLToPath } from 'node:url';

const SHARED_FOLDER = '/assets';
const ownFiles = fileURLToPath(new URL('../.next/static', import.meta.url));

cpSync(ownFiles, SHARED_FOLDER, { recursive: true });

const files = readdirSync(ownFiles, { recursive: true, withFileTypes: true });
console.log(
  JSON.stringify({
    time: new Date().toISOString(),
    level: 'info',
    message: 'Estáticos da versão copiados',
    files: files.filter((entry) => entry.isFile()).length,
  }),
);
