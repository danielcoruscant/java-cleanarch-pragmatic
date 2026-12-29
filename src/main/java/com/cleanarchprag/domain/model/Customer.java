package com.cleanarchprag.domain.model;

import java.util.Objects;

public record Customer(String id, String name, String cpf, boolean isValidCpf, Address address) {

    public static Customer register(String name, String cpf, Address address) {
        return pendingValidation(null, name, cpf, address);
    }

    public Customer changeDetails(String name, String cpf, Address address) {
        return pendingValidation(id, name, cpf, address);
    }

    private static Customer pendingValidation(String id, String name, String cpf, Address address) {
        if (name == null || name.isBlank() || cpf == null || cpf.isBlank()) {
            throw new IllegalArgumentException("Name and CPF are required");
        }
        return new Customer(id, name, cpf, false, Objects.requireNonNull(address, "Address is required"));
    }
}
