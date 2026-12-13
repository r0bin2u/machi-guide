package com.machiguide.service.impl;

import com.machiguide.entity.SeckillVoucher;
import com.machiguide.mapper.SeckillVoucherMapper;
import com.machiguide.service.ISeckillVoucherService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

/**
 * <p>
 * Flash sale voucher table, one-to-one with vouchers Service implementation
 * </p>
 *
 * @since 2022-01-04
 */
@Service
public class SeckillVoucherServiceImpl extends ServiceImpl<SeckillVoucherMapper, SeckillVoucher> implements ISeckillVoucherService {

}
