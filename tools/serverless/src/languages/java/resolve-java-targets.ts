import type { TargetConfiguration } from '@nx/devkit';

import { pickDefaultConfiguration } from '../../core/stage-configurations.js';
import {
  commonServerlessTargets,
  createTargetFactory,
  DEPLOY_CONFIGURATIONS,
} from '../../core/target-builders.js';
import type { ServerlessManifest, TargetContext } from '../../core/types.js';
import { QUARKUS_NATIVE_FLAGS } from '../../shared/constants.js';

const GRADLE_INPUTS = [
  '{projectRoot}/**/build.gradle.kts',
  '{projectRoot}/**/build.gradle',
  '{projectRoot}/gradle.properties',
  '{workspaceRoot}/settings.gradle.kts',
  '{workspaceRoot}/settings.gradle',
  '{workspaceRoot}/build.gradle.kts',
  '{workspaceRoot}/build.gradle',
  '{workspaceRoot}/gradle.properties',
  '{workspaceRoot}/gradle/**/*',
  { runtime: 'java -version 2>&1' },
];

// WHY: `^production` cobre os projetos Gradle aninhados (por exemplo o core),
// que o Nx atribui a outro projeto e o @nx/gradle liga como dependência; sem
// ele, mudar o core deixaria o zip em cache velho.
const BUILD_INPUTS = [
  '{projectRoot}/src/main/**/*',
  '^production',
  ...GRADLE_INPUTS,
];

// WHY: `quarkusBuild` gera o build/function.zip sem passar pelo `check`
// (testes e spotless), que têm targets próprios inferidos pelo @nx/gradle.
const quarkusBuildCommand = (gradleCommand: string, project: string): string =>
  `${gradleCommand} ${project}:quarkusBuild --console=plain`;

// WHY: no Floci vale o build JVM, rápido para o ciclo de dev; os stages da AWS
// recebem o nativo. Como no Go, o build tem a mesma defaultConfiguration do
// deploy, porque o Nx só repassa às dependências a configuration digitada.
function javaBuildConfigurations(
  jvmBuild: string,
  nativeBuild: string,
): Record<string, { command: string }> {
  return Object.fromEntries(
    DEPLOY_CONFIGURATIONS.map((name) => [
      name,
      { command: name === 'floci' ? jvmBuild : nativeBuild },
    ]),
  );
}

export function gradleProjectPath(
  projectRoot: string,
  declared: string | undefined,
): string {
  if (declared) {
    return declared.startsWith(':') ? declared : `:${declared}`;
  }
  return `:${projectRoot.split('/').filter(Boolean).join(':')}`;
}

// WHY: sem target `test` aqui: o @nx/gradle já infere `test` na mesma raiz e o
// plugin, registrado depois, sobrescreveria o dele.
export function resolveJavaTargets(
  ctx: TargetContext,
  manifest: Pick<ServerlessManifest, 'gradleProject'>,
): Record<string, TargetConfiguration> {
  const factory = createTargetFactory(ctx, 'java');
  const { buildTargetName, gradleCommand } = ctx.options;
  const project = gradleProjectPath(ctx.projectRoot, manifest.gradleProject);

  const jvmBuild = quarkusBuildCommand(gradleCommand, project);
  const nativeBuild = `${jvmBuild} ${QUARKUS_NATIVE_FLAGS}`;
  const defaultConfiguration = pickDefaultConfiguration(
    DEPLOY_CONFIGURATIONS,
    ctx.options.defaultConfiguration,
  );

  const buildConfigurations = javaBuildConfigurations(jvmBuild, nativeBuild);

  return {
    [buildTargetName]: factory.withMetadata(
      {
        command: jvmBuild,
        configurations: buildConfigurations,
        ...(defaultConfiguration ? { defaultConfiguration } : {}),
        cache: true,
        inputs: [...BUILD_INPUTS, ...factory.pluginInputs],
        outputs: ['{projectRoot}/build'],
      },
      'Compila pelo Gradle: JVM no Floci, nativo nos stages da AWS',
    ),
    ...commonServerlessTargets(factory, ctx),
  };
}
