package com.mooc.common.autoconfigure.mq;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessagePostProcessor;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.core.ReturnedMessage;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class RabbitMqHelperTest {
    private RabbitTemplate template;
    private RabbitMqHelper helper;

    @BeforeEach
    void setUp() {
        template = mock(RabbitTemplate.class);
        ConnectionFactory connection = mock(ConnectionFactory.class);
        when(template.getConnectionFactory()).thenReturn(connection);
        when(connection.isPublisherConfirms()).thenReturn(true);
        when(connection.isPublisherReturns()).thenReturn(true);
        when(template.isMandatoryFor(any(Message.class))).thenReturn(true);
        helper = new RabbitMqHelper(template);
    }

    private void simulate(boolean ack, boolean returned) {
        doAnswer(invocation -> {
            MessagePostProcessor processor = invocation.getArgument(3);
            CorrelationData data = invocation.getArgument(4);
            Message message = processor.postProcessMessage(new Message(new byte[0], new MessageProperties()));
            assertEquals("request-1", message.getMessageProperties().getMessageId());
            assertEquals(MessageDeliveryMode.PERSISTENT, message.getMessageProperties().getDeliveryMode());
            if (returned) {
                data.setReturned(new ReturnedMessage(message, 312, "NO_ROUTE", "exchange", "key"));
            }
            data.getFuture().set(new CorrelationData.Confirm(ack, ack ? null : "nack"));
            return null;
        }).when(template).convertAndSend(eq("exchange"), eq("key"), eq("payload"),
                any(MessagePostProcessor.class), any(CorrelationData.class));
    }

    @Test
    void ackWithoutReturnSucceeds() {
        simulate(true, false);
        assertDoesNotThrow(() -> helper.sendConfirmed("exchange", "key", "payload", "request-1"));
    }

    @Test
    void ackWithReturnFails() {
        simulate(true, true);
        assertTrue(assertThrows(IllegalStateException.class, () ->
                helper.sendConfirmed("exchange", "key", "payload", "request-1")).getMessage().contains("NO_ROUTE"));
    }

    @Test
    void nackFails() {
        simulate(false, false);
        assertTrue(assertThrows(IllegalStateException.class, () ->
                helper.sendConfirmed("exchange", "key", "payload", "request-1")).getMessage().contains("nack"));
    }

    @Test
    void timeoutRemainsUnknown() {
        assertThrows(IllegalStateException.class, () ->
                helper.sendConfirmed("exchange", "key", "payload", "request-1"));
    }
}