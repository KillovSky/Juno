# Juno

Plugin em Java para a [Iris](https://github.com/KillovSky/Iris) 2.0. Roda em um processo separado, recebe as mensagens por Socket.IO e usa os recursos da Iris pela API REST.

## Requisitos

- JDK 21+. Não há dependências externas.
- Iris 2.0 em execução, com o plugin `iris/terminal` ativo (porta HTTP 3000 por padrão).

## Uso

1. Em `settings/config.json`, preencha `commands.owners` com o seu número (DDI e DDD, só dígitos).
2. Informe a `secretKey` da Iris em `IRIS_PASSWORD`. Se o usuário não for `User`, defina `IRIS_USERNAME`.
3. Dentro desta pasta:

```bash
export IRIS_PASSWORD='sua-senha'
./build.sh && java -Dfile.encoding=UTF-8 -jar out/juno.jar
```

Envie `!jvping` em um chat para testar.

## Comandos

| Comando | O que faz |
|---|---|
| `!jvmenu` | Lista os comandos |
| `!jvping` | Reage e responde |
| `!jvenv` | Mostra os dados da mensagem |
| `!jvgrupo` | Resumo do grupo |
| `!jvapi <ação> {json}` | Qualquer ação do catálogo (somente donos) |

## Criando um comando

```java
// src/juno/commands/General.java
void hello(Message message) throws IOException, InterruptedException {
    client.reply(message, "Olá, " + message.data().get("senderName").asString() + "!");
}

// no construtor de Commands
register("ola", general::hello);
```

Os recursos da Iris são chamadas do catálogo:

```java
client.api("presence", Map.of("chatId", message.chatId(), "presence", "composing"));
```

Ações, parâmetros e configuração: [docs/PARAMETROS.md](docs/PARAMETROS.md). Conexão: [docs/PROTOCOLO.md](docs/PROTOCOLO.md).

## Estrutura

```
src/juno/Main.java      ponto de entrada
src/juno/Config.java    configuração
src/juno/UpdateChecker.java verificação de versão
src/juno/iris/          cliente REST, eventos Socket.IO e mensagem
src/juno/commands/      registro e comandos
src/juno/json/          leitor e escritor de JSON
build.sh                compilação sem ferramentas de build
settings/   configuração e catálogo de ações
docs/       referência
```

## Segurança

Ações administrativas exigem `permissions.admin`; o shell no servidor da Iris exige `permissions.exec`. Ambas vêm desligadas. Fora de `localhost`, use HTTPS.

## Licença

MIT. Veja [LICENSE](LICENSE).
