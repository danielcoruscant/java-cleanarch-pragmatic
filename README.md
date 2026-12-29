# java-cleanarch-pragmatic

API de cadastro de clientes em Java 25 e Spring Boot 4.2.1. A aplicação consulta o endereço pelo CEP, persiste o cliente no MongoDB e solicita a validação do CPF pelo Kafka. O resultado chega em outro tópico e atualiza o cadastro.

Na primeira execução, **o `POST` retorna `200` com corpo vazio**. O ID gerado aparece na listagem e na mensagem publicada. O campo `isValidCpf` começa como `false` e pode mudar depois da resposta do validador.

[Início rápido](#início-rápido) · [Demonstração](#demonstração) · [Tecnologias e versões](#tecnologias-e-versões) · [Configuração](#configuração) · [API HTTP](#api-http) · [Kafka](#kafka) · [Arquitetura](#arquitetura) · [Classes](#diagramas-de-classes) · [Sequências](#diagramas-de-sequência) · [Limites](#consistência-e-limites) · [Testes](#testes-e-cobertura) · [Diagnóstico](#diagnóstico)

```mermaid
flowchart LR
    client["Cliente HTTP"] -->|REST| api["API de clientes"]
    api -->|GET por CEP| cep["API de endereço"]
    api -->|Leitura e escrita| db[("MongoDB")]
    api -->|Solicitação| req["cpf-validation-topic"]
    req --> validator["Validador externo"]
    validator --> res["cpf-validated-topic"]
    res -->|Resultado| api
```

O [Compose](docker-compose.yml) define o MongoDB. O broker Kafka, a API de endereço e o validador de CPF são dependências externas. O roteiro abaixo executa o fluxo completo localmente com um broker temporário, uma resposta fixa de CEP e uma mensagem de validação enviada pelo terminal.

## Início rápido

Escolha o roteiro de acordo com o ambiente.

- **Só executar os testes** — rode `./mvnw clean verify` com Docker disponível. A suíte prepara as dependências de integração.
- **Usar MongoDB, Kafka e API de CEP existentes** — compile no passo 1 e siga a [configuração para infraestrutura existente](#infraestrutura-existente).
- **Explorar a API em ambiente isolado** — siga os cinco passos abaixo. Os comandos usam Bash em três terminais, a partir da raiz do repositório.

| Terminal | Função | Portas locais |
| --- | --- | --- |
| A | Compilar, preparar os contêineres e executar os exemplos | MongoDB `27018` e Kafka `9092` |
| B | Simular a API de endereço | `18089` |
| C | Rodar o JAR da aplicação | `8080` |

### 1. Conferir os pré-requisitos e compilar

No **terminal A**, confira o JDK 25, o Docker com Compose, o Python 3, o curl e o jq. Use o Maven Wrapper incluído no projeto. As versões de cada componente estão em [Tecnologias e versões](#tecnologias-e-versões). A primeira execução precisa de acesso aos repositórios de dependências e imagens. Python e jq são usados apenas na demonstração.

```bash
java -version
./mvnw -v
docker info --format '{{.ServerVersion}}'
docker compose version
python3 --version
curl --version
jq --version
./mvnw clean verify
```

Confira `BUILD SUCCESS` e a existência de `target/java-cleanarch-pragmatic-0.0.1-SNAPSHOT.jar`. No Windows, o wrapper também está disponível como `mvnw.cmd`. Para copiar o roteiro completo, use Bash, por exemplo no WSL.

### 2. Iniciar MongoDB e Kafka

No **terminal A**, use os contêineres descartáveis abaixo. A porta `27018` permite manter um MongoDB existente na `27017`. A opção `--rm` remove os contêineres ao pará-los. Use apenas dados fictícios.

```bash
docker compose run --rm --no-deps -d --name cleanarch-mongo-demo \
  -p 127.0.0.1:27018:27017 mongo
docker run --rm -d --name cleanarch-kafka-demo \
  -p 127.0.0.1:9092:9092 apache/kafka:4.1.2
```

Aguarde a inicialização dos serviços. Confira o MongoDB e crie os dois tópicos no [Kafka local](https://kafka.apache.org/41/getting-started/quickstart/).

```bash
docker exec cleanarch-mongo-demo mongosh --quiet -u root -p example \
  --authenticationDatabase admin --eval 'db.adminCommand({ping: 1})'

for topic in cpf-validation-topic cpf-validated-topic; do
  docker exec cleanarch-kafka-demo /opt/kafka/bin/kafka-topics.sh \
    --bootstrap-server localhost:9092 --create --if-not-exists \
    --topic "$topic" --partitions 1 --replication-factor 1
done
docker exec cleanarch-kafka-demo /opt/kafka/bin/kafka-topics.sh \
  --bootstrap-server localhost:9092 --list
```

O primeiro comando deve mostrar `{ ok: 1 }`. A listagem final deve incluir os dois tópicos. Se o broker ainda estiver iniciando, aguarde e repita este segundo bloco. A opção `--if-not-exists` permite repetir a criação.

### 3. Simular a consulta de CEP

No **terminal B**, execute o servidor HTTP e deixe-o aberto. Ele atende somente o CEP `50000000`. Os demais caminhos retornam `404`.

```bash
python3 - <<'PY'
from http.server import BaseHTTPRequestHandler, HTTPServer

class Cep(BaseHTTPRequestHandler):
    def do_GET(self):
        if self.path != "/address/50000000":
            return self.send_error(404)
        body = b'{"street":"Rua A","city":"Recife","state":"PE"}'
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.end_headers()
        self.wfile.write(body)

HTTPServer(("127.0.0.1", 18089), Cep).serve_forever()
PY
```

### 4. Iniciar a aplicação

No **terminal C**, verifique a resposta do CEP, configure as dependências locais e inicie o JAR.

```bash
curl -fsS http://127.0.0.1:18089/address/50000000

export SPRING_MONGODB_URI='mongodb://root:example@127.0.0.1:27018/cleanarch?authSource=admin'
export SPRING_KAFKA_BOOTSTRAP_SERVERS='localhost:9092'
export API_CLIENT_ADDRESS_URL='http://127.0.0.1:18089/address'
export SERVER_ADDRESS='127.0.0.1'
export SERVER_PORT=8080

java -jar target/java-cleanarch-pragmatic-0.0.1-SNAPSHOT.jar
```

Procure `Started JavaCleanarchPragmaticApplication` no log. A mensagem `partitions assigned: [cpf-validated-topic-0]` indica que o consumidor recebeu a partição do tópico de retorno.

Para desenvolver com Spring Boot DevTools, use `./mvnw spring-boot:run` no lugar do comando `java -jar`, com as mesmas variáveis de ambiente.

### 5. Verificar a API

Volte ao **terminal A**. Mantenha essa sessão aberta para reutilizar `API` e `ID` nos exemplos.

```bash
API='http://127.0.0.1:8080/api/v1/customers'
curl -i "$API"
```

Em um banco novo, espere `HTTP 200` e `[]`. Essa chamada verifica a API e a leitura no MongoDB. A demonstração a seguir também exercita o Feign, o produtor e o consumidor Kafka.

## Demonstração

### Cadastrar e localizar um cliente

Execute o cadastro **uma vez** no terminal A. O exemplo usa um CPF fictício. A aplicação delega a validação ao serviço externo.

```bash
curl -i -X POST "$API" -H 'Content-Type: application/json' \
  -d '{"name":"Ana Lima","cpf":"00000000000","zipCode":"50000000"}'
```

Como a resposta de criação tem corpo vazio, consulte a lista para obter o ID. O filtro exige um único cliente com esse CPF na base de demonstração.

```bash
ID=$(curl -fsS "$API" | jq -er '
  map(select(.cpf == "00000000000"))
  | if length == 1 then .[0].id else error("Esperado um cadastro de teste") end
')
curl -fsS "$API/$ID" | jq
```

Se o filtro indicar que encontrou uma quantidade inesperada de cadastros, confira a listagem antes de continuar. O exemplo abaixo mostra uma resposta com o ID gerado durante a inserção.

```json
{
  "id": "6b34130ebf535bebc3d17604",
  "name": "Ana Lima",
  "cpf": "00000000000",
  "isValidCpf": false,
  "address": {
    "street": "Rua A",
    "city": "Recife",
    "state": "PE"
  }
}
```

### Conferir a solicitação e simular o resultado

Leia o primeiro pedido no tópico de demonstração. Em um broker reutilizado, `--from-beginning` pode recuperar um registro antigo. Compare `customerId` com o valor de `$ID`.

```bash
docker exec cleanarch-kafka-demo /opt/kafka/bin/kafka-console-consumer.sh \
  --bootstrap-server localhost:9092 --topic cpf-validation-topic \
  --from-beginning --max-messages 1 --timeout-ms 10000
```

Apenas no broker local, simule uma resposta positiva. O comando publica o resultado diretamente, sem executar um algoritmo de validação de CPF.

```bash
jq -nc --arg id "$ID" '{id:$id,cpf:"00000000000",isValidCpf:true}' |
  docker exec -i cleanarch-kafka-demo /opt/kafka/bin/kafka-console-producer.sh \
    --bootstrap-server localhost:9092 --topic cpf-validated-topic

curl -fsS "$API/$ID" | jq
```

Aguarde `isValidCpf` passar para `true`. Se necessário, repita o `GET`, pois o consumo é assíncrono. O nome e o endereço devem permanecer iguais.

### Editar e testar um evento atrasado

```bash
curl -i -X PUT "$API/$ID" -H 'Content-Type: application/json' \
  -d '{"name":"Ana Souza","cpf":"11111111111","zipCode":"50000000"}'
curl -fsS "$API/$ID" | jq
```

O `PUT` retorna `204`, redefine `isValidCpf` para `false` e solicita outra validação. Para testar um resultado atrasado, repita o comando de publicação anterior com o CPF antigo `00000000000`. O cadastro deve continuar com o CPF `11111111111` e `isValidCpf=false`.

### Verificar erros e excluir

```bash
curl -i -X POST "$API" -H 'Content-Type: application/json' \
  -d '{"name":"Ana Lima","cpf":"00000000000","zipCode":" "}'

curl -i -X DELETE "$API/$ID"
curl -i "$API/$ID"
```

Espere `400` pelo CEP em branco, `204` pela exclusão e `404` ao buscar o registro excluído.

### Encerrar a demonstração

Interrompa a aplicação no terminal C e o simulador no terminal B com `Ctrl+C`. No terminal A, encerre apenas os contêineres criados neste roteiro.

```bash
docker stop cleanarch-kafka-demo cleanarch-mongo-demo
```

## Tecnologias e versões

O [POM](pom.xml) define o Java, o Spring Boot e a linha de versões do Spring Cloud. A tabela inclui também as versões que o Maven resolveu para os componentes usados pela aplicação. Para consultar a árvore completa, inclusive bibliotecas transitivas, use os [comandos de conferência](#como-conferir-as-versões).

### Aplicação

| Tecnologia | Versão | Uso no projeto |
| --- | --- | --- |
| Java (JDK) | `25` | Compilação e execução. O domínio e os contratos usam `record`. |
| Spring Boot | `4.2.1` | Inicialização, autoconfiguração e starters de Web MVC, validação, MongoDB e Kafka. |
| Spring Framework e Spring Web MVC | `7.1.1` | Injeção de dependências, rotas REST e tratamento de exceções. |
| Apache Tomcat | `11.0.30` | Servidor HTTP embarcado no JAR. |
| Spring Cloud | `2026.0.1` | O BOM `spring-cloud-dependencies` gerencia as versões dos componentes Spring Cloud. |
| Spring Cloud OpenFeign / OpenFeign Core | `5.1.1` / `13.17` | Cliente HTTP declarativo para a consulta de CEP. |
| Spring Data MongoDB / MongoDB Java Driver Sync | `5.2.1` / `5.13.0` | Mapeamento de documentos e acesso síncrono ao MongoDB com `MongoOperations`. |
| Spring for Apache Kafka / Apache Kafka Clients | `4.2.1` / `4.4.0` | Publicação com `KafkaTemplate` e consumo com `@KafkaListener`. |
| Jakarta Validation / Hibernate Validator | `3.1.1` / `9.1.6.Final` | Validação de requisições com `@Valid` e `@NotBlank`. |
| Jackson Core e Databind | `3.1.9` | Conversão entre objetos Java e JSON nas rotas HTTP e nas mensagens Kafka. |
| SnakeYAML | `2.7` | Leitura da configuração YAML. |
| SLF4J / Logback Classic | `2.0.20` / `1.6.8` | API e implementação de logs. |

### Serviços e imagens Docker

As versões dos clientes Java são independentes das versões dos servidores. O [Compose](docker-compose.yml) define apenas o MongoDB. O [roteiro local](#início-rápido) inicia o Kafka separadamente.

| Serviço | Demonstração local | Testes de integração |
| --- | --- | --- |
| MongoDB | Imagem `mongo` do Compose, equivalente a `mongo:latest` | `mongo:latest` em um contêiner temporário do Testcontainers |
| Apache Kafka | Broker `apache/kafka:4.1.2` | Broker embarcado `4.4.0` com `@EmbeddedKafka` |
| API de endereço | Servidor HTTP em Python 3 | `HttpServer` do JDK |
| Validador de CPF | Resposta simulada pelo produtor de console do Kafka | Resposta simulada com `KafkaTemplate` |

A imagem local `mongo:latest` usada na verificação indicava **MongoDB 9.0.9**. A tag pode apontar para outra versão em uma instalação futura. O projeto também não fixa a versão de um broker Kafka externo. Para conferir a versão do servidor MongoDB durante a demonstração, execute `docker exec cleanarch-mongo-demo mongod --version`.

### Compilação, desenvolvimento e testes

| Tecnologia | Versão | Uso no projeto |
| --- | --- | --- |
| Apache Maven / Maven Wrapper | `3.10.2` / `3.3.4` | O [wrapper](.mvn/wrapper/maven-wrapper.properties) baixa e executa a distribuição Maven configurada. |
| Maven Compiler / Surefire | `3.16.0` / `3.6.1` | Compilação para Java 25 e execução da suíte de testes. |
| Spring Boot Maven Plugin / DevTools | `4.2.1` | Empacotamento do JAR executável e reinício automático durante o desenvolvimento. |
| Spring Boot Test | `4.2.1` | Starters de teste para Web MVC, validação, MongoDB e Kafka. |
| Spring Test / MockMvc | `7.1.1` | Testes das rotas, códigos HTTP e respostas do controller. |
| JUnit Jupiter / Mockito | `6.1.3` / `5.24.0` | Testes unitários e parametrizados, simulação das portas e verificação das chamadas. |
| AssertJ / JsonPath | `3.27.7` / `3.0.0` | Asserções sobre objetos e campos JSON. |
| Awaitility | `4.3.0` | Espera pelo efeito assíncrono do processamento de CPF. |
| Spring Kafka Test / Testcontainers | `4.2.1` / `2.0.5` | Kafka embarcado e MongoDB isolado nos testes de integração. |
| ArchUnit | `1.4.1` | Verificação das regras de dependência entre pacotes. |
| JaCoCo Maven Plugin | `0.8.16` | Versão invocada pelo [comando de cobertura](#testes-e-cobertura). O `verify` padrão não gera o relatório. |

O roteiro foi verificado com Docker Engine `29.10.2` e Docker Compose `5.8.1`. São versões do ambiente de demonstração. O campo `version: "3.1"` no YAML não indica a versão instalada do Compose. Os exemplos usam Bash, curl e jq. Os diagramas usam Mermaid.

### Como conferir as versões

Execute os comandos na raiz após atualizar o POM ou trocar de ambiente. O primeiro mostra o JDK efetivamente usado pelo Maven. O segundo lista as dependências diretas e transitivas por escopo.

```bash
./mvnw -v
./mvnw dependency:tree
docker version
docker compose version
```

## Configuração

A [configuração YAML](src/main/resources/application.yaml) fornece os valores padrão. As variáveis exportadas no roteiro valem para a sessão do terminal C. O nome da aplicação está em [application.properties](src/main/resources/application.properties).

| Variável | Padrão do projeto | Uso |
| --- | --- | --- |
| `SERVER_PORT` | `8080` | Porta HTTP da aplicação |
| `SPRING_MONGODB_URI` | `mongodb://root:example@localhost:27017/cleanarch?authSource=admin` | Banco `cleanarch` e autenticação em `admin` |
| `SPRING_KAFKA_BOOTSTRAP_SERVERS` | `192.168.200.20:9092` | Endereço inicial do broker Kafka |
| `SPRING_KAFKA_CONSUMER_GROUP_ID` | `validated-cpf-group` | Grupo que consome os resultados |
| `API_CLIENT_ADDRESS_URL` | `https://3zz3d7.wiremockapi.cloud/address` | URL base à qual o Feign acrescenta `/{zipCode}` |

### Infraestrutura existente

1. Configure `SPRING_MONGODB_URI`, `SPRING_KAFKA_BOOTSTRAP_SERVERS` e `API_CLIENT_ADDRESS_URL` no terminal da aplicação ou na configuração de execução da IDE. Use as credenciais do ambiente fora do controle de versão.
2. Confirme a existência dos [dois tópicos](#kafka) e a conectividade com os endereços anunciados pelo broker. Para receber resultados automaticamente, o validador externo precisa consumir as solicitações e publicar as respostas.
3. Inicie com `./mvnw spring-boot:run` ou execute a classe `com.cleanarchprag.JavaCleanarchPragmaticApplication` na IDE.
4. Confira a API com `curl -i http://localhost:8080/api/v1/customers`. Para testar a criação, use um CEP atendido pelo serviço configurado.

Se preferir o MongoDB padrão do projeto, execute `docker compose up -d mongo` e use a URI da tabela com a porta `27017`. O Compose publica essa porta em todas as interfaces de rede. Reserve as credenciais de exemplo para desenvolvimento local. Para parar somente esse serviço, use `docker compose stop mongo`.

O [cliente Feign](src/main/java/com/cleanarchprag/adapter/out/feign/FindAddressByZipCodeClient.java) envia `GET {URL_BASE}/{zipCode}`. O serviço deve responder com JSON contendo `street`, `city` e `state`. Uma resposta sem corpo interrompe a operação antes da gravação.

## API HTTP

Base local em `http://127.0.0.1:8080/api/v1/customers`. Os caminhos abaixo são relativos à base.

| Método | Caminho | Entrada | Sucesso | Erros tratados |
| --- | --- | --- | --- | --- |
| `POST` | Base | `CustomerRequest` | `200` sem corpo | `400` |
| `GET` | Base | Nenhuma | `200` com uma lista, possivelmente vazia | — |
| `GET` | `/{id}` | ID do cliente | `200` com `CustomerResponse` | `404` |
| `PUT` | `/{id}` | ID e `CustomerRequest` completo | `204` sem corpo | `400`, `404` |
| `DELETE` | `/{id}` | ID do cliente | `204` sem corpo | `404` |

- Envie `Content-Type: application/json` no `POST` e no `PUT`. Os campos `name`, `cpf` e `zipCode` são strings obrigatórias e devem ter ao menos um caractere diferente de espaço. Mantenha zeros à esquerda.
- O [controller](src/main/java/com/cleanarchprag/adapter/in/web/CustomerController.java) usa o ID do caminho na edição. O endereço vem do serviço de CEP. A resposta expõe o endereço resolvido e omite o CEP.
- A listagem retorna todos os clientes, sem paginação ou ordem explícita. O fluxo de cadastro não verifica unicidade de CPF.
- O indicador `isValidCpf=false` pode representar tanto uma validação pendente quanto um resultado negativo. A API atual não distingue esses estados.

## Kafka

| Tópico | Ação da aplicação | Contrato |
| --- | --- | --- |
| `cpf-validation-topic` | Publica após criar ou editar | [ValidationCpfMessage](src/main/java/com/cleanarchprag/adapter/out/kafka/ValidationCpfMessage.java) |
| `cpf-validated-topic` | Consome o resultado | [CustomerMessage](src/main/java/com/cleanarchprag/adapter/in/kafka/CustomerMessage.java) |

**Solicitação** gerada após a gravação.

```json
{"cpf":"00000000000","customerId":"6b34130ebf535bebc3d17604","customerName":"Ana Lima"}
```

**Resultado** com os campos necessários para aplicar a validação.

```json
{"id":"6b34130ebf535bebc3d17604","cpf":"00000000000","isValidCpf":true}
```

O validador deve copiar `customerId` para `id`, manter o CPF e enviar um booleano em `isValidCpf`. O consumidor aceita `name` e `zipCode`, mas usa apenas o ID, o CPF e o resultado. ID ou CPF em branco e resultado ausente geram erro. O grupo usa `earliest` quando não há posição válida registrada para o consumo.

O mapeamento do produtor no YAML preserva o cabeçalho `__TypeId__` anterior. O consumidor desserializa o JSON como `CustomerMessage` independentemente do cabeçalho enviado. No MongoDB, `@TypeAlias` preserva o valor histórico de `_class` da coleção `customers`.

## Arquitetura

O projeto usa Clean Architecture em um único módulo Maven. O domínio e a aplicação dependem apenas do JDK e de tipos internos. O Spring monta as dependências por construtor em [CustomerConfig](src/main/java/com/cleanarchprag/configuration/CustomerConfig.java). A [classe principal](src/main/java/com/cleanarchprag/JavaCleanarchPragmaticApplication.java) inicia a aplicação e habilita os clientes Feign.

| Pacote em `com.cleanarchprag` | Responsabilidade |
| --- | --- |
| [domain.model](src/main/java/com/cleanarchprag/domain/model) | `Customer` e `Address` são imutáveis. Cadastro e edição criam uma nova representação com validação pendente. |
| [application.port.in](src/main/java/com/cleanarchprag/application/port/in) | Contratos de entrada, dados de cadastro e exceção de cliente ausente. |
| [application.usecase](src/main/java/com/cleanarchprag/application/usecase) | `CustomerService` coordena as operações cadastrais. `ApplyCpfValidation` aplica o resultado recebido. |
| [application.port.out](src/main/java/com/cleanarchprag/application/port/out) | Operações de persistência, consulta de CEP e publicação solicitadas pelos casos de uso. |
| [adapter.in.web](src/main/java/com/cleanarchprag/adapter/in/web) | Rotas HTTP, validação e conversão entre DTOs e dados da aplicação. |
| [adapter.in.kafka](src/main/java/com/cleanarchprag/adapter/in/kafka) | Recepção e tradução do resultado de CPF. |
| [adapter.out.mongodb](src/main/java/com/cleanarchprag/adapter/out/mongodb) | Documentos MongoDB, conversões e operações com `MongoOperations`. |
| [adapter.out.feign](src/main/java/com/cleanarchprag/adapter/out/feign) | Integração HTTP com a API de endereço. |
| [adapter.out.kafka](src/main/java/com/cleanarchprag/adapter/out/kafka) | Publicação da solicitação por `KafkaTemplate`. |

**Direção das dependências.** Os adaptadores de entrada recebem as portas de entrada pelo construtor. Cada porta de entrada tem uma implementação na aplicação. Os casos de uso consomem as portas de saída, implementadas pelos adaptadores de infraestrutura.

Para adicionar uma interface de linha de comando ao cadastro, por exemplo, crie um adaptador em `adapter.in.cli`, converta os argumentos em `CustomerDetails` e chame `ManageCustomersUseCase.create`. O novo adaptador pode reutilizar o serviço registrado sem depender de `CustomerController`, de DTOs HTTP ou do MongoDB.

## Diagramas de classes

### Portas, casos de uso e adaptadores

Os diagramas usam Mermaid. Para visualizá-los, abra o README no GitHub ou em um editor Markdown com suporte a Mermaid.

As setas tracejadas com ponta aberta indicam uso. O triângulo aponta para a interface implementada. O diagrama omite a configuração do Spring para destacar as dependências de código.

```mermaid
classDiagram
    direction TB
    class ManageCustomersUseCase {
        <<interface>>
        +findAll() List~Customer~
        +findById(String id) Customer
        +create(CustomerDetails details) void
        +update(String id, CustomerDetails details) void
        +delete(String id) void
    }
    class ApplyCpfValidationUseCase {
        <<interface>>
        +apply(String id, String cpf, boolean valid) void
    }
    class AddressLookup {
        <<interface>>
        +findByZipCode(String zipCode) Address
    }
    class CustomerRepository {
        <<interface>>
        +insert(Customer customer) Customer
        +findById(String id) Optional~Customer~
        +findAll() List~Customer~
        +replace(Customer customer) boolean
        +deleteById(String id) boolean
        +updateCpfValidationIfCurrent(String id, String cpf, boolean valid) void
    }
    class CpfValidationPublisher {
        <<interface>>
        +requestValidation(Customer customer) void
    }
    CustomerController ..> ManageCustomersUseCase
    ValidatedCpfConsumer ..> ApplyCpfValidationUseCase
    ManageCustomersUseCase <|.. CustomerService
    ApplyCpfValidationUseCase <|.. ApplyCpfValidation
    CustomerService ..> AddressLookup
    CustomerService ..> CustomerRepository
    CustomerService ..> CpfValidationPublisher
    ApplyCpfValidation ..> CustomerRepository
    AddressLookup <|.. FeignAddressLookup
    CustomerRepository <|.. MongoCustomerRepository
    CpfValidationPublisher <|.. KafkaCpfValidationPublisher
```

### Domínio e representação dos dados

O CEP existe na entrada. O caso de uso resolve o endereço antes de criar ou editar o cliente. A API e o MongoDB têm representações próprias dos dados.

```mermaid
classDiagram
    direction LR
    class CustomerRequest {
        +String name
        +String cpf
        +String zipCode
        +toDetails() CustomerDetails
    }
    class CustomerDetails {
        +String name
        +String cpf
        +String zipCode
    }
    class Customer {
        +String id
        +String name
        +String cpf
        +boolean isValidCpf
        +register(String name, String cpf, Address address) Customer
        +changeDetails(String name, String cpf, Address address) Customer
    }
    class Address {
        +String street
        +String city
        +String state
    }
    class CustomerResponse {
        +from(Customer customer) CustomerResponse
    }
    class CustomerEntity {
        +from(Customer customer) CustomerEntity
        +toDomain() Customer
    }
    CustomerRequest ..> CustomerDetails : converte
    CustomerService ..> CustomerDetails : recebe
    CustomerService ..> Customer : cria ou altera
    CustomerResponse ..> Customer : lê
    CustomerEntity ..> Customer : converte
    Customer *-- "0..1" Address
    CustomerEntity *-- "0..1" AddressEntity
    CustomerResponse *-- "0..1" AddressResponse
```

O `AddressResponse` acima pertence à API HTTP. O cliente Feign tem um tipo homônimo em outro pacote. A cardinalidade opcional cobre a leitura de documentos antigos sem endereço. Novos cadastros e edições exigem endereço.

## Diagramas de sequência

Os participantes usam os nomes das implementações para mostrar o fluxo em execução. As chamadas entre camadas passam pelas portas do diagrama de classes.

### Cadastro e envio para validação

```mermaid
sequenceDiagram
    autonumber
    actor Cliente
    participant Web as CustomerController
    participant App as CustomerService
    participant CEP as FeignAddressLookup
    participant Repo as MongoCustomerRepository
    participant Pub as KafkaCpfValidationPublisher
    participant Kafka
    Cliente->>Web: POST /api/v1/customers
    Web->>App: create(CustomerDetails)
    App->>CEP: findByZipCode(zipCode)
    CEP-->>App: Address
    App->>App: Customer.register com isValidCpf=false
    App->>Repo: insert(customer)
    Repo-->>App: Customer com ID gerado
    App->>Pub: requestValidation(saved)
    Pub-)Kafka: cpf-validation-topic
    Pub-->>App: Envio iniciado
    App-->>Web: Cadastro concluído
    Web-->>Cliente: 200 sem corpo
```

O código chama `KafkaTemplate.send` depois da persistência. O retorno HTTP não confirma a entrega ao broker nem a conclusão da validação.

### Resultado de CPF e proteção contra eventos atrasados

```mermaid
sequenceDiagram
    autonumber
    participant Val as Validador externo
    participant Kafka
    participant In as ValidatedCpfConsumer
    participant App as ApplyCpfValidation
    participant Repo as MongoCustomerRepository
    participant DB as MongoDB
    Val-)Kafka: cpf-validated-topic
    Kafka->>In: CustomerMessage
    alt isValidCpf ausente
        In-->>In: Rejeita a mensagem
    else Resultado informado
        In->>App: apply(id, cpf, valid)
        alt ID ou CPF ausente ou em branco
            App-->>In: IllegalArgumentException
        else Identificação preenchida
            App->>Repo: updateCpfValidationIfCurrent(id, cpf, valid)
            Repo->>DB: updateFirst por ID e CPF
            alt Cadastro e CPF correspondem
                DB-->>Repo: Atualiza apenas isValidCpf
            else Cliente excluído ou CPF alterado
                DB-->>Repo: Nenhum documento corresponde
            end
        end
    end
```

Essa operação usa um único filtro de atualização no MongoDB. O consumidor preserva nome e endereço, dispensa nova consulta ao CEP e encerra o fluxo sem publicar outro pedido.

### Edição e exclusão concorrente

```mermaid
sequenceDiagram
    autonumber
    actor Cliente
    participant Web as CustomerController
    participant App as CustomerService
    participant Repo as MongoCustomerRepository
    participant CEP as FeignAddressLookup
    participant Pub as KafkaCpfValidationPublisher
    Cliente->>Web: PUT /api/v1/customers/{id}
    Web->>App: update(id, details)
    App->>Repo: findById(id)
    alt Cliente ausente
        App-->>Web: CustomerNotFoundException
        Web-->>Cliente: 404
    else Cliente encontrado
        App->>CEP: findByZipCode(zipCode)
        CEP-->>App: Address
        App->>App: changeDetails com isValidCpf=false
        App->>Repo: replace(changed)
        alt Documento substituído ou já idêntico
            Repo-->>App: true
            App->>Pub: requestValidation(changed)
            App-->>Web: Edição concluída
            Web-->>Cliente: 204
        else Cliente excluído durante a operação
            Repo-->>App: false
            App-->>Web: CustomerNotFoundException
            Web-->>Cliente: 404
        end
    end
```

O `PUT` solicita validação mesmo se o CPF continuar igual. A substituição exige correspondência pelo ID, de modo que uma edição atrasada não recria um cliente excluído.

### Consultas e exclusão

```mermaid
sequenceDiagram
    actor Cliente
    participant Web as CustomerController
    participant App as CustomerService
    participant Repo as MongoCustomerRepository
    alt Listar
        Cliente->>Web: GET /api/v1/customers
        Web->>App: findAll()
        App->>Repo: findAll()
        Repo-->>App: Lista de clientes
        App-->>Web: Lista de clientes
        Web-->>Cliente: 200 com lista de CustomerResponse
    else Buscar por ID
        Cliente->>Web: GET /api/v1/customers/{id}
        Web->>App: findById(id)
        App->>Repo: findById(id)
        Repo-->>App: Optional de Customer
        App-->>Web: Customer ou CustomerNotFoundException
        Web-->>Cliente: 200 ou 404
    else Excluir
        Cliente->>Web: DELETE /api/v1/customers/{id}
        Web->>App: delete(id)
        App->>Repo: deleteById(id)
        Repo-->>App: Indica se removeu um documento
        App-->>Web: Sucesso ou CustomerNotFoundException
        Web-->>Cliente: 204 ou 404
    end
```

A exclusão usa a contagem de documentos removidos para decidir entre `204` e `404`. Essas três operações acessam apenas a persistência.

## Consistência e limites

- **Gravação e publicação.** MongoDB e Kafka são operações separadas. Uma falha de envio pode deixar o cadastro gravado sem validação. Antes de repetir um `POST` após erro, confira a listagem para evitar duplicidade. Se a entrega precisar sobreviver a falhas, uma opção é registrar a solicitação junto com o cadastro e publicá-la a partir de uma outbox.
- **Duplicidade e ordem.** Reaplicar o mesmo resultado para o mesmo ID e CPF é idempotente. Se chegarem resultados divergentes para o mesmo par, prevalece a última atualização aplicada. O contrato atual não inclui versão ou ID da solicitação.
- **Dados pessoais.** As respostas HTTP e mensagens Kafka contêm CPF. Os exemplos são fictícios. O projeto não configura autenticação HTTP, autorização por cliente ou mascaramento de CPF.

## Testes e cobertura

A suíte completa usa JUnit, Mockito, MockMvc, ArchUnit, Testcontainers e Kafka embarcado. Os testes de integração inicializam MongoDB temporário e um servidor HTTP local para o CEP. Eles independem dos processos iniciados na demonstração. Sem Docker, a classe de integração é ignorada. Confira a coluna `Skipped` no resumo do Maven.

| Objetivo | Comando |
| --- | --- |
| Executar testes e empacotar | `./mvnw clean verify` |
| Verificar regras de dependência | `./mvnw -Dtest=ArchitectureTest test` |
| Testar domínio e casos de uso | `./mvnw -Dtest=CustomerTest,CustomerServiceTest,ApplyCpfValidationTest test` |
| Testar a integração com Docker | `./mvnw -Dtest=JavaCleanarchPragmaticApplicationTests test` |

O [teste de arquitetura](src/test/java/com/cleanarchprag/ArchitectureTest.java) verifica o isolamento dos adaptadores, a independência do domínio e da aplicação e a implementação das portas de entrada pelos casos de uso. Os [testes integrados](src/test/java/com/cleanarchprag/JavaCleanarchPragmaticApplicationTests.java) cobrem a resolução das portas pelo Spring, os contratos HTTP e Kafka, a persistência e os efeitos de eventos atrasados.

Para gerar o relatório de cobertura local com JaCoCo, execute o comando abaixo.

```bash
./mvnw clean org.jacoco:jacoco-maven-plugin:0.8.16:prepare-agent verify \
  org.jacoco:jacoco-maven-plugin:0.8.16:report
```

Abra `target/site/jacoco/index.html`. Os relatórios de cada classe de teste ficam em `target/surefire-reports/`. O diretório `target` é recriado por `clean`.

## Diagnóstico

| Sintoma | O que conferir |
| --- | --- |
| Maven rejeita `release 25` | Compare `java -version` e `./mvnw -v`. Ajuste `JAVA_HOME` para o JDK 25. |
| Porta ocupada ou nome de contêiner em uso | Confira `docker ps -a`. Reutilize o serviço correto ou ajuste a porta e a variável correspondente. |
| Compose avisa que `version` é obsoleto | Confira `docker compose config --services`. O serviço esperado é `mongo`. |
| MongoDB recusa a conexão ou a autenticação | Confira `docker logs cleanarch-mongo-demo`, a porta `27018` e `authSource=admin`. A configuração padrão usa `27017`. |
| A API tenta acessar `192.168.200.20` | Exporte `SPRING_KAFKA_BOOTSTRAP_SERVERS` no mesmo terminal que inicia o processo Java e reinicie a aplicação. |
| A listagem funciona, mas o cadastro falha | Teste `curl -i http://127.0.0.1:18089/address/50000000`. Verifique a URL base, o corpo JSON e a disponibilidade do Kafka. |
| CPF continua com `false` | Confira o pedido publicado, o tópico de retorno, o grupo de consumo e a coincidência de `id` e `cpf`. Sem um validador, envie o evento da demonstração. |
| O filtro de ID encontra vários cadastros | Liste os clientes com `curl -fsS "$API" \| jq` e atribua a `ID` apenas o identificador do registro de teste desejado. |
| Testes integrados ignorados | Confira `docker info` e o acesso ao daemon Docker na sessão que executa o Maven. |
