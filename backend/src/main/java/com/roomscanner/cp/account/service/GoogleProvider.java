package com.roomscanner.cp.account.service;

import com.roomscanner.cp.account.dto.GoogleData.*;
import com.roomscanner.cp.shared.error.ApiException;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.ObjectMapper;

@Component
@Profile("google")
class GoogleProvider {
    private final String client;
    private final String secret;
    private final GoogleTokens tokens;
    private final ObjectMapper json;
    private final HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER)
            .connectTimeout(Duration.ofSeconds(3)).build();

    GoogleProvider(@Value("${CP_GOOGLE_CLIENT_ID}") String client, @Value("${CP_GOOGLE_CLIENT_SECRET}") String secret,
                   GoogleTokens tokens, ObjectMapper json) {
        if (client.isBlank() || secret.isBlank()) throw new IllegalArgumentException("Missing Google client settings");
        this.client = client;
        this.secret = secret;
        this.tokens = tokens;
        this.json = json;
    }

    URI authorize(String state, State data) {
        String challenge = Base64.getUrlEncoder().withoutPadding().encodeToString(AuthService.digest(data.verifier()));
        return UriComponentsBuilder.fromUriString("https://accounts.google.com/o/oauth2/v2/auth")
                .queryParam("response_type","code").queryParam("scope","openid email profile")
                .queryParam("client_id","{client}").queryParam("redirect_uri","{redirect}")
                .queryParam("state",state).queryParam("nonce",data.nonce())
                .queryParam("code_challenge_method","S256").queryParam("code_challenge",challenge)
                .encode().buildAndExpand(client, data.redirectUri()).toUri();
    }

    Identity exchange(String code, State state) {
        var request = HttpRequest.newBuilder(URI.create("https://oauth2.googleapis.com/token"))
                .timeout(Duration.ofSeconds(6)).header("Content-Type","application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form(code, state))).build();
        try {
            var response = http.send(request, HttpResponse.BodyHandlers.limiting(HttpResponse.BodyHandlers.ofByteArray(), 65536));
            if (response.statusCode() == 400) throw failed();
            if (response.statusCode() != 200) throw unavailable();
            var id = json.readTree(response.body()).path("id_token");
            if (!id.isString()) throw failed();
            return tokens.verify(id.asString(), state.nonce());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw unavailable();
        } catch (IOException | tools.jackson.core.JacksonException ex) {
            throw unavailable();
        }
    }

    String form(String code, State state) {
        var fields = new StringJoiner("&");
        Map.of("grant_type","authorization_code","client_id",client,"client_secret",secret,
                "redirect_uri",state.redirectUri(),"code",code,"code_verifier",state.verifier())
                .forEach((k,v) -> fields.add(k + "=" + URLEncoder.encode(v, StandardCharsets.UTF_8)));
        return fields.toString();
    }

    static ApiException failed() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "SSO_FAILED", "Restart Google sign-in.");
    }

    static ApiException unavailable() {
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "SSO_UNAVAILABLE", "Restart Google sign-in later.");
    }

    @PreDestroy
    void close() { http.close(); }
}
