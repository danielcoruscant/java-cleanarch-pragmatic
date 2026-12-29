package com.cleanarchprag.application.port.in;

public interface ApplyCpfValidationUseCase {

    void apply(String id, String cpf, boolean valid);
}
