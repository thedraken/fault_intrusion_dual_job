package org.uni.lu.messages;

import org.uni.lu.SenderType;

import java.util.List;

public class NewViewMessage extends AbstractMessage {

    private final List<ViewChangeMessage> viewChanges;
    private final List<PrePrepareMessage> prePrepares;

    public NewViewMessage(Long messageId, Long senderId, Long newView, List<ViewChangeMessage> viewChanges, List<PrePrepareMessage> prePrepares) {
        super(messageId, senderId, SenderType.DRONE, newView);
        this.viewChanges = List.copyOf(viewChanges);
        this.prePrepares = List.copyOf(prePrepares);
    }

    public Long getNewView() {
        return getSequenceNumber();
    }

    public List<ViewChangeMessage> getViewChanges() {
        return viewChanges;
    }

    public List<PrePrepareMessage> getPrePrepares() {
        return prePrepares;
    }
}
