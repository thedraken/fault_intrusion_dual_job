package org.uni.lu.messages;


import org.uni.lu.SenderType;

import java.util.Objects;

public abstract class AbstractMessage {

    private final Long messageId;
    /**
     * Client requests and replies: the client's request timestamp t.
     * Pre-prepare, prepare and commit: the PBFT sequence number n assigned by the primary.
     */
    private final Long sequenceNumber;
    private final Long senderId;
    private final SenderType senderType;

    public AbstractMessage(Long messageId, Long senderId, SenderType senderType, Long sequenceNumber) {
        this.messageId = messageId;
        this.sequenceNumber = sequenceNumber;
        this.senderId = senderId;
        this.senderType = senderType;
    }

    public Long getMessageId() {
        return messageId;
    }

    public Long getSequenceNumber() {
        return sequenceNumber;
    }

    /***
     * A sender ID, another node cannot forge another's sender ID, as it's assumed to be signed by the sender. This is a prototype
     * @return Returns the sender's ID
     */
    public Long getSenderId() {
        return senderId;
    }

    public SenderType getSenderType() {
        return senderType;
    }

    @Override
    public boolean equals(Object o) {
        if (o == null || getClass() != o.getClass()) return false;
        AbstractMessage that = (AbstractMessage) o;
        return Objects.equals(getMessageId(), that.getMessageId()) && Objects.equals(getSequenceNumber(), that.getSequenceNumber()) && Objects.equals(getSenderId(), that.getSenderId()) && getSenderType() == that.getSenderType();
    }

    @Override
    public int hashCode() {
        return Objects.hash(getMessageId(), getSequenceNumber(), getSenderId(), getSenderType());
    }
}
