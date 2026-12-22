# GH-95: relatório de decisões

Relatório da issue [#95](https://github.com/mateusmacedo/process-platform/issues/95), "Subir o heap do daemon do Gradle no CI para o lote com todos os projetos Java", no formato do [relatório da entrega 01](./01-relatorio-de-decisoes.md). O plano é o [GH-95-heap-do-gradle-no-ci.md](./GH-95-heap-do-gradle-no-ci.md).

## Decididas pelo mantenedor

| Data e hora      | Questão     | Escolha                                                                                                                    |
| ---------------- | ----------- | -------------------------------------------------------------------------------------------------------------------------- |
| 21/12/2026 11:54 | Como seguir | Seguir até todas as issues entrarem na `main`, pelos caminhos recomendados, registrando tudo como manda a regra do projeto |

## Escolhidas pelo caminho recomendado

### Onde subir o heap (21/12/2026, 18:23)

- **Questão**: o daemon do Gradle do CI ficou sem memória no PR #94, com o teto de 1,5 GiB do `gradle.properties`.
- **Opções**: 1) só no CI, pelo `~/.gradle/gradle.properties` que a action `setup` escreve; ganha: o runner de 16 GB comporta o lote inteiro, e a máquina de desenvolvimento segue com 1,5 GiB, como o heap do Node, que só existe nos workflows; 2) no `gradle.properties` do repositório; perde: a máquina de desenvolvimento divide a RAM com o Floci e o editor; 3) repetir o job; perde: a falta de memória volta com o mesmo lote.
- **Escolhida**: 1, numa issue própria, mesclada antes da #92.
- **Por quê**: O runner de 16 GB comporta o lote inteiro e a máquina de desenvolvimento segue com 1,5 GiB, enquanto subir o `gradle.properties` do repositório faria a máquina dividir a RAM com o Floci e o editor, e repetir o job traria de volta a falta de memória.
- **Fonte**: o log do job `Checks` (execução 50899477764), o guia do Gradle (precedência das propriedades, pelo Context7) e o `docs/guides/desempenho-e-recursos.md`.

### O valor do heap (21/12/2026, 18:30)

- **Questão**: quanto heap dar ao daemon no runner.
- **Opções**: 1) 3 GiB; ganha: o dobro do teto que estourou, e sobra RAM no runner de 16 GB para os workers dos testes (2) e para o Node do lint e do typecheck (3 GiB cada, em até 3 tarefas); 2) 4 GiB ou mais; perde: aperta o Node e os workers quando as três tarefas do Nx rodam juntas.
- **Escolhida**: 1.
- **Por quê**: 3 GiB é o dobro do teto que estourou e deixa RAM no runner para os workers dos testes e para o Node, o que 4 GiB ou mais apertaria quando as três tarefas do Nx rodam juntas.
- **Fonte**: `org.gradle.workers.max=2` no `gradle.properties`, `--parallel=3` no `ci.yml` e o `NODE_OPTIONS` de 3072 MB do guia.

### Como validar (21/12/2026, 18:30)

- **Questão**: a mudança só tem efeito no runner, e nenhum projeto Nx muda.
- **Opções**: 1) o `bash tools/lint-actions.sh` na máquina e o `Checks` do PR #94 depois do merge e do rebase; ganha: a prova é o próprio lote que falhou; 2) forçar um lote grande neste PR; perde: precisaria de mudança artificial nos projetos Java.
- **Escolhida**: 1. A análise do Sonar fica sem escopo (nenhum arquivo do delta nas pastas do `sonar.sources`).
- **Por quê**: A prova é o próprio lote que falhou, enquanto forçar um lote grande neste PR pediria mudança artificial nos projetos Java.
- **Fonte**: a rule `local-ci-first`.

### Pós-merge (21/12/2026, 18:32)

- O PR #96 entrou na `main` por rebase às 18:32 (`468c3c8ad`), com os 12 checks verdes, e a #95 fechou com o `Target date` de 21/12/2026. Na rodada seguinte do PR #94, o `Checks` passou do heap.
- Divergência da rule `local-ci-first`: o `gh pr ready 96` saiu com uma execução do `PR rules` do rascunho ainda em andamento; as execuções do `ready_for_review` (CI, SonarQube, PR rules e actionlint) rodaram sem cancelamento.
- A worktree foi para a lixeira, e a branch local foi apagada.
