package lab.coupon.claim.messaging.config;

import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
public class ClaimMessaging {
    public static final String QUEUE = "coupon.issue";
    static final String DEAD = "coupon.issue.dead";

    @Bean
    Queue issueQueue() {
        return QueueBuilder.durable(QUEUE).deadLetterExchange("").deadLetterRoutingKey(DEAD).build();
    }

    @Bean
    Queue deadQueue() {
        return QueueBuilder.durable(DEAD).build();
    }

    @Bean
    CachingConnectionFactory claimConnectionFactory(
            @Value("${spring.amqp.rabbitmq.host}") String host,
            @Value("${spring.amqp.rabbitmq.username}") String user,
            @Value("${spring.amqp.rabbitmq.password}") String password) {
        CachingConnectionFactory factory = new CachingConnectionFactory(host);
        factory.setUsername(user);
        factory.setPassword(password);
        factory.setPublisherConfirmType(CachingConnectionFactory.ConfirmType.CORRELATED);
        factory.setPublisherReturns(true);
        return factory;
    }

    @Bean
    RabbitTemplate claimRabbitTemplate(CachingConnectionFactory factory) {
        RabbitTemplate template = new RabbitTemplate(factory);
        template.setMandatory(true);
        return template;
    }

    @Bean
    RabbitAdmin claimAdmin(CachingConnectionFactory factory) {
        return new RabbitAdmin(factory);
    }

    @Bean
    SimpleRabbitListenerContainerFactory claimListenerFactory(CachingConnectionFactory factory) {
        SimpleRabbitListenerContainerFactory listener = new SimpleRabbitListenerContainerFactory();
        listener.setConnectionFactory(factory);
        listener.setDefaultRequeueRejected(false);
        listener.setPrefetchCount(10);
        return listener;
    }
}
