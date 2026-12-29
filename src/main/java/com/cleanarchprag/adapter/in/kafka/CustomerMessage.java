package com.cleanarchprag.adapter.in.kafka;

public record CustomerMessage(String id, String name, String cpf, String zipCode, Boolean isValidCpf) {
}
