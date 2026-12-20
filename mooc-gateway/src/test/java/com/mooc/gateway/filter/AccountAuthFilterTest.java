package com.mooc.gateway.filter;

import com.mooc.authsdk.gateway.util.AuthUtil;
import com.mooc.common.domain.R;
import com.mooc.common.domain.dto.LoginUserDTO;
import com.mooc.common.exceptions.UnauthorizedException;
import com.mooc.gateway.config.AuthProperties;
import org.junit.jupiter.api.Test;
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
}
