package com.machiguide.controller;


import com.machiguide.dto.Result;
import com.machiguide.entity.Voucher;
import com.machiguide.service.IVoucherService;
import com.machiguide.service.cache.VoucherListCacheService;
import com.machiguide.utils.AdminOnly;
import org.springframework.web.bind.annotation.*;

import javax.annotation.Resource;

/**
 * <p>
 *  Front-end controller
 * </p>
 */
@RestController
@RequestMapping("/voucher")
public class VoucherController {

    @Resource
    private IVoucherService voucherService;

    @Resource
    private VoucherListCacheService voucherListCacheService;

    /**
     * Add a regular voucher
     * @param voucher voucher details
     * @return voucher ID
     */
    @AdminOnly
    @PostMapping
    public Result addVoucher(@RequestBody Voucher voucher) {
        voucherService.save(voucher);
        // Evict the shop's cached voucher list so the new voucher shows up right away
        voucherListCacheService.evict(voucher.getShopId());
        return Result.ok(voucher.getId());
    }

    /**
     * Add a flash-sale voucher
     * @param voucher voucher details, including flash-sale details
     * @return voucher ID
     */
    @AdminOnly
    @PostMapping("seckill")
    public Result addSeckillVoucher(@RequestBody Voucher voucher) {
        voucherService.addSeckillVoucher(voucher);
        // Evict here, after the transaction has committed, so a concurrent read cannot re-cache the old list
        voucherListCacheService.evict(voucher.getShopId());
        return Result.ok(voucher.getId());
    }

    /**
     * Query the voucher list for a shop
     * @param shopId shop ID
     * @return voucher list
     */
    @GetMapping("/list/{shopId}")
    public Result queryVoucherOfShop(@PathVariable("shopId") Long shopId) {
       return voucherService.queryVoucherOfShop(shopId);
    }
}
