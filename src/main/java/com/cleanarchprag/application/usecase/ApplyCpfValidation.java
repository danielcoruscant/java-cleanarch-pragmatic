package com.cleanarchprag.application.usecase;

import com.cleanarchprag.application.port.in.ApplyCpfValidationUseCase;
import com.cleanarchprag.application.port.out.CustomerRepository;

public class ApplyCpfValidation implements ApplyCpfValidationUseCase {

    private final CustomerRepository customers;

    public ApplyCpfValidation(CustomerRepository customers) {
        this.customers = customers;
    }

    @Override
    public void apply(String id, String cpf, boolean valid) {
        if (id == null || id.isBlank() || cpf == null || cpf.isBlank()) {
            throw new IllegalArgumentException("Customer id and CPF are required");
        }
        customers.updateCpfValidationIfCurrent(id, cpf, valid);
    }
}
