package com.mooc.gateway.filter;

import com.mooc.authsdk.gateway.util.AuthUtil;
import com.mooc.common.domain.R;
import com.mooc.common.domain.dto.LoginUserDTO;
import com.mooc.common.exceptions.UnauthorizedException;
import com.mooc.gateway.config.AuthProperties;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.route.Route;
import org.springframework.http.HttpStatus;
import static org.springframework.cloud.gateway.support.ServerWebExchangeUtils.GATEWAY_ROUTE_ATTR;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;
import reactor.core.publisher.Mono;

import static com.mooc.auth.common.constants.JwtConstants.AUTHORIZATION_HEADER;
import static com.mooc.auth.common.constants.JwtConstants.USER_HEADER;

@Component
public class AccountAuthFilter implements GlobalFilter, Ordered {

    private static final PathPatternParser ROUTES = new PathPatternParser();
    private static final PathPattern COURSE_FAVORITES = ROUTES.parse("/cs/courses/favorites");
    private static final PathPattern COURSE_FAVORITE = ROUTES.parse("/cs/courses/{courseId}/favorite");
    private static final PathPattern COURSE_REVIEWS = ROUTES.parse("/cs/courses/{courseId}/reviews");
    private static final PathPattern MY_COURSE_REVIEW = ROUTES.parse("/cs/courses/{courseId}/reviews/mine");
    private static final PathPattern LIKES = ROUTES.parse("/rs/likes");
    // Route-level StripPrefix can run before this global filter.
    private static final PathPattern COURSE_FAVORITES_INTERNAL = ROUTES.parse("/courses/favorites");
    private static final PathPattern COURSE_FAVORITE_INTERNAL = ROUTES.parse("/courses/{courseId}/favorite");
    private static final PathPattern COURSE_REVIEWS_INTERNAL = ROUTES.parse("/courses/{courseId}/reviews");
    private static final PathPattern MY_COURSE_REVIEW_INTERNAL = ROUTES.parse("/courses/{courseId}/reviews/mine");
    private static final PathPattern LIKES_INTERNAL = ROUTES.parse("/likes");

    private static final String AI_ROUTE_ID = "mooc-ai-assistant";
    private static final String AI_SECRET_HEADER = "x-mooc-ai-secret";
    @Value("${MOOC_AI_GATEWAY_SECRET:}")
    private String aiSecret = "";

    private final AuthUtil authUtil;
    private final AuthProperties authProperties;
    private final AntPathMatcher antPathMatcher = new AntPathMatcher();

    public AccountAuthFilter(AuthUtil authUtil, AuthProperties authProperties) {
        this.authUtil = authUtil;
        this.authProperties = authProperties;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String method = request.getMethodValue();
        String antPath = method + ":" + request.getPath();

        // Only authenticated gateway state can supply this internal principal.
        request = request.mutate().headers(headers -> {
            headers.remove(USER_HEADER);
            headers.remove(AI_SECRET_HEADER);
        }).build();
        ServerWebExchange sanitized = exchange.mutate().request(request).build();

        Route route = exchange.getAttribute(GATEWAY_ROUTE_ATTR);
        boolean aiRoute = route != null && AI_ROUTE_ID.equals(route.getId());
        boolean aiRequest = aiRoute && !"OPTIONS".equals(method);
        boolean loginRequired = aiRequest || requiresLogin(request);
        if (!loginRequired && isExcludePath(antPath)) {
            return chain.filter(sanitized);
        }

        String token = request.getHeaders().getFirst(AUTHORIZATION_HEADER);
        R<LoginUserDTO> r = authUtil.parseToken(token == null ? "" : token);
        if (loginRequired && !r.success()) {
            throw new UnauthorizedException(r.getCode(), r.getMsg());
        }

        // Keep existing role checks and public-route rules in force.
        authUtil.checkAuth(antPath, r);
        if (aiRequest && (!r.success() || r.getData() == null || r.getData().getUserId() == null)) {
            exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
            return exchange.getResponse().setComplete();
        }
        // AI 服务不对公网开放；网关缺少内部密钥时拒绝转发。
        if (aiRequest && aiSecret.length() < 32) {
            exchange.getResponse().setStatusCode(HttpStatus.SERVICE_UNAVAILABLE);
            return exchange.getResponse().setComplete();
        }
        if (r.success()) {
            ServerHttpRequest trusted = request.mutate()
                    .headers(headers -> {
                        headers.set(USER_HEADER, r.getData().getUserId().toString());
                        if (aiRequest) headers.set(AI_SECRET_HEADER, aiSecret);
                    })
                    .build();
            sanitized = sanitized.mutate().request(trusted).build();
        }

        return chain.filter(sanitized);
    }

    private boolean requiresLogin(ServerHttpRequest request) {
        String method = request.getMethodValue();
        if ("OPTIONS".equals(method)) return false;
        var path = request.getPath().pathWithinApplication();
        return COURSE_FAVORITES.matches(path) || COURSE_FAVORITES_INTERNAL.matches(path)
                || COURSE_FAVORITE.matches(path) || COURSE_FAVORITE_INTERNAL.matches(path)
                || MY_COURSE_REVIEW.matches(path) || MY_COURSE_REVIEW_INTERNAL.matches(path)
                || "POST".equals(method) && (COURSE_REVIEWS.matches(path) || COURSE_REVIEWS_INTERNAL.matches(path)
                || LIKES.matches(path) || LIKES_INTERNAL.matches(path));
    }

    private boolean isExcludePath(String antPath) {
        for (String pathPattern : authProperties.getExcludePath()) {
            if (antPathMatcher.match(pathPattern, antPath)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public int getOrder() {
        return 1000;
    }
}
