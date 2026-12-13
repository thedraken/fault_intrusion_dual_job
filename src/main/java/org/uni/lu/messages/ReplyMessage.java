package org.uni.lu.messages;

import org.uni.lu.SenderType;

public class ReplyMessage extends AbstractViewMessage {

    private final Long clientId;
    private final Long replicaId;
    private final Integer result;

    /**
     * @param sequenceNumber The timestamp t of the client request this reply answers
     */
    public ReplyMessage(Long messageId, Long senderId, SenderType senderType, Long viewId, String digest, Long clientId, Long replicaId, Integer result, Long sequenceNumber) {
        super(messageId, senderId, senderType, viewId, digest, sequenceNumber);
        this.clientId = clientId;
        this.replicaId = replicaId;
        this.result = result;
    }

    public Long getClientId() {
        return clientId;
    }

    public Long getReplicaId() {
        return replicaId;
    }

    public Integer getResult() {
        return result;
    }
}
