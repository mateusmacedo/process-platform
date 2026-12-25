# Pedido ao agente `lacunas-pilha-efs`

Descrição: terminar o armazenamento da pilha local de observabilidade (a parte que ficou pela metade da lacuna 17), dentro da issue #182.

Aberto em: 25/12/2026 15:28, na worktree `.claude/worktrees/GH-182`.

Projeto process-platform. Você trabalha SÓ na worktree `.claude/worktrees/GH-182` do checkout principal (branch `feat/GH-182-bpmn-messages`). Outro agente desta sessão escreve em `apps/backend/run`, `packages/run-persistence` e `packages/contracts`: não toque, não formate e não desfaça nada fora da sua lista.

## O que aconteceu antes

Um agente anterior fechou os painéis, os alertas e a retenção da pilha (retorno em `plans/backend/13-levantamento/retornos/retorno-lacunas-pilha-go.md`) e foi parado no meio da parte do armazenamento. O retorno dele descreve o estado ANTES do EFS. O que ele escreveu do EFS só está nos arquivos, sem commit e sem validação nenhuma.

**Comece por aqui**: leia o `git diff` e os arquivos novos de `infra/terraform/modules/observability-stack/` e de `infra/terraform/envs/local/observability/`, em especial `main.tf`, `variables.tf`, `config/tempo.yaml`, `config/loki.yaml`, `config/disk-guard.sh`, `tests/observability_stack.tftest.hcl` e `providers.tf`. Escreva no começo do seu retorno, antes de editar, a lista do que já está pronto e do que falta.

## A decisão, já tomada (relatório de decisões, entrada "Retomada (25/12 14:57)")

- EFS com um access point por componente, para os TRÊS: Tempo, Loki e Prometheus. O dado sobrevive à tarefa recriada.
- A retenção continua por variável do módulo (`data_retention_days`, 7 dias por padrão, de 1 a 30).
- A guarda de disco, que hoje protege a máquina do Loki cheio, passa a cobrir os três.
- O ADR 0051 é revisado NO LUGAR: a decisão dos dados efêmeros e a alternativa descartada, com o custo do volume órfão escrito (o Floci não apaga o volume Docker quando o EFS é destruído).
- O guia `docs/guides/observabilidade-local.md` ganha o comando para LISTAR os volumes órfãos. NENHUM script apaga volume, nem o sugere como passo automático.
- A linha de `endpoints` do EFS em `infra/terraform/envs/local/observability/providers.tf` está autorizada: sem ela, o provider chamaria a AWS real.
- O Prometheus não aceita EFS real, só o do Floci, que é volume local: isso fica escrito no ADR e no README do módulo.

## Entregue

1. O módulo completo, com os três componentes no EFS, a rede e as permissões que ele pede no padrão do módulo, e o env ajustado.
2. A guarda de disco dos três, com o teste no padrão do que existe.
3. Os testes do módulo (`tests/observability_stack.tftest.hcl`) cobrindo os access points, as montagens de cada tarefa, a retenção e a guarda.
4. A documentação no lugar: ADR 0051; ADRs 0011 e 0014 só onde afirmarem o que você muda; README do módulo; `docs/guides/observabilidade-local.md`; e, em `docs/guides/observabilidade-de-recurso-novo.md`, a lacuna "Os dados da pilha local somem com a tarefa" SAI da seção "Lacunas da base" sem renumerar as outras, com as citações `arquivo:linha` que você deslocar corrigidas.
5. Os dois achados que o agente anterior deixou "fora da lista", agora seus: `docs/adr/0052-traces-http-com-opentelemetry-nos-servicos.md` (perto da linha 23: o BFF também leva o `code` da recusa) e `docs/guides/desempenho-e-recursos.md` (perto da linha 153: cita só a dimensão `Service` e diz que os painéis esperam o ADR 0011).
6. O achado do cache: `infra/terraform/envs/local/observability/project.json` (perto da linha 23) lista só `config/*.yaml` nas entradas do alvo `test`, e mudar um painel em JSON ou um modelo devolve o resultado antigo. Acrescente os padrões que faltam.

## Validação

Você pode rodar, uma por vez e com a carga de 1 minuto abaixo de 8 (`cut -d' ' -f1 /proc/loadavg`), sempre pelo wrapper:

- `~/.claude/bin/heavy-run 'terraform fmt -check -diff -recursive infra/terraform/modules/observability-stack infra/terraform/envs/local/observability'`;
- `~/.claude/bin/heavy-run 'terraform -chdir=infra/terraform/modules/observability-stack init -backend=false -input=false'`, `... validate` e `... test`, com `TF_DATA_DIR` conforme `infra/terraform/AGENTS.md`. O `terraform test` do módulo usa provider simulado: confira isso no próprio arquivo de teste ANTES de rodar, e não rode nada que chame a AWS ou o Floci;
- `bash -n` nos scripts alterados.

NÃO rode nx, pnpm, gradle, `apply`, `plan` contra o Floci, `docker` que suba ou apague algo, nem o `validate-config` (quem orquestra roda).

## Regras (definições do mantenedor)

- Nada deduzido, suposto ou pressuposto: leia o código, as instruções (`AGENTS.md` da raiz, `infra/terraform/AGENTS.md`, `infra/local/AGENTS.md`, `.agents/rules/observability-delivery.md`, `.agents/rules/floci-only.md`) e a documentação antes de escrever; cada afirmação do retorno sobre o código leva arquivo e linha; o que não der para conferir, diga como "não conferido".
- Problema igual, solução igual: procure antes como o repositório já usa EFS (`grep -rn 'aws_efs' infra/`) e a prova da issue #117 citada no retorno anterior.
- Arquivos que você pode alterar: os dois diretórios do Terraform acima, os documentos citados em "Entregue" e o seu retorno. NADA em `apps/`, em `packages/`, em `plans/` (fora o seu retorno) nem no resto de `infra/`.
- Dependência, provider ou ferramenta nova não entra: descreva como bloqueio, com a evidência.
- NÃO faça commit, push nem PR; não crie nem edite issue. NÃO abra subagentes. NÃO chame nenhuma ferramenta `mcp__serena__*`.
- Código e nomes em inglês; comentários e documentação em PT-BR com acentuação correta; comentário só do porquê, acima da declaração; nenhuma menção a IA, assistente, agente ou ferramenta de geração em arquivo do repositório; nenhum caminho da máquina.
- Nunca apague com rm: use `trash`. Não use `cd` para subpastas. Nada grande em `/tmp`. Antes de sobrescrever arquivo que ainda não está no git, copie-o para `/tmp/claude-backups/<data_hora>/`.
- A saída do terminal e a leitura de arquivo são cortadas acima de uns 4 KB: grave em arquivo e leia por faixas.
- Espere tarefas dentro do seu turno, por comando bloqueante com tempo limite; encerre o turno só com o retorno final gravado.

## Retorno

Grave em `plans/backend/13-levantamento/retornos/retorno-lacunas-pilha-efs.md`, com a linha "Situação: PARCIAL" ou "Situação: FINAL" no começo, atualizado a cada item. Traz: o que estava pronto e o que faltava; o que foi feito, com arquivo e linha; cada teste e a saída da validação que rodou; cada decisão (opções, escolhida, porquê, fonte); o que não foi conferido; os bloqueios; e os arquivos alterados. Devolva um resumo de até 30 linhas com o caminho do retorno.
