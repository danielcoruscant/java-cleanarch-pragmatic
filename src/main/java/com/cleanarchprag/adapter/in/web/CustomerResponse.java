package com.cleanarchprag.adapter.in.web;

import com.cleanarchprag.domain.model.Customer;

public record CustomerResponse(String id, String name, String cpf, boolean isValidCpf, AddressResponse address) {

    public static CustomerResponse from(Customer customer) {
        var address = customer.address();
        var response = address == null ? null : new AddressResponse(address.street(), address.city(), address.state());
        return new CustomerResponse(customer.id(), customer.name(), customer.cpf(), customer.isValidCpf(), response);
    }
}
