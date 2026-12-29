# Cadastro de clientes

Aplicação Java 25 com Spring Boot, MongoDB, OpenFeign e Kafka. O projeto usa Clean Architecture em um único módulo Maven. O domínio e os casos de uso compilam apenas com o JDK.

## Organização dos pacotes

| Pacote em `com.cleanarchprag` | Responsabilidade |
| --- | --- |
| `domain.model` | `Customer` e `Address` representam o cliente, seu endereço e as regras de cadastro e edição. |
| `application.port.in` | `ManageCustomersUseCase` define as operações de clientes. `ApplyCpfValidationUseCase` recebe o resultado da validação. |
| `application.usecase` | `CustomerService` coordena o cadastro, as consultas, a edição e a exclusão. `ApplyCpfValidation` aplica o resultado assíncrono. |
| `application.port.out` | `CustomerRepository`, `AddressLookup` e `CpfValidationPublisher` definem as operações externas usadas pelos casos de uso. |
| `adapter.in.web` | Recebe requisições HTTP, valida os dados e traduz as respostas da aplicação. |
| `adapter.in.kafka` | Consome o resultado da validação de CPF. |
| `adapter.out.mongodb` | Persiste clientes e converte documentos em objetos de domínio. |
| `adapter.out.feign` | Consulta endereços pelo CEP via HTTP. |
| `adapter.out.kafka` | Publica solicitações de validação de CPF. |
| `configuration` | `CustomerConfig` conecta as implementações das portas aos casos de uso com Spring. |

Os adaptadores de entrada traduzem requisições HTTP e mensagens Kafka e chamam as interfaces de `application.port.in` recebidas pelo construtor. Os serviços em `application.usecase` implementam essas interfaces. Os adaptadores de saída implementam as interfaces de `application.port.out`.

| Adaptador de entrada | Porta consumida | Serviço que implementa a porta |
| --- | --- | --- |
| `CustomerController` | `ManageCustomersUseCase` | `CustomerService` |
| `ValidatedCpfConsumer` | `ApplyCpfValidationUseCase` | `ApplyCpfValidation` |

`CustomerConfig` registra um único serviço por porta de entrada. Um novo adaptador pode receber a mesma porta pelo construtor e reutilizar o caso de uso.

O contrato de cadastro inclui os dados de entrada (`CustomerDetails`) e o erro de cliente inexistente (`CustomerNotFoundException`). O adaptador HTTP traduz esse erro para HTTP 404.

Cada adaptador mantém seus DTOs, mensagens ou documentos no próprio pacote. Os testes seguem a mesma estrutura. As regras do [ArchUnit](src/test/java/com/cleanarchprag/ArchitectureTest.java) verificam se apenas os casos de uso implementam as portas de entrada, se os adaptadores estão isolados entre si e se o domínio e a aplicação permanecem independentes dos frameworks.

## Contratos e fluxo de validação

A base HTTP é `/api/v1/customers`. O corpo de criação e edição exige `name`, `cpf` e `zipCode`. A API mantém HTTP 200 para criação e consultas, 204 para edição e exclusão, 400 para campos obrigatórios inválidos e 404 quando o cliente solicitado não existe.

1. O cadastro ou a edição consulta o endereço pelo CEP e grava o cliente na coleção `customers` com `isValidCpf=false`. A anotação `@TypeAlias` preserva o valor de `_class` dos documentos existentes.
2. Após a gravação, o produtor envia `cpf`, `customerId` e `customerName` a `cpf-validation-topic`. O mapeamento no YAML preserva o cabeçalho de tipo anterior.
3. O consumidor de `cpf-validated-topic` usa `id`, `cpf` e `isValidCpf`. Uma operação atômica do MongoDB altera somente `isValidCpf` quando o ID e o CPF ainda correspondem ao cadastro. Resultados repetidos com o mesmo valor são idempotentes. O consumo não consulta o CEP nem publica outra solicitação.

A gravação no MongoDB e a publicação assíncrona no Kafka são operações separadas. Se a publicação falhar, o cadastro pode ficar sem validação. Para exigir entrega após falhas, uma evolução possível é persistir a solicitação junto ao cadastro e reenviá-la por meio de uma outbox. O contrato atual também não distingue duas solicitações relativas ao mesmo ID e CPF.

## Execução e testes

Use o JDK 25 e o Maven Wrapper. Execute a suíte e gere o JAR com o comando abaixo.

```sh
./mvnw clean verify
```

Com Docker disponível, os testes integrados criam um MongoDB temporário com Testcontainers, sobem um Kafka embarcado e simulam a API de CEP em HTTP local. Sem Docker, os testes integrados são ignorados. Os testes unitários, de MVC e de arquitetura continuam disponíveis.

Para gerar o [relatório de cobertura](target/site/jacoco/index.html), execute o JaCoCo junto com a suíte.

```sh
./mvnw clean org.jacoco:jacoco-maven-plugin:0.8.16:prepare-agent verify \
  org.jacoco:jacoco-maven-plugin:0.8.16:report
```

Para executar a aplicação, ajuste `SPRING_MONGODB_URI`, `SPRING_KAFKA_BOOTSTRAP_SERVERS` e `API_CLIENT_ADDRESS_URL` conforme o ambiente. Os valores padrão estão em [application.yaml](src/main/resources/application.yaml). O Compose inclui o MongoDB. O broker Kafka e o serviço de validação de CPF são externos.

```sh
docker compose up -d mongo
./mvnw spring-boot:run
```
