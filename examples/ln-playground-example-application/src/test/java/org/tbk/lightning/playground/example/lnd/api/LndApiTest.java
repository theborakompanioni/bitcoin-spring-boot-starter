package org.tbk.lightning.playground.example.lnd.api;

import org.junit.jupiter.api.Test;
import org.lightningj.lnd.wrapper.SynchronousLndAPI;
import org.lightningj.lnd.wrapper.message.Invoice;
import org.lightningj.lnd.wrapper.message.PaymentHash;
import org.mockito.ArgumentCaptor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.json.JsonMapper;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class LndApiTest {

    @Test
    void itShouldBindPaymentHashOfInvoiceLookup() throws Exception {
        SynchronousLndAPI lndApi = mock(SynchronousLndAPI.class);
        when(lndApi.lookupInvoice(any(PaymentHash.class))).thenReturn(new Invoice());

        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new LndApi(lndApi, JsonMapper.builder().build())).build();

        mockMvc.perform(get("/api/v1/lnd/invoice/{hash}", "00ff"))
                .andExpect(status().isOk());

        ArgumentCaptor<PaymentHash> captor = ArgumentCaptor.forClass(PaymentHash.class);
        verify(lndApi).lookupInvoice(captor.capture());
        assertThat(captor.getValue().getRHashStr(), is("00ff"));
    }
}
