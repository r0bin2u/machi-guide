package com.machiguide.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * <p>
 * Seckill voucher table, one-to-one with the voucher table
 * </p>
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("tb_seckill_voucher")
public class SeckillVoucher implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * Id of the associated voucher
     */
    @TableId(value = "voucher_id", type = IdType.INPUT)
    private Long voucherId;

    /**
     * Stock
     */
    private Integer stock;

    /**
     * Creation time
     */
    private LocalDateTime createTime;

    /**
     * Effective time
     */
    private LocalDateTime beginTime;

    /**
     * Expiration time
     */
    private LocalDateTime endTime;

    /**
     * Update time
     */
    private LocalDateTime updateTime;


}
