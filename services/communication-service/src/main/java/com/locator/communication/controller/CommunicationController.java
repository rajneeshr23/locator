package com.locator.communication.controller;

import com.locator.common.security.LocatorUserPrincipal;
import com.locator.common.web.PageResponse;
import com.locator.communication.dto.ConversationResponse;
import com.locator.communication.dto.CreateConversationRequest;
import com.locator.communication.dto.MessageResponse;
import com.locator.communication.dto.SendMessageRequest;
import com.locator.communication.dto.UpdateMessageStatusRequest;
import com.locator.communication.service.CommunicationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/communications")
public class CommunicationController {

    private final CommunicationService communicationService;

    public CommunicationController(CommunicationService communicationService) {
        this.communicationService = communicationService;
    }

    @PostMapping("/conversations")
    public ResponseEntity<ConversationResponse> createOrGetConversation(
            @Valid @RequestBody CreateConversationRequest request,
            @AuthenticationPrincipal LocatorUserPrincipal principal
    ) {
        var result = communicationService.createOrGetConversation(request, principal);
        HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).body(result.conversation());
    }

    @GetMapping("/conversations/by-delivery/{deliveryId}")
    public ConversationResponse getByDeliveryId(
            @PathVariable UUID deliveryId,
            @AuthenticationPrincipal LocatorUserPrincipal principal
    ) {
        return communicationService.getByDeliveryId(deliveryId, principal);
    }

    @GetMapping("/conversations/{conversationId}/messages")
    public PageResponse<MessageResponse> listMessages(
            @PathVariable UUID conversationId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size,
            @AuthenticationPrincipal LocatorUserPrincipal principal
    ) {
        return communicationService.listMessages(conversationId, page, size, principal);
    }

    @PostMapping("/conversations/{conversationId}/messages")
    public ResponseEntity<MessageResponse> sendMessage(
            @PathVariable UUID conversationId,
            @Valid @RequestBody SendMessageRequest request,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            @AuthenticationPrincipal LocatorUserPrincipal principal
    ) {
        String rawToken = null;
        if (authorizationHeader != null && authorizationHeader.regionMatches(true, 0, "Bearer ", 0, 7)) {
            rawToken = authorizationHeader.substring(7).trim();
        }
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(communicationService.sendMessage(conversationId, request, principal, rawToken));
    }

    @PostMapping("/messages/{messageId}/status")
    public MessageResponse updateMessageStatus(
            @PathVariable UUID messageId,
            @Valid @RequestBody UpdateMessageStatusRequest request,
            @AuthenticationPrincipal LocatorUserPrincipal principal
    ) {
        return communicationService.updateMessageStatus(messageId, request, principal);
    }
}
