# Pedido ao backend: achados do Sonar no PR #369, código de produção

Valem as `regras-comuns.md`, com a worktree `GH-353`. Corrija a causa de cada achado, sem marcar, suprimir nem mudar comportamento. O `S2259` (nulo) é o primeiro: diga se era defeito de verdade e, se era, o caso que o prova, para o teste nascer dele. O `S107` pede agrupar o que anda junto, no molde de outro recurso do repositório, e não esconder parâmetro.

No `S6213`, o nome novo diz o que o método faz; troque também as chamadas nos testes e nos dublês, e só o nome. Nos demais testes não toque: um qa trabalha neles ao mesmo tempo.

- `javabugs:S2259` `packages/task-persistence/src/main/java/dev/processplatform/task/persistence/DynamoFieldCheckReceipts.java:140`: Fix this access that will throw a NullPointerException when executed.
- `shell:S1192` `apps/backend/process/scripts/smoke-local.sh:437`: Define a constant instead of using the literal '.document.graph.nodes[] | select(.id == \"task-1\") | .data.label' 5 times.
- `java:S6213` `apps/backend/run/core/src/main/java/dev/processplatform/run/core/domain/port/out/MigrationReceipts.java:16`: Rename this method to not match a restricted identifier.
- `java:S6213` `apps/backend/run/core/src/testFixtures/java/dev/processplatform/run/core/application/service/InMemoryMigrationReceipts.java:24`: Rename this method to not match a restricted identifier.
- `java:S5411` `apps/backend/task/core/src/main/java/dev/processplatform/task/core/application/service/CheckTaskField.java:121`: Use a primitive boolean expression here.
- `java:S2094` `apps/backend/task/core/src/main/java/dev/processplatform/task/core/domain/port/out/FieldCheckReceipts.java:32`: Remove this empty class, write its code or make it an "interface".
- `java:S6213` `packages/run-persistence/src/main/java/dev/processplatform/run/persistence/DynamoMigrationReceipts.java:52`: Rename this method to not match a restricted identifier.
- `java:S6213` `apps/backend/process/src/main/java/dev/processplatform/process/adapters/in/rest/RequestRecording.java:20`: Rename this method to not match a restricted identifier.
- `java:S9358` `apps/backend/process/src/main/java/dev/processplatform/process/adapters/out/persistence/ReceiptItems.java:77`: Move the conditional expression inside this operation.
- `java:S6213` `apps/backend/process/core/src/testFixtures/java/dev/processplatform/process/core/application/service/InMemorySampleSets.java:110`: Rename this method to not match a restricted identifier.
- `java:S107` `apps/backend/process/src/main/java/dev/processplatform/process/adapters/in/rest/ProcessesResource.java:70`: Constructor has 8 parameters, which is greater than 7 authorized.
- `java:S1488` `apps/backend/process/src/main/java/dev/processplatform/process/adapters/out/persistence/DynamoDefinitions.java:259`: Immediately return this expression instead of assigning it to the temporary variable "actions".

Retorno: `../retornos/sonar-369-backend.md`, com arquivo, mudança e risco de cada um, e o que rodar.
