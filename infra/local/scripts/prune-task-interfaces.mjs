// WHY: o Floci grava em disco as interfaces de rede das tarefas do ECS, mas não
// as tarefas. Cada religada deixa uma leva sem dono, até acabarem os endereços
// da sub-rede, e a API do emulador recusa apagá-las. A limpeza altera o arquivo
// interno dele, só com o volume sem uso.
import { execFileSync } from 'node:child_process';
import { createHash } from 'node:crypto';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';

export const STORE_FILE = 'ec2-network-interfaces.json';

const VOLUME_KEY = 'floci-data';
const TASK_DESCRIPTION_PREFIX = 'ECS task ';
const SUBNET_CAPACITY = 251;
const WARNING_THRESHOLD = 200;
const LOG_PREFIX = 'interfaces do Floci:';
const COMPOSE_DIR = join(import.meta.dirname, '..');

const isObject = (value) =>
  typeof value === 'object' && value !== null && !Array.isArray(value);

const isInterfaceStore = (records) =>
  isObject(records) &&
  Object.values(records).every(
    (record) =>
      isObject(record) && typeof record.networkInterfaceId === 'string',
  );

function parseStore(content) {
  try {
    const records = JSON.parse(content);
    return isInterfaceStore(records) ? records : null;
  } catch {
    return null;
  }
}

const isDetachedTaskInterface = (record) =>
  Boolean(
    record.description?.startsWith(`${TASK_DESCRIPTION_PREFIX}arn:aws:ecs:`),
  ) && !record.attachment;

function splitTaskInterfaces(records) {
  const entries = Object.entries(records);
  return {
    kept: Object.fromEntries(
      entries.filter(([, record]) => !isDetachedTaskInterface(record)),
    ),
    removed: entries
      .filter(([, record]) => isDetachedTaskInterface(record))
      .map(([key, record]) => ({
        key,
        id: record.networkInterfaceId,
        ip: record.privateIpAddress,
        subnetId: record.subnetId,
        task: record.description.slice(TASK_DESCRIPTION_PREFIX.length),
      })),
  };
}

function countBySubnet(interfaces) {
  const counts = new Map();
  for (const { subnetId } of interfaces) {
    counts.set(subnetId, (counts.get(subnetId) ?? 0) + 1);
  }
  return [...counts];
}

const occupancy = (counts) =>
  counts
    .map(([subnetId, count]) => `${subnetId}: ${count} de ${SUBNET_CAPACITY}`)
    .join(', ');

// WHY: com o Floci no ar a conta inclui as interfaces das tarefas vivas, e ele
// pode regravar o arquivo a qualquer momento: só se informa a ocupação.
function reportInUse(records, { log, warn }) {
  const counts = countBySubnet(Object.values(records));
  log(
    `${LOG_PREFIX} o volume está em uso e nada é gravado. ${occupancy(counts)}`,
  );
  const crowded = counts.filter(([, count]) => count >= WARNING_THRESHOLD);
  if (crowded.length > 0) {
    warn(
      `${LOG_PREFIX} sub-rede perto do limite (${occupancy(crowded)}). Para limpar, rode "pnpm nx down infra-local" e depois "pnpm nx up infra-local".`,
    );
  }
}

function removeFromStore({ store, original, kept, removed, removedAt, log }) {
  const { copy, record } = store.replace({
    original,
    content: JSON.stringify(kept, null, 2),
    stamp: removedAt.replace(/[:.]/g, '-'),
    record: JSON.stringify({ removedAt, removed }, null, 2),
  });
  const bySubnet = countBySubnet(removed)
    .map(([subnetId, count]) => `${subnetId}: ${count}`)
    .join(', ');
  log(
    `${LOG_PREFIX} ${removed.length} interfaces de tarefas do ECS retiradas (${bySubnet}). Cópia: ${copy}. Registro: ${record}.`,
  );
}

// WHY: o uso é conferido antes da leitura, para o conteúdo ser o que ficou
// depois da parada do Floci, e outra vez antes da troca, porque outra sessão
// pode ligá-lo no intervalo.
function prune({ store, now, log, warn }) {
  const mode = store.storageMode();
  if (mode === 'memory') {
    log(`${LOG_PREFIX} armazenamento em memória, nada fica gravado.`);
    return 'memory';
  }
  if (mode !== 'persistent') {
    warn(
      `${LOG_PREFIX} a limpeza só age no armazenamento "persistent", e o configurado é "${mode}". Nada foi conferido nem gravado.`,
    );
    return 'unsupported-mode';
  }
  const inUse = store.isInUse();
  const content = store.read();
  if (content === null) {
    log(`${LOG_PREFIX} nenhuma interface gravada no volume.`);
    return 'absent';
  }
  const records = parseStore(content);
  if (records === null) {
    warn(
      `${LOG_PREFIX} formato desconhecido em ${STORE_FILE}. Nada foi gravado.`,
    );
    return 'unreadable';
  }
  if (inUse) {
    reportInUse(records, { log, warn });
    return 'in-use';
  }
  const { kept, removed } = splitTaskInterfaces(records);
  if (removed.length === 0) {
    log(`${LOG_PREFIX} nenhuma interface de tarefa do ECS a retirar.`);
    return 'clean';
  }
  if (store.isInUse()) {
    reportInUse(records, { log, warn });
    return 'in-use';
  }
  removeFromStore({
    store,
    original: content,
    kept,
    removed,
    removedAt: now().toISOString(),
    log,
  });
  return 'pruned';
}

// WHY: a limpeza roda dentro do `up` e nunca pode impedir a subida.
export function pruneTaskInterfaces({
  store,
  now = () => new Date(),
  log,
  warn,
}) {
  try {
    return prune({ store, now, log, warn });
  } catch (error) {
    warn(
      `${LOG_PREFIX} a limpeza falhou e a subida segue sem ela. ${error.message}`,
    );
    return 'failed';
  }
}

export function dockerRunner(execute = execFileSync) {
  return (args, { input } = {}) =>
    execute('docker', args, {
      cwd: COMPOSE_DIR,
      input,
      encoding: 'utf8',
      stdio: 'pipe',
      timeout: 120_000,
      maxBuffer: 16 * 1024 * 1024,
    });
}

const sha256 = (text) => createHash('sha256').update(text).digest('hex');

const stillHolds = (file, original) =>
  `[ "$(sha256sum < '${file}' | cut -d ' ' -f 1)" = ${sha256(original)} ]`;

// WHY: sem a conferência antes da cópia, o registro diria que saiu algo de um
// arquivo que outra sessão gravou e que não foi trocado.
const backupScript = ({ file, original, folder, copy, removed }) =>
  [
    stillHolds(file, original),
    `mkdir -p '${folder}'`,
    `cp -p '${file}' '${copy}'`,
    `cat > '${removed}'`,
  ].join(' && ');

// WHY: o conteúdo entra por um temporário copiado com `cp -p`, que mantém dono e
// modo, e só substitui o arquivo se chegou inteiro e se ninguém o gravou desde
// a leitura.
const swapScript = ({ file, original, content }) =>
  [
    `cp -p '${file}' '${file}.tmp'`,
    `cat > '${file}.tmp'`,
    `[ "$(wc -c < '${file}.tmp')" -eq ${Buffer.byteLength(content)} ]`,
    stillHolds(file, original),
    `mv '${file}.tmp' '${file}'`,
  ].join(' && ');

// WHY: `--no-deps` porque o `floci-bootstrap` depende do Floci saudável, e sem
// ele o compose o subiria antes da limpeza.
const oneOffShellArgs = (mount, command) => [
  'compose',
  'run',
  '--rm',
  '--no-deps',
  '-T',
  '--volume',
  mount,
  'floci-bootstrap',
  command,
];

export function dockerStore({
  run = dockerRunner(),
  dataDir = '/floci-data',
} = {}) {
  const file = `${dataDir}/${STORE_FILE}`;
  let cachedConfig;
  const config = () => {
    cachedConfig ??= JSON.parse(run(['compose', 'config', '--format', 'json']));
    return cachedConfig;
  };
  const volume = () => config().volumes[VOLUME_KEY].name;
  const volumeExists = () =>
    run(['volume', 'ls', '-q']).split('\n').includes(volume());
  const inVolume = (command, input) =>
    run(oneOffShellArgs(`${volume()}:${dataDir}`, command), { input });

  return {
    storageMode: () => config().services.floci.environment.FLOCI_STORAGE_MODE,
    isInUse: () =>
      run(['ps', '-q', '--filter', `volume=${volume()}`]).trim() !== '',
    read: () =>
      volumeExists()
        ? inVolume(`if [ -f '${file}' ]; then cat '${file}'; fi`) || null
        : null,
    replace({ original, content, stamp, record }) {
      const name = `backups/ec2-network-interfaces-${stamp}`;
      const copy = `${name}.json`;
      const removed = `${name}.removed.json`;
      inVolume(
        backupScript({
          file,
          original,
          folder: `${dataDir}/backups`,
          copy: `${dataDir}/${copy}`,
          removed: `${dataDir}/${removed}`,
        }),
        record,
      );
      inVolume(swapScript({ file, original, content }), content);
      return {
        copy: `${volume()}:${copy}`,
        record: `${volume()}:${removed}`,
      };
    },
  };
}

export function main({
  run,
  dataDir,
  env = process.env,
  log = console.log,
  warn = console.warn,
} = {}) {
  if (env.FLOCI_PRUNE_INTERFACES === 'false') {
    log(`${LOG_PREFIX} limpeza pulada por FLOCI_PRUNE_INTERFACES=false.`);
    return 'skipped';
  }
  return pruneTaskInterfaces({
    store: dockerStore({ run, dataDir }),
    log,
    warn,
  });
}

if (process.argv[1] === fileURLToPath(import.meta.url)) {
  main();
}
