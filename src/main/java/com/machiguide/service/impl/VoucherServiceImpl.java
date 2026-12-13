package com.machiguide.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.machiguide.dto.Result;
import com.machiguide.entity.Voucher;
import com.machiguide.mapper.VoucherMapper;
import com.machiguide.entity.SeckillVoucher;
import com.machiguide.service.ISeckillVoucherService;
import com.machiguide.service.IVoucherService;
import com.machiguide.service.cache.VoucherListCacheService;
import com.machiguide.utils.RedisConstants;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.Resource;
import java.util.List;

/**
 * <p>
 *  Service implementation class
 * </p>
 */
@Service
public class VoucherServiceImpl extends ServiceImpl<VoucherMapper, Voucher> implements IVoucherService {

    @Autowired
    private ISeckillVoucherService seckillVoucherService;
    @Autowired
    private StringRedisTemplate stringRedisTemplate;
    @Autowired
    private VoucherListCacheService voucherListCacheService;

    @Override
    public Result queryVoucherOfShop(Long shopId) {
        // Query vouchers through the multi-level cache
        List<Voucher> vouchers = voucherListCacheService.getVoucherByShopId(shopId);
        return Result.ok(vouchers);
    }

    @Override
    @Transactional
    public void addSeckillVoucher(Voucher voucher) {
        // Save the voucher
        save(voucher);
        // Save the seckill information
        SeckillVoucher seckillVoucher = new SeckillVoucher();
        seckillVoucher.setVoucherId(voucher.getId());
        seckillVoucher.setStock(voucher.getStock());
        seckillVoucher.setBeginTime(voucher.getBeginTime());
        seckillVoucher.setEndTime(voucher.getEndTime());
        seckillVoucherService.save(seckillVoucher);
        // Save the seckill stock to Redis
        stringRedisTemplate.opsForValue().set(RedisConstants.SECKILL_STOCK_KEY + voucher.getId(), voucher.getStock().toString());


    }
}
