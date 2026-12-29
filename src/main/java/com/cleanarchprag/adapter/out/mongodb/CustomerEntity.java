package com.cleanarchprag.adapter.out.mongodb;

import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.TypeAlias;
import org.springframework.data.mongodb.core.mapping.Document;

import com.cleanarchprag.domain.model.Address;
import com.cleanarchprag.domain.model.Customer;

@Document(collection = "customers")
@TypeAlias("com.cleanarchprag.dataprovider.repository.entity.CustomerEntity")
public record CustomerEntity(@Id String id, String name, String cpf, Boolean isValidCpf, AddressEntity address) {

    public static CustomerEntity from(Customer customer) {
        var source = customer.address();
        var address = source == null ? null : new AddressEntity(source.street(), source.city(), source.state());
        return new CustomerEntity(customer.id(), customer.name(), customer.cpf(), customer.isValidCpf(), address);
    }

    public Customer toDomain() {
        var location = address == null ? null : new Address(address.street(), address.city(), address.state());
        return new Customer(id, name, cpf, Boolean.TRUE.equals(isValidCpf), location);
    }
}
