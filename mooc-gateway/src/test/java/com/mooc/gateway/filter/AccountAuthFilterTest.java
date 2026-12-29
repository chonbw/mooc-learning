package com.mooc.gateway.filter;

import com.mooc.authsdk.gateway.util.AuthUtil;
import com.mooc.common.domain.R;
import com.mooc.common.domain.dto.LoginUserDTO;
import com.mooc.common.exceptions.UnauthorizedException;
import com.mooc.gateway.config.AuthProperties;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.route.Route;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.http.HttpStatus;
import static org.springframework.cloud.gateway.support.ServerWebExchangeUtils.GATEWAY_ROUTE_ATTR;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import reactor.core.publisher.Mono;
import java.util.Collections;
import static com.mooc.auth.common.constants.JwtConstants.AUTHORIZATION_HEADER;
import static com.mooc.auth.common.constants.JwtConstants.USER_HEADER;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AccountAuthFilterTest {
    private final AuthUtil auth = mock(AuthUtil.class);
    private final AuthProperties props = new AuthProperties();

    @Test void publicReviewReadDoesNotCarryUntrustedIdentity() {
        props.setExcludePath(Collections.emptySet());
        when(auth.parseToken("")).thenReturn(R.error("Not logged in"));
        var request = MockServerHttpRequest.get("/cs/courses/5/reviews").header(USER_HEADER, "99").build();
        new AccountAuthFilter(auth, props).filter(MockServerWebExchange.from(request), exchange -> {
            assertNull(exchange.getRequest().getHeaders().getFirst(USER_HEADER));
            return Mono.empty();
        }).block();
    }

    @Test void excludedPublicRouteAlsoStripsUntrustedIdentity() {
        props.setExcludePath(Collections.singleton("GET:/public/**"));
        var request = MockServerHttpRequest.get("/public/info").header(USER_HEADER, "99").build();
        new AccountAuthFilter(auth, props).filter(MockServerWebExchange.from(request), exchange -> {
            assertNull(exchange.getRequest().getHeaders().getFirst(USER_HEADER));
            return Mono.empty();
        }).block();
        verifyNoInteractions(auth);
    }

    @Test void protectedRoutesRequireLoginEvenWithoutDynamicRule() {
        props.setExcludePath(Collections.emptySet());
        when(auth.parseToken("")).thenReturn(R.error("Not logged in"));
        for (var request : new MockServerHttpRequest[] {
            MockServerHttpRequest.get("/cs/courses/favorites").build(),
            MockServerHttpRequest.get("/cs/courses/5/favorite").build(),
            MockServerHttpRequest.put("/cs/courses/5/favorite").build(),
            MockServerHttpRequest.delete("/cs/courses/5/favorite").build(),
            MockServerHttpRequest.get("/cs/courses/5/reviews/mine").build(),
            MockServerHttpRequest.post("/cs/courses/5/reviews").build(),
            MockServerHttpRequest.post("/rs/likes").build(),
            MockServerHttpRequest.post("/likes").build(),
            MockServerHttpRequest.put("/courses/5/favorite").build(),
            MockServerHttpRequest.post("/courses/5/reviews").build()
        }) {
            assertThrows(UnauthorizedException.class, () -> new AccountAuthFilter(auth, props)
                    .filter(MockServerWebExchange.from(request), exchange -> fail("Unexpected forwarding")));
        }
    }

    @Test void validatedIdentityReplacesCallerHeader() {
        props.setExcludePath(Collections.emptySet());
        LoginUserDTO login = new LoginUserDTO();
        login.setUserId(42L);
        when(auth.parseToken("token")).thenReturn(R.ok(login));
        var request = MockServerHttpRequest.put("/cs/courses/5/favorite")
                .header(AUTHORIZATION_HEADER, "token").header(USER_HEADER, "99", "100").build();
        new AccountAuthFilter(auth, props).filter(MockServerWebExchange.from(request), exchange -> {
            assertEquals(Collections.singletonList("42"), exchange.getRequest().getHeaders().get(USER_HEADER));
            return Mono.empty();
        }).block();
    }

    private MockServerWebExchange aiExchange(MockServerHttpRequest request) {
        var exchange = MockServerWebExchange.from(request);
        exchange.getAttributes().put(GATEWAY_ROUTE_ATTR, Route.async()
                .id("mooc-ai-assistant").uri("http://127.0.0.1:8010").predicate(e -> true).build());
        return exchange;
    }

    @Test void aiRouteRequiresLoginAfterStripPrefixEvenWhenExcluded() {
        props.setExcludePath(Collections.singleton("POST:/chat"));
        when(auth.parseToken("")).thenReturn(R.error("Not logged in"));
        var exchange = aiExchange(MockServerHttpRequest.post("/chat")
                .header(USER_HEADER, "99").header("x-mooc-ai-secret", "spoof").build());
        assertThrows(UnauthorizedException.class, () -> new AccountAuthFilter(auth, props)
                .filter(exchange, e -> fail("Unexpected forwarding")));
    }

    @Test void aiRouteOverridesBothCallerHeadersAndRelaysValidatedIdentity() {
        props.setExcludePath(Collections.emptySet());
        LoginUserDTO login = new LoginUserDTO();
        login.setUserId(42L);
        when(auth.parseToken("token")).thenReturn(R.ok(login));
        var exchange = aiExchange(MockServerHttpRequest.post("/chat")
                .header(AUTHORIZATION_HEADER, "token").header(USER_HEADER, "99", "100")
                .header("x-mooc-ai-secret", "spoof", "another").build());
        var filter = new AccountAuthFilter(auth, props);
        String secret = "test-only-123456789012345678901234567890";
        ReflectionTestUtils.setField(filter, "aiSecret", secret);
        filter.filter(exchange, e -> {
            assertEquals(Collections.singletonList("42"), e.getRequest().getHeaders().get(USER_HEADER));
            assertEquals(Collections.singletonList(secret), e.getRequest().getHeaders().get("x-mooc-ai-secret"));
            assertEquals("token", e.getRequest().getHeaders().getFirst(AUTHORIZATION_HEADER));
            return Mono.empty();
        }).block();
    }

    @Test void missingAiSecretFailsClosed() {
        props.setExcludePath(Collections.emptySet());
        LoginUserDTO login = new LoginUserDTO();
        login.setUserId(42L);
        when(auth.parseToken("token")).thenReturn(R.ok(login));
        var exchange = aiExchange(MockServerHttpRequest.post("/chat").header(AUTHORIZATION_HEADER, "token").build());
        new AccountAuthFilter(auth, props).filter(exchange, e -> fail("Unexpected forwarding")).block();
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, exchange.getResponse().getStatusCode());
    }

    @Test void nonAiRoutesNeverRelayCallerInternalSecret() {
        props.setExcludePath(Collections.singleton("GET:/public/**"));
        var request = MockServerHttpRequest.get("/public/info").header("x-mooc-ai-secret", "attacker").build();
        new AccountAuthFilter(auth, props).filter(MockServerWebExchange.from(request), e -> {
            assertNull(e.getRequest().getHeaders().getFirst("x-mooc-ai-secret"));
            return Mono.empty();
        }).block();
    }
}
