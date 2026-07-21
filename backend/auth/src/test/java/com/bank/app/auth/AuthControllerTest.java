package com.bank.app.auth;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestAuthConfig.class)
class AuthControllerTest {

  @Autowired
  private MockMvc mockMvc;

  @Test
  void loginShouldSetRefreshTokenCookie() throws Exception {
    var registerBody = """
        {"email":"cookie-test@test.com","firstName":"John","lastName":"Doe","password":"Pass1234!"}
        """;
    var loginBody = """
        {"email":"cookie-test@test.com","password":"Pass1234!"}
        """;

    // First register
    mockMvc.perform(post("/api/auth/register")
            .contentType(MediaType.APPLICATION_JSON)
            .content(registerBody))
        .andExpect(status().isCreated());

    // Login and check cookie
    mockMvc.perform(post("/api/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .content(loginBody))
        .andExpect(status().isOk())
        .andExpect(cookie().exists("refresh_token"))
        .andExpect(cookie().httpOnly("refresh_token", true))
        .andExpect(cookie().path("refresh_token", "/api/auth"))
        .andExpect(cookie().secure("refresh_token", false))
        .andExpect(jsonPath("$.accessToken").exists())
        .andExpect(jsonPath("$.refreshToken").isEmpty());
  }

  @Test
  void refreshShouldReadFromCookie() throws Exception {
    var registerBody = """
        {"email":"cookie-refresh-test@test.com","firstName":"Jane","lastName":"Doe","password":"Pass1234!"}
        """;
    var loginBody = """
        {"email":"cookie-refresh-test@test.com","password":"Pass1234!"}
        """;

    // Register
    mockMvc.perform(post("/api/auth/register")
            .contentType(MediaType.APPLICATION_JSON)
            .content(registerBody))
        .andExpect(status().isCreated());

    // Login to get the refresh token cookie
    var result = mockMvc.perform(post("/api/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .content(loginBody))
        .andReturn();

    var refreshTokenCookie = result.getResponse().getCookie("refresh_token");

    // Refresh using the cookie (no body)
    mockMvc.perform(post("/api/auth/refresh")
            .cookie(refreshTokenCookie))
        .andExpect(status().isOk())
        .andExpect(cookie().exists("refresh_token"))
        .andExpect(jsonPath("$.accessToken").exists())
        .andExpect(jsonPath("$.refreshToken").isEmpty());
  }
}
