package com.mall.product.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * SKU 只存价格与规格，库存归库存服务，避免商品与库存双写不一致。
 */
@Data
@TableName("t_sku")
public class Sku {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long spuId;
    private String title;
    private String image;
    private BigDecimal price;
    /** 规格 JSON，如 {"颜色":"黑色","容量":"256G"} */
    private String specs;
    private Integer status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
