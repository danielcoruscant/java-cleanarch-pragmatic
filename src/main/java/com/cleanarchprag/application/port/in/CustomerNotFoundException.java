package com.cleanarchprag.application.port.in;

public class CustomerNotFoundException extends RuntimeException {

    public CustomerNotFoundException(String id) {
        super("Customer not found: " + id);
    }
}
