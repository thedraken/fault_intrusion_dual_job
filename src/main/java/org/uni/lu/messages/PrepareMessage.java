package org.uni.lu.messages;

import org.uni.lu.SenderType;

public class PrepareMessage extends AbstractReplicaViewMessage {

    public PrepareMessage(Long messageId, Long senderId, SenderType senderType, Long viewId, String digest, Long replicaId, Long sequenceNumber) {
        super(messageId, senderId, senderType, viewId, digest, replicaId, sequenceNumber);
    }
}
