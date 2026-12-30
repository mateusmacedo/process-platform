# Pedido: passos 1.9 e 1.10, a observabilidade e a documentação da base da IA

Leia antes: `regras-comuns.md`; os passos 1.9 e 1.10 de `plans/backend/GH-275-partes/01-base.md`; as partes de observabilidade dos desenhos desta pasta; `docs/guides/observabilidade-de-recurso-novo.md`; os ADRs 0051, 0052, 0055, 0056 e 0065; os retornos `backend-276-bff.md` e `backend-276-contrato.md`.

1. **Inventário primeiro.** Para cada coisa da base (as rotas, o pedido, a fila, o consumidor, cada volta do laço, a chamada ao fornecedor, as ferramentas de leitura, a reserva e a liquidação do gasto, o cancelar e o parar, a perda do lugar, a entrega ao canal), uma linha: o sinal que existe (log, medida ou trace), onde nasce (arquivo e linha), o teste que o prova e onde se vê (painel, alerta). O que faltar é o seu trabalho.
2. **O que faltar**, no padrão do vizinho do mesmo tipo e com teste: a linha única por sugestão ao terminar (resultado, etapa em que parou, voltas, leituras, partes, tokens, custo, duração, fornecedor), as medidas do consumidor (pendentes, tempo até a primeira parte, duração, falhas por motivo, retentativas do fornecedor), a idade da fila e a fila de falhas, e os painéis e alertas em `infra/terraform/modules/observability-stack`.
3. **Privacidade**: o texto da pessoa, a resposta do modelo e o conteúdo das ferramentas não aparecem em log, medida nem trace. Um teste passa um texto marcado por todo o caminho e falha se ele aparecer.
4. **Cardinalidade e custo**: nenhuma pessoa nem pedido vira dimensão; diga o número de séries que cada medida cria.
5. **Alertas** que uma pessoa consegue agir: mínimo de amostras onde couber, e a descrição diz o que fazer.
6. **Documentação** (1.10): README e `AGENTS.md` do `assistance`, o guia da API do painel, a ordem de implantação, o mapa de `docs/` e o guia de observabilidade. Rode `node tools/ai/check-instructions.mjs`, `check-floci-only.mjs` e `check-legacy-name.mjs`.

Fluxo vermelho, verde, refatoração; cada `@Test` afirma no próprio corpo; diga a sabotagem de cada teste. `terraform fmt`, `validate` e `test` com `TF_DATA_DIR` fora do repositório; Go pelo `~/.claude/bin/heavy-run`; o Gradle é de quem orquestra. Retorno: `../retornos/observabilidade-276.md`.
