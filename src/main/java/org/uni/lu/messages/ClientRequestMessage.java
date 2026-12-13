package org.uni.lu.messages;

import org.uni.lu.DualFunction;
import org.uni.lu.SenderType;

public class ClientRequestMessage extends AbstractRequestMessage {
    private final DualFunction function;

    public ClientRequestMessage(Long messageId, Long senderId, DualFunction function, Long sequenceNumber) {
        super(messageId, senderId, SenderType.CLIENT, sequenceNumber);
        this.function = function;
    }

    public DualFunction getFunction() {
        return function;
    }

    @Override
    public Long getClientId() {
        return getSenderId();
    }

    @Override
    public String canonical() {
        return "REQ|" + getSenderId() + "|" + getSequenceNumber() + "|" + function.canonical();
    }
}
