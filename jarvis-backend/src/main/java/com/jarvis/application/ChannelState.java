package com.jarvis.application;

/**
 * SRS Section 9 truthful channel states: clearly distinguishes generated drafts,
 * opened WhatsApp chats, filled forms awaiting approval, clicked sends, and confirmed applications.
 */
public enum ChannelState {
    MESSAGE_GENERATED,
    DRAFT_PREPARED,
    WHATSAPP_CHAT_OPENED,
    FORM_FILLED_AWAITING_APPROVAL,
    PAUSED_MANUAL_INTERVENTION,
    USER_CLICKED_SEND,
    API_CONFIRMED_SEND,
    CONFIRMED_APPLICATION,
    FAILED
}
