package com.locator.communication.controller;

import com.locator.common.error.LocatorException;
import com.locator.common.security.LocatorUserPrincipal;
import com.locator.communication.dto.MessageResponse;
import com.locator.communication.dto.SendMessageRequest;
import com.locator.communication.dto.UpdateMessageStatusRequest;
import com.locator.communication.service.CommunicationService;
import com.locator.communication.websocket.JwtHandshakeInterceptor;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;

import java.security.Principal;
import java.util.UUID;

@Controller
public class CommunicationWebSocketController {

    private final CommunicationService communicationService;

    public CommunicationWebSocketController(CommunicationService communicationService) {
        this.communicationService = communicationService;
    }

    @MessageMapping("/conversations/{conversationId}/send")
    public MessageResponse sendViaStomp(
            @DestinationVariable UUID conversationId,
            @Payload SendMessageRequest request,
            Principal principal,
            SimpMessageHeaderAccessor accessor
    ) {
        LocatorUserPrincipal userPrincipal = extractPrincipal(principal, accessor);
        String rawToken = accessor.getSessionAttributes() != null
                ? (String) accessor.getSessionAttributes().get(JwtHandshakeInterceptor.ATTR_RAW_TOKEN)
                : null;
        return communicationService.sendMessage(conversationId, request, userPrincipal, rawToken);
    }

    @MessageMapping("/messages/{messageId}/status")
    public MessageResponse updateStatusViaStomp(
            @DestinationVariable UUID messageId,
            @Payload UpdateMessageStatusRequest request,
            Principal principal,
            SimpMessageHeaderAccessor accessor
    ) {
        LocatorUserPrincipal userPrincipal = extractPrincipal(principal, accessor);
        return communicationService.updateMessageStatus(messageId, request, userPrincipal);
    }

    private static LocatorUserPrincipal extractPrincipal(Principal principal, SimpMessageHeaderAccessor accessor) {
        if (principal instanceof Authentication auth && auth.getPrincipal() instanceof LocatorUserPrincipal lup) {
            return lup;
        }
        if (accessor.getSessionAttributes() != null
                && accessor.getSessionAttributes().get(JwtHandshakeInterceptor.ATTR_PRINCIPAL) instanceof LocatorUserPrincipal lup) {
            return lup;
        }
        throw LocatorException.unauthorized("UNAUTHORIZED", "WebSocket session is not authenticated");
    }
}
