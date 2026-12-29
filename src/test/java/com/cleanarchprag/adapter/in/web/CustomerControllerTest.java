package com.cleanarchprag.adapter.in.web;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.cleanarchprag.application.port.in.CustomerDetails;
import com.cleanarchprag.application.port.in.CustomerNotFoundException;
import com.cleanarchprag.application.port.in.ManageCustomersUseCase;
import com.cleanarchprag.domain.model.Customer;

class CustomerControllerTest {

    private static final String URL = "/api/v1/customers";
    private final ManageCustomersUseCase customers = mock(ManageCustomersUseCase.class);
    private final MockMvc api = MockMvcBuilders.standaloneSetup(new CustomerController(customers)).build();

    @Test
    void passesCustomerDetailsToInputPort() throws Exception {
        var body = """
                {"name":"Ana","cpf":"111","zipCode":"50000"}
                """;
        api.perform(post(URL).contentType(APPLICATION_JSON).content(body)).andExpect(status().isOk());
        api.perform(put(URL + "/1").contentType(APPLICATION_JSON).content(body)).andExpect(status().isNoContent());

        var details = new CustomerDetails("Ana", "111", "50000");
        verify(customers).create(details);
        verify(customers).update("1", details);
        verifyNoMoreInteractions(customers);
    }

    @Test
    void looksUpCustomerOnlyOnce() throws Exception {
        when(customers.findById("1")).thenReturn(new Customer("1", "Ana", "111", false, null));

        api.perform(get(URL + "/1")).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Ana"))
                .andExpect(jsonPath("$.isValidCpf").value(false));

        verify(customers).findById("1");
        verifyNoMoreInteractions(customers);
    }

    @Test
    void returnsNotFoundForMissingCustomers() throws Exception {
        var missing = new CustomerNotFoundException("missing");
        when(customers.findById("missing")).thenThrow(missing);
        doThrow(missing).when(customers).update("missing", new CustomerDetails("Ana", "111", "50000"));
        doThrow(missing).when(customers).delete("missing");

        api.perform(get(URL + "/missing")).andExpect(status().isNotFound());
        api.perform(put(URL + "/missing").contentType(APPLICATION_JSON).content("""
                {"name":"Ana","cpf":"111","zipCode":"50000"}
                """)).andExpect(status().isNotFound());
        api.perform(delete(URL + "/missing")).andExpect(status().isNotFound());
    }

    @Test
    void rejectsInvalidInputBeforeCallingInputPort() throws Exception {
        api.perform(post(URL).contentType(APPLICATION_JSON).content("""
                {"name":"Ana","cpf":"111","zipCode":" "}
                """)).andExpect(status().isBadRequest());
        api.perform(put(URL + "/1").contentType(APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(customers);
    }
}
