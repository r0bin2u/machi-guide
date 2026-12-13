package com.machiguide.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("tb_shop")
public class Shop implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * Primary key
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * Shop name
     */
    private String name;

    /**
     * Shop type id
     */
    private Long typeId;

    /**
     * Shop images, multiple images separated by ','
     */
    private String images;

    /**
     * Business district, e.g. Lujiazui
     */
    private String area;

    /**
     * Address
     */
    private String address;

    /**
     * Longitude
     */
    private Double x;

    /**
     * Latitude
     */
    private Double y;

    /**
     * Average price, as an integer
     */
    private Long avgPrice;

    /**
     * Sales volume
     */
    private Integer sold;

    /**
     * Number of comments
     */
    private Integer comments;

    /**
     * Rating, 1 to 5, stored multiplied by 10 to avoid decimals
     */
    private Integer score;

    /**
     * Business hours, e.g. 10:00-22:00
     */
    private String openHours;

    /**
     * Creation time
     */
    private LocalDateTime createTime;

    /**
     * Update time
     */
    private LocalDateTime updateTime;


    @TableField(exist = false)
    private Double distance;
}
