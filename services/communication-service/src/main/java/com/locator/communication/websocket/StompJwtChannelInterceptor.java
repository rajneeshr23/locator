package com.locator.communication.websocket;

import com.locator.common.security.LocatorUserPrincipal;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
public class StompJwtChannelInterceptor implements ChannelInterceptor {

    private final JwtDecoder jwtDecoder;

    public StompJwtChannelInterceptor(JwtDecoder jwtDecoder) {
        this.jwtDecoder = jwtDecoder;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor != null && StompCommand.CONNECT.equals(accessor.getCommand())) {
            LocatorUserPrincipal principal = null;
            String auth = accessor.getFirstNativeHeader("Authorization");
            if (auth != null && auth.regionMatches(true, 0, "Bearer ", 0, 7)) {
                Jwt jwt = jwtDecoder.decode(auth.substring(7).trim());
                principal = new LocatorUserPrincipal(
                        UUID.fromString(jwt.getSubject()),
                        jwt.getClaimAsString("email"),
                        jwt.getClaimAsString("role")
                );
            } else {
                Map<String, Object> attrs = accessor.getSessionAttributes();
                if (attrs != null && attrs.get(JwtHandshakeInterceptor.ATTR_PRINCIPAL) instanceof LocatorUserPrincipal p) {
                    principal = p;
                }
            }
            if (principal != null) {
                var authorities = principal.role() == null || principal.role().isBlank()
                        ? List.<SimpleGrantedAuthority>of()
                        : List.of(new SimpleGrantedAuthority("ROLE_" + principal.role()));
                accessor.setUser(new UsernamePasswordAuthenticationToken(principal, null, authorities));
            }
        }
        return message;
    }
}
