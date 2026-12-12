package com.splitwise.expensetracker.integration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@Transactional
class ExpenseFlowIntegrationTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private ObjectMapper objectMapper;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();
    }

    @Test
    void fullSplitwiseFlow_authGroupExpensesSimplifySettleAndCsv() throws Exception {
        // 1. Unauthenticated request is rejected
        mockMvc.perform(get("/api/v1/groups"))
                .andExpect(status().isUnauthorized());

        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String aliceEmail = "alice-" + suffix + "@test.com";
        String bobEmail = "bob-" + suffix + "@test.com";
        String charlieEmail = "charlie-" + suffix + "@test.com";

        JsonNode alice = register("Alice", aliceEmail);
        JsonNode bob = register("Bob", bobEmail);
        JsonNode charlie = register("Charlie", charlieEmail);

        String aliceToken = alice.get("accessToken").asString();
        long aliceId = alice.get("userId").asLong();
        long bobId = bob.get("userId").asLong();
        long charlieId = charlie.get("userId").asLong();

        // 2. Create group and add members
        MvcResult groupRes = mockMvc.perform(post("/api/v1/groups")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Integration Trip"}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        long groupId = objectMapper.readTree(groupRes.getResponse().getContentAsString()).get("id").asLong();

        addMember(groupId, aliceToken, bobEmail);
        addMember(groupId, aliceToken, charlieEmail);

        // 3. Add 3 expenses (same 300 / 150 / 60 scenario)
        addEqualExpense(groupId, aliceToken, "Cab", "300.00", aliceId, aliceId, bobId, charlieId);
        addEqualExpense(groupId, aliceToken, "Snacks", "150.00", bobId, aliceId, bobId, charlieId);
        addEqualExpense(groupId, aliceToken, "Water", "60.00", charlieId, aliceId, bobId, charlieId);

        // 4. Verify simplified debts: Charlie -> Alice 110, Bob -> Alice 20
        mockMvc.perform(get("/api/v1/groups/" + groupId + "/balances")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.simplifiedDebts", hasSize(2)))
                .andExpect(jsonPath("$.simplifiedDebts[0].fromUserId").value(charlieId))
                .andExpect(jsonPath("$.simplifiedDebts[0].toUserId").value(aliceId))
                .andExpect(jsonPath("$.simplifiedDebts[0].amount").value(110.00))
                .andExpect(jsonPath("$.simplifiedDebts[1].fromUserId").value(bobId))
                .andExpect(jsonPath("$.simplifiedDebts[1].amount").value(20.00));

        // 5. Charlie settles 110.00 -> only Bob -> Alice 20.00 remains
        mockMvc.perform(post("/api/v1/groups/" + groupId + "/settlements")
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"payerUserId": %d, "payeeUserId": %d, "amount": 110.00}
                                """.formatted(charlieId, aliceId)))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/v1/groups/" + groupId + "/balances")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.simplifiedDebts", hasSize(1)))
                .andExpect(jsonPath("$.simplifiedDebts[0].fromUserId").value(bobId))
                .andExpect(jsonPath("$.simplifiedDebts[0].amount").value(20.00));

        // 6. Verify CSV export
        mockMvc.perform(get("/api/v1/groups/" + groupId + "/expenses/export")
                        .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(content().string(containsString("Expense ID,Date,Description")))
                .andExpect(content().string(containsString("Cab")));

        // 7. Verify refresh token rotation (old refresh token cannot be reused)
        String refreshToken = alice.get("refreshToken").asString();
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"refreshToken": "%s"}
                                """.formatted(refreshToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken", not(emptyString())));

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"refreshToken": "%s"}
                                """.formatted(refreshToken)))
                .andExpect(status().isUnauthorized());
    }

    private JsonNode register(String name, String email) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "%s", "email": "%s", "password": "password123"}
                                """.formatted(name, email)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private void addMember(long groupId, String token, String email) throws Exception {
        mockMvc.perform(post("/api/v1/groups/" + groupId + "/members")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "%s"}
                                """.formatted(email)))
                .andExpect(status().isOk());
    }

    private void addEqualExpense(long groupId, String token, String desc, String amount,
                                 long paidBy, long u1, long u2, long u3) throws Exception {
        mockMvc.perform(post("/api/v1/groups/" + groupId + "/expenses")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "description": "%s",
                                  "amount": %s,
                                  "paidByUserId": %d,
                                  "splitType": "EQUAL",
                                  "splits": [{"userId": %d}, {"userId": %d}, {"userId": %d}]
                                }
                                """.formatted(desc, amount, paidBy, u1, u2, u3)))
                .andExpect(status().isCreated());
    }
}
