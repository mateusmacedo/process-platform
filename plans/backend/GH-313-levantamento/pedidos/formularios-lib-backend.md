# Pedido ao backend: conferência numa lib só e marca de "não conferido" no incidente (passo D2b do pacote 3), #352

Valem as `regras-comuns.md`, com a worktree `GH-352`. Leia o retorno `formularios-excecao-backend.md`, a entrada 98 do `GH-313-relatorio-de-decisoes.md` e a rule `services-java` ("Código Java que dois ou mais serviços usam vai para uma lib em `packages/`").

## Arquivos exclusivos

Código de produção de `apps/backend/{task,run}/**`, `packages/{process-graph,field-check-client,run-persistence}` e, por causa da mudança de pacote, os `src/test` de `task` e `run` só no que deixar de compilar. A lib `field-check-client` já foi criada pelo gerador. Nada de Go, infraestrutura ou painel.

## O que entregar

1. **Regra comum no `process-graph`**: o veredito, a pergunta pendente, a junção de valores distintos com o teto de 50 e a volta do veredito a cada campo ou célula, hoje escritos no `task-core` e no `run-core`. Cada serviço guarda só o que é dele (o erro de domínio, a regra do prazo, o que faz com o recusado).
2. **Adaptador comum em `packages/field-check-client`**, no pacote `dev.processplatform.field.check.client` (o do gerador), plano: o cliente REST das rotas de conferência, a tradução das respostas (recusado, indisponível, `429`, resposta de tamanho errado) e a linha `field_check_batch`. O `task` e o `run` ficam com um adaptador fino sobre a porta deles. O log e as medidas continuam com os mesmos nomes e campos.
3. **Marca de "não conferido" no dado da etapa confirmada pelo incidente**: o `ResolutionInput` leva, em campo opcional, as chaves dos campos e células sem conferência ou que passaram por exceção, e o `UncheckedMarks` as anota no dado novo. Histórico antigo do Temporal lê a ausência como vazio, e nenhum comando novo entra no workflow (o replay não pode mudar). Confira o caminho inteiro: fato, mensagem, entrega e `StepStatesView`.
4. Nada muda no contrato HTTP nem nos códigos de erro.

Java não se compila nem se testa aqui: confira cada importação por leitura, diga que não rodou e liste o que rodar.

Retorno: `../retornos/formularios-lib-backend.md`, com as decisões e as opções, as assinaturas novas e os casos a provar.
