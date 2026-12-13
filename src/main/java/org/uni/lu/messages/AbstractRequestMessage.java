package org.uni.lu.messages;

import org.uni.lu.SenderType;

import java.nio.charset.StandardCharsets;

public abstract class AbstractRequestMessage extends AbstractMessage {

    public AbstractRequestMessage(Long messageId, Long senderId, SenderType senderType, Long timestamp) {
        super(messageId, senderId, senderType, timestamp);
    }

    public abstract Long getClientId();

    public abstract String canonical();

    public Long getTimestamp() {
        return getSequenceNumber();
    }

    public byte[] canonicalBytes() {
        return canonical().getBytes(StandardCharsets.UTF_8);
    }

    public String digest() {
        return DigestMessageFunction.sha256Hex(canonicalBytes());
    }
}
