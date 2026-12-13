package org.uni.lu.messages;

import org.uni.lu.SenderType;

import java.util.List;

public class PrePrepareMessage extends AbstractViewMessage {

    public static final String NULL_DIGEST = "NULL";

    private final AbstractRequestMessage requestMessage;
    private final List<ForwardedRequestMessage> proof;

    public PrePrepareMessage(Long messageId, Long senderId, SenderType senderType, Long viewId, String digest,
                             AbstractRequestMessage requestMessage, List<ForwardedRequestMessage> proof, Long sequenceNumber) {
        super(messageId, senderId, senderType, viewId, digest, sequenceNumber);
        this.requestMessage = requestMessage;
        this.proof = List.copyOf(proof);
    }

    public AbstractRequestMessage getRequestMessage() {
        return requestMessage;
    }

    public List<ForwardedRequestMessage> getProof() {
        return proof;
    }

    public boolean isNullRequest() {
        return requestMessage == null;
    }
}
