package com.rivers.moment.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.FanoutExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.rabbit.annotation.EnableRabbit;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.retry.RejectAndDontRequeueRecoverer;
import org.springframework.amqp.rabbit.config.RetryInterceptorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 动态审核 MQ 拓扑。
 *
 * <pre>
 * moment.review.exchange (direct)
 *   └── moment.review.request  (key=review.request) — 发起审核
 * approval.flow.exchange (fanout, approval-server 声明)
 *   └── moment.approval.events — 审核流程结果
 * </pre>
 *
 * @author rivers
 * @since 2026-11-17
 */
@Configuration
@EnableRabbit
@EnableScheduling
public class MomentRabbitConfig {

    public static final String REVIEW_EXCHANGE = "moment.review.exchange";
    public static final String REVIEW_REQUEST_QUEUE = "moment.review.request";
    public static final String REVIEW_REQUEST_KEY = "review.request";
    public static final String REVIEW_DLX = "moment.review.dlx";
    public static final String REVIEW_REQUEST_DLQ = "moment.review.request.dlq";

    public static final String APPROVAL_FLOW_EXCHANGE = "approval.flow.exchange";
    public static final String APPROVAL_EVENT_QUEUE = "moment.approval.events";
    public static final String APPROVAL_EVENT_DLQ = "moment.approval.events.dlq";

    public static final String LISTENER_FACTORY = "momentReviewListenerFactory";

    @Bean
    public DirectExchange reviewExchange() {
        return new DirectExchange(REVIEW_EXCHANGE, true, false);
    }

    @Bean
    public DirectExchange reviewDlx() {
        return new DirectExchange(REVIEW_DLX, true, false);
    }

    @Bean
    public Queue reviewRequestQueue() {
        return QueueBuilder.durable(REVIEW_REQUEST_QUEUE)
                .deadLetterExchange(REVIEW_DLX)
                .deadLetterRoutingKey(REVIEW_REQUEST_DLQ)
                .build();
    }

    @Bean
    public Queue reviewRequestDlq() {
        return QueueBuilder.durable(REVIEW_REQUEST_DLQ).build();
    }

    @Bean
    public Binding reviewRequestBinding() {
        return BindingBuilder.bind(reviewRequestQueue())
                .to(reviewExchange()).with(REVIEW_REQUEST_KEY);
    }

    @Bean
    public Binding reviewRequestDlqBinding() {
        return BindingBuilder.bind(reviewRequestDlq())
                .to(reviewDlx()).with(REVIEW_REQUEST_DLQ);
    }

    /** approval-server 自身的 fanout 交换机，这里声明绑定自己的结果队列 */
    @Bean
    public FanoutExchange approvalFlowExchange() {
        return new FanoutExchange(APPROVAL_FLOW_EXCHANGE, true, false);
    }

    @Bean
    public Queue approvalEventQueue() {
        return QueueBuilder.durable(APPROVAL_EVENT_QUEUE)
                .deadLetterExchange(REVIEW_DLX)
                .deadLetterRoutingKey(APPROVAL_EVENT_DLQ)
                .build();
    }

    @Bean
    public Queue approvalEventDlq() {
        return QueueBuilder.durable(APPROVAL_EVENT_DLQ).build();
    }

    @Bean
    public Binding approvalEventBinding() {
        return BindingBuilder.bind(approvalEventQueue()).to(approvalFlowExchange());
    }

    @Bean
    public Binding approvalEventDlqBinding() {
        return BindingBuilder.bind(approvalEventDlq())
                .to(reviewDlx()).with(APPROVAL_EVENT_DLQ);
    }

    /** 本地重试 3 次后进入队列 DLQ，避免无限 requeue 空转 */
    @Bean(LISTENER_FACTORY)
    public SimpleRabbitListenerContainerFactory momentReviewListenerFactory(
            ConnectionFactory connectionFactory) {
        var factory = new SimpleRabbitListenerContainerFactory();
        factory.setConnectionFactory(connectionFactory);
        factory.setDefaultRequeueRejected(false);
        factory.setAdviceChain(RetryInterceptorBuilder.stateless()
                .maxRetries(3)
                .backOffOptions(1000, 2.0, 5000)
                .recoverer(new RejectAndDontRequeueRecoverer())
                .build());
        return factory;
    }
}