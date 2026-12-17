package com.mall.inventory.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 库存流水。唯一索引 (order_no, sku_id, type) 是幂等的最终防线：
 * 同一订单同一 SKU 的扣减/回补只会成功一次。
 */
@Data
@TableName("t_stock_log")
public class StockLog {

    public static final String TYPE_DEDUCT = "DEDUCT";
    public static final String TYPE_RELEASE = "RELEASE";

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private String orderNo;
    private Long skuId;
    private Integer quantity;
    private String type;
    private LocalDateTime createdAt;
}
