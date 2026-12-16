import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  FlatList,
  PermissionsAndroid,
  Platform,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';
import { AppScreenProps } from '../../app/navigationTypes';
import { LoadingErrorView } from '../../components/LoadingErrorView';
import { PrimaryButton } from '../../components/PrimaryButton';
import { colors, spacing } from '../../components/theme';
import { communicationApi } from '../../services/communicationApi';
import { useAuthStore } from '../../store/authStore';
import {
  ChatMessageResponse,
  ConversationResponse,
  DeliveryTemplateItem,
  MessageDeliveryStatus,
} from '../../types/api';

function formatStatusTick(status: MessageDeliveryStatus): string {
  switch (status) {
    case 'READ':
      return '✓✓ Read';
    case 'DELIVERED':
      return '✓✓ Delivered';
    default:
      return '✓ Sent';
  }
}

export function DeliveryChatScreen({ route }: AppScreenProps<'DeliveryChat'>) {
  const { user, accessToken } = useAuthStore();
  const params = route.params;

  const preferredLang = (user?.preferredLanguage || 'en').toLowerCase();
  const [conversation, setConversation] = useState<ConversationResponse | null>(null);
  const [messages, setMessages] = useState<ChatMessageResponse[]>([]);
  const [templates, setTemplates] = useState<DeliveryTemplateItem[]>([]);
  const [draftText, setDraftText] = useState('');
  const [selectedTemplateKey, setSelectedTemplateKey] = useState<string | undefined>(undefined);
  const [loading, setLoading] = useState(true);
  const [sending, setSending] = useState(false);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);
  const [wsState, setWsState] = useState<'CONNECTING' | 'CONNECTED' | 'DISCONNECTED'>('DISCONNECTED');

  // Voice & microphone privacy disclosure states
  const [showMicDisclosure, setShowMicDisclosure] = useState(false);
  const [micPermissionGranted, setMicPermissionGranted] = useState(false);
  const [voiceFallbackBanner, setVoiceFallbackBanner] = useState<string | null>(null);
  const [voiceBusy, setVoiceBusy] = useState(false);

  const inputRef = useRef<TextInput>(null);

  const loadChat = useCallback(async () => {
    setLoading(true);
    setErrorMessage(null);
    try {
      let targetDeliveryId = params?.deliveryId;
      let targetPartnerId = params?.deliveryPartnerId;

      if (!targetDeliveryId) {
        const deliveries = await communicationApi.listDeliveries();
        const first = deliveries.items[0];
        if (first) {
          targetDeliveryId = first.id;
          targetPartnerId = first.deliveryPartnerId;
        }
      }

      if (!targetDeliveryId) {
        setErrorMessage('No active delivery found for chat. Create a delivery assignment first.');
        setLoading(false);
        return;
      }

      let conv: ConversationResponse;
      try {
        conv = await communicationApi.getConversationByDelivery(targetDeliveryId);
      } catch {
        if (!targetPartnerId || !user?.id) {
          throw new Error('Delivery partner details are required to start conversation.');
        }
        conv = await communicationApi.createOrGetConversation({
          deliveryId: targetDeliveryId,
          customerId: user.id,
          deliveryPartnerId: targetPartnerId,
          customerLanguage: preferredLang,
          partnerLanguage: 'hi',
        });
      }
      setConversation(conv);

      const [pageRes, tmplRes] = await Promise.all([
        communicationApi.listMessages(conv.id),
        communicationApi.getTemplates(preferredLang, {
          landmark: params?.landmark,
          entrance_name: params?.entranceName,
          gate_number: params?.gateNumber,
          flat_number: params?.flatNumber,
        }).catch(() => ({ language: preferredLang, supportedLanguages: [preferredLang], templates: [] })),
      ]);

      setMessages(pageRes.items);
      setTemplates(tmplRes.templates);

      // Acknowledge partner messages as READ
      for (const item of pageRes.items) {
        if (item.senderId !== user?.id && item.deliveryStatus !== 'READ') {
          communicationApi.updateMessageStatus(item.id, 'READ').catch(() => undefined);
        }
      }
    } catch (err) {
      setErrorMessage(err instanceof Error ? err.message : 'Unable to load delivery chat');
    } finally {
      setLoading(false);
    }
  }, [params, preferredLang, user?.id]);

  useEffect(() => {
    loadChat();
  }, [loadChat]);

  useEffect(() => {
    if (!conversation?.id || !accessToken) {
      return undefined;
    }
    const connection = communicationApi.connectChatWebSocket({
      conversationId: conversation.id,
      accessToken,
      onConnectionChange: setWsState,
      onMessage: (incoming) => {
        setMessages((prev) => {
          const idx = prev.findIndex((m) => m.id === incoming.id);
          if (idx >= 0) {
            const copy = [...prev];
            copy[idx] = incoming;
            return copy;
          }
          return [...prev, incoming];
        });
        if (incoming.senderId !== user?.id && incoming.deliveryStatus !== 'READ') {
          communicationApi.updateMessageStatus(incoming.id, 'READ').catch(() => undefined);
        }
      },
      onStatus: (statusEvent) => {
        setMessages((prev) =>
          prev.map((msg) =>
            msg.id === statusEvent.messageId
              ? {
                  ...msg,
                  deliveryStatus: statusEvent.deliveryStatus,
                  deliveredAt: statusEvent.deliveredAt,
                  readAt: statusEvent.readAt,
                }
              : msg,
          ),
        );
      },
    });
    return () => connection.disconnect();
  }, [accessToken, conversation?.id, user?.id]);

  const handleSendText = async (overrideText?: string, overrideTemplateKey?: string) => {
    const textToSend = (overrideText ?? draftText).trim();
    if (!textToSend || !conversation) {
      return;
    }
    setSending(true);
    setErrorMessage(null);
    try {
      const sent = await communicationApi.sendMessage(conversation.id, {
        originalText: textToSend,
        sourceLanguage: preferredLang,
        preserveEntities: [params?.landmark, params?.entranceName, params?.gateNumber, params?.flatNumber].filter(
          (v): v is string => Boolean(v && v.trim()),
        ),
        templateKey: overrideTemplateKey ?? selectedTemplateKey,
        clientMessageId: `cust-${Date.now()}-${Math.random().toString(36).slice(2, 8)}`,
      });
      setMessages((prev) => (prev.some((m) => m.id === sent.id) ? prev : [...prev, sent]));
      if (!overrideText) {
        setDraftText('');
        setSelectedTemplateKey(undefined);
      }
    } catch (err) {
      setErrorMessage(err instanceof Error ? err.message : 'Failed to send message');
    } finally {
      setSending(false);
    }
  };

  const handleConfirmMicrophoneAndVoiceTranslate = async () => {
    setVoiceBusy(true);
    setVoiceFallbackBanner(null);
    try {
      let granted = Platform.OS !== 'android';
      if (Platform.OS === 'android') {
        const result = await PermissionsAndroid.request(
          PermissionsAndroid.PERMISSIONS.RECORD_AUDIO,
          {
            title: 'Microphone Permission for Voice Delivery Chat',
            message:
              'Locator uses your microphone only in memory to transcribe and translate this message. Audio is never saved on your device or server.',
            buttonPositive: 'Allow',
            buttonNegative: 'Use Text Instead',
          },
        );
        granted = result === PermissionsAndroid.RESULTS.GRANTED;
      }

      if (!granted) {
        setMicPermissionGranted(false);
        setShowMicDisclosure(false);
        setVoiceFallbackBanner('Microphone permission declined. Switched to text-only fallback.');
        inputRef.current?.focus();
        return;
      }

      setMicPermissionGranted(true);
      setShowMicDisclosure(false);

      const targetLang = conversation?.partnerLanguage || 'hi';
      const voiceRes = await communicationApi.speechTranslate({
        audioPayload: `MOCK_SPEECH:${preferredLang}:Please meet at ${params?.gateNumber ?? 'Gate 3'}`,
        sourceLanguage: preferredLang,
        targetLanguage: targetLang,
        preserveEntities: [params?.gateNumber ?? 'Gate 3'],
      });

      if (voiceRes.textFallbackRequired || !voiceRes.originalText) {
        setVoiceFallbackBanner(
          voiceRes.fallbackReason || 'Voice translation unavailable. Please type your message below.',
        );
        inputRef.current?.focus();
        return;
      }

      setDraftText(voiceRes.originalText);
    } catch {
      setVoiceFallbackBanner('Voice translation unavailable right now. Switched to text-only mode.');
      inputRef.current?.focus();
    } finally {
      setVoiceBusy(false);
    }
  };

  const renderMessage = ({ item }: { item: ChatMessageResponse }) => {
    const isOwn = item.senderId === user?.id || item.senderRole === 'CUSTOMER';
    return (
      <View style={[styles.bubble, isOwn ? styles.ownBubble : styles.peerBubble]} testID={`chat-msg-${item.id}`}>
        <View style={styles.bubbleHeader}>
          <Text style={styles.senderTag}>{isOwn ? 'You' : 'Delivery Partner'}</Text>
          <Text style={styles.langTag}>{item.sourceLanguage.toUpperCase()}</Text>
        </View>
        <Text style={styles.originalText}>{item.originalText}</Text>

        {item.translatedText ? (
          <View style={styles.translationBox}>
            <Text style={styles.translationLabel}>
              Translated ({(item.targetLanguage ?? '').toUpperCase()}):
            </Text>
            <Text style={styles.translatedText}>{item.translatedText}</Text>
          </View>
        ) : item.translationStatus === 'FALLBACK_ORIGINAL_ONLY' ? (
          <Text style={styles.fallbackNote}>Translation unavailable — displaying original text only</Text>
        ) : null}

        {item.preservedEntities.length > 0 ? (
          <Text style={styles.entitiesTag}>Preserved: {item.preservedEntities.join(', ')}</Text>
        ) : null}

        <View style={styles.bubbleFooter}>
          <Text style={styles.statusTick} testID={`msg-status-${item.id}`}>
            {formatStatusTick(item.deliveryStatus)}
          </Text>
        </View>
      </View>
    );
  };

  return (
    <View style={styles.container}>
      <View style={styles.topBanner}>
        <Text style={styles.bannerTitle}>Delivery Chat</Text>
        <Text style={styles.wsStatus} testID="ws-connection-badge">
          WS: {wsState}
        </Text>
      </View>

      <LoadingErrorView
        loading={loading}
        error={errorMessage}
        loadingLabel="Connecting to delivery chat..."
        onRetry={loadChat}
      />

      {voiceFallbackBanner ? (
        <View style={styles.fallbackBanner} testID="voice-fallback-banner">
          <Text style={styles.fallbackBannerText}>{voiceFallbackBanner}</Text>
        </View>
      ) : null}

      {showMicDisclosure ? (
        <View style={styles.disclosureCard} testID="mic-disclosure-card">
          <Text style={styles.disclosureTitle}>Microphone Audio-Usage Notice</Text>
          <Text style={styles.disclosureBody}>
            Locator processes short voice messages strictly in memory for speech-to-text translation. Raw audio is never saved to disk or stored in databases.
          </Text>
          <View style={styles.disclosureActions}>
            <PrimaryButton
              testID="btn-confirm-mic-permission"
              title={voiceBusy ? 'Processing...' : 'Allow Microphone'}
              disabled={voiceBusy}
              onPress={handleConfirmMicrophoneAndVoiceTranslate}
            />
            <Pressable
              testID="btn-cancel-mic-use-text"
              style={styles.secondaryAction}
              onPress={() => {
                setShowMicDisclosure(false);
                setVoiceFallbackBanner('Text-only input active.');
                inputRef.current?.focus();
              }}
            >
              <Text style={styles.secondaryActionText}>Use Text Instead</Text>
            </Pressable>
          </View>
        </View>
      ) : null}

      {templates.length > 0 ? (
        <View style={styles.templateSection}>
          <Text style={styles.sectionLabel}>Quick Delivery Templates ({preferredLang.toUpperCase()})</Text>
          <ScrollView horizontal showsHorizontalScrollIndicator={false}>
            {templates.map((tpl) => {
              const labelText = tpl.renderedText ?? tpl.template;
              return (
                <Pressable
                  key={tpl.key}
                  testID={`template-chip-${tpl.key}`}
                  style={styles.templateChip}
                  onPress={() => {
                    setDraftText(labelText);
                    setSelectedTemplateKey(tpl.key);
                  }}
                >
                  <Text style={styles.templateChipText}>{labelText}</Text>
                </Pressable>
              );
            })}
          </ScrollView>
        </View>
      ) : null}

      <FlatList
        data={messages}
        keyExtractor={(item) => item.id}
        renderItem={renderMessage}
        style={styles.list}
        ListEmptyComponent={
          !loading ? (
            <Text style={styles.emptyText}>No messages yet. Tap a template or write a note below.</Text>
          ) : null
        }
      />

      <View style={styles.composerRow}>
        <TextInput
          ref={inputRef}
          testID="input-chat-message"
          value={draftText}
          onChangeText={setDraftText}
          placeholder="Message delivery partner (e.g. Gate 3, Flat 402)"
          style={styles.input}
          multiline
        />
        <Pressable
          testID="btn-voice-input"
          style={styles.voiceBtn}
          onPress={() => {
            if (micPermissionGranted) {
              handleConfirmMicrophoneAndVoiceTranslate();
            } else {
              setShowMicDisclosure(true);
            }
          }}
        >
          <Text style={styles.voiceBtnText}>Voice</Text>
        </Pressable>
        <PrimaryButton
          testID="btn-send-chat"
          title={sending ? '...' : 'Send'}
          disabled={sending || !draftText.trim() || !conversation}
          onPress={() => handleSendText()}
        />
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1, backgroundColor: colors.background, padding: spacing.md },
  topBanner: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'center',
    backgroundColor: colors.surface,
    padding: spacing.sm,
    borderRadius: 10,
    borderWidth: 1,
    borderColor: colors.border,
    marginBottom: spacing.sm,
  },
  bannerTitle: { fontSize: 16, fontWeight: '700', color: colors.text },
  wsStatus: { fontSize: 12, fontWeight: '700', color: colors.primary },
  fallbackBanner: {
    backgroundColor: '#FEF3C7',
    padding: spacing.sm,
    borderRadius: 8,
    marginBottom: spacing.sm,
  },
  fallbackBannerText: { color: '#92400E', fontSize: 13 },
  disclosureCard: {
    backgroundColor: '#EEF2FF',
    borderColor: colors.primary,
    borderWidth: 1,
    borderRadius: 10,
    padding: spacing.md,
    marginBottom: spacing.sm,
  },
  disclosureTitle: { fontSize: 15, fontWeight: '700', color: colors.text, marginBottom: 4 },
  disclosureBody: { fontSize: 13, color: colors.textMuted, marginBottom: spacing.sm },
  disclosureActions: { flexDirection: 'row', alignItems: 'center', gap: 10 },
  secondaryAction: { paddingHorizontal: 12, paddingVertical: 8 },
  secondaryActionText: { color: colors.primary, fontWeight: '600' },
  templateSection: { marginBottom: spacing.sm },
  sectionLabel: { fontSize: 12, fontWeight: '600', color: colors.textMuted, marginBottom: 6 },
  templateChip: {
    backgroundColor: colors.surface,
    borderColor: colors.border,
    borderWidth: 1,
    borderRadius: 16,
    paddingHorizontal: 12,
    paddingVertical: 7,
    marginRight: 8,
  },
  templateChipText: { fontSize: 13, color: colors.text },
  list: { flex: 1, marginVertical: spacing.xs },
  emptyText: { textAlign: 'center', color: colors.textMuted, marginTop: spacing.lg },
  bubble: {
    borderRadius: 12,
    padding: spacing.sm,
    marginBottom: spacing.sm,
    maxWidth: '88%',
  },
  ownBubble: { alignSelf: 'flex-end', backgroundColor: '#DBEAFE' },
  peerBubble: { alignSelf: 'flex-start', backgroundColor: colors.surface, borderWidth: 1, borderColor: colors.border },
  bubbleHeader: { flexDirection: 'row', justifyContent: 'space-between', marginBottom: 4 },
  senderTag: { fontSize: 11, fontWeight: '700', color: colors.textMuted },
  langTag: { fontSize: 11, color: colors.primary, fontWeight: '600' },
  originalText: { fontSize: 15, color: colors.text },
  translationBox: { marginTop: 6, paddingTop: 6, borderTopWidth: 1, borderTopColor: '#BFDBFE' },
  translationLabel: { fontSize: 11, fontWeight: '600', color: colors.textMuted },
  translatedText: { fontSize: 14, color: '#1E3A8A' },
  fallbackNote: { marginTop: 4, fontSize: 11, color: '#92400E' },
  entitiesTag: { marginTop: 4, fontSize: 11, color: '#065F46', fontWeight: '600' },
  bubbleFooter: { marginTop: 4, alignItems: 'flex-end' },
  statusTick: { fontSize: 11, fontWeight: '600', color: colors.textMuted },
  composerRow: { flexDirection: 'row', alignItems: 'center', gap: 8, paddingTop: spacing.xs },
  input: {
    flex: 1,
    backgroundColor: colors.surface,
    borderColor: colors.border,
    borderWidth: 1,
    borderRadius: 10,
    paddingHorizontal: 12,
    paddingVertical: 8,
    maxHeight: 90,
  },
  voiceBtn: {
    backgroundColor: '#E0E7FF',
    paddingHorizontal: 12,
    paddingVertical: 10,
    borderRadius: 10,
  },
  voiceBtnText: { color: colors.primary, fontWeight: '700', fontSize: 13 },
});
