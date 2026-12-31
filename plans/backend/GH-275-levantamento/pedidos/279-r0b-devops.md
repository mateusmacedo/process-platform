# R0b (#279, devops): o motor de expressão no `assistance`

Leia `../desenho-regras-e-teste.md` (seções 2.5 e 8) e `regras-comuns.md`. A worktree é a GH-279.

**Arquivos**: `apps/backend/assistance/build.gradle`, `apps/backend/assistance/consumer/build.gradle`. Os locks e o `gradle/verification-metadata.xml` são regenerados por quem orquestra: não os edite nem rode o Gradle.

**Fazer**: a dependência de projeto da lib `process-cel` nas duas aplicações, do modo que o `process` e o `run` a declaram, e nada no `core`. Confira se o build nativo, os índices do Quarkus e a configuração de reflexão dos vizinhos pedem alguma linha a mais (`application.properties`, `reflection-config`); se pedirem, escreva no retorno, sem editar.

**Retorno**: `../retornos/devops-279b.md`, com a comparação com os vizinhos (arquivo:linha), os comandos exatos dos locks que quem orquestra deve rodar, e cada decisão com opções.
