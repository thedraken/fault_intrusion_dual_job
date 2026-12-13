package org.uni.lu.messages;

import org.uni.lu.Function;
import org.uni.lu.SenderType;

public class ClientRequestMessage extends AbstractMessage {
    private final Function function;

    public ClientRequestMessage(Long messageId, Long senderId, Function function, Long sequenceNumber) {
        super(messageId, senderId, SenderType.CLIENT, sequenceNumber);
        this.function = function;
    }

    public Function getFunction() {
        return function;
    }

    public byte[] canonicalBytes() {
        String s = getSenderId() + "|" + getSequenceNumber() + "|" + function.canonical();
        return s.getBytes(java.nio.charset.StandardCharsets.UTF_8);
    }
}
