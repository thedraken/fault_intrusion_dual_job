package org.uni.lu.messages;

import org.uni.lu.Function;
import org.uni.lu.SenderType;

public class ForwardedRequestMessage extends AbstractRequestMessage {

    private final Long clientId;
    private final Function function;
    private final String originDigest;

    public ForwardedRequestMessage(Long messageId, Long senderId, Long clientId, Function function, String originDigest, Long timestamp) {
        super(messageId, senderId, SenderType.DRONE, timestamp);
        this.clientId = clientId;
        this.function = function;
        this.originDigest = originDigest;
    }

    @Override
    public Long getClientId() {
        return clientId;
    }

    public Function getFunction() {
        return function;
    }

    public String getOriginDigest() {
        return originDigest;
    }

    @Override
    public String canonical() {
        return "FWD|" + clientId + "|" + getSequenceNumber() + "|" + originDigest + "|" + function.canonical();
    }
}
