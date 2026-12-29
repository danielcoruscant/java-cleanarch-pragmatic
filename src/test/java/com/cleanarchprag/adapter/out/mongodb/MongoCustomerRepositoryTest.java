package com.cleanarchprag.adapter.out.mongodb;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.MongoOperations;

import com.cleanarchprag.domain.model.Address;
import com.cleanarchprag.domain.model.Customer;

class MongoCustomerRepositoryTest {

    private final MongoOperations mongo = mock(MongoOperations.class);
    private final MongoCustomerRepository customers = new MongoCustomerRepository(mongo);

    @Test
    void mapsStoredCustomersAndAcceptsOlderDocumentsWithMissingFields() {
        var address = new AddressEntity("Rua A", "Recife", "PE");
        when(mongo.findAll(CustomerEntity.class)).thenReturn(List.of(
                new CustomerEntity("1", "Maria", "111", true, address),
                new CustomerEntity("2", "Ana", "222", null, null)));

        assertThat(customers.findAll()).containsExactly(
                new Customer("1", "Maria", "111", true, new Address("Rua A", "Recife", "PE")),
                new Customer("2", "Ana", "222", false, null));
    }

    @Test
    void returnsEmptyListWhenNoCustomersExist() {
        when(mongo.findAll(CustomerEntity.class)).thenReturn(List.of());

        assertThat(customers.findAll()).isEmpty();
    }
}
