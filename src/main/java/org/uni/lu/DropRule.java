package org.uni.lu;

import org.uni.lu.devices.AbstractSender;
import org.uni.lu.messages.AbstractMessage;

@FunctionalInterface
public interface DropRule {

    boolean drop(AbstractSender from, AbstractSender to, AbstractMessage message, long round);
}
