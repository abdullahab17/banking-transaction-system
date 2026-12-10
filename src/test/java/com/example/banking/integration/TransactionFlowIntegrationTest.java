package com.example.banking.integration;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class TransactionFlowIntegrationTest {

    @Autowired
    private MockMvc mvc;

    private String registerAndGetToken() throws Exception {
        String body = mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Test User","email":"%s","password":"Passw0rd123"}
                                """.formatted("u-" + UUID.randomUUID() + "@example.com")))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.token");
    }

    private String[] createAccount(String token) throws Exception {
        String body = mvc.perform(post("/api/v1/accounts").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"currency\":\"EUR\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Number id = JsonPath.read(body, "$.id");
        String number = JsonPath.read(body, "$.accountNumber");
        return new String[]{String.valueOf(id.longValue()), number};
    }

    private void deposit(String token, String accountId, String amount) throws Exception {
        mvc.perform(post("/api/v1/accounts/" + accountId + "/deposits")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":" + amount + ",\"description\":\"test deposit\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("COMPLETED"));
    }

    @Test
    @DisplayName("Deposit then transfer updates both balances and history")
    void depositAndTransferFlow() throws Exception {
        String tokenA = registerAndGetToken();
        String tokenB = registerAndGetToken();
        String[] accA = createAccount(tokenA);
        String[] accB = createAccount(tokenB);

        deposit(tokenA, accA[0], "500.00");

        mvc.perform(post("/api/v1/transfers").header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sourceAccountId":%s,"targetAccountNumber":"%s","amount":200.00,"description":"rent"}
                                """.formatted(accA[0], accB[1])))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("TRANSFER"))
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.riskLevel").value("LOW"));

        mvc.perform(get("/api/v1/accounts/" + accA[0]).header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(300.0));
        mvc.perform(get("/api/v1/accounts/" + accB[0]).header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(200.0));

        mvc.perform(get("/api/v1/accounts/" + accA[0] + "/transactions")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].type").value("TRANSFER"));
    }

    @Test
    @DisplayName("Transfer above the balance returns 422 and moves no money")
    void insufficientFunds() throws Exception {
        String tokenA = registerAndGetToken();
        String tokenB = registerAndGetToken();
        String[] accA = createAccount(tokenA);
        String[] accB = createAccount(tokenB);
        deposit(tokenA, accA[0], "100.00");

        mvc.perform(post("/api/v1/transfers").header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sourceAccountId":%s,"targetAccountNumber":"%s","amount":1000.00}
                                """.formatted(accA[0], accB[1])))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message").value("Insufficient funds"));

        mvc.perform(get("/api/v1/accounts/" + accA[0]).header("Authorization", "Bearer " + tokenA))
                .andExpect(jsonPath("$.balance").value(100.0));
    }

    @Test
    @DisplayName("A user cannot see or use another user's account")
    void ownershipIsEnforced() throws Exception {
        String tokenA = registerAndGetToken();
        String tokenB = registerAndGetToken();
        String[] accA = createAccount(tokenA);

        mvc.perform(get("/api/v1/accounts/" + accA[0]).header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/accounts/" + accA[0] + "/deposits")
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"amount\":10.00}"))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Invalid amounts are rejected with 400")
    void invalidAmountsRejected() throws Exception {
        String token = registerAndGetToken();
        String[] acc = createAccount(token);

        mvc.perform(post("/api/v1/accounts/" + acc[0] + "/deposits")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"amount\":-5}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.amount").exists());

        mvc.perform(post("/api/v1/accounts/" + acc[0] + "/deposits")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"amount\":1.234}"))
                .andExpect(status().isBadRequest());

        mvc.perform(post("/api/v1/accounts/" + acc[0] + "/deposits")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("not json"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Withdrawal reduces the balance")
    void withdrawalWorks() throws Exception {
        String token = registerAndGetToken();
        String[] acc = createAccount(token);
        deposit(token, acc[0], "250.00");

        mvc.perform(post("/api/v1/accounts/" + acc[0] + "/withdrawals")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"amount\":50.00}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("WITHDRAWAL"));

        mvc.perform(get("/api/v1/accounts/" + acc[0]).header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.balance").value(200.0));
    }
}
