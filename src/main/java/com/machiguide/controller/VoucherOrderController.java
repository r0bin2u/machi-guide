package com.machiguide.controller;


import com.machiguide.dto.Result;
import com.machiguide.limiter.annotation.RateLimiter;
import com.machiguide.service.IVoucherOrderService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * <p>
 *  Front-end controller
 * </p>
 */
@RestController
@RequestMapping("/voucher-order")
public class VoucherOrderController {

    @Autowired
    private IVoucherOrderService voucherOrderService;

    // Per-user limit: a person clicks once or twice, a script keeps going
    @RateLimiter(
            key = "limit:seckill:",
            window = 10,
            limit = 5,
            message = "Too many requests. Please try again later.",
            type = RateLimiter.LimitType.USER
    )
    @PostMapping("seckill/{id}")
    public Result seckillVoucher(@PathVariable("id") Long voucherId) {

        return voucherOrderService.seckillVoucher(voucherId);
    }
}
