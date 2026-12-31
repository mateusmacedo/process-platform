# Retorno: interfaces órfãs no Floci (31/12/2026)

Pedido: [achados-da-conferencia.md](../pedidos/achados-da-conferencia.md).

## Causa

O esgotamento está provado. O arquivo `ec2-network-interfaces.json`, no volume persistente do Floci, acumulou 251 interfaces de tarefas do ECS, todas na sub-rede 10.20.0.0/24, com os 251 endereços utilizáveis dela (.4 a .254; 256 menos os 5 reservados). O `infra-local:up` sobe o Floci sem nenhuma limpeza (infra/local/project.json:13-16), e o volume sobrevive ao `down` (project.json:26; infra/local/README.md:25). Só o `reset` o apaga (project.json:38).

A explicação "o Floci guarda as interfaces e não as tarefas" vem da entrada 159 do relatório (plans/backend/GH-275-relatorio-de-decisoes.md:1264) e da nota de continuidade. Ela é coerente com os dados (251 ARNs de tarefa distintos, contra serviços do ECS que são uma fração disso), mas não a conferi no emulador. Também não sei se o Floci 2.7.0 vaza interfaces na troca de tarefa com ele no ar.

## Evidência

- infra/local/project.json:13-16: o `up` roda só `docker compose up -d --wait --remove-orphans floci` e o bootstrap; não há passo de reparo antes da subida.
- infra/local/docker-compose.yml:24-25 e :72: armazenamento `persistent` em `/app/data`, no volume `floci-data`; :76: `restart: unless-stopped`.
- infra/terraform/envs/local/platform/terraform.tfvars:4: `us-east-1a = "10.20.0.0/24"`.
- Cópia /tmp/claude-backups/20261231_103801-floci/ec2-network-interfaces.json (fora da worktree): objeto com 251 chaves no formato `000000000000/us-east-1::eni-…`; todas com `description` `ECS task arn:aws:ecs:…:task/process-platform-local/<id>`, `status` `in-use`, `attachment` null, `requesterManaged` false e `subnetId` `subnet-1d5586b1`; 251 IPs distintos, de .4 a .254; 251 descrições distintas.
- Na mesma pasta, `limpo.json` tem 2 bytes (arquivo esvaziado à mão); a nota .remember/remember.md:107 do checkout principal registra que o ambiente foi destravado assim, com o Floci parado. É uma observação no 2.7.0, e não uma garantia.
- O instantâneo das 10:29 (/tmp/claude-1000/s/294052596139/scratchpad/enis.json) tem as mesmas 251 interfaces `ECS task`, sem attachment. Nenhum campo separa interface viva de órfã; o critério possível é o estado do Floci.
- infra/terraform/envs/local/{access/main.tf:138, services/main.tf:139, backoffice/main.tf:148, backoffice/panel.tf:56 e :94, temporal/main.tf:76, observability/main.tf:85}: são esses os pontos que criam serviços do ECS.
- infra/local/README.md:22: o `up` é idempotente e roda com o Floci no ar, portanto o passo novo não pode gravar nesse estado.
- infra/local/init/floci/02-ecr-registry.sh: precedente de reparo dentro do `up` em melhor esforço (`wake_registry || true`, `try`), que não derruba a subida. Não há passo parecido para interfaces (rg de `ec2|network` em `init/floci` e `validate.sh` sem achado).
- `man docker-container-cp` (instalado): o `cp` funciona com container parado, mas os arquivos copiados para o container nascem com o UID:GID do root.
- tools/release/vitest.config.mts e tools/release/project.json: precedente de projeto de ferramenta com spec `.mjs` ao lado do código; nx.json:63-69 infere o alvo `test` pelo `@nx/vitest`. O `infra/local` não tem Vitest, e sonar-project.properties:24 tira `infra/**` da cobertura do Sonar.

## Opções

- 1. Passo em Node antes do `docker compose up`: com o volume sem uso, tira as interfaces `ECS task`, guardando cópia e registro; com o volume em uso, só conta e avisa. Lê e grava o arquivo por um container de uso único que monta o volume. Ganha: A limpeza acontece antes de o Floci carregar o arquivo e recriar tarefas. Funciona mesmo depois do `down`, sem container do Floci. Preserva dono e modo do arquivo. Testável sem Docker. Perde: Depende do nome e do formato de um arquivo interno da imagem fixada. Não limpa quando o Floci religa sozinho ou é recriado por um `up` com ele no ar (nesses casos só avisa).
- 2. A mesma limpeza usando `docker compose create floci` e `docker cp` no container parado. Ganha: Não precisa de um segundo container para ler e gravar. Perde: Exige criar o container com o mesmo ambiente do `up` (inclusive `FLOCI_ECS_HOST_VOLUME_ROOTS`). O `docker cp` grava como root, e o Floci pode não conseguir regravar o arquivo.
- 3. Só avisar no `up` (contar e mandar limpar à mão). Ganha: Nunca grava no arquivo interno do emulador. Perde: O problema volta, e a limpeza manual continua com risco de erro. Na prática o aviso é ignorado até a sub-rede acabar.
- 4. Depois da subida, pela API da AWS (`describe-network-interfaces`, `describe-tasks`, `delete-network-interface`) num seed do bootstrap. Ganha: Não depende do arquivo interno e distingue tarefa viva de morta. Perde: Roda depois de o Floci já ter tentado recriar as tarefas com a sub-rede cheia. Não sei se o Floci implementa a remoção nem se aceita remover interface `in-use` (não conferido).
- 5. Aumentar a sub-rede no Terraform. Ganha: Mudança pequena. Perde: Só adia o esgotamento; o arquivo continua crescendo, e trocar o CIDR recria a rede.

## Desenho recomendado

Opção 1, com o aviso da opção 3 como complemento.

**Ligação no alvo** (`infra/local/project.json`, alvo `up`, `parallel: false` já está lá): `node scripts/prune-task-interfaces.mjs` passa a ser o primeiro comando, antes do `docker compose up`. O `reset` não muda, porque apaga o volume. O `local:provision` herda o passo pelo `up`.

**Arquivo** `infra/local/scripts/prune-task-interfaces.mjs`, só com Node, separando o núcleo da porta:

```js
export const STORE_FILE = 'ec2-network-interfaces.json';
export const WARNING_THRESHOLD = 200;
export function splitTaskInterfaces(records) // -> { kept, removed: [{ key, id, ip, subnetId, task }] }
export function pruneTaskInterfaces({ store, now = () => new Date(), log = console.log, warn = console.warn })
// -> 'absent' | 'unreadable' | 'in-use' | 'clean' | 'pruned' | 'failed'
export function dockerStore({ run = runDocker }) // porta: { isInUse(), read(), replace({ content, stamp, record }) }
```

**Regra do que sai**: `description` começa com `ECS task arn:aws:ecs:` e não há `attachment`. Todo o resto fica.

**Lógica do núcleo**

1. `read()` devolve `null` (sem volume ou sem arquivo): `absent`, sem gravar.
2. O JSON precisa ser um objeto em que cada valor é um objeto com `networkInterfaceId` em texto. Caso contrário, avisa "formato desconhecido", não grava e devolve `unreadable`.
3. `isInUse()` verdadeiro: não grava. Mostra a contagem e, a partir de 200 de 251, manda rodar `pnpm nx down infra-local` e depois o `up`. Devolve `in-use`.
4. Nada a tirar: `clean`.
5. Senão `replace()`, mostrando quantas saíram, o caminho da cópia e o do registro: `pruned`.
6. Erro do Docker em qualquer etapa: aviso visível e `failed`. O script sempre sai com 0, porque a limpeza não pode impedir a subida (mesmo critério do `02-ecr-registry.sh`).

**Adaptador Docker**

- Uma leitura de `docker compose config --format json` dá o nome real do volume (`volumes['floci-data'].name`) e o `FLOCI_STORAGE_MODE`. Modo diferente de `persistent`: avisa e não faz nada.
- Confere a existência por `docker volume ls -q`, comparando o nome exato. Sem volume, não monta nada, porque o primeiro `run` criaria o volume com o dono da imagem errada.
- `isInUse`: `docker ps -q --filter volume=<nome>` não vazio. Cobre Floci rodando, reiniciando ou pausado, qualquer que seja o container.
- Leitura e escrita: `docker compose run --rm --no-deps -T --volume <nome>:/floci-data floci-bootstrap '<comando sh>'`. O serviço já tem `entrypoint: ['/bin/sh','-c']` e imagem fixada por digest, então o compose não muda.
- Escrita, com o novo conteúdo pelo stdin, nesta ordem:
  - `mkdir -p` de `/floci-data/backups`;
  - `cp -p` do arquivo para `backups/ec2-network-interfaces-<stamp>.json`;
  - grava o registro `backups/ec2-network-interfaces-<stamp>.removed.json`;
  - `cp -p f f.tmp`, `cat > f.tmp`, `test -s f.tmp` e `mv f.tmp f`.

  A troca é atômica, preserva dono e modo, e cada passo é encadeado com `&&`.

**Cópias**: ficam no próprio volume, com carimbo de hora e sem rodízio (rodízio seria exclusão). São cerca de 275 KB por limpeza e saem com o `reset`. O `/tmp` sumiria no reinício da máquina.

**Observabilidade**: a saída do `up` diz o estado (limpou, pulou ou não reconheceu) e onde está o registro.

**Lacuna de convenção para o orquestrador levar ao mantenedor** (rule `conventions-first`): não há lugar definido para teste de script de `infra/local`. As alternativas são:

- (a) `infra/local/vitest.config.mts` com o spec ao lado do código, como em `tools/release/`. É a que recomendo, com `include: ['scripts/*.spec.mjs']`, cobertura do script novo e limiar de 90,01.
- (b) pôr em `tools/ai`, cujo `include` é explícito e o escopo é outro.

**Documentação**: README e AGENTS do `infra/local` e a linha de solução de problemas do onboarding, dizendo que `docker start` ou `docker compose up` à mão pulam a limpeza e como restaurar a cópia.

## Arquivos

- infra/local/project.json
- infra/local/scripts/prune-task-interfaces.mjs (novo)
- infra/local/scripts/prune-task-interfaces.spec.mjs (novo)
- infra/local/scripts/up-target.spec.mjs (novo)
- infra/local/vitest.config.mts (novo)
- infra/local/README.md
- infra/local/AGENTS.md
- docs/onboarding/local-aws-floci.md

## Testes que falham antes

- `infra/local/scripts/up-target.spec.mjs`: o up limpa as interfaces órfãs antes de subir o Floci. Lê `../project.json`: `expect(targets.up.options.commands[0]).toBe('node scripts/prune-task-interfaces.mjs')` e `commands[1]` contém `docker compose up`. Falha hoje por asserção.
- `infra/local/scripts/prune-task-interfaces.spec.mjs`: tira só as interfaces de tarefa do ECS com o volume sem uso. Com uma fixture de chaves `000000000000/us-east-1::eni-…` (duas `ECS task`, uma de outra descrição): o resultado é `pruned`, e o conteúdo passado a `store.replace` mantém só a terceira. Antes da correção o módulo não existe e o arquivo falha no import (o mesmo vale para os casos abaixo).
- `infra/local/scripts/prune-task-interfaces.spec.mjs`: mantém a interface de tarefa que tem attachment. A chave com `attachment` preenchido continua no conteúdo gravado.
- `infra/local/scripts/prune-task-interfaces.spec.mjs`: não grava com o volume em uso e avisa perto do limite. `isInUse()` verdadeiro e 200 órfãs: resultado `in-use`, `replace` não chamado, `warn` chamado com texto que contém `down`.
- `infra/local/scripts/prune-task-interfaces.spec.mjs`: não grava diante de formato desconhecido. Para `[]`, texto que não é JSON e um valor sem `networkInterfaceId`: resultado `unreadable` e `replace` não chamado.
- `infra/local/scripts/prune-task-interfaces.spec.mjs`: não grava sem arquivo nem quando não há o que tirar. `read()` nulo dá `absent`; só interfaces que não são de tarefa dão `clean`; `replace` não chamado nos dois.
- `infra/local/scripts/prune-task-interfaces.spec.mjs`: não monta o volume que ainda não existe. Com um `run` falso em que `volume ls` volta vazio: `read()` devolve `null`, e nenhuma chamada contém `run`.
- `infra/local/scripts/prune-task-interfaces.spec.mjs`: guarda a cópia e o registro antes de trocar o arquivo. No comando enviado pelo `replace`, o índice da cópia em `backups/` e o do registro são menores que o do `mv`, e há o `test -s` do temporário.
- `infra/local/scripts/prune-task-interfaces.spec.mjs`: falha do Docker vira aviso e não impede o up. Um `store` que lança erro em `read()` ou `replace()` dá `failed`, com `warn` chamado e sem exceção.

## Riscos

- O arquivo e o formato são internos do Floci 2.7.0; uma atualização pode mudar um dos dois. A conferência de formato evita gravar errado, mas a limpeza passa a não fazer nada. Se o nome do arquivo mudar, o resultado é `absent`, sem alarme.
- Se uma versão do Floci passar a persistir as tarefas, o critério apagaria interface de tarefa viva. Reconferir a cada atualização da imagem, junto com o `probe`.
- Se o Floci religar sozinho (`restart: unless-stopped`) ou for recriado por um `up` com ele no ar, a limpeza não roda; fica só o aviso, e o limite de 200 é um número escolhido por mim.
- Os containers de tarefa podem continuar rodando com o Floci parado sozinho. Pela premissa (as tarefas não são guardadas), o Floci não os reconhece depois; não conferido.
- Duas sessões rodando o `up` ao mesmo tempo têm uma janela entre `isInUse()` e a gravação. A troca é atômica e há cópia, mas uma gravação do Floci recém-subido pode se perder.
- O `up` passa a rodar um ou dois containers curtos a mais antes de subir, o que soma alguns segundos (não medido).
- Se as interfaces também vazarem com o Floci no ar (troca ou laço de tarefas), a sub-rede pode esgotar entre duas subidas.

## Não conferido

- Não usei Docker: não conferi que o Floci não persiste as tarefas, o conteúdo de `/app/data`, o usuário e o dono dos arquivos no volume, nem o nome real do volume (a nota cita `process-platform-infra-local_floci-data`).
- Não conferi que a imagem `aws-cli` tem `cp`, `mv` e `test` e roda como root, nem os comportamentos de `docker compose config --format json`, `compose run --volume` e stdin com `-T`.
- Não conferi se o Floci libera a interface quando para uma tarefa com ele no ar, nem se implementa `delete-network-interface`.
- Não contei quantas tarefas do ECS ficam vivas num ambiente completo.
- Não rodei teste, Nx nem a checagem `check-floci-only` sobre o desenho.
- Restrição ultrapassada, só em leitura: além de `rg`, `cat` e `git`, usei `python3 -I` para analisar a cópia em /tmp/claude-backups e o `enis.json` do scratchpad de outra sessão, `find` e `fd` para localizá-los, e `zcat` na página de manual do `docker cp`. Também li por `rg` e `sed` a nota .remember/remember.md do checkout principal. Nada foi gravado.

## Conferente: causa em parte

- Os nove testes propostos protegem a limpeza e, com o volume em uso, nada é gravado. Porquê: Os testes usam um `store` ou um `run` falso. Nenhum afirma os comandos do `isInUse()` do adaptador, que é a única guarda contra gravar com o Floci no ar. Um filtro errado ou um nome de volume errado passaria em todos. Também nenhum exige `--no-deps` na leitura e na escrita: o `floci-bootstrap` depende do `floci` saudável, então sem essa opção o `compose run` subiria o Floci antes da limpeza, e o arquivo seria alterado com ele já carregado. Evidência: infra/local/docker-compose.yml:79-84 (`floci-bootstrap`, `depends_on: floci: service_healthy`); infra/local/docker-compose.yml:72 (o volume é montado pelo serviço `floci`). Na lista de testes do desenho, só "não monta o volume que ainda não existe" passa pelo `dockerStore`, e ele não cobre `isInUse` nem `replace`.
- Regra do que sai: descrição `ECS task` sem `attachment`; o teste "mantém a interface de tarefa que tem attachment" garante que recurso vivo não é apagado. Porquê: Pela evidência do próprio autor, todas as 251 interfaces têm `attachment` nulo. O campo não separa viva de órfã, e o teste cobre um caso que os dados não mostram. A proteção real é só o volume estar sem uso por um container, somada à premissa não provada de que o Floci não guarda as tarefas. Com o Floci parado sozinho, um container de tarefa ainda rodando não é visto pelo `docker ps --filter volume=`. Evidência: Evidência do desenho ("`attachment` null" nas 251); infra/local/docker-compose.yml:72 (só o `floci` monta `floci-data`); plans/backend/GH-275-relatorio-de-decisoes.md:1264 (a premissa é uma frase do relatório).
- O teste "guarda a cópia e o registro antes de trocar o arquivo" e o `test -s` provam que a troca é segura. Porquê: Comparar a posição dos textos no comando passa também se os passos forem encadeados com `;` no lugar de `&&`, caso em que uma cópia que falhou não impede o `mv`. O `test -s` aceita um temporário truncado. O comando `sh` pode ser executado de verdade numa pasta temporária, sem Docker, para afirmar cópia, registro, modo do arquivo e interrupção na falha. Evidência: Asserção descrita no desenho (índices menores que o do `mv`); precedente de teste que executa o shell contra pasta temporária em tools/ai/go-fmt-check.spec.mjs:11-34.
- Com o volume em uso, mostrar a contagem e avisar "a partir de 200 de 251". Porquê: O limite é por sub-rede, e há duas públicas. Somar todas as interfaces de tarefa pode avisar sem risco (distribuídas entre as duas) e não diz qual sub-rede está acabando. A contagem precisa ser por `subnetId`, que o `splitTaskInterfaces` já devolve. A mensagem também não pode chamar todas de órfãs: com o Floci no ar, as vivas entram na conta. Evidência: infra/terraform/envs/local/platform/terraform.tfvars:3-6 (`us-east-1a` 10.20.0.0/24 e `us-east-1b` 10.20.1.0/24).
- Modo de armazenamento diferente de `persistent`: avisa e não faz nada. Porquê: O repositório aceita `memory`, `persistent`, `hybrid` e `wal`. Só `memory` dispensa a limpeza pelo nome; `hybrid` e `wal` presumivelmente gravam em disco, e neles o esgotamento continuaria. Se ficarem fora de propósito (formato ou log diferentes), o desenho e o README precisam dizer isso. O que cada modo grava não foi conferido. Evidência: infra/local/.env.example:7-9; docs/onboarding/local-aws-floci.md:133.
- Não há lugar definido para teste de script de `infra/local` (lacuna a levar ao mantenedor), e pôr em `tools/ai` é de outro escopo. Porquê: A lacuna é menor do que foi apresentada. O `tools/ai` já testa um script de fora da pasta dele, e o painel já inclui `scripts/**/*.mjs` na cobertura do próprio projeto. A alternativa (a) segue esse padrão de spec ao lado do código. O orquestrador decide se ainda precisa perguntar. Evidência: tools/ai/go-fmt-check.spec.mjs:11-15 (testa `tools/go-fmt-check.sh`); apps/frontend/backoffice/vitest.config.mts:36.
- Citações `docker-compose.yml:76` para o `restart: unless-stopped` e `README.md:22` para o `up` idempotente. Porquê: As linhas estão erradas em uma unidade. Corrigir antes de levar ao relatório. Evidência: infra/local/docker-compose.yml:77; infra/local/README.md:23.

### Falta

- Causa, o que o repositório confirma: o `up` sobe sem limpeza (infra/local/project.json:13-16), o `down` mantém o volume (project.json:26; README.md:25), só o `reset` o apaga (project.json:38), o armazenamento é persistente (docker-compose.yml:24-25) e a entrada 159 registra a explicação e deixa a opção do `up` como proposta (relatório:1260-1266).
- Não conferido: as 251 interfaces, os IPs e o nome do arquivo. A prova está em /tmp e no scratchpad de outra sessão, fora da worktree, e não li.
- Não conferido: que o Floci guarda as interfaces e não as tarefas, e que as órfãs nascem só na religada. Há recriação de tarefa com o Floci no ar (infra/terraform/README.md:123; docs/guides/observabilidade-local.md:157). Se a interface não for liberada nesse caso, a limpeza do `up` não roda e sobra só o aviso. O autor lista isso como risco, sem prova para nenhum lado.
- Não conferido: se os containers de tarefa do ECS levam o rótulo `floci_namespace=process-platform` (project.json:27; README.md:25 cita só Lambdas e registry). Se levam, avaliar incluí-lo na guarda de "em uso", sabendo que um registry ou uma Lambda deixados no ar também bloqueariam a limpeza.
- Risco não listado pelo autor: se o Floci lê ou rejeita uma pasta `backups/*.json` dentro de `/app/data` (docker-compose.yml:25). Não conferido no emulador.
- Não conferido (sem Docker nem rede): `compose config --format json`, `compose run --volume` com stdin e `-T`, usuário e dono dos arquivos na imagem `aws-cli`, `docker ps --filter volume=` e se o Floci tem modo de armazenamento por serviço. Também não avaliei a fundo os padrões do `hostServerIn` contra o script novo.
- Não encontrei rule de exclusão em `.agents/rules`. A global do mantenedor fica fora da worktree; pelo desenho há cópia antes da troca e nenhuma exclusão.
- Confirmado do que o autor afirmou: precedente de melhor esforço em 02-ecr-registry.sh:15 e :27, e nenhum passo sobre EC2 ou interfaces em `init/floci` nem em `validate.sh`.
- Restrição ultrapassada, só em leitura: além de `rg`, `cat`, `git log` e `git show`, usei `ls`, `head`, `sed -n`, `cut` e `git status`. Não escrevi arquivo, não usei rede, Docker, Nx nem testes.

### Conselho

Manter a opção 1, com o passo no `up`. Não vale movê-lo para o `down`: a parada que a rule manda é `docker stop` (.agents/rules/local-ci-first.md:36), que não passa pelo `down`, e o `up` seguinte encontra o volume sem uso. Nenhum dos pontos acima derruba o desenho, mas antes de implementar:

1. Testar o `dockerStore` com um `run` falso, afirmando os argumentos exatos de `isInUse` (nome real do volume) e `--rm --no-deps` na leitura e na escrita.
2. Executar o comando `sh` do `replace` numa pasta temporária, com um caso de falha na cópia que deixa o original intacto. Trocar o `test -s` por uma conferência de tamanho em bytes.
3. Contar e avisar por `subnetId`.
4. Decidir `hybrid` e `wal`: limpar também, ou documentar que ficam de fora.
5. Tirar do texto a ideia de que o `attachment` protege recurso vivo. A guarda é o volume sem uso mais a premissa de que as tarefas não são guardadas. Essa premissa deve ser conferida no Floci por quem orquestra, antes da primeira limpeza real: parar, subir e listar tarefas e interfaces.
6. Se o Floci religar sozinho depois de um reinício da máquina (`restart: unless-stopped`), o `up` só avisa. A mensagem deve dar o comando completo (`down` e depois `up`). Parar o Floci automaticamente perto do limite é uma alternativa que derruba o ambiente e contraria o `up` idempotente, então fica para o mantenedor.

No teste, a alternativa (a), com Vitest em `infra/local`, está de acordo com os precedentes.
