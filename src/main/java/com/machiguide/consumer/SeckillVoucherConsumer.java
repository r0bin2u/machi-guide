package com.machiguide.consumer;

import com.machiguide.entity.VoucherOrder;
import com.machiguide.service.IVoucherOrderService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;

import static com.machiguide.config.KafkaConfig.SECKILL_ORDER_TOPIC;

@Slf4j
@Component
public class SeckillVoucherConsumer {

    @Resource
    private IVoucherOrderService voucherOrderService;

    // @KafkaListener declares the message handler method;
    // the listener container pulls messages and, after the method returns successfully, commits the consumer group offset to the broker;
    // the broker stores it in the internal topic __consumer_offsets.
    @KafkaListener(topics = SECKILL_ORDER_TOPIC)
    public void consume(VoucherOrder voucherOrder) {
        log.info(
                "Received seckill order: orderId={}, userId={}, voucherId={}",
                voucherOrder.getId(),
                voucherOrder.getUserId(),
                voucherOrder.getVoucherId()
        );

        try {
            voucherOrderService.createVoucherOrder(voucherOrder);
        } catch (DuplicateKeyException e) {
            // The unique index on (user_id, voucher_id) rejected a second order for this user.
            // The transaction, including the stock deduction, was rolled back, so there is nothing to retry.
            log.warn(
                    "Skipped duplicate seckill order: orderId={}, userId={}, voucherId={}",
                    voucherOrder.getId(),
                    voucherOrder.getUserId(),
                    voucherOrder.getVoucherId()
            );
        }
    }
}
