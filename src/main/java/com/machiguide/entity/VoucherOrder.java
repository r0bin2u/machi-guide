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
 * 
 * </p>
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("tb_voucher_order")
public class VoucherOrder implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * Primary key
     */
    @TableId(value = "id", type = IdType.INPUT)
    private Long id; // voucher id

    /**
     * Id of the user who placed the order
     */
    private Long userId;

    /**
     * Id of the purchased voucher
     */
    private Long voucherId;

    /**
     * Payment method: 1 = balance, 2 = Alipay, 3 = WeChat
     */
    private Integer payType;

    /**
     * Order status: 1 = unpaid, 2 = paid, 3 = redeemed, 4 = canceled, 5 = refunding, 6 = refunded
     */
    private Integer status;

    /**
     * Order time
     */
    private LocalDateTime createTime;

    /**
     * Payment time
     */
    private LocalDateTime payTime;

    /**
     * Redemption time
     */
    private LocalDateTime useTime;

    /**
     * Refund time
     */
    private LocalDateTime refundTime;

    /**
     * Update time
     */
    private LocalDateTime updateTime;


}
