package com.cleanarchprag;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.bson.Document;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.cleanarchprag.application.port.in.ApplyCpfValidationUseCase;
import com.cleanarchprag.application.port.in.ManageCustomersUseCase;
import com.cleanarchprag.application.port.out.CustomerRepository;
import com.cleanarchprag.application.usecase.ApplyCpfValidation;
import com.cleanarchprag.application.usecase.CustomerService;
import com.cleanarchprag.domain.model.Address;
import com.cleanarchprag.domain.model.Customer;
import com.sun.net.httpserver.HttpServer;

import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(properties = {"logging.level.org.apache.kafka=WARN", "logging.level.kafka=WARN"})
@AutoConfigureMockMvc
@EmbeddedKafka(partitions = 1, topics = {"cpf-validation-topic", "cpf-validated-topic"})
@Testcontainers(disabledWithoutDocker = true)
@DirtiesContext
class JavaCleanarchPragmaticApplicationTests {

    private static final String CUSTOMERS = "/api/v1/customers";
    private static final String REQUESTS = "cpf-validation-topic";

    @Container
    static final GenericContainer<?> mongo = new GenericContainer<>("mongo:latest").withExposedPorts(27017);

    private static HttpServer addresses;

    @DynamicPropertySource
    static void configureDependencies(DynamicPropertyRegistry registry) throws IOException {
        addresses = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        stubAddress("50000", """
                {"street":"Rua A","city":"Recife","state":"PE"}
                """);
        stubAddress("01000", """
                {"street":"Rua B","city":"São Paulo","state":"SP"}
                """);
        addresses.start();
        registry.add("api.client.address.url", () -> "http://127.0.0.1:" + addresses.getAddress().getPort() + "/address");
        registry.add("spring.mongodb.uri",
                () -> "mongodb://" + mongo.getHost() + ":" + mongo.getMappedPort(27017) + "/customers_test");
    }

    private static void stubAddress(String zipCode, String json) {
        addresses.createContext("/address/" + zipCode, exchange -> {
            try (exchange) {
                var body = json.getBytes(UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
            }
        });
    }

    @AfterAll
    static void stopAddressServer() {
        if (addresses != null) {
            addresses.stop(0);
        }
    }

    @Autowired
    MockMvc api;

    @Autowired
    CustomerRepository customers;

    @Autowired
    MongoOperations database;

    @Autowired
    KafkaTemplate<String, Object> kafka;

    @Autowired
    EmbeddedKafkaBroker broker;

    @Autowired
    JsonMapper json;

    @Test
    void eachInputPortHasExactlyOneApplicationService(@Autowired List<ManageCustomersUseCase> management,
            @Autowired List<ApplyCpfValidationUseCase> validation) {
        assertThat(management).singleElement().isInstanceOf(CustomerService.class);
        assertThat(validation).singleElement().isInstanceOf(ApplyCpfValidation.class);
    }

    @Test
    void validatesCpfWithoutRewritingCustomerOrRequestingAnotherValidation() throws Exception {
        var props = KafkaTestUtils.consumerProps(broker, "validation-test", false);
        try (var consumer = new KafkaConsumer<>(props, new StringDeserializer(), new StringDeserializer())) {
            broker.consumeFromAnEmbeddedTopic(consumer, REQUESTS);
            var id = createCustomer(consumer);
            validateCpf(id);
            changeCpf(consumer, id);
        }
    }

    private String createCustomer(KafkaConsumer<String, String> consumer) throws Exception {
        api.perform(post(CUSTOMERS).contentType(APPLICATION_JSON).content("""
                {"name":"Maria","cpf":"111","zipCode":"50000"}
                """)).andExpect(status().isOk());

        var request = KafkaTestUtils.getSingleRecord(consumer, REQUESTS, Duration.ofSeconds(10));
        assertThat(new String(request.headers().lastHeader("__TypeId__").value(), UTF_8))
                .isEqualTo("com.cleanarchprag.entrypoint.event.message.ValidationCpfMessage");
        var body = json.readTree(request.value());
        var id = body.get("customerId").asString();
        assertThat(id).isNotBlank();
        var document = database.getCollection("customers").find(new Document("cpf", "111")).first();
        assertThat(document).containsEntry("_class", "com.cleanarchprag.dataprovider.repository.entity.CustomerEntity");
        assertThat(body.get("cpf").asString()).isEqualTo("111");
        assertThat(body.get("customerName").asString()).isEqualTo("Maria");
        api.perform(get(CUSTOMERS)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(id))
                .andExpect(jsonPath("$[0].isValidCpf").value(false));
        return id;
    }

    private void validateCpf(String id) throws Exception {
        kafka.send("cpf-validated-topic", Map.of("id", id, "cpf", "111", "name", "Old",
                "zipCode", "00000", "isValidCpf", true)).get(10, TimeUnit.SECONDS);
        await().atMost(Duration.ofSeconds(15)).until(() -> customers.findById(id).orElseThrow().isValidCpf());

        api.perform(get(CUSTOMERS + "/{id}", id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Maria"))
                .andExpect(jsonPath("$.address.city").value("Recife"))
                .andExpect(jsonPath("$.isValidCpf").value(true));
    }

    private void changeCpf(KafkaConsumer<String, String> consumer, String id) throws Exception {
        api.perform(put(CUSTOMERS + "/{id}", id).contentType(APPLICATION_JSON).content("""
                {"name":"Ana","cpf":"222","zipCode":"01000"}
                """)).andExpect(status().isNoContent());
        var update = KafkaTestUtils.getSingleRecord(consumer, REQUESTS, Duration.ofSeconds(10));
        assertThat(json.readTree(update.value()).get("cpf").asString()).isEqualTo("222");

        customers.updateCpfValidationIfCurrent(id, "111", true);
        var changed = customers.findById(id).orElseThrow();
        assertThat(changed.isValidCpf()).isFalse();
        assertThat(changed.address().city()).isEqualTo("São Paulo");
    }

    @Test
    void deletingCustomerPreventsLateWritesFromRecreatingIt() throws Exception {
        var saved = customers.insert(Customer.register("Ana", "333", new Address("Rua A", "Recife", "PE")));
        var id = saved.id();
        api.perform(delete(CUSTOMERS + "/{id}", id)).andExpect(status().isNoContent());
        api.perform(delete(CUSTOMERS + "/{id}", id)).andExpect(status().isNotFound());
        customers.updateCpfValidationIfCurrent(id, "333", true);
        assertThat(customers.replace(saved)).isFalse();
        api.perform(get(CUSTOMERS + "/{id}", id)).andExpect(status().isNotFound());
    }
}
