package com.machiguide.service.impl;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.machiguide.dto.Result;
import com.machiguide.entity.SeckillVoucher;
import com.machiguide.entity.VoucherOrder;
import com.machiguide.mapper.VoucherOrderMapper;
import com.machiguide.service.ISeckillVoucherService;
import com.machiguide.service.IVoucherOrderService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.machiguide.utils.RedisConstants;
import com.machiguide.utils.RedisIdWorker;
import com.machiguide.utils.UserHolder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

import static com.machiguide.config.KafkaConfig.SECKILL_ORDER_TOPIC;

/**
 * <p>
 *  Service implementation class
 * </p>
 */
@Service
@Slf4j
public class VoucherOrderServiceImpl extends ServiceImpl<VoucherOrderMapper, VoucherOrder> implements IVoucherOrderService {

    @Autowired
    private ISeckillVoucherService seckillVoucherService;
    @Autowired
    private RedisIdWorker redisIdWorker;
    @Autowired
    private StringRedisTemplate stringRedisTemplate;
    @Autowired
    private KafkaTemplate<String, VoucherOrder> kafkaTemplate;

    // Lua script that checks stock and the one-order-per-user rule atomically
    private static final DefaultRedisScript<Long> SECKILL_SCRIPT;
    static {
        SECKILL_SCRIPT = new DefaultRedisScript<>();
        SECKILL_SCRIPT.setLocation(new ClassPathResource("seckill.lua"));
        SECKILL_SCRIPT.setResultType(Long.class);
    }

    // Local cache of flash-sale vouchers, so the time-window check does not hit MySQL on every request
    private final Cache<Long, SeckillVoucher> seckillVoucherCache = Caffeine.newBuilder()
            .maximumSize(1000)
            .expireAfterWrite(1, TimeUnit.MINUTES)
            .build();

    @Override
    public Result seckillVoucher(Long voucherId) {
        // 1. Check that the flash sale is currently running
        SeckillVoucher voucher = seckillVoucherCache.get(voucherId, seckillVoucherService::getById);
        if (voucher == null) {
            return Result.fail("Voucher not found");
        }
        LocalDateTime now = LocalDateTime.now();
        if (voucher.getBeginTime().isAfter(now)) {
            return Result.fail("The flash sale has not started yet");
        }
        if (voucher.getEndTime().isBefore(now)) {
            return Result.fail("The flash sale has ended");
        }

        // 2. Run the Lua script: check stock and duplicate orders, then deduct stock in Redis
        Long userId = UserHolder.getUser().getId();
        Long result = stringRedisTemplate.execute(
                SECKILL_SCRIPT,
                Collections.emptyList(),
                voucherId.toString(), userId.toString()
        );
        int r = result.intValue();
        if (r != 0) {
            // A non-zero result means the user is not eligible
            return Result.fail(r == 1 ? "Insufficient stock" : "Duplicate orders are not allowed");
        }

        // 3. Build the order message
        long orderId = redisIdWorker.nextId("order");
        VoucherOrder voucherOrder = new VoucherOrder();
        voucherOrder.setUserId(userId);
        voucherOrder.setId(orderId);
        voucherOrder.setVoucherId(voucherId);

        // 4. Send the order to Kafka; the consumer writes it to MySQL asynchronously
        try {
            sendOrderToKafka(voucherOrder);
        } catch (RuntimeException e) {
            log.error("Failed to send seckill order to Kafka, rolling back Redis: orderId={}", orderId, e);
            rollbackSeckill(voucherId, userId);
            return Result.fail("Failed to place the order, please try again");
        }

        // 5. Return the order ID
        return Result.ok(orderId);
    }

    @Override
    @Transactional
    public void createVoucherOrder(VoucherOrder voucherOrder) {
        // 1. One order per user
        Long userId  = voucherOrder.getUserId();
        Long voucherId = voucherOrder.getVoucherId();

        int count = query().eq("user_id", userId).eq("voucher_id", voucherId).count();
        if (count > 0) {
            log.error("Voucher order already exists");
            return;
        }

        // 2. Deduct stock
        boolean success = seckillVoucherService.update()
                .setSql("stock = stock - 1")
                .eq("voucher_id", voucherId).gt("stock", 0) // Optimistic locking
                .update();
        if (!success) {
            log.error("Insufficient stock");
            return;
        }

        // 3. Save the voucher order
        save(voucherOrder);
    }

    /**
     * Sends a seckill order to Kafka and waits for Broker acknowledgment.
     */
    private void sendOrderToKafka(VoucherOrder voucherOrder) {
        try {
            kafkaTemplate.send(SECKILL_ORDER_TOPIC, voucherOrder.getUserId().toString(), voucherOrder).get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(
                    "Interrupted while sending the order to Kafka", e
            );
        } catch (ExecutionException e) {
            throw new IllegalStateException(
                    "Failed to send the order to Kafka", e
            );
        }
    }

    /**
     * Undoes what seckill.lua did when the order could not be handed to Kafka,
     * so the stock is not lost and the user can try again.
     */
    private void rollbackSeckill(Long voucherId, Long userId) {
        stringRedisTemplate.opsForSet().remove(RedisConstants.SECKILL_ORDER_KEY + voucherId, userId.toString());
        stringRedisTemplate.opsForValue().increment(RedisConstants.SECKILL_STOCK_KEY + voucherId);
    }
}
