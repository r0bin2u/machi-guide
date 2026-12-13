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
@TableName("tb_blog_comments")
public class BlogComments implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * Primary key
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * User id
     */
    private Long userId;

    /**
     * Blog id
     */
    private Long blogId;

    /**
     * Id of the associated top-level comment, 0 if this is a top-level comment
     */
    private Long parentId;

    /**
     * Id of the comment being replied to
     */
    private Long answerId;

    /**
     * Reply content
     */
    private String content;

    /**
     * Number of likes
     */
    private Integer liked;

    /**
     * Status: 0 = normal, 1 = reported, 2 = viewing disabled
     */
    private Integer status;

    /**
     * Creation time
     */
    private LocalDateTime createTime;

    /**
     * Update time
     */
    private LocalDateTime updateTime;

    @TableField(exist = false)
    private String userName;

    @TableField(exist = false)
    private String userIcon;

    @TableField(exist = false)
    private String answerUserName;

}
