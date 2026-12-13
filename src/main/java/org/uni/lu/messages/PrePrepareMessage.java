package org.uni.lu.messages;

import org.uni.lu.SenderType;

public class PrePrepareMessage extends AbstractViewMessage {

    private final ClientRequestMessage requestMessage;

    public PrePrepareMessage(Long messageId, Long senderId, SenderType senderType, Long viewId, String digest, ClientRequestMessage requestMessage, Long sequenceNumber) {
        super(messageId, senderId, senderType, viewId, digest, sequenceNumber);
        this.requestMessage = requestMessage;
    }

    public ClientRequestMessage getRequestMessage() {
        return requestMessage;
    }
}
