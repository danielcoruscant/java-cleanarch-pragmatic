package com.cleanarchprag.adapter.in.kafka;

import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import com.cleanarchprag.application.port.in.ApplyCpfValidationUseCase;

@Component
class ValidatedCpfConsumer {

    private final ApplyCpfValidationUseCase validation;

    ValidatedCpfConsumer(ApplyCpfValidationUseCase validation) {
        this.validation = validation;
    }

    @KafkaListener(topics = "cpf-validated-topic")
    public void receive(CustomerMessage message) {
        if (message.isValidCpf() == null) {
            throw new IllegalArgumentException("CPF validation result is required");
        }
        validation.apply(message.id(), message.cpf(), message.isValidCpf());
    }
}
