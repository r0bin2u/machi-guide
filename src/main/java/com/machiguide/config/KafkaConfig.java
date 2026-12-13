package com.machiguide.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.TopicPartition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.SeekToCurrentErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

@Configuration
public class KafkaConfig {

    public static final String SECKILL_ORDER_TOPIC = "seckill-voucher-order";

    public static final String SECKILL_ORDER_DLT_TOPIC = "seckill-voucher-order.DLT";

    @Bean
    public NewTopic seckillOrderTopic() {
        return TopicBuilder.name(SECKILL_ORDER_TOPIC)
                .partitions(3)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic seckillOrderDltTopic() {
        return TopicBuilder.name(SECKILL_ORDER_DLT_TOPIC)
                .partitions(3)
                .replicas(1)
                .build();
    }

    @Bean
    public SeekToCurrentErrorHandler kafkaErrorHandler(
            KafkaTemplate<Object, Object> kafkaTemplate){

        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(
                kafkaTemplate,
                (record, exception) -> new TopicPartition(SECKILL_ORDER_DLT_TOPIC, record.partition()
                )
        );
        return new SeekToCurrentErrorHandler(
                recoverer,
                new FixedBackOff(1000L, 2L)
        );

    }

}
