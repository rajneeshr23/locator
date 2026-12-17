package com.locator.communication.websocket;

import com.locator.common.security.LocatorUserPrincipal;
import com.locator.communication.domain.entity.ConversationEntity;
import com.locator.communication.repository.ConversationRepository;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class StompJwtChannelInterceptor implements ChannelInterceptor {

    private static final Pattern CONVERSATION_DEST_PATTERN =
            Pattern.compile("^/(?:topic|app)/conversations/([0-9a-fA-F-]{36})(?:/.*)?$");

    private final JwtDecoder jwtDecoder;
    private final ConversationRepository conversationRepository;

    public StompJwtChannelInterceptor(JwtDecoder jwtDecoder, ConversationRepository conversationRepository) {
        this.jwtDecoder = jwtDecoder;
        this.conversationRepository = conversationRepository;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null) {
            return message;
        }
        StompCommand command = accessor.getCommand();
        if (StompCommand.CONNECT.equals(command)) {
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
        } else if (StompCommand.SUBSCRIBE.equals(command) || StompCommand.SEND.equals(command)) {
            String destination = accessor.getDestination();
            if (destination != null) {
                Matcher matcher = CONVERSATION_DEST_PATTERN.matcher(destination);
                if (matcher.matches()) {
                    LocatorUserPrincipal principal = extractPrincipal(accessor);
                    if (principal == null) {
                        throw new AccessDeniedException("Unauthenticated STOMP operation on conversation destination");
                    }
                    UUID conversationId = UUID.fromString(matcher.group(1));
                    ConversationEntity conv = conversationRepository.findById(conversationId)
                            .orElseThrow(() -> new AccessDeniedException("Conversation not found: " + conversationId));
                    if (!principal.isAdmin()
                            && !conv.getCustomerId().equals(principal.userId())
                            && !conv.getDeliveryPartnerId().equals(principal.userId())) {
                        throw new AccessDeniedException("Caller is not a participant in conversation " + conversationId);
                    }
                }
            }
        }
        return message;
    }

    private static LocatorUserPrincipal extractPrincipal(StompHeaderAccessor accessor) {
        if (accessor.getUser() instanceof Authentication auth && auth.getPrincipal() instanceof LocatorUserPrincipal p) {
            return p;
        }
        Map<String, Object> attrs = accessor.getSessionAttributes();
        if (attrs != null && attrs.get(JwtHandshakeInterceptor.ATTR_PRINCIPAL) instanceof LocatorUserPrincipal p) {
            return p;
        }
        return null;
    }
}
