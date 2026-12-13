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
@TableName("tb_blog")
public class Blog implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * Primary key
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    /**
     * Shop id
     */
    private Long shopId;
    /**
     * User id
     */
    private Long userId;
    /**
     * User avatar
     */
    @TableField(exist = false)
    private String icon;
    /**
     * User name
     */
    @TableField(exist = false)
    private String name;
    /**
     * Whether the current user has liked it
     */
    @TableField(exist = false)
    private Boolean isLike;

    /**
     * Title
     */
    private String title;

    /**
     * Review photos, up to 9, separated by ","
     */
    private String images;

    /**
     * Review text
     */
    private String content;

    /**
     * Number of likes
     */
    private Integer liked;

    /**
     * Number of comments
     */
    private Integer comments;

    /**
     * Creation time
     */
    private LocalDateTime createTime;

    /**
     * Update time
     */
    private LocalDateTime updateTime;


}
