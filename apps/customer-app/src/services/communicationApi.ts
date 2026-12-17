import { appConfig } from '../config/env';
import { useAuthStore } from '../store/authStore';
import {
  ChatMessageResponse,
  ConversationResponse,
  DeliverySummaryItem,
  MessageDeliveryStatus,
  MessageStatusEvent,
  PageResponse,
  SpeechTranslateResponse,
  TemplatesResponse,
} from '../types/api';
import { apiRequest } from './apiClient';

export interface CreateConversationInput {
  deliveryId: string;
  customerId: string;
  deliveryPartnerId: string;
  customerLanguage?: string;
  partnerLanguage?: string;
}

export interface SendMessageInput {
  originalText: string;
  sourceLanguage?: string;
  targetLanguage?: string;
  preserveEntities?: string[];
  templateKey?: string;
  clientMessageId?: string;
}

export interface ChatSocketConnection {
  disconnect: () => void;
  sendMessageFrame: (conversationId: string, payload: SendMessageInput) => boolean;
}

function buildWebSocketUrl(accessToken: string): string {
  const base = appConfig.apiBaseUrl.replace(/\/api\/v1\/?$/, '');
  const wsBase = base.replace(/^https:/i, 'wss:').replace(/^http:/i, 'ws:');
  return `${wsBase}/ws/communications?token=${encodeURIComponent(accessToken)}`;
}

function parseStompFrame(raw: string): { command: string; headers: Record<string, string>; body: string } | null {
  const cleaned = raw.replace(/\0/g, '');
  if (!cleaned.trim()) {
    return null;
  }
  const splitIdx = cleaned.indexOf('\n\n');
  const headerPart = splitIdx >= 0 ? cleaned.slice(0, splitIdx) : cleaned;
  const bodyPart = splitIdx >= 0 ? cleaned.slice(splitIdx + 2) : '';
  const lines = headerPart.split(/\r?\n/);
  const command = lines[0]?.trim() ?? '';
  const headers: Record<string, string> = {};
  for (let i = 1; i < lines.length; i += 1) {
    const colon = lines[i].indexOf(':');
    if (colon > 0) {
      headers[lines[i].slice(0, colon)] = lines[i].slice(colon + 1);
    }
  }
  return { command, headers, body: bodyPart };
}

export const communicationApi = {
  listDeliveries(): Promise<PageResponse<DeliverySummaryItem>> {
    return apiRequest<PageResponse<DeliverySummaryItem>>('/deliveries?page=0&size=20');
  },

  createOrGetConversation(input: CreateConversationInput): Promise<ConversationResponse> {
    return apiRequest<ConversationResponse>('/communications/conversations', {
      method: 'POST',
      body: input,
    });
  },

  getConversationByDelivery(deliveryId: string): Promise<ConversationResponse> {
    return apiRequest<ConversationResponse>(`/communications/conversations/by-delivery/${deliveryId}`);
  },

  listMessages(conversationId: string, page = 0, size = 50): Promise<PageResponse<ChatMessageResponse>> {
    return apiRequest<PageResponse<ChatMessageResponse>>(
      `/communications/conversations/${conversationId}/messages?page=${page}&size=${size}`,
    );
  },

  sendMessage(conversationId: string, input: SendMessageInput): Promise<ChatMessageResponse> {
    return apiRequest<ChatMessageResponse>(`/communications/conversations/${conversationId}/messages`, {
      method: 'POST',
      body: input,
    });
  },

  updateMessageStatus(messageId: string, status: Extract<MessageDeliveryStatus, 'DELIVERED' | 'READ'>): Promise<ChatMessageResponse> {
    return apiRequest<ChatMessageResponse>(`/communications/messages/${messageId}/status`, {
      method: 'POST',
      body: { status },
    });
  },

  getTemplates(
    language: string,
    context?: { landmark?: string; entrance_name?: string; gate_number?: string; flat_number?: string },
  ): Promise<TemplatesResponse> {
    const params = new URLSearchParams({ language });
    if (context?.landmark) params.set('landmark', context.landmark);
    if (context?.entrance_name) params.set('entrance_name', context.entrance_name);
    if (context?.gate_number) params.set('gate_number', context.gate_number);
    if (context?.flat_number) params.set('flat_number', context.flat_number);
    return apiRequest<TemplatesResponse>(`/translations/templates?${params.toString()}`);
  },

  async speechTranslate(input: {
    audioPayload: string | Blob;
    targetLanguage: string;
    sourceLanguage?: string;
    preserveEntities?: string[];
  }): Promise<SpeechTranslateResponse> {
    const token = useAuthStore.getState().accessToken;
    const formData = new FormData();
    if (typeof input.audioPayload === 'string') {
      formData.append('audio', {
        uri: input.audioPayload,
        name: 'voice-clip.wav',
        type: 'audio/wav',
      } as unknown as Blob);
    } else {
      formData.append('audio', input.audioPayload as unknown as Blob);
    }
    formData.append('targetLanguage', input.targetLanguage);
    if (input.sourceLanguage) {
      formData.append('sourceLanguage', input.sourceLanguage);
    }
    for (const entity of input.preserveEntities ?? []) {
      formData.append('preserveEntities', entity);
    }

    const headers: Record<string, string> = {
      'X-Correlation-Id': 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, (c) => {
        const r = Math.floor(Math.random() * 16);
        const v = c === 'x' ? r : (r & 0x3) | 0x8;
        return v.toString(16);
      }),
    };
    if (token) {
      headers.Authorization = `Bearer ${token}`;
    }

    const response = await fetch(`${appConfig.apiBaseUrl}/translations/speech-translate`, {
      method: 'POST',
      headers,
      body: formData,
    });
    if (!response.ok) {
      return {
        targetLanguage: input.targetLanguage,
        provider: 'unavailable',
        preservedEntities: [],
        textFallbackRequired: true,
        fallbackReason: `Voice service returned HTTP ${response.status}; please send text instead.`,
      };
    }
    return (await response.json()) as SpeechTranslateResponse;
  },

  connectChatWebSocket(params: {
    conversationId: string;
    accessToken: string;
    onMessage: (message: ChatMessageResponse) => void;
    onStatus: (statusEvent: MessageStatusEvent) => void;
    onConnectionChange?: (status: 'CONNECTING' | 'CONNECTED' | 'DISCONNECTED') => void;
  }): ChatSocketConnection {
    const WebSocketCtor = (globalThis as { WebSocket?: typeof WebSocket }).WebSocket;
    if (!WebSocketCtor) {
      params.onConnectionChange?.('DISCONNECTED');
      return {
        disconnect: () => {},
        sendMessageFrame: () => false,
      };
    }

    params.onConnectionChange?.('CONNECTING');
    let connected = false;
    const ws = new WebSocketCtor(buildWebSocketUrl(params.accessToken));

    ws.onopen = () => {
      const connectFrame =
        `CONNECT\naccept-version:1.2\nAuthorization:Bearer ${params.accessToken}\nhost:locator\n\n\0`;
      ws.send(connectFrame);
    };

    ws.onmessage = (event) => {
      const text = typeof event.data === 'string' ? event.data : '';
      const frames = text.split('\0').filter((chunk) => chunk.trim().length > 0);
      for (const raw of frames) {
        const frame = parseStompFrame(raw);
        if (!frame) continue;
        if (frame.command === 'CONNECTED') {
          connected = true;
          params.onConnectionChange?.('CONNECTED');
          ws.send(
            `SUBSCRIBE\nid:sub-msg\ndestination:/topic/conversations/${params.conversationId}\n\n\0`,
          );
          ws.send(
            `SUBSCRIBE\nid:sub-status\ndestination:/topic/conversations/${params.conversationId}/status\n\n\0`,
          );
        } else if (frame.command === 'MESSAGE') {
          const dest = frame.headers.destination ?? '';
          try {
            const parsed = JSON.parse(frame.body);
            if (dest.endsWith('/status')) {
              params.onStatus(parsed as MessageStatusEvent);
            } else {
              params.onMessage(parsed as ChatMessageResponse);
            }
          } catch {
            // Ignore malformed socket frames gracefully
          }
        }
      }
    };

    ws.onclose = () => {
      connected = false;
      params.onConnectionChange?.('DISCONNECTED');
    };
    ws.onerror = () => {
      connected = false;
      params.onConnectionChange?.('DISCONNECTED');
    };

    return {
      disconnect: () => {
        try {
          if (connected) {
            ws.send('DISCONNECT\n\n\0');
          }
          ws.close();
        } catch {
          // Ignore close errors
        }
      },
      sendMessageFrame: (conversationId, payload) => {
        if (!connected) return false;
        const body = JSON.stringify(payload);
        ws.send(
          `SEND\ndestination:/app/conversations/${conversationId}/send\ncontent-type:application/json\n\n${body}\0`,
        );
        return true;
      },
    };
  },
};
