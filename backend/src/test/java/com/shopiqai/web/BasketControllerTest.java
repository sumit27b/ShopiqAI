package com.shopiqai.web;

import com.shopiqai.basket.BasketRequest;
import com.shopiqai.basket.BasketService;
import com.shopiqai.config.AppProperties;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Regression: a JSON body that omits optional fields must be accepted. An earlier primitive
 * boolean for a requirement made the endpoint answer 400 when the client simply left it out.
 */
@WebMvcTest(BasketController.class)
class BasketControllerTest {

    /** The web slice does not register @ConfigurationProperties beans, but WebConfig needs AppProperties. */
    @TestConfiguration
    @EnableConfigurationProperties(AppProperties.class)
    static class PropertiesConfig {
    }

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private BasketService basket;

    @Test
    void omittedOptionalFieldsAreAcceptedAndMeanNoRequirementOrCategory() throws Exception {
        mvc.perform(post("/api/basket")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"budget\": 5000, \"priorities\": [\"battery\"]}"))
                .andExpect(status().isOk());

        ArgumentCaptor<BasketRequest> captor = ArgumentCaptor.forClass(BasketRequest.class);
        verify(basket).build(captor.capture());
        assertThat(captor.getValue().category()).isNull();
        assertThat(captor.getValue().requirements()).isEmpty();
        assertThat(captor.getValue().priorities()).containsExactly("battery");
    }

    @Test
    void categoryAndRequirementsArePassedThrough() throws Exception {
        mvc.perform(post("/api/basket")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\": \"headphones\", \"budget\": 5000, "
                                + "\"requirements\": {\"anc\": true, \"battery_hours\": 20}}"))
                .andExpect(status().isOk());

        ArgumentCaptor<BasketRequest> captor = ArgumentCaptor.forClass(BasketRequest.class);
        verify(basket).build(captor.capture());
        assertThat(captor.getValue().category()).isEqualTo("headphones");
        assertThat(captor.getValue().requirements()).containsEntry("anc", true).containsEntry("battery_hours", 20);
    }

    @Test
    void nonPositiveBudgetIsRejectedBeforeReachingTheService() throws Exception {
        mvc.perform(post("/api/basket")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"budget\": 0}"))
                .andExpect(status().isBadRequest());
    }
}
