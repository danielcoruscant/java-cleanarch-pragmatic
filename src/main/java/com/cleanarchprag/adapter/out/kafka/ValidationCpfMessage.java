package com.cleanarchprag.adapter.out.kafka;

public record ValidationCpfMessage(String cpf, String customerId, String customerName) {
}
