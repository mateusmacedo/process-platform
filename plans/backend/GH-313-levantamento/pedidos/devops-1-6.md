# Pedido ao devops: pacote 1, passo 1.6 (lista única do trace, #334)

Objetivo: o coletor, o Java e o Go lerem a mesma lista de atributos permitidos, e a lib Go existir para o backend escrever a limpeza.

Valem as `regras-comuns.md`. Leia a seção 4 do `../desenho-pacote-1.md` inteira e a linha 1.6 do devops na seção 7, que é a sua lista exclusiva de arquivos, a issue #334 e o ADR 0052.

## Fazer, nesta ordem

1. **Lib `packages/go-tracing`**: `go.mod`, `go.sum` e `project.json`, com as tags e os alvos do projeto Go vizinho. Avise quando existir: o backend depende dela.
2. **Fonte única**: a cópia pelo `contracts:sync-go`, os `inputs`, os `outputs` e as dependências do Nx da seção 4.1, a cópia no `processResources` da lib Java e o `COPY` dos dois Dockerfiles. O arquivo JSON é do backend: se ainda não existir, crie-o com as 25 chaves de hoje e o `rpc.method`, e diga no retorno.
3. **Coletor**: o marcador no `collector.yaml`, o `replace` no `main.tf`, os quatro scripts que montam o arquivo cru e o teste que compara a lista decodificada com o JSON.
4. **Esteira**: a lib Go na cobertura, no lint e na análise, nos três pontos que o desenho cita.

## Cuidados

- Não mude as regras do coletor além da lista e do que a seção 4 manda (D21): ele continua sendo a segunda barreira.
- Mudar só o JSON precisa reexecutar os testes do Java, do Go e do coletor: prove pelos `inputs`, com `nx show project`, e diga o que não rodou.
- Nada de container, aplicação de Terraform ou implantação. O `validate-config` fica para a conferência da entrega.

## Conferência e retorno

`terraform fmt`, `validate` e `test` do módulo, `go vet` da lib pelo `heavy-run`, `bash tools/lint-actions.sh`, `check-floci-only` e `check-instructions`. Retorno em `../retornos/devops-1-6.md`.
