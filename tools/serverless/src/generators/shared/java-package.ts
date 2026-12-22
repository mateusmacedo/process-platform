const BASE_PACKAGE = /^[a-z][a-z0-9]*(\.[a-z][a-z0-9]*)*$/;
const LIB_NAME_SEGMENT = /^[a-z][a-z0-9]*$/;

// WHY: o nome do serviço vira um segmento de pacote; uma palavra reservada do
// Java ali gera código que não compila.
const RESERVED_WORDS: ReadonlySet<string> = new Set([
  'abstract',
  'assert',
  'boolean',
  'break',
  'byte',
  'case',
  'catch',
  'char',
  'class',
  'const',
  'continue',
  'default',
  'do',
  'double',
  'else',
  'enum',
  'extends',
  'false',
  'final',
  'finally',
  'float',
  'for',
  'goto',
  'if',
  'implements',
  'import',
  'instanceof',
  'int',
  'interface',
  'long',
  'native',
  'new',
  'null',
  'package',
  'private',
  'protected',
  'public',
  'return',
  'short',
  'static',
  'strictfp',
  'super',
  'switch',
  'synchronized',
  'this',
  'throw',
  'throws',
  'transient',
  'true',
  'try',
  'void',
  'volatile',
  'while',
]);

export interface JavaPackageInput {
  readonly serviceName: string;
  readonly basePackage: string;
}

/** O pacote da aplicação (`dev.processplatform.orders`) e o mesmo pacote como caminho de pasta (`dev/processplatform/orders`). */
export interface JavaPackage {
  readonly name: string;
  readonly path: string;
}

export interface LibJavaPackageInput {
  readonly libName: string;
  readonly basePackage: string;
}

interface PackageSegmentsInput {
  readonly basePackage: string;
  readonly nameSegments: readonly string[];
}

function packageFromSegments({
  basePackage,
  nameSegments,
}: PackageSegmentsInput): JavaPackage {
  if (!BASE_PACKAGE.test(basePackage)) {
    throw new Error(
      `Pacote base "${basePackage}" inválido. Use segmentos em minúsculas separados por ponto, como dev.processplatform.`,
    );
  }
  const segments = [...basePackage.split('.'), ...nameSegments];
  for (const candidate of segments) {
    if (RESERVED_WORDS.has(candidate)) {
      throw new Error(
        `"${candidate}" é palavra reservada do Java e não pode ser segmento de pacote. Escolha outro nome.`,
      );
    }
  }
  return { name: segments.join('.'), path: segments.join('/') };
}

export function resolveJavaPackage({
  serviceName,
  basePackage,
}: JavaPackageInput): JavaPackage {
  const segment = serviceName.replaceAll('-', '');
  return packageFromSegments({ basePackage, nameSegments: [segment] });
}

/** O pacote de uma lib: cada palavra do nome vira um segmento (`rest-errors` em `dev.processplatform.rest.errors`). */
export function resolveLibJavaPackage({
  libName,
  basePackage,
}: LibJavaPackageInput): JavaPackage {
  const nameSegments = libName.split('-');
  for (const segment of nameSegments) {
    if (!LIB_NAME_SEGMENT.test(segment)) {
      throw new Error(
        `Nome de lib inválido "${libName}". Use kebab-case com cada palavra começando por letra minúscula, como rest-errors.`,
      );
    }
  }
  return packageFromSegments({ basePackage, nameSegments });
}
