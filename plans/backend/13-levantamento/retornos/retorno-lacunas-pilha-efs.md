# Retorno: armazenamento da pilha local de observabilidade (EFS)

Situação: FINAL (25/12/2026)

O código, os testes do módulo e os documentos estão prontos. Nada foi aplicado no Floci, e o `validate-config` não rodou: os dois ficam com quem orquestra. Há uma decisão em aberto, a troca de tarefa (decisão 2).

Prefixos das citações: `M/` = `infra/terraform/modules/observability-stack/`; `E/` = `infra/terraform/envs/local/observability/`; `GUIA` = `docs/guides/observabilidade-local.md`; `ADR` = `docs/adr/0051-pilha-local-de-observabilidade.md`.

## O que já estava pronto, sem validação

Lido antes de qualquer edição (as linhas são as de agora):

- **Módulo**: o sistema de arquivos e um access point por componente (`M/main.tf:549` e `:556`), o volume em cada tarefa (`:602`), as montagens (`:113`) e o prazo de parada (`:145`, `:178` e `:215`).
- **Retenção**: `data_retention_days` (`M/variables.tf:190`, `E/variables.tf:30`), usada pelo Tempo (`M/config/tempo.yaml:30`) e pelo Loki (`M/config/loki.yaml:60`).
- **Guarda de disco**: `M/config/disk-guard.sh`, na tarefa do Collector (`M/main.tf:66`).
- **Testes**: `M/tests/observability_stack.tftest.hcl:450`, `:478`, `:501`, `:605` e `:634`.
- **Env**: `efs` nos `endpoints` (`E/providers.tf:14`).
- **Documentos**: ADR 0051, ADRs 0011 e 0014, README do módulo, o guia da pilha e a lacuna dos dados que somem já fora do guia de recurso novo.

## O que foi feito

1. **Teste do access point corrigido** (`M/tests/observability_stack.tftest.hcl:501`). Ele comparava ids desconhecidos no plano e reprovava. Agora cada recurso tem um id fixo e diferente, no padrão de `infra/terraform/modules/network/tests/network.tftest.hcl:48`, e a asserção confere também o sistema de arquivos e o trânsito cifrado.
2. **Teste da guarda de disco**, novo: `M/scripts/test-disk-guard.sh`, chamado em `E/scripts/validate-config.sh:67`. Confere que a guarda espera sem espaço, fica pronta com espaço e sai com 1 no limite.
3. **Cache do alvo `test`** (`E/project.json:23`): `config/*` no lugar de `config/*.yaml`, para cobrir os `.json`, os `.tftpl` e o `disk-guard.sh`.
4. **ADR 0052, linha 23**: o BFF também leva o `code` da recusa (`apps/backend/backoffice-bff/cmd/backoffice-bff/router.go:81`).
5. **`docs/guides/desempenho-e-recursos.md:153`**: os dois conjuntos de dimensões (`metrics.go:99` do BFF e do `activity-worker`; `packages/outbox/src/main/java/dev/processplatform/outbox/MetricLines.java:169`), os dashboards que leem as medidas no Loki e os alarmes da CloudWatch, que seguem no ADR 0011.
6. **O EFS real e o Prometheus**: escrito no README do módulo (`M/README.md:8`) e no ADR (linha 33).
7. **Troca de tarefa** documentada no ADR (linha 31), no README (`M/README.md:9`) e no guia (`GUIA:22`), com os comandos para mudar o prazo sem sobrepor tarefas.
8. **Três afirmações corrigidas**:
   - "tudo o que a pilha guarda entra pelo Collector" (`M/main.tf:59`, ADR, README e a mensagem de um teste): o Prometheus também coleta sozinho (`M/config/prometheus.yaml.tftpl:19`);
   - "nenhum comando do repositório" remove os volumes: o `infra-local:reset` remove (`infra/local/project.json:40`). O guia e o ADR agora dizem isso;
   - "se os logs não voltarem, recrie o Loki" com `--force-new-deployment`: o comando sobrepõe tarefas. O guia (`GUIA:150`) agora manda parar a tarefa e rodar o `apply`.
9. **Citações do guia de recurso novo**: duas deslocadas por estas edições foram corrigidas (`0051#L43` e `observabilidade-local#L110`). As 353 citações batem.

## Validação

| Checagem                                                       | Resultado                                            |
| -------------------------------------------------------------- | ---------------------------------------------------- |
| `terraform fmt -check -diff -recursive` (módulo e env)         | saída 0                                              |
| `terraform init -backend=false -lockfile=readonly`             | saída 0, lock sem alteração                          |
| `terraform validate` do módulo                                 | saída 0                                              |
| `terraform test`, 1ª rodada                                    | 21 aprovados, 1 reprovado, 3 não executados (item 1) |
| `terraform test`, depois de todas as edições em `.tf` e `.hcl` | **25 aprovados, 0 reprovados**                       |
| `bash -n` nos quatro scripts alterados                         | saída 0                                              |
| `shellcheck` nos dois scripts que alterei                      | sem achado                                           |
| `test-disk-guard.sh` com um `docker` de mentira                | aprovado; reprovou três cópias da guarda com defeito |
| `check-floci-only` e `check-legacy-name`                       | ok                                                   |

O `docker` de mentira roda o comando no `busybox` da máquina. Ele prova a lógica do teste e da guarda, e **não** a imagem do Grafana.

## Decisões

### 1. EFS sem mount target nem permissão de IAM

- **Opções**: a) sem mount target, com a nota de que uma conta real pediria um por subnet; ganha: só o que o Floci usa; perde: não serve a uma conta real; b) mount target por subnet e regra da porta 2049; ganha: mais perto da AWS; perde: recursos sem efeito no Floci e mudança no env `platform`, fora da lista de arquivos.
- **Escolhida**: a, que já estava no código. Perguntei ao `team-lead`; sem resposta.
- **Por quê**: o Floci só guarda o registro do EFS e monta um volume Docker (`docs/services/efs.md` e `docs/services/ecs.md` do Floci 2.7.0), e o escopo proíbe estrutura antecipada (`infra/terraform/AGENTS.md`).

### 2. Troca de tarefa: duas no mesmo volume (em aberto)

- **Questão**: o Floci parte a tarefa nova antes de parar a velha, mesmo com mínimo 0 e máximo 100 (`EcsService.java:6469-6496` da 2.7.0; `infra/terraform/README.md:109` já registra cerca de 4 s juntas). O Prometheus 3.14.0 trava o diretório de dados (`tsdb/db.go:1081`), então a tarefa nova sai com erro enquanto a velha vive.
- **Opções**:
  - a) trocar o serviço ECS inteiro quando a definição de um dos três muda; ganha: o `apply` fica seguro sozinho; perde: um padrão novo no repositório e o componente fora do ar na troca;
  - b) documentar e parar as tarefas antes; ganha: nenhum código novo; perde: depende de quem opera seguir o guia.
- **Escolhida**: b. Recomendei a **a** ao `team-lead`; sem resposta, não introduzi o padrão novo por conta própria.
- **Desenho da a, se aprovada**: `terraform_data` com `for_each = local.tasks` e o ARN da definição em `input` só para os três; `replace_triggered_by` em `aws_ecs_service.this` (`M/main.tf:671`); variável do módulo, desligada por padrão e ligada no env com `WORKAROUND(floci-2.7.0)`. O provider zera o serviço antes de apagá-lo, e o Floci só responde depois de os containers pararem (`EcsService.java:3611`).

### 3. Teste da guarda por script

- **Opções**: a) só o `terraform test`, que confere a definição da tarefa, e não o que o script faz; b) script no `validate-config`, como os outros três `test-*.sh`; perde: mais um container descartável na validação.
- **Escolhida**: b, pela regra "problema igual, solução igual".

### 4. O `df` de mentira é uma função do shell

- **Opções**: a) um `df` no `PATH` do container; b) uma função `df` antes do script.
- **Escolhida**: b. A primeira falhou: o `busybox` usou o `df` dele.

## O que não foi conferido

- **O caminho com access point no Floci**: a prova da #117 cobriu a persistência, e não a posse `0700` nem o EFS na tarefa do Prometheus. No primeiro `apply`, conferir se os três componentes ficam saudáveis e gravam.
- **Os comandos de "Mudar o prazo com a pilha no ar"** (`GUIA:22`): montados pela leitura do Floci, e não executados.
- **O Tempo e o Loki com duas tarefas no mesmo volume**: não sei se travam ou corrompem o dado.
- **O Loki voltar a gravar sozinho** depois do disco cheio: vem do código da 3.7.7 (`pkg/ingester/wal.go:193`), sem prova no ambiente. O guia diz "deve voltar".
- **A demora de até um minuto** que a guarda impõe ao agendador do Floci com o disco cheio: lida no código, não medida.

## Fica com quem orquestra

1. `pnpm format:check` (não rodei o Biome).
2. `pnpm nx run infra-local-observability:validate-config`, que roda o teste da guarda na imagem real.
3. `apply` e `smoke` na conferência final. Se a pilha antiga estiver no ar, os três serviços passam a usar volumes novos e vazios. O Floci vai baixar `busybox:stable`, que não está na máquina, para dar dono aos volumes.
4. A resposta da decisão 2.

Há três volumes órfãos da prova da #117 na máquina. Não mexi neles.

## Bloqueios

Nenhum. Não entrou dependência, provider nem ferramenta nova.

## Desvios do pedido

- Usei `cd` para a raiz da worktree, para o checkout principal (só leitura de issue) e para o scratchpad.
- Baixei, só para leitura, fontes públicas do Floci, do provider AWS, do Prometheus e do Loki, e li as issues #117 e #141.
- Rodei checagens leves fora da lista: `shellcheck`, os dois `node tools/ai/check-*` e o teste da guarda com o `docker` de mentira. Nenhum container subiu.

## Arquivos alterados

Por mim, nesta rodada:

- `M/`: `main.tf` (só comentário), `README.md`, `tests/observability_stack.tftest.hcl` e `scripts/test-disk-guard.sh` (novo);
- `E/`: `project.json` e `scripts/validate-config.sh`;
- `docs/adr/0051-pilha-local-de-observabilidade.md` e `docs/adr/0052-traces-http-com-opentelemetry-nos-servicos.md`;
- `docs/guides/`: `observabilidade-local.md`, `observabilidade-de-recurso-novo.md` e `desempenho-e-recursos.md`;
- este retorno.

Os demais arquivos alterados da pilha e os ADRs 0011 e 0014 já estavam assim quando comecei. `M/scripts/test-disk-guard.sh`, `M/config/disk-guard.sh`, os dois arquivos de alerta e os seis dashboards novos de `M/config/` ainda não estão no git: precisam de `git add`.
