package com.cleanarchprag.adapter.out.kafka;

import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import com.cleanarchprag.application.port.out.CpfValidationPublisher;
import com.cleanarchprag.domain.model.Customer;

@Component
class KafkaCpfValidationPublisher implements CpfValidationPublisher {

    private final KafkaTemplate<String, ValidationCpfMessage> kafka;

    KafkaCpfValidationPublisher(KafkaTemplate<String, ValidationCpfMessage> kafka) {
        this.kafka = kafka;
    }

    @Override
    public void requestValidation(Customer customer) {
        var message = new ValidationCpfMessage(customer.cpf(), customer.id(), customer.name());
        kafka.send("cpf-validation-topic", message);
    }
}
