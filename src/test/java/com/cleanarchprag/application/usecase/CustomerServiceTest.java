package com.cleanarchprag.application.usecase;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.cleanarchprag.application.port.in.CustomerDetails;
import com.cleanarchprag.application.port.in.CustomerNotFoundException;
import com.cleanarchprag.application.port.out.AddressLookup;
import com.cleanarchprag.application.port.out.CpfValidationPublisher;
import com.cleanarchprag.application.port.out.CustomerRepository;
import com.cleanarchprag.domain.model.Address;
import com.cleanarchprag.domain.model.Customer;

@ExtendWith(MockitoExtension.class)
class CustomerServiceTest {

    private static final CustomerDetails DETAILS = new CustomerDetails("Maria", "111", "50000");
    private static final Address ADDRESS = new Address("Rua A", "Recife", "PE");
    private static final Customer SAVED = new Customer("1", "Maria", "111", false, ADDRESS);

    @Mock CustomerRepository customers;
    @Mock AddressLookup addresses;
    @Mock CpfValidationPublisher publisher;
    @InjectMocks CustomerService service;

    @Test
    void requestsValidationWithGeneratedIdAfterInsert() {
        var pending = new Customer(null, "Maria", "111", false, ADDRESS);
        when(addresses.findByZipCode("50000")).thenReturn(ADDRESS);
        when(customers.insert(pending)).thenReturn(SAVED);

        service.create(DETAILS);

        var order = inOrder(customers, publisher);
        order.verify(customers).insert(pending);
        order.verify(publisher).requestValidation(SAVED);
    }

    @Test
    void doesNotPersistOrPublishWhenAddressLookupFails() {
        when(addresses.findByZipCode("50000")).thenThrow(new IllegalStateException("Unavailable"));

        assertThatThrownBy(() -> service.create(DETAILS)).isInstanceOf(IllegalStateException.class);

        verifyNoInteractions(customers, publisher);
    }

    @Test
    void doesNotPublishWhenInsertFails() {
        when(addresses.findByZipCode("50000")).thenReturn(ADDRESS);
        when(customers.insert(Customer.register("Maria", "111", ADDRESS)))
                .thenThrow(new IllegalStateException("Write failed"));

        assertThatThrownBy(() -> service.create(DETAILS)).isInstanceOf(IllegalStateException.class);

        verifyNoInteractions(publisher);
    }

    @Test
    void resetsValidationAndPersistsBeforePublishingOnUpdate() {
        var original = new Customer("1", "Ana", "222", true, ADDRESS);
        when(customers.findById("1")).thenReturn(Optional.of(original));
        when(addresses.findByZipCode("50000")).thenReturn(ADDRESS);
        when(customers.replace(SAVED)).thenReturn(true);

        service.update("1", DETAILS);

        var order = inOrder(customers, publisher);
        order.verify(customers).findById("1");
        order.verify(customers).replace(SAVED);
        order.verify(publisher).requestValidation(SAVED);
        verifyNoMoreInteractions(customers, publisher);
    }

    @Test
    void stopsBeforeAddressLookupWhenCustomerIsMissing() {
        assertThatThrownBy(() -> service.update("missing", DETAILS)).isInstanceOf(CustomerNotFoundException.class);

        verify(customers).findById("missing");
        verifyNoMoreInteractions(customers);
        verifyNoInteractions(addresses, publisher);
    }

    @Test
    void doesNotPublishIfCustomerWasDeletedDuringAddressLookup() {
        when(customers.findById("1")).thenReturn(Optional.of(SAVED));
        when(addresses.findByZipCode("50000")).thenReturn(ADDRESS);
        when(customers.replace(SAVED)).thenReturn(false);

        assertThatThrownBy(() -> service.update("1", DETAILS)).isInstanceOf(CustomerNotFoundException.class);

        verifyNoInteractions(publisher);
    }

    @Test
    void reportsMissingCustomerOnDeleteWithoutPreloadingIt() {
        assertThatThrownBy(() -> service.delete("missing")).isInstanceOf(CustomerNotFoundException.class);

        verify(customers).deleteById("missing");
        verifyNoMoreInteractions(customers);
    }
}
