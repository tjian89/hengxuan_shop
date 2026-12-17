package com.mall.product.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("t_spu")
public class Spu {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long categoryId;
    private String name;
    private String subtitle;
    private String brand;
    private String mainImage;
    /** 1 上架 0 下架 */
    private Integer status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
