package com.cleanarchprag.adapter.in.web;

import com.cleanarchprag.application.port.in.CustomerDetails;

import jakarta.validation.constraints.NotBlank;

public record CustomerRequest(@NotBlank String name, @NotBlank String cpf, @NotBlank String zipCode) {

    public CustomerDetails toDetails() {
        return new CustomerDetails(name, cpf, zipCode);
    }
}
