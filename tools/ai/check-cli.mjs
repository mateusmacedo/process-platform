// Relatório e entrada de linha de comando comuns às checagens de `tools/ai`.
import path from 'node:path';
import { fileURLToPath } from 'node:url';

// NOTE: devolve o código de saída em vez de encerrar o processo, para o teste
// chamar a checagem no próprio processo.
export function report({
  name,
  errors,
  scanned,
  log = console.log,
  logError = console.error,
}) {
  if (errors.length > 0) {
    logError(`${name}: ${errors.length} problema(s)\n`);
    for (const error of errors) logError(`- ${error}`);
    return 1;
  }
  log(`${name}: ok (${scanned} arquivos conferidos)`);
  return 0;
}

export function isEntryPoint(moduleUrl, script = process.argv[1]) {
  return (
    script !== undefined && path.resolve(script) === fileURLToPath(moduleUrl)
  );
}
